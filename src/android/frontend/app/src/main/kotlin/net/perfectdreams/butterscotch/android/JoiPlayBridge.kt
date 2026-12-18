package net.perfectdreams.butterscotch.android

import android.system.Os
import android.util.Log
import net.perfectdreams.butterscotch.android.library.GameEntry
import net.perfectdreams.butterscotch.android.library.GameLibrary
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

/**
 * Glue between JoiPlay and Butterscotch's game library.
 *
 * JoiPlay gives us the folder of a game that lives in shared storage. Butterscotch wants its games
 * in a "bundle" folder inside the app's private storage, so for every JoiPlay game we keep one
 * library entry (with a stable id derived from the JoiPlay game id) whose bundle folder only holds
 * symbolic links to the files of the real game folder. Nothing big is copied; saves stay in the
 * library entry, like in the normal Butterscotch app. If a symbolic link cannot be created we fall
 * back to copying that file.
 *
 * Some GameMaker games are a single .exe with the game data (data.win) packed inside. For those the
 * data is cut out of the .exe once and stored as `data.win` in the bundle.
 */
object JoiPlayBridge {
    private const val TAG = "JoiPlayBridge"
    private const val EXTRACTED_NAME = "data.win"
    private const val EXTRACTED_MARKER = ".extracted-from"

    class JoiPlayException(message: String) : Exception(message)

    /** Stable library id for a JoiPlay game id. */
    fun entryIdFor(joiPlayGameId: String): UUID =
        UUID.nameUUIDFromBytes("joiplay:$joiPlayGameId".toByteArray(Charsets.UTF_8))

    /** Finds the GameMaker data file in [folder]: a well known name first, otherwise any `*.win`. */
    fun findWad(folder: File): File? {
        val files = folder.listFiles()?.filter { it.isFile } ?: return null
        for (known in GameImporter.WAD_FILENAMES) {
            files.firstOrNull { it.name.equals(known, ignoreCase = true) }?.let { return it }
        }
        return files.firstOrNull { it.extension.equals("win", ignoreCase = true) }
    }

    /** Picks the .exe to extract from: the one JoiPlay selected, otherwise the biggest .exe in the folder. */
    fun findExe(folder: File, execFileHint: String?): File? {
        if (!execFileHint.isNullOrBlank()) {
            val hinted = File(execFileHint)
            val candidates = listOf(hinted, File(folder, execFileHint), File(folder, hinted.name))
            candidates.firstOrNull { it.isFile && it.extension.equals("exe", ignoreCase = true) }?.let { return it }
        }
        return folder.listFiles()
            ?.filter { it.isFile && it.extension.equals("exe", ignoreCase = true) }
            ?.maxByOrNull { it.length() }
    }

    private fun looksLikeWad(file: File): Boolean = try {
        file.inputStream().use { input ->
            val magic = ByteArray(4)
            input.read(magic) == 4 && String(magic, Charsets.ISO_8859_1) == "FORM"
        }
    } catch (e: Exception) {
        false
    }

    /**
     * Cuts the GameMaker data file out of a single-file game. A data.win is an IFF-like file:
     * "FORM", the size of the rest as a little endian uint32, then the first chunk "GEN8". We look for
     * that pattern inside the .exe and copy `8 + size` bytes starting at the "FORM".
     */
    fun extractWadFromExe(exe: File, output: File) {
        RandomAccessFile(exe, "r").use { raf ->
            val total = raf.length()
            val bufferSize = 4 * 1024 * 1024
            val overlap = 12
            val buffer = ByteArray(bufferSize + overlap)
            var position = 0L
            var found = -1L
            var foundSize = 0L
            while (position < total && found < 0) {
                raf.seek(position)
                val read = raf.read(buffer, 0, buffer.size)
                if (read <= 0) break
                var i = 0
                while (i <= read - 12) {
                    if (buffer[i] == 'F'.code.toByte() && buffer[i + 1] == 'O'.code.toByte() &&
                        buffer[i + 2] == 'R'.code.toByte() && buffer[i + 3] == 'M'.code.toByte() &&
                        buffer[i + 8] == 'G'.code.toByte() && buffer[i + 9] == 'E'.code.toByte() &&
                        buffer[i + 10] == 'N'.code.toByte() && buffer[i + 11] == '8'.code.toByte()
                    ) {
                        val size = (buffer[i + 4].toLong() and 0xFF) or
                            ((buffer[i + 5].toLong() and 0xFF) shl 8) or
                            ((buffer[i + 6].toLong() and 0xFF) shl 16) or
                            ((buffer[i + 7].toLong() and 0xFF) shl 24)
                        val start = position + i
                        if (size > 0 && start + 8 + size <= total) {
                            found = start
                            foundSize = size
                            break
                        }
                    }
                    i++
                }
                // Move on, keeping a small overlap so a match that straddles two blocks is not missed
                position += if (read < buffer.size) read.toLong() else bufferSize.toLong()
            }
            if (found < 0) throw JoiPlayException("Could not find the GameMaker data inside ${exe.name}.")

            output.parentFile?.mkdirs()
            val tmp = File(output.parentFile, output.name + ".tmp")
            tmp.outputStream().buffered().use { out ->
                raf.seek(found)
                var remaining = 8 + foundSize
                val chunk = ByteArray(1024 * 1024)
                while (remaining > 0) {
                    val n = raf.read(chunk, 0, minOf(chunk.size.toLong(), remaining).toInt())
                    if (n <= 0) throw JoiPlayException("Unexpected end of ${exe.name} while extracting the game data.")
                    out.write(chunk, 0, n)
                    remaining -= n
                }
            }
            if (output.exists()) output.delete()
            if (!tmp.renameTo(output)) throw JoiPlayException("Could not write ${output.name}.")
        }
    }

