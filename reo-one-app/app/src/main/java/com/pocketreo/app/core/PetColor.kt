package com.pocketreo.app.core

import com.pocketreo.app.R

/** The colour of the pet's shell. The whole app's palette is derived from it (shell = the drawn pet, accent = buttons and highlights). */
enum class PetColor(val label: Int, val shell: Long, val accent: Long) {
    Blush(R.string.col_blush, 0xFFF6B3C1, 0xFFFF7EA1),
    Lavender(R.string.col_lavender, 0xFFCDB8F2, 0xFF9B7BEA),
    Sky(R.string.col_sky, 0xFFAFD3F5, 0xFF4E9BE8),
    Mint(R.string.col_mint, 0xFFAEE3D0, 0xFF2FB892),
    Peach(R.string.col_peach, 0xFFFFC8A2, 0xFFFF8A4C),
    Cherry(R.string.col_cherry, 0xFFF59A9A, 0xFFE5484D),
    Cloud(R.string.col_cloud, 0xFFF3EEE8, 0xFFFF7EA1),
    Midnight(R.string.col_midnight, 0xFF3D3745, 0xFFFF7EA1);
}
