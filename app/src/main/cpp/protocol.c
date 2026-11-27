#include "protocol.h"
#include <stdio.h>
#include <inttypes.h>

typedef struct {
    const uint8_t *data;
    size_t size;
} Field;

static unsigned le16(const uint8_t *p) { return p[0] | ((unsigned) p[1] << 8); }

static uint32_t le32(const uint8_t *p) { return le16(p) | ((uint32_t) le16(p + 2) << 16); }

static bool fields(const uint8_t *p, size_t n, Field out[256]) {
    while (n) {
        if (n < 3) return false;
        unsigned id = p[0], len = le16(p + 1);
        if (len > n - 3 || out[id].data) return false;
        out[id] = (Field) {p + 3, len};
        p += 3 + len;
        n -= 3 + len;
    }
    return out[2].size == 4 && le32(out[2].data) == 0;
}

static bool decode_plmn(const uint8_t *p, char out[8]) {
    unsigned digits[] = {p[0] & 15, p[0] >> 4, p[1] & 15, p[2] & 15, p[2] >> 4, p[1] >> 4};
    for (unsigned i = 0; i < 6; ++i)
        if (digits[i] > 9 && !(i == 5 && digits[i] == 15)) return false;
    snprintf(out, 8, "%u%u%u-%u%u", digits[0], digits[1], digits[2], digits[3], digits[4]);
    if (digits[5] != 15) {
        out[6] = (char) ('0' + digits[5]);
        out[7] = 0;
    }
    return true;
}

bool decode_cell(const uint8_t *bytes, size_t size, Cell *cell) {
    Field f[256] = {0};
    if (!fields(bytes, size, f) || f[0x2e].size != 4 || f[0x2f].size != 22) return false;
    const uint8_t *p = f[0x2f].data;
    if (!decode_plmn(p, cell->plmn)) return false;
    cell->channel = le32(f[0x2e].data);
    cell->tac = ((unsigned) p[3] << 16) | ((unsigned) p[4] << 8) | p[5];
    cell->nci = le32(p + 6) | ((uint64_t) le32(p + 10) << 32);
    cell->pci = le16(p + 14);
    cell->rsrq = (int16_t) le16(p + 16);
    cell->rsrp = (int16_t) le16(p + 18);
    cell->snr = (int16_t) le16(p + 20);
    return cell->pci <= 1007 && cell->nci < (UINT64_C(1) << 36) && cell->channel <= 3279165;
}

static const unsigned bands[] = {
        [250] = 1,
        [251] = 2,
        [252] = 3,
        [253] = 5,
        [254] = 7,
        [255] = 8,
        [256] = 20,
        [257] = 28,
        [258] = 38,
        [259] = 41,
        [260] = 50,
        [261] = 51,
        [262] = 66,
        [263] = 70,
        [264] = 71,
        [265] = 74,
        [266] = 75,
        [267] = 76,
        [268] = 77,
        [269] = 78,
        [270] = 79,
        [271] = 80,
        [272] = 81,
        [273] = 82,
        [274] = 83,
        [275] = 84,
        [276] = 85,
        [277] = 257,
        [278] = 258,
        [279] = 259,
        [280] = 260,
        [281] = 261,
        [282] = 12,
        [283] = 25,
        [284] = 34,
        [285] = 39,
        [286] = 40,
        [287] = 65,
        [288] = 86,
        [289] = 48,
        [290] = 14,
        [291] = 13,
        [292] = 18,
        [293] = 26,
        [294] = 30,
        [295] = 29,
        [296] = 53,
        [297] = 46,
        [298] = 91,
        [299] = 92,
        [300] = 93,
        [301] = 94,
        [315] = 100,
        [316] = 101,
};
static const unsigned widths[] = {
        [6] = 5,
        [7] = 10,
        [8] = 15,
        [9] = 20,
        [10] = 25,
        [11] = 30,
        [12] = 40,
        [13] = 50,
        [14] = 60,
        [15] = 80,
        [16] = 90,
        [17] = 100,
        [18] = 200,
        [19] = 400,
        [24] = 70,
};

static bool list_valid(Field f, unsigned stride) {
    return f.size && f.size == 1u + f.data[0] * stride;
}

