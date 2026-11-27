#include "protocol.h"
#include <dlfcn.h>
#include <inttypes.h>
#include <poll.h>
#include <stdio.h>
#include <time.h>

typedef int (*Init)(void *, unsigned, void *, void *, void *, unsigned, void **);

typedef int (*Query)(void *, unsigned, void *, unsigned, void *, unsigned, unsigned *, unsigned);

typedef int (*Release)(void *);

static int64_t now_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_BOOTTIME, &t);
    return (int64_t) t.tv_sec * 1000 + t.tv_nsec / 1000000;
}

static bool
request(Query query, void *client, unsigned id, uint8_t *data, unsigned cap, unsigned *len) {
    *len = 0;
    int rc = query(client, id, NULL, 0, data, cap, len, 2500);
    if (rc || *len > cap) {
        fprintf(stderr, "NAS 0x%x failed (%d)\n", id, rc);
        return false;
    }
    return true;
}

static void sample(Query query, void *client) {
    uint8_t data[8192];
    unsigned len;
    Cell cell;
    if (!request(query, client, 0x43, data, sizeof(data), &len)) {
        puts("{\"status\":\"query_error\"}");
        return;
    }
    if (!decode_cell(data, len, &cell)) {
        uint8_t signal[2048], radio[2048];
        unsigned signal_len, radio_len;
        int64_t at = now_ms();
        int snr = request(query, client, 0x4f, signal, sizeof(signal), &signal_len)
                  ? lte_snr(signal, signal_len) : INT16_MIN;
        if (!request(query, client, 0x31, radio, sizeof(radio), &radio_len)) radio_len = 0;
        if (!emit_lte_sample(data, len, at, snr, radio, radio_len))
            puts("{\"status\":\"no_cell\"}");
        return;
    }
    int64_t timestamp = now_ms();
    Radio rf = {0};
    if (request(query, client, 0x31, data, sizeof(data), &len))
        rf = decode_radio(data, len, cell.channel);
    printf("{\"status\":\"sample\",\"ms\":%"
    PRId64
    ",\"plmn\":\"%s\",\"pci\":%u,"
    "\"nci\":%"
    PRIu64
    ",\"tac\":%u,\"arfcn\":%u,\"rsrp\":%d,"
    "\"rsrq\":%d,\"snr\":%d,\"band\":%u,\"bandwidth\":%u}\n",
            timestamp, cell.plmn, cell.pci, cell.nci, cell.tac, cell.channel,
            cell.rsrp, cell.rsrq, cell.snr, rf.band, rf.bandwidth);
}

int capture_nas(void *services, void *cci) {
    void *nas = dlsym(services, "nas_qmi_idl_service_object_v01");
    Init init = (Init) dlsym(cci, "qmi_client_init_instance");
    Query query = (Query) dlsym(cci, "qmi_client_send_raw_msg_sync");
    Release release = (Release) dlsym(cci, "qmi_client_release");
    if (!nas || !init || !query || !release) {
        fputs("Incompatible NAS library\n", stderr);
        return 2;
    }
    void *client = NULL;
    int rc = init(nas, 0xffff, NULL, NULL, NULL, 3000, &client);
    if (rc) {
        fprintf(stderr, "NAS init failed (%d)\n", rc);
        return 3;
    }
    struct pollfd input = {.fd=0, .events=POLLIN};
    do {
        sample(query, client);
    } while (poll(&input, 1, 1000) == 0);
    release(client);
    return 0;
}



