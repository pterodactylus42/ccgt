package de.fff.ccgt.domain.model

data class TuningState(
    val note: Note,
    val cents: Double,
    val status: TuningStatus,
    val confidence: Float,
    val isHeld: Boolean = false
) {
    init {
        require(cents.isFinite()) { "cents must be finite" }
        require(confidence.isFinite() && confidence in 0f..1f) {
            "confidence must be within 0..1"
        }
    }
}