    /**
     * Makes sure a library entry exists and its bundle points at [folder]. Must be called on the
     * main thread, like everything else that touches [GameLibrary]. Returns the entry id to pass to
     * [GameActivity.EXTRA_GAME_ID].
     */
    fun prepare(library: GameLibrary, joiPlayGameId: String, title: String, folder: File, execFileHint: String? = null): UUID {
        if (!folder.isDirectory) throw JoiPlayException("Game folder not found: ${folder.path}")

        val id = entryIdFor(joiPlayGameId)
        val gameDir = library.gameDir(id)
        val bundleDir = File(gameDir, "bundle")
        val savesDir = File(gameDir, "saves")
        bundleDir.mkdirs()
        savesDir.mkdirs()
        library.logsDir(id).mkdirs()

        val folderWad = findWad(folder)
        val wadName: String
        if (folderWad != null) {
            if (!looksLikeWad(folderWad)) throw JoiPlayException("${folderWad.name} is not a valid GameMaker data file.")
            wadName = folderWad.name
            syncBundle(bundleDir, folder, keepName = null)
        } else {
            // No data.win next to the game: the data is packed inside the .exe
            val exe = findExe(folder, execFileHint)
                ?: throw JoiPlayException("No data.win and no .exe were found in this folder.")
            wadName = EXTRACTED_NAME
            syncBundle(bundleDir, folder, keepName = EXTRACTED_NAME)
            val extracted = File(bundleDir, EXTRACTED_NAME)
            val marker = File(bundleDir, EXTRACTED_MARKER)
            val signature = "${exe.name}:${exe.length()}:${exe.lastModified()}"
            val upToDate = extracted.isFile && extracted.length() > 0 && marker.isFile && marker.readText() == signature
            if (!upToDate) {
                extractWadFromExe(exe, extracted)
                marker.writeText(signature)
            }
            if (!looksLikeWad(extracted)) throw JoiPlayException("The game data extracted from ${exe.name} is not valid.")
        }

        val existing = library.findById(id)
        if (existing == null) {
            val parsed = ParsedDataWin.parseLight(File(bundleDir, wadName).absolutePath)?.use { dw ->
                (dw.displayName ?: dw.name)?.takeIf { it.isNotBlank() } to dw.wadVersion
            }
            val wadVersion = parsed?.second ?: -1
            library.commit(
                staged = GameLibrary.StagedGame(id, bundleDir, savesDir),
                title = title.ifBlank { parsed?.first ?: folder.name },
                gameType = GameEntry.GameType.GameMakerStudio(wadVersion, wadName),
            )
        } else {
            val current = existing.gameType
            if (current is GameEntry.GameType.GameMakerStudio && current.filename != wadName) {
                library.update(id) { it.copy(gameType = GameEntry.GameType.GameMakerStudio(current.wadVersion, wadName)) }
            }
        }
        return id
    }

    /**
     * Recreates the bundle so it mirrors the top level of [source] (links, or copies as a fallback).
     * A file called [keepName] that already lives in the bundle (the data extracted from an .exe) is kept.
     */
    private fun syncBundle(bundleDir: File, source: File, keepName: String?) {
        bundleDir.listFiles()?.forEach { old ->
            if (keepName != null && (old.name == keepName || old.name == EXTRACTED_MARKER) && !isSymlink(old)) return@forEach
            // A symbolic link must be removed itself; never delete the real files it points to.
            if (isSymlink(old)) old.delete() else old.deleteRecursively()
        }
        source.listFiles()?.forEach { child ->
            if (keepName != null && child.name == keepName) return@forEach
            val link = File(bundleDir, child.name)
            try {
                Os.symlink(child.absolutePath, link.absolutePath)
            } catch (e: Exception) {
                Log.w(TAG, "symlink failed for ${child.name}, copying instead", e)
                if (child.isDirectory) child.copyRecursively(link, overwrite = true)
                else child.copyTo(link, overwrite = true)
            }
        }
    }

    private fun isSymlink(file: File): Boolean = try {
        java.nio.file.Files.isSymbolicLink(file.toPath())
    } catch (e: Exception) {
        false
    }
}