Radio decode_radio(const uint8_t *bytes, size_t size, uint32_t channel) {
    Field fields_by_id[256] = {0};
    Radio r = {0};
    if (!fields(bytes, size, fields_by_id)) return r;
    Field carriers = fields_by_id[0x11], bandwidths = fields_by_id[0x12];
    if (!list_valid(carriers, 7)) return r;
    unsigned nr = 0, matches = 0;
    for (unsigned i = 0; i < carriers.data[0]; ++i) {
        const uint8_t *p = carriers.data + 1 + 7 * i;
        if (p[0] != 12) continue;
        ++nr;
        if (le32(p + 3) != channel) continue;
        ++matches;
        unsigned code = le16(p + 1);
        if (code < sizeof(bands) / sizeof(*bands)) r.band = bands[code];
    }
    if (matches != 1) return (Radio) {0};
    if (nr != 1 || !list_valid(bandwidths, 5)) return r;
    unsigned count = 0;
    for (unsigned i = 0; i < bandwidths.data[0]; ++i) {
        const uint8_t *p = bandwidths.data + 1 + 5 * i;
        if (p[0] != 12) continue;
        ++count;
        uint32_t code = le32(p + 1);
        if (code < sizeof(widths) / sizeof(*widths)) r.bandwidth = widths[code];
    }
    if (count != 1) r.bandwidth = 0;
    return r;
}

int lte_snr(const uint8_t *data, size_t size) {
    Field f[256] = {0};
    if (!fields(data, size, f) || f[0x14].size != 6) return INT16_MIN;
    return (int16_t) le16(f[0x14].data + 4);
}

int lte_width(const uint8_t *data, size_t size, unsigned channel) {
    Field f[256] = {0};
    if (!fields(data, size, f) || !list_valid(f[0x11], 7) || !list_valid(f[0x12], 5)) return 0;
    unsigned carriers = 0, widths_found = 0, width = 0;
    static const unsigned khz[] = {1400, 3000, 5000, 10000, 15000, 20000};
    for (unsigned i = 0; i < f[0x11].data[0]; ++i) {
        const uint8_t *entry = f[0x11].data + 1 + 7 * i;
        if (entry[0] != 8) continue;
        if (le32(entry + 3) != channel) return 0;
        ++carriers;
    }
    for (unsigned i = 0; i < f[0x12].data[0]; ++i) {
        const uint8_t *entry = f[0x12].data + 1 + 5 * i;
        if (entry[0] != 8) continue;
        ++widths_found;
        unsigned code = le32(entry + 1);
        if (code < sizeof(khz) / sizeof(*khz)) width = khz[code];
    }
    return carriers == 1 && widths_found == 1 ? (int) width : 0;
}

bool
emit_lte_sample(const uint8_t *bytes, size_t size, int64_t timestamp, int snr, const uint8_t *rf,
                size_t rf_len) {
    Field f[256] = {0};
    if (!fields(bytes, size, f) || f[0x13].size < 19) return false;
    const uint8_t *p = f[0x13].data;
    unsigned count = p[18], serving = le16(p + 12);
    if (f[0x13].size != 19 + 10u * count || serving > 503) return false;
    for (unsigned i = 0; i < count; ++i)
        if (le16(p + 19 + i * 10) > 503) return false;
    char plmn[8] = "";
    if (!decode_plmn(p + 1, plmn)) plmn[0] = 0;
    printf("{\"plmn\":\"%s\",\"tac\":%u,\"snr\":%d,\"widthKhz\":%d,",
           plmn, le16(p + 4), snr, lte_width(rf, rf_len, le16(p + 10)));
    printf("\"status\":\"lte\",\"ms\":%"
    PRId64
    ",\"eci\":%u,\"channel\":%u,\"serving\":%u,\"cells\":[",
            timestamp, le32(p + 6), le16(p + 10), serving);
    for (unsigned i = 0; i < count; ++i) {
        const uint8_t *row = p + 19 + i * 10;
        printf("%s[%u,%d,%d]", i ? "," : "", le16(row), (int16_t) le16(row + 4),
               (int16_t) le16(row + 2));
    }
    puts("]}");
    return true;
}
