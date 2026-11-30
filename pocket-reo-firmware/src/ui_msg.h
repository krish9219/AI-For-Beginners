#pragma once
// Message screens. Templated on the display so the same code renders on the OLED and in the
// PC preview (host/ui_host.cpp, which uses the real U8g2 C library and fonts).
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include "messages.h"
#include "faces.h"

namespace UiMsg {

constexpr int ROWS = 3;

template <class G> inline void line(G &d, int y, const char *s) { d.drawStr(1, y, s); }

// ">" list with three visible rows; item(k) returns the label of entry k.
template <class G, class F>
void list(G &d, int cursor, const char *title, int n, F item, const char *footer) {
    d.setFont(u8g2_font_5x7_tr);
    line(d, 9, title);
    for (int i = 0; i < (n < ROWS ? n : ROWS); ++i) {
        const int k = (cursor + i) % n;
        d.drawStr(1, 22 + 12 * i, i == 0 ? ">" : " ");
        d.drawStr(11, 22 + 12 * i, item(k));
    }
    line(d, 62, footer);
}

// Word-wrap onto up to maxLines lines of `cols` characters.
template <class G>
void wrapped(G &d, const char *s, int x, int y, int cols, int lineH, int maxLines) {
    const int len = (int)strlen(s);
    char buf[32];
    int pos = 0;
    for (int ln = 0; ln < maxLines && pos < len; ++ln) {
        int take = len - pos < cols ? len - pos : cols;
        if (pos + take < len) { int sp = take; while (sp > 0 && s[pos + sp] != ' ') --sp; if (sp > 0) take = sp; }
        if (take > 31) take = 31;
        memcpy(buf, s + pos, take); buf[take] = 0;
        d.drawStr(x, y + ln * lineH, buf);
        pos += take;
        while (s[pos] == ' ') ++pos;
    }
}

template <class G> void envelope(G &d, int x, int y) {
    static const char *const rows[7] = {"###########", "##.......##", "#.#.....#.#", "#..#...#..#",
                                        "#...###...#", "#.........#", "###########"};
    for (int r = 0; r < 7; ++r)
        for (int c = 0; rows[r][c]; ++c)
            if (rows[r][c] == '#') d.drawPixel(x + c, y + r);
}

inline const char *wheelLabel(int i, bool shortForm, char *tmp) {
    if (i < Msg::wheelChars) { tmp[0] = Msg::wheel[i] == ' ' ? '_' : Msg::wheel[i]; tmp[1] = 0; return tmp; }
    if (i == Msg::wheelDel) return shortForm ? "DL" : "DEL";
    if (i == Msg::wheelSend) return shortForm ? "OK" : "SEND";
    return shortForm ? "BK" : "BACK";
}

template <class G> void menu(G &d, int cursor, const Msg::Inbox &in) {
    static char inboxLabel[20];
    const int un = in.unread();
    if (un) snprintf(inboxLabel, sizeof inboxLabel, "Inbox (%d new)", un);
    else snprintf(inboxLabel, sizeof inboxLabel, "Inbox (%d)", in.count);
    list(d, cursor, "Messages", 5, [](int k) -> const char * {
        static const char *const names[] = {"Quick message", "Write message", "Send my face", "", "Back"};
        return k == 3 ? inboxLabel : names[k];
    }, "Tilt / knock / left back");
}

template <class G> void pick(G &d, int cursor, bool paired) {
    list(d, cursor, paired ? "Send to your Reo" : "Not paired yet", Msg::presetCount + 1,
         [](int k) -> const char * { return k == Msg::presetCount ? "Back" : Msg::presets[k]; },
         "Knock=send  R-tilt=+5");
}

// Text on a small black backing, so a caption stays readable over the face artwork.
template <class G> void caption(G &d, int x, int y, const char *s) {
    d.setDrawColor(0);
    d.drawBox(x - 1, y - 8, d.getStrWidth(s) + 3, 9);
    d.setDrawColor(1);
    d.drawStr(x, y, s);
}

// Browse the faces: no bow / tuft (they would sit under the captions), name top-left.
template <class G> void faceBrowse(G &d, int cursor, uint8_t girl, uint32_t now, const char *footer) {
    d.setFont(u8g2_font_5x7_tr);
    Faces::panda(d, cursor, girl, now, false);
    caption(d, 1, 8, Faces::list[cursor].name);
    caption(d, 1, 63, footer);
}
template <class G> void faceSend(G &d, int cursor, uint8_t girl, uint32_t now) {
    faceBrowse(d, cursor, girl, now, "Knock: send this face");
}

template <class G> void compose(G &d, int cursor, const char *buf, int len, uint32_t now) {
    char tmp[4], tmp2[4];
    d.setFont(u8g2_font_6x10_tr);
    d.drawStr(1, 10, buf);
    if ((now / 400) & 1) d.drawStr(1 + 6 * len, 10, "_");
    d.drawHLine(0, 13, 128);
    const char *sel = wheelLabel(cursor, false, tmp);
    d.setFont(u8g2_font_10x20_tr);
    d.drawStr((128 - d.getStrWidth(sel)) / 2, 42, sel);
    d.setFont(u8g2_font_6x10_tr);
    static const int dxs[4] = {-2, -1, 1, 2}, xs[4] = {6, 26, 102, 116};
    for (int i = 0; i < 4; ++i) {
        const char *s = wheelLabel((cursor + dxs[i] + Msg::wheelCount) % Msg::wheelCount, true, tmp2);
        d.drawStr(xs[i] - d.getStrWidth(s) / 2 + (abs(dxs[i]) == 2 ? 3 : 0), 40, s);
    }
    d.drawStr(36, 40, "<"); d.drawStr(86, 40, ">");
    d.setFont(u8g2_font_5x7_tr);
    line(d, 62, "Tilt:pick Knock:add R:+5");
}

template <class G> void inboxPage(G &d, int cursor, const Msg::Inbox &in) {
    d.setFont(u8g2_font_5x7_tr);
    if (!in.count) { line(d, 10, "No messages yet"); line(d, 24, "Send one from Messages"); line(d, 62, "Left tilt to go back"); return; }
    const Msg::Entry *e = in.newest(cursor);
    char t[8], head[32];
    Msg::clockText(t, sizeof t, e->when);
    snprintf(head, sizeof head, "%d/%d %s  %s", cursor + 1, in.count, e->dir ? "You" : "Reo", t);
    line(d, 8, head);
    d.setFont(u8g2_font_6x10_tr);
    wrapped(d, e->text, 1, 26, 21, 12, 3);
    d.setFont(u8g2_font_5x7_tr);
    line(d, 62, e->dir ? (e->flag ? "Delivered" : "Not delivered") : "Tilt: next  Knock: reply");
}

template <class G> void view(G &d, const Msg::Entry &e, uint8_t girl, uint32_t now) {
    d.setFont(u8g2_font_5x7_tr);
    if (e.type == Msg::Face) {
        Faces::panda(d, e.face, girl, now, false);
        caption(d, 1, 63, "Reo sent you this!");
        return;
    }
    char t[8], head[32];
    Msg::clockText(t, sizeof t, e.when);
    snprintf(head, sizeof head, "Reo says:        %s", t);
    line(d, 8, head);
    d.setFont(u8g2_font_6x10_tr);
    wrapped(d, e.text, 1, 28, 21, 12, 3);
    d.setFont(u8g2_font_5x7_tr);
    line(d, 62, "Knock: reply  Hold: close");
}

template <class G> void sending(G &d, const char *text, uint32_t now) {
    char head[16] = "Sending";
    for (int i = 0; i < (int)((now / 300) % 4); ++i) strcat(head, ".");
    d.setFont(u8g2_font_6x10_tr);
    d.drawStr(1, 12, head);
    wrapped(d, text, 1, 30, 21, 12, 3);
    d.setFont(u8g2_font_5x7_tr);
    line(d, 62, "Hold to cancel");
}

}  // namespace UiMsg
