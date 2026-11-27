#define _GNU_SOURCE
#include "dci.h"
#include <dlfcn.h>
#include <errno.h>
#include <poll.h>
#include <signal.h>
#include <stddef.h>
#include <stdio.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>

int capture_nas(void *services, void *cci);

static int accept_service(const char *name) {
    struct sockaddr_un address = {.sun_family = AF_UNIX};
    size_t length = strlen(name);
    if (!length || length >= sizeof(address.sun_path)) return -1;
    memcpy(address.sun_path + 1, name, length);
    int listener = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (listener < 0) return -1;
    int peer = -1;
    if (bind(listener, (struct sockaddr *)&address,
             offsetof(struct sockaddr_un, sun_path) + 1 + length) == 0 && listen(listener, 1) == 0) {
        puts("READY");
        fflush(stdout);
        struct pollfd fds[] = {{listener, POLLIN, 0}, {STDIN_FILENO, POLLIN, 0}};
        if (poll(fds, 2, 5000) > 0 && !fds[1].revents && (fds[0].revents & POLLIN)) {
            peer = accept4(listener, NULL, NULL, SOCK_CLOEXEC);
            if (peer >= 0) {
                struct ucred credentials;
                socklen_t size = sizeof(credentials);
                if (getsockopt(peer, SOL_SOCKET, SO_PEERCRED, &credentials, &size) ||
                    credentials.uid != getuid() || credentials.pid != getppid()) {
                    close(peer);
                    peer = -1;
                }
            }
        }
    }
    close(listener);
    return peer;
}

static void *load_vendor(int peer, const char *name) {
    void *library = dlopen(name, RTLD_NOW);
    if (!library) dprintf(peer, "ERROR %s\n", dlerror());
    return library;
}

int main(int argc, char **argv) {
    if (argc != 3 || (strcmp(argv[1], "nas") && strcmp(argv[1], "dci"))) return 2;
    setvbuf(stdout, NULL, _IOLBF, 0);
    signal(SIGPIPE, SIG_IGN);
    int peer = accept_service(argv[2]);
    if (peer < 0) return 2;
    int rc = 2;
    if (strcmp(argv[1], "dci") == 0) {
        signal(SIGUSR1, SIG_IGN);
        void *diag = load_vendor(peer, "libdiag.so");
        if (diag && dprintf(peer, "OK\n") > 0)
            rc = capture_dci(diag, peer, STDIN_FILENO, SIGUSR1);
    } else {
        void *services = load_vendor(peer, "libqmiservices.so");
        void *cci = services ? load_vendor(peer, "libqmi_cci.so") : NULL;
        if (cci && dprintf(peer, "OK\n") > 0 && dup2(peer, STDOUT_FILENO) >= 0)
            rc = capture_nas(services, cci);
    }
    close(peer);
    return rc;
}

