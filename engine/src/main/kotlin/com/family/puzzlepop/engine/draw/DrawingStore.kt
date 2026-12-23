package com.family.puzzlepop.engine.draw

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.json.Json

/** One JSON file per drawing in [dir], written to a temp file first so a crash leaves the previous one intact. */
class DrawingStore(private val dir: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun file(id: String) = File(dir, "$id$EXTENSION")

    fun write(id: String, drawing: Drawing) {
        dir.mkdirs()
        val tmp = File(dir, "$id.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(json.encodeToString(Drawing.serializer(), drawing).toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        Files.move(tmp.toPath(), file(id).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    /** Null when there is none or it cannot be read. (A SerializationException is an IllegalArgumentException.) */
    fun read(id: String): Drawing? = try {
        file(id).takeIf { it.isFile }?.let { json.decodeFromString(Drawing.serializer(), it.readText(Charsets.UTF_8)) }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IOException) {
        null
    }

    fun delete(id: String) {
        file(id).delete()
    }

    /** The ids of all drawings here. */
    fun ids(): Set<String> = dir.list().orEmpty().filter { it.endsWith(EXTENSION) }.mapTo(HashSet()) { it.removeSuffix(EXTENSION) }

    private companion object {
        const val EXTENSION = ".json"
    }
}
