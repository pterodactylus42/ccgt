package com.example.vibetuner.domain.model

import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow

data class Note(
    val name: NoteName,
    val octave: Int
) {
    val midiNumber: Int
        get() = 12 * (octave + 1) + name.semitone

    val displayName: String
        get() = "${name.displayName}$octave"

    fun frequencyHz(referenceA4Hz: Double = TuningTarget.DEFAULT_REFERENCE_A4_HZ): Double {
        require(referenceA4Hz.isFinite() && referenceA4Hz > 0.0) {
            "referenceA4Hz must be positive and finite"
        }
        return referenceA4Hz * 2.0.pow((midiNumber - A4_MIDI_NUMBER) / 12.0)
    }

    companion object {
        const val A4_MIDI_NUMBER = 69

        fun fromMidi(midiNumber: Int): Note {
            val semitone = Math.floorMod(midiNumber, 12)
            val octave = Math.floorDiv(midiNumber, 12) - 1
            return Note(NoteName.entries[semitone], octave)
        }

        fun nearestTo(
            frequencyHz: Double,
            referenceA4Hz: Double = TuningTarget.DEFAULT_REFERENCE_A4_HZ
        ): Note {
            require(frequencyHz.isFinite() && frequencyHz > 0.0) {
                "frequencyHz must be positive and finite"
            }
            require(referenceA4Hz.isFinite() && referenceA4Hz > 0.0) {
                "referenceA4Hz must be positive and finite"
            }
            val exactMidi = A4_MIDI_NUMBER + 12.0 * log2(frequencyHz / referenceA4Hz)
            return fromMidi(floor(exactMidi + 0.5).toInt())
        }
    }
}
