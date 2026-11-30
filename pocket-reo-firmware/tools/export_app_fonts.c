#include "u8g2.h"
#include <stdio.h>
#include <string.h>
static uint8_t cb(u8x8_t *u, uint8_t m, uint8_t a, void *p){return 1;}
static int px(u8g2_t*g,int x,int y){uint8_t*b=u8g2_GetBufferPtr(g);return (b[(y/8)*128+x]>>(y%8))&1;}
static void dump(FILE*f,u8g2_t*g,const uint8_t*font,const char*name){
  u8g2_SetFont(g,font); u8g2_SetFontPosBaseline(g);
  int asc=u8g2_GetAscent(g), desc=u8g2_GetDescent(g); int W=u8g2_GetMaxCharWidth(g), H=asc-desc; if(H<1)H=u8g2_GetMaxCharHeight(g);
  fprintf(f,"%s %d %d %d\n",name,W,H,asc);
  for(int c=32;c<127;c++){ u8g2_ClearBuffer(g); char s[2]={c,0}; u8g2_DrawStr(g,0,asc,s); int adv=u8g2_GetStrWidth(g,s);
    fprintf(f,"%d %d ",c,adv); for(int y=0;y<H;y++){unsigned row=0; for(int x=0;x<W;x++) if(px(g,x,y)) row|=1u<<x; fprintf(f,"%x%s",row,y<H-1?",":"");} fprintf(f,"\n"); }
}
int main(){ u8g2_t g; u8g2_Setup_ssd1306_128x64_noname_f(&g,U8G2_R0,cb,cb); u8g2_InitDisplay(&g);
  FILE*f=fopen("fonts.txt","w");
  dump(f,&g,u8g2_font_5x7_tr,"f5x7"); dump(f,&g,u8g2_font_6x10_tr,"f6x10"); dump(f,&g,u8g2_font_10x20_tr,"f10x20"); fclose(f); return 0;}
