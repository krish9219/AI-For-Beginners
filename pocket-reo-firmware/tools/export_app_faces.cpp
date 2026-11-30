#include <cstdio>
#include <cstring>
#include <cstdint>
#include "faces_data.h"
using namespace FaceData;
static FILE *f;
static void u8(unsigned v){fputc(v&255,f);} static void u16(unsigned v){u8(v);u8(v>>8);} static void u32(uint32_t v){u16(v);u16(v>>16);}
int main(int c,char**v){ f=fopen(v[1],"wb");
 const unsigned nEV=sizeof eyevar/sizeof eyevar[0], nEI=sizeof eyeidx/sizeof eyeidx[0], nM=sizeof markIdx/sizeof markIdx[0], nA=sizeof accMoves;
 fwrite("REOF",1,4,f); u16(FACE_COUNT); u16(SPRITE_COUNT); u16(nEV); u16(nEI); u16(nM); u16(nA); u32(sizeof bits);
 fwrite(bits,1,sizeof bits,f);
 for(unsigned i=0;i<SPRITE_COUNT;i++){u8(spr[i].x);u8(spr[i].y);u8(spr[i].w);u8(spr[i].h);u32(spr[i].off);}
 for(unsigned i=0;i<nEV;i++){u8(eyevar[i].nb);u8(eyevar[i].nl);u8(eyevar[i].nf);u16(eyevar[i].base);}
 for(unsigned i=0;i<nEI;i++)u16(eyeidx[i]);
 for(unsigned i=0;i<FACE_COUNT;i++)for(int a=0;a<3;a++)for(int b=0;b<2;b++)u16(lowerIdx[i][a][b]);
 for(unsigned i=0;i<nM;i++)for(int a=0;a<3;a++)for(int b=0;b<2;b++)u16(markIdx[i][a][b]);
 for(unsigned i=0;i<nA;i++)for(int a=0;a<3;a++)u16(accIdx[i][a]);
 for(unsigned i=0;i<nA;i++)u8(accMoves[i]);
 u16(girlBow);u16(boyExtras);
 for(unsigned i=0;i<FACE_COUNT;i++){const Face&F=faces[i];u8(strlen(F.name));fwrite(F.name,1,strlen(F.name),f);u8(F.eyeL);u8(F.eyeR);u8(F.eyeLg);u8(F.eyeRg);u8(F.mark);u8(F.acc);u8(F.frames);u8(F.flags);}
 fclose(f); printf("faces=%d sprites=%d ev=%u ei=%u marks=%u acc=%u bits=%zu\n",FACE_COUNT,SPRITE_COUNT,nEV,nEI,nM,nA,sizeof bits); }
