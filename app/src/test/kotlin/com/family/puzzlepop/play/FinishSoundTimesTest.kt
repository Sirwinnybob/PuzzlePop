package com.family.puzzlepop.play

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The finish show is drawn to times copied from tools/make_sounds.py; this catches one changing without the other. */
class FinishSoundTimesTest {
    private val script = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "tools/make_sounds.py") }.first { it.exists() }.readText()

    private fun number(name: String) = Regex("""^$name = ([\d.]+)""", RegexOption.MULTILINE).find(script)!!.groupValues[1].toFloat()

    @Test
    fun bigHitsAndChordMatchTheSounds() {
        val hits = Regex("""^BIG_HITS = \[(.*)]""", RegexOption.MULTILINE).find(script)!!.groupValues[1]
        assertEquals(hits.split(",").map { it.trim().toFloat() }, FANFARE_BIG_S.toList())
        assertEquals(number("CHIME_LAND"), CHIME_LAND_S, 0.001f)
        assertTrue(FANFARE_BIG_S.any { it == FinishShow.BIG.landAt })
    }

    /** The trumpets press the real valves of what is heard: a B flat trumpet reads two half steps above it. */
    @Test
    fun trumpetsPlayTheNotesHeard() {
        val table = script.substringAfter("FANFARE = [").substringBefore("\n]")
        val notes = Regex("""\(([\d.]+), ([\d.]+), \[([A-G]\d)(?:, ([A-G]\d))?""").findAll(table).toList()
        assertEquals(notes.map { it.groupValues[1].toFloat() }, FANFARE_NOTES_S.toList())
        assertEquals(notes.map { it.groupValues[2].toFloat() }, FANFARE_LENGTHS_S.toList())
        val halfSteps = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
        // Valve bits (1, 2, 4) for the written notes from G4 up to D6.
        val fingers = listOf(0, 6, 3, 1, 2, 0, 3, 1, 2, 0, 1, 2, 0, 6, 3, 1, 2, 0, 3, 1)
        fun valves(note: String) = fingers[(note[1] - '4') * 12 + halfSteps.getValue(note[0]) + 2 - 7]
        assertEquals(notes.map { valves(it.groupValues[3]) }, VALVES[0].toList())
        assertEquals(notes.map { valves(it.groupValues[4].ifEmpty { it.groupValues[3] }) }, VALVES[1].toList())
    }

    @Test
    fun soundsFitInASoundPoolSample() {
        val raw = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "app/src/main/res/raw") }.first { it.isDirectory }
        for (name in listOf("fanfare.wav", "finish.wav")) assertTrue(name, File(raw, name).length() < 1_000_000)
    }
}
