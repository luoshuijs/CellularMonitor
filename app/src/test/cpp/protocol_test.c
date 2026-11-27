#include "protocol.h"
#include <assert.h>
#include <string.h>
#include <stdio.h>

int main(void) {
    uint8_t cell_packet[] = {
        2,4,0,0,0,0,0, 0x2e,4,0,0x40,0x92,9,0,
        0x2f,22,0,0x64,0xf0,0x10,0x81,0x98,0xf4,
        0x59,0xd0,0xed,0x19,8,0,0,0,0xa5,0,0x95,0xff,0x36,0xfc,0xb4,0
    };
    uint8_t rf[] = {2,4,0,0,0,0,0, 0x11,8,0,1,12,13,1,0x40,0x92,9,0,
                    0x12,6,0,1,12,17,0,0,0};
    uint8_t lte[] = {2,4,0,0,0,0,0, 0x13,29,0, 1,0x64,0xf0,0x10,0,0,
                     1,0,0,0,0xd6,6,0x90,1,0,0,0,0,1,
                     0x90,1,0xd9,0xff,0x0f,0xfd,0,0,0,0};
    assert(emit_lte_sample(lte, sizeof(lte), 42, INT16_MIN, NULL, 0));
    assert(!emit_lte_sample(lte, sizeof(lte)-1, 42, INT16_MIN, NULL, 0));
    lte[28] = 2;
    assert(!emit_lte_sample(lte, sizeof(lte), 42, INT16_MIN, NULL, 0));
    Cell cell;
    assert(decode_cell(cell_packet,sizeof(cell_packet),&cell));
    assert(strcmp(cell.plmn,"460-01")==0 && cell.pci==165 && cell.channel==627264);
    assert(cell.tac==8493300 && cell.nci==UINT64_C(34794754137));
    assert(cell.rsrp==-970 && cell.rsrq==-107 && cell.snr==180);
    for (size_t n=0;n<sizeof(cell_packet);n++)
        assert(!decode_cell(cell_packet,n,&cell));
    cell_packet[3]=1;
    assert(!decode_cell(cell_packet,sizeof(cell_packet),&cell));
    Radio observed=decode_radio(rf,sizeof(rf),627264);
    assert(observed.band==78 && observed.bandwidth==100);
    assert(decode_radio(rf,sizeof(rf),627265).bandwidth==0);
    assert(decode_radio(rf,sizeof(rf)-1,627264).band==0);
    uint8_t multi[]={2,4,0,0,0,0,0, 0x11,15,0,2,
                     12,13,1,0x40,0x92,9,0,12,13,1,0x41,0x92,9,0,
                     0x12,6,0,1,12,17,0,0,0};
    observed=decode_radio(multi,sizeof(multi),627264);
    assert(observed.band==78 && observed.bandwidth==0);
    puts("NAS protocol fixtures passed");
}

