package com.example.vibetuner.audio.confidence

enum class FrameState {
    UNKNOWN,
    HIGH_CONFIDENCE_SIGNAL,
    LOW_CONFIDENCE_CANDIDATE,
    ASSIGNED_TO_KNOWN_SPECTRUM,
    NOISE_DOMINANT
}

enum class CandidateState {
    UNASSIGNED,
    CANDIDATE,
    MATCHED,
    CONFIRMED,
    REJECTED,
    NOISE_COMPONENT
}

enum class ConfidenceClass {
    HIGH,
    LOW,
    UNCERTAIN
}
