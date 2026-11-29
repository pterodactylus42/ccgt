package de.fff.ccgt.ui.tuner

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

internal fun displayCents(cents: Double): Double {
    if (!cents.isFinite()) return 0.0
    val rounded = cents.roundToInt()
    return if (rounded == 0) 0.0 else rounded.toDouble()
}

internal fun formatCentsValue(cents: Double): String {
    val rounded = displayCents(cents)
    val sign = if (rounded > 0.0) "+" else ""
    val format = NumberFormat.getNumberInstance(Locale.getDefault())
    format.minimumFractionDigits = 0
    format.maximumFractionDigits = 0
    return sign + format.format(rounded)
}
