#pragma once

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

typedef struct {
    uint32_t channel, tac;
    uint64_t nci;
    unsigned pci;
    char plmn[8];
    int rsrp, rsrq, snr;
} Cell;
typedef struct {
    unsigned band, bandwidth;
} Radio;

bool decode_cell(const uint8_t *bytes, size_t size, Cell *cell);

bool
emit_lte_sample(const uint8_t *bytes, size_t size, int64_t timestamp, int snr, const uint8_t *rf,
                size_t rf_len);

int lte_snr(const uint8_t *data, size_t size);

int lte_width(const uint8_t *data, size_t size, unsigned channel);

Radio decode_radio(const uint8_t *bytes, size_t size, uint32_t channel);
