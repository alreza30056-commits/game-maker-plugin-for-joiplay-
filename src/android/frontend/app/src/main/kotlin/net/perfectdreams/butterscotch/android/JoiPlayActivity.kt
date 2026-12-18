package net.perfectdreams.butterscotch.android

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.widget.Toast
import org.json.JSONObject
import java.io.File

/**
 * Entry point used by JoiPlay (action `cyou.joiplay.runtime.gamemaker.run`).
 *
 * JoiPlay sends the selected game as a JSON string in the `game` extra with the fields
 * `title`, `id`, `folder`, `execFile` and `type`. We make sure the plugin may read the game
 * folder, register the game in the library through [JoiPlayBridge] and start [GameActivity].
 */
class JoiPlayActivity : Activity() {
    private companion object {
        const val TAG = "JoiPlayActivity"
        const val REQUEST_ACCESS = 4711
        const val READ = "android.permission.READ_EXTERNAL_STORAGE"
        const val WRITE = "android.permission.WRITE_EXTERNAL_STORAGE"
    }

    private var gameJson: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gameJson = intent?.getStringExtra("game")
        if (gameJson == null) {
            fail("This plugin must be started from JoiPlay.")
            return
        }
        checkAccessThenLaunch()
    }

    private fun hasAccess(): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
            checkSelfPermission(READ) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(WRITE) == PackageManager.PERMISSION_GRANTED
        else -> true
    }

    private fun checkAccessThenLaunch() {
        if (hasAccess()) {
            launchGame()
            return
        }
        Toast.makeText(
            this,
            "Please allow file access for the GameMaker plugin, then start the game again.",
            Toast.LENGTH_LONG
        ).show()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(
                    Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:$packageName")),
                    REQUEST_ACCESS
                )
            } catch (e: Exception) {
                try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"), REQUEST_ACCESS)
                } catch (e2: Exception) {
                    finish()
                }
            }
        } else {
            requestPermissions(arrayOf(READ, WRITE), REQUEST_ACCESS)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (hasAccess()) launchGame() else finish()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasAccess()) launchGame() else finish()
    }

    private fun launchGame() {
        try {
            val json = JSONObject(gameJson ?: throw JoiPlayBridge.JoiPlayException("No game data received."))
            val folder = File(json.optString("folder"))
            val title = json.optString("title", "")
            val joiPlayId = json.optString("id", "").ifBlank { folder.absolutePath }

            val library = Libraries.loadGameLibrary(applicationContext)
            val execFile = json.optString("execFile", "").ifBlank { null }
            val entryId = JoiPlayBridge.prepare(library, joiPlayId, title, folder, execFile)

            startActivity(
                Intent(this, GameActivity::class.java)
                    .putExtra(GameActivity.EXTRA_GAME_ID, entryId.toString())
            )
            finish()
        } catch (e: JoiPlayBridge.JoiPlayException) {
            fail(e.message ?: "Could not start the game.")
        } catch (e: Exception) {
            Log.e(TAG, "Could not start the game", e)
            fail("Could not start the game: ${e.message}")
        }
    }

    private fun fail(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }
}
