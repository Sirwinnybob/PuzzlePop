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

    @Test
    fun soundsFitInASoundPoolSample() {
        val raw = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "app/src/main/res/raw") }.first { it.isDirectory }
        for (name in listOf("fanfare.wav", "finish.wav")) assertTrue(name, File(raw, name).length() < 1_000_000)
    }
}
