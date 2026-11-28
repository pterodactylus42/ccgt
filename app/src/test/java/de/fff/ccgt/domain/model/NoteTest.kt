package de.fff.ccgt.domain.model

import de.fff.ccgt.domain.model.Note
import de.fff.ccgt.domain.model.NoteName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NoteTest {

    @Test
    fun a4MatchesMidiAndConcertPitch() {
        val note = Note.fromMidi(69)

        assertEquals(NoteName.A, note.name)
        assertEquals(4, note.octave)
        assertEquals("A4", note.displayName)
        assertEquals(69, note.midiNumber)
        assertEquals(440.0, note.frequencyHz(), 1e-9)
    }

    @Test
    fun mapsMidiNotesAcrossChromaticSteps() {
        assertEquals("C4", Note.fromMidi(60).displayName)
        assertEquals("C#4", Note.fromMidi(61).displayName)
        assertEquals("E4", Note.fromMidi(64).displayName)
        assertEquals("B4", Note.fromMidi(71).displayName)
        assertEquals("C5", Note.fromMidi(72).displayName)
    }

    @Test
    fun mapsAllMidiNotesBackToTheirMidiNumber() {
        for (midiNumber in 0..127) {
            assertEquals(midiNumber, Note.fromMidi(midiNumber).midiNumber)
        }
    }

    @Test
    fun detectedFrequenciesMapBackToTheSameNote() {
        for (midiNumber in 21..108) {
            val note = Note.fromMidi(midiNumber)
            assertEquals(note, Note.nearestTo(note.frequencyHz()))
        }
    }

    @Test
    fun computesFrequenciesFromReferencePitch() {
        assertEquals(220.0, Note(NoteName.A, 3).frequencyHz(440.0), 1e-9)
        assertEquals(440.0, Note(NoteName.A, 4).frequencyHz(440.0), 1e-9)
        assertEquals(880.0, Note(NoteName.A, 5).frequencyHz(440.0), 1e-9)
        assertEquals(261.625565, Note(NoteName.C, 4).frequencyHz(440.0), 1e-6)
        assertEquals(442.0, Note(NoteName.A, 4).frequencyHz(442.0), 1e-9)
    }

    @Test
    fun findsNearestChromaticNote() {
        assertEquals("A4", Note.nearestTo(440.0).displayName)
        assertEquals("C4", Note.nearestTo(261.625565).displayName)
        assertEquals("B4", Note.nearestTo(493.883301).displayName)
        assertEquals("E1", Note.nearestTo(41.203445).displayName)
        assertEquals("B6", Note.nearestTo(1975.533485).displayName)
    }

    @Test
    fun roundsToClosestChromaticStep() {
        assertEquals("A4", Note.nearestTo(450.0).displayName)
        assertEquals("A#4", Note.nearestTo(455.0).displayName)
        assertEquals("G#4", Note.nearestTo(415.304698).displayName)
    }

    @Test
    fun nearestNoteUsesProvidedReferencePitch() {
        val note = Note.nearestTo(442.0, referenceA4Hz = 442.0)

        assertEquals("A4", note.displayName)
        assertEquals(442.0, note.frequencyHz(442.0), 1e-9)
    }

    @Test
    fun rejectsInvalidFrequencies() {
        assertThrows(IllegalArgumentException::class.java) { Note.nearestTo(0.0) }
        assertThrows(IllegalArgumentException::class.java) { Note.nearestTo(-440.0) }
        assertThrows(IllegalArgumentException::class.java) { Note.nearestTo(Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { Note.nearestTo(Double.POSITIVE_INFINITY) }
    }

    @Test
    fun rejectsInvalidReferencePitch() {
        assertThrows(IllegalArgumentException::class.java) {
            Note.nearestTo(440.0, referenceA4Hz = 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Note(NoteName.A, 4).frequencyHz(0.0)
        }
    }
}
