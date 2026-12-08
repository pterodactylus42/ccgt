package de.fff.ccgt.settings

object TerminalStyle {
    val DEFAULT_FONT_COLOR_ARGB: Int = 0xFF4CFF7A.toInt()
    val FONT_COLOR_OPTIONS: List<Int> = listOf(
        0xFF4CFF7A.toInt(),
        0xFFFFC857.toInt(),
        0xFF66D9FF.toInt(),
        0xFFFF8AD8.toInt(),
        0xFFF2F2F2.toInt(),
        0xFFFF6B6B.toInt()
    )

    fun normalizeFontColor(argb: Int): Int = argb or 0xFF000000.toInt()
}
