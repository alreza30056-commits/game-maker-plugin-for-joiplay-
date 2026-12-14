package net.perfectdreams.butterscotch.android

import android.system.Os
import android.util.Log
import net.perfectdreams.butterscotch.android.library.GameEntry
import net.perfectdreams.butterscotch.android.library.GameLibrary
import java.io.File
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
 */
object JoiPlayBridge {
    private const val TAG = "JoiPlayBridge"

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

    private fun looksLikeWad(file: File): Boolean = try {
        file.inputStream().use { input ->
            val magic = ByteArray(4)
            input.read(magic) == 4 && String(magic, Charsets.ISO_8859_1) == "FORM"
        }
    } catch (e: Exception) {
        false
    }

    /**
     * Makes sure a library entry exists and its bundle points at [folder]. Must be called on the
     * main thread, like everything else that touches [GameLibrary]. Returns the entry id to pass to
     * [GameActivity.EXTRA_GAME_ID].
     */
    fun prepare(library: GameLibrary, joiPlayGameId: String, title: String, folder: File): UUID {
        if (!folder.isDirectory) throw JoiPlayException("Game folder not found: ${folder.path}")

        val wad = findWad(folder)
            ?: throw JoiPlayException("No data.win (or other GameMaker data file) was found in this folder.")
        if (!looksLikeWad(wad)) throw JoiPlayException("${wad.name} is not a valid GameMaker data file.")

        val id = entryIdFor(joiPlayGameId)
        val gameDir = library.gameDir(id)
        val bundleDir = File(gameDir, "bundle")
        val savesDir = File(gameDir, "saves")
        bundleDir.mkdirs()
        savesDir.mkdirs()
        library.logsDir(id).mkdirs()

        syncBundle(bundleDir, folder)

        val existing = library.findById(id)
        if (existing == null) {
            val parsed = ParsedDataWin.parseLight(File(bundleDir, wad.name).absolutePath)?.use { dw ->
                (dw.displayName ?: dw.name)?.takeIf { it.isNotBlank() } to dw.wadVersion
            }
            val wadVersion = parsed?.second ?: -1
            library.commit(
                staged = GameLibrary.StagedGame(id, bundleDir, savesDir),
                title = title.ifBlank { parsed?.first ?: folder.name },
                gameType = GameEntry.GameType.GameMakerStudio(wadVersion, wad.name),
            )
        } else {
            val current = existing.gameType
            if (current is GameEntry.GameType.GameMakerStudio && current.filename != wad.name) {
                library.update(id) { it.copy(gameType = GameEntry.GameType.GameMakerStudio(current.wadVersion, wad.name)) }
            }
        }
        return id
    }

    /** Recreates the bundle so it mirrors the top level of [source] (links, or copies as a fallback). */
    private fun syncBundle(bundleDir: File, source: File) {
        bundleDir.listFiles()?.forEach { old ->
            // A symbolic link must be removed itself; never delete the real files it points to.
            if (isSymlink(old)) old.delete() else old.deleteRecursively()
        }
        source.listFiles()?.forEach { child ->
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
