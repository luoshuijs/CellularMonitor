#include "dci.h"
#include <fcntl.h>
#include <pthread.h>
#include <string.h>
#include <unistd.h>
#include <dlfcn.h>
#include <errno.h>
#include <inttypes.h>
#include <poll.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdatomic.h>
#include <stdlib.h>
#include <time.h>

typedef void (*StreamCallback)(unsigned char *, int);

enum {
    DCI_SUCCESS = 1001, B97F = 0xb97f
};
static atomic_uint frames;
static atomic_uint secure_frames;

static pthread_mutex_t output_lock = PTHREAD_MUTEX_INITIALIZER;
static int output_fd = -1;
static int cancel_fd = -1;

static void emit(const char *line) {
    // A Binder client may close its pipe between poll and write.
    sigset_t pipe_signal, old_mask;
    sigemptyset(&pipe_signal);
    sigaddset(&pipe_signal, SIGPIPE);
    if (pthread_sigmask(SIG_BLOCK, &pipe_signal, &old_mask) != 0) return;
    size_t left = strlen(line);
    pthread_mutex_lock(&output_lock);
    while (left && output_fd >= 0) {
        struct pollfd fds[] = {{cancel_fd, POLLIN,  0},
                               {output_fd, POLLOUT, 0}};
        int rc = poll(fds, 2, -1);
        if (rc < 0 && errno == EINTR) continue;
        if (rc < 0 || fds[0].revents || !(fds[1].revents & POLLOUT)) break;
        ssize_t n = write(output_fd, line, left);
        if (n < 0 && (errno == EINTR || errno == EAGAIN)) continue;
        if (n < 0 && errno == EPIPE && !sigismember(&old_mask, SIGPIPE)) {
            struct timespec now = {0};
            while (sigtimedwait(&pipe_signal, NULL, &now) < 0 && errno == EINTR) {}
        }
        if (n <= 0) break;
        line += n;
        left -= (size_t) n;
    }
    pthread_mutex_unlock(&output_lock);
    pthread_sigmask(SIG_SETMASK, &old_mask, NULL);
}

static void ignore_event(unsigned char *data, int size) {
    (void) data;
    (void) size;
}

static void receive_log(unsigned char *data, int size) {
    if (!data || size < 16) return;
    int length = data[0] | data[1] << 8;
    int code = data[2] | data[3] << 8;
    if (length != size || code != B97F) {
        if (size >= 32 && data[0] == 0x9e && data[1] == 1) {
            int inner_size = data[20] | data[21] << 8;
            int inner_code = data[22] | data[23] << 8;
            if (inner_code == B97F && inner_size >= 12 && inner_size <= size - 20)
                atomic_fetch_add(&secure_frames, 1);
        }
        return;
    }
    static const char digits[] = "0123456789abcdef";
    struct timespec t;
    clock_gettime(CLOCK_BOOTTIME, &t);
    int64_t ms = (int64_t) t.tv_sec * 1000 + t.tv_nsec / 1000000;
    size_t capacity = (size_t) size * 2 + 64;
    char *line = malloc(capacity);
    if (!line) return;
    int prefix = snprintf(line, capacity, "DCI_FRAME %"
    PRId64
    " ", ms);
    char *hex = line + prefix;
    for (int i = 0; i < size; ++i) {
        hex[2 * i] = digits[data[i] >> 4];
        hex[2 * i + 1] = digits[data[i] & 15];
    }
    hex[size * 2] = '\n';
    hex[size * 2 + 1] = 0;
    emit(line);
    atomic_fetch_add(&frames, 1);
    free(line);
}

int capture_dci(void *lib, int sink, int cancel, int notification_signal) {
    int flags = fcntl(sink, F_GETFL);
    if (flags < 0 || fcntl(sink, F_SETFL, flags | O_NONBLOCK) < 0) return 2;
    int (*init)(void *) = dlsym(lib, "Diag_LSM_Init");
    int (*deinit)(void) = dlsym(lib, "Diag_LSM_DeInit");
    int (*reg)(int *, void *, int, void *) = dlsym(lib, "diag_register_dci_client");
    int
    (*stream)(int, StreamCallback, StreamCallback) = dlsym(lib, "diag_register_dci_stream_proc");
    int (*config)(int, int, uint16_t *, int) = dlsym(lib, "diag_log_stream_config");
    int (*set_version)(int, int) = dlsym(lib, "diag_dci_set_version");
    int (*release)(int *) = dlsym(lib, "diag_release_dci_client");
    if (!init || !deinit || !reg || !stream || !config || !release || !init(NULL)) return 2;

    int client = 0, sig = notification_signal;
    pthread_mutex_lock(&output_lock);
    output_fd = sink;
    cancel_fd = cancel;
    atomic_store(&frames, 0);
    atomic_store(&secure_frames, 0);
    pthread_mutex_unlock(&output_lock);
    uint32_t mask = 2;
    uint16_t code = B97F;
    int result = reg(&client, &mask, 0, &sig);
    if (result == DCI_SUCCESS) {
        result = stream(client, receive_log, ignore_event);
        if (result == DCI_SUCCESS) result = config(client, 1, &code, 1);
        if (result == DCI_SUCCESS) {
            emit("DCI_STATE subscribed\n");
            struct pollfd inputs[] = {{cancel, POLLIN, 0},
                                      {sink,   0,      0}};
            unsigned previous = 0, previous_secure = 0;
            int tried_v2 = 0;
            for (;;) {
                int ready = poll(inputs, 2, 10000);
                if (ready < 0 && errno == EINTR) continue;
                if (ready != 0) break;
                unsigned current = atomic_load(&frames);
                unsigned secure = atomic_load(&secure_frames);
                if (current == previous) {
                    if (secure != previous_secure) {
                        char line[48];
                        snprintf(line, sizeof(line), "DCI_SECURE %u\n", secure - previous_secure);
                        emit(line);
                    } else {
                        if (current == 0 && !tried_v2 && set_version) {
                            tried_v2 = 1;
                            if (set_version(client, 2) == DCI_SUCCESS)
                                emit("DCI_STATE version_2\n");
                        }
                        emit("DCI_STATE no_frames\n");
                    }
                }
                previous_secure = secure;
                previous = current;
            }
            result = config(client, 0, &code, 1);
        }
        if (release(&client) != DCI_SUCCESS) result = -1;
    }
    if (!deinit()) result = -1;
    pthread_mutex_lock(&output_lock);
    output_fd = cancel_fd = -1;
    pthread_mutex_unlock(&output_lock);
    return result == DCI_SUCCESS ? 0 : 3;
}


