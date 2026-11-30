// Renders each face's 4.2 s animation loop with the firmware's own Faces::poseAt() clock.
//   usage: anim_host out.bin   -> for id 0..35, girl 0/1, 40 frames (105 ms apart): 1024-byte buffers
#include <cstdio>
#include <cstdint>
extern "C" {
#include "u8g2.h"
}
#include "faces.h"
struct HostGfx {
    u8g2_t u;
    HostGfx() { u8g2_Setup_ssd1306_i2c_128x64_noname_f(&u, U8G2_R0, u8x8_byte_empty, u8x8_dummy_cb); }
    void setBitmapMode(uint8_t m) { u8g2_SetBitmapMode(&u, m); }
    void setDrawColor(uint8_t c) { u8g2_SetDrawColor(&u, c); }
    void drawXBM(int x, int y, int w, int h, const uint8_t *b) { u8g2_DrawXBM(&u, x, y, w, h, b); }
    void drawPixel(int x, int y) { u8g2_DrawPixel(&u, x, y); }
};
int main(int argc, char **argv) {
    FILE *out = fopen(argc > 1 ? argv[1] : "/tmp/reo_host/anim.bin", "wb");
    static HostGfx g;
    for (int id = 0; id < Faces::count; ++id)
        for (int girl = 0; girl < 2; ++girl)
            for (int i = 0; i < 40; ++i) {
                u8g2_ClearBuffer(&g.u);
                const uint32_t now = 100000 + i * 105;               // epoch = 100000: loop starts at frame 0
                Faces::compose(g, id, girl, Faces::poseAt(id, now, 100000));
                fwrite(u8g2_GetBufferPtr(&g.u), 1, 1024, out);
            }
    fclose(out);
    return 0;
}
