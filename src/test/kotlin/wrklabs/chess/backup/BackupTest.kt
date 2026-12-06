package wrklabs.chess.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class BackupTest {
    @Test
    fun settingsKeepTheirKinds() {
        val read = Backup.readSettings("""{"sound":true,"lineLength":8,"accent":"BLUE","x":1.5,"y":null}""")
        assertEquals(mapOf("sound" to true, "lineLength" to 8, "accent" to "BLUE"), read)
    }

    /**
     * On a copy of real data (XDG_DATA_HOME set to a folder holding one): export it, read the file back, and put it in
     * place again. CHESS_BACKUP_OUT names the file to write.
     */
    @Test
    fun exportsAndReadsBack() {
        val out = System.getenv("CHESS_BACKUP_OUT")
        assumeTrue(out != null)
        val context = android.app.App
        val settings = wrklabs.chess.settings.SettingsStore(context).exportEntries()
        val file = File(out!!)
        val written = file.outputStream().use { Backup.export(context, "desktop", settings, it) }
        assertTrue(written.games > 0)
        val staged = file.inputStream().use { Backup.stage(context, it) }
        assertEquals(written.games, staged.info.games)
        assertEquals(written.cards, staged.info.cards)
        assertEquals("desktop", staged.info.platform)
        var restored: Map<String, Any>? = null
        Backup.apply(context, staged, "desktop", settings) { restored = it }
        assertEquals(settings, restored)
        assertTrue(Backup.previous(context).exists())
        val db = wrklabs.chess.db.AppDatabaseHelper.getInstance(context).writableDatabase
        val games = db.rawQuery("SELECT COUNT(*) FROM game", null).use { it.moveToFirst(); it.getInt(0) }
        assertEquals(written.games, games)
        println("backup: ${file.length()} bytes, ${written.games} games, ${written.cards} cards, ${written.lessons} lessons")
    }

    /** Imports the backup CHESS_BACKUP_IN (one from the phone, say) into the data folder XDG_DATA_HOME, then opens it as the app would. */
    @Test
    fun importsAFile() {
        val input = System.getenv("CHESS_BACKUP_IN")
        assumeTrue(input != null)
        val context = android.app.App
        val store = wrklabs.chess.settings.SettingsStore(context)
        val staged = File(input!!).inputStream().use { Backup.stage(context, it) }
        Backup.apply(context, staged, "desktop", store.exportEntries()) { store.restore(it) }
        val db = wrklabs.chess.db.AppDatabaseHelper.getInstance(context).writableDatabase
        assertEquals(wrklabs.chess.db.AppDatabaseHelper.DATABASE_VERSION, db.version)
        val games = db.rawQuery("SELECT COUNT(*) FROM game", null).use { it.moveToFirst(); it.getInt(0) }
        val answers = db.rawQuery("SELECT COUNT(*) FROM answer", null).use { it.moveToFirst(); it.getInt(0) }
        assertEquals(staged.info.games, games)
        assertTrue(store.value.chesscomUser.isNotBlank())
        println("imported from ${staged.info.platform} (db ${staged.info.dbVersion}): $games games, $answers answers rebuilt, lessons ${File(context.filesDir, "lessons").list()?.toList()}")
    }
}
