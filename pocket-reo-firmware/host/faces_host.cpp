// PC test harness: renders faces with the SAME src/faces.h the firmware uses, drawing through
// the real U8g2 C library (compiled for the PC), so bit order, transparency and clipping match.
//   in : file of 8-byte records  id girl frame look blink bounce sx sy
//   out: one 1024-byte SSD1306 page buffer per record
#include <cstdio>
#include <cstdint>
#include <vector>
extern "C" {
#include "u8g2.h"
}
#include "faces.h"

struct HostGfx {
    u8g2_t u;
    HostGfx() {
        u8g2_Setup_ssd1306_i2c_128x64_noname_f(&u, U8G2_R0, u8x8_byte_empty, u8x8_dummy_cb);
        u8g2_ClearBuffer(&u);
    }
    void setBitmapMode(uint8_t m) { u8g2_SetBitmapMode(&u, m); }
    void setDrawColor(uint8_t c) { u8g2_SetDrawColor(&u, c); }
    void drawXBM(int x, int y, int w, int h, const uint8_t *b) {
        u8g2_DrawXBM(&u, (u8g2_uint_t)x, (u8g2_uint_t)y, (u8g2_uint_t)w, (u8g2_uint_t)h, b);
    }
    void drawPixel(int x, int y) { u8g2_DrawPixel(&u, (u8g2_uint_t)x, (u8g2_uint_t)y); }
};

int main(int argc, char **argv) {
    if (argc < 3) { fprintf(stderr, "usage: faces_host states.bin frames.bin\n"); return 2; }
    FILE *in = fopen(argv[1], "rb"), *out = fopen(argv[2], "wb");
    if (!in || !out) return 2;
    static HostGfx g;
    uint8_t r[8];
    long n = 0;
    while (fread(r, 1, 8, in) == 8) {
        u8g2_ClearBuffer(&g.u);
        Faces::Pose p;
        p.frame = r[2]; p.look = r[3]; p.blink = r[4];
        p.bounce = (int8_t)r[5]; p.sx = (int8_t)r[6]; p.sy = (int8_t)r[7];
        Faces::compose(g, r[0], r[1] != 0, p);
        fwrite(u8g2_GetBufferPtr(&g.u), 1, 1024, out);
        ++n;
    }
    fclose(in); fclose(out);
    fprintf(stderr, "rendered %ld states\n", n);
    return 0;
}
