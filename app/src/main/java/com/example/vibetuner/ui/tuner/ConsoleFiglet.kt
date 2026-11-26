package com.example.vibetuner.ui.tuner

import java.util.Locale

internal const val CONSOLE_FIGLET_HEIGHT = 5

private const val FIGLET_BLOCK = '#'

internal fun buildFigletText(text: String): String {
    if (text.isEmpty()) return ""
    val glyphs = text.uppercase(Locale.ROOT).map { character ->
        FIGLET_GLYPHS[character] ?: FIGLET_GLYPHS.getValue(' ')
    }
    return (0 until CONSOLE_FIGLET_HEIGHT).joinToString(separator = "\n") { row ->
        glyphs.joinToString(separator = " ") { glyph ->
            glyph[row].map { bit ->
                if (bit == '1') FIGLET_BLOCK else ' '
            }.joinToString(separator = "")
        }
    }
}

private val FIGLET_GLYPHS: Map<Char, List<String>> = mapOf(
    ' ' to List(CONSOLE_FIGLET_HEIGHT) { "00000" },
    'A' to listOf("01110", "10001", "11111", "10001", "10001"),
    'B' to listOf("11110", "10001", "11110", "10001", "11110"),
    'C' to listOf("01111", "10000", "10000", "10000", "01111"),
    'D' to listOf("11110", "10001", "10001", "10001", "11110"),
    'E' to listOf("11111", "10000", "11110", "10000", "11111"),
    'F' to listOf("11111", "10000", "11110", "10000", "10000"),
    'G' to listOf("01111", "10000", "10011", "10001", "01111"),
    'H' to listOf("10001", "10001", "11111", "10001", "10001"),
    'I' to listOf("11111", "00100", "00100", "00100", "11111"),
    'J' to listOf("00111", "00010", "00010", "10010", "01100"),
    'K' to listOf("10001", "10010", "11100", "10010", "10001"),
    'L' to listOf("10000", "10000", "10000", "10000", "11111"),
    'M' to listOf("10001", "11011", "10101", "10001", "10001"),
    'N' to listOf("10001", "11001", "10101", "10011", "10001"),
    'O' to listOf("01110", "10001", "10001", "10001", "01110"),
    'P' to listOf("11110", "10001", "11110", "10000", "10000"),
    'Q' to listOf("01110", "10001", "10001", "10011", "01111"),
    'R' to listOf("11110", "10001", "11110", "10010", "10001"),
    'S' to listOf("01111", "10000", "01110", "00001", "11110"),
    'T' to listOf("11111", "00100", "00100", "00100", "00100"),
    'U' to listOf("10001", "10001", "10001", "10001", "01110"),
    'V' to listOf("10001", "10001", "10001", "01010", "00100"),
    'W' to listOf("10001", "10001", "10101", "11011", "10001"),
    'X' to listOf("10001", "01010", "00100", "01010", "10001"),
    'Y' to listOf("10001", "01010", "00100", "00100", "00100"),
    'Z' to listOf("11111", "00010", "00100", "01000", "11111"),
    '0' to listOf("01110", "10011", "10101", "11001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00110", "01000", "11111"),
    '3' to listOf("11110", "00001", "01110", "00001", "11110"),
    '4' to listOf("00010", "00110", "01010", "11111", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "11110"),
    '6' to listOf("01110", "10000", "11110", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000"),
    '8' to listOf("01110", "10001", "01110", "10001", "01110"),
    '9' to listOf("01110", "10001", "01111", "00001", "01110"),
    '#' to listOf("01010", "11111", "01010", "11111", "01010"),
    '-' to listOf("00000", "00000", "11111", "00000", "00000")
)
