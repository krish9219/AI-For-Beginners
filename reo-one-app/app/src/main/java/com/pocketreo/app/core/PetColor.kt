package com.pocketreo.app.core

import com.pocketreo.app.R

/**
 * The five Pocket Reo colourways, sampled from the product photos. Every part of the drawn pet comes from here
 * (body, the coloured inside of the ears, cheeks, lanyard, clip); the app's own palette is derived from [shell] and
 * [accent] (accent = buttons and highlights, chosen to stay readable on light and dark backgrounds).
 * Shared with the website (pocket-reo-site/src/reo3d.js, COLOURS).
 */
enum class PetColor(
    val label: Int,
    val shell: Long, val earInner: Long, val cheek: Long, val strap: Long, val clip: Long,
    val accent: Long,
) {
    Ivory(R.string.col_ivory, 0xFFE4DFD6, 0xFFE7A4A7, 0xFFEB9FA7, 0xFF2E4A3B, 0xFFA9ABB0, 0xFFD25F7A),
    Sage(R.string.col_sage, 0xFFB9D3BF, 0xFFE8907A, 0xFFEE927E, 0xFFD9C8A6, 0xFFA9ABB0, 0xFF3F8F6B),
    Blush(R.string.col_blush, 0xFFEBBABD, 0xFFF2E1C9, 0xFFDA6B6D, 0xFFEADDC4, 0xFFC9A35B, 0xFFD5566C),
    Charcoal(R.string.col_charcoal, 0xFF51565D, 0xFFECE3D3, 0xFF8FCBA8, 0xFF1B1B1E, 0xFF7C7F86, 0xFF2FA57A),
    RoyalBlue(R.string.col_royal_blue, 0xFF2449B8, 0xFFE6E8EE, 0xFFE9EBF1, 0xFF1B1B1E, 0xFF7C7F86, 0xFF2449B8);

    /** Dark bodies need light marks (check marks, the engraved name). */
    val darkShell: Boolean get() = this == Charcoal || this == RoyalBlue

    companion object {
        val DEFAULT = Blush
        /** Ear rims, the face mask and the screen bezel are the same matte black on every colourway. */
        const val BLACK = 0xFF1E1E22
    }
}
