package com.waffil.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.WaffilDatabase
import com.waffil.app.data.settings.SettingsRepository
import kotlinx.coroutines.withContext

data class RestoreSummary(val matched: Int, val skipped: Int)

class BackupRepository(
    private val context: Context,
    private val db: WaffilDatabase,
    private val settings: SettingsRepository,
    dispatchers: DispatcherProvider,
) {
    private val io = dispatchers.io()

    suspend fun export(target: Uri): Result<Int> = withContext(io) {
        runCatching {
            val manga = db.mangaDao().getAll()
            val json = BackupCodec.encode(manga, db.chapterDao().getAll(), settings.current())
            val out = context.contentResolver.openOutputStream(target, "wt") ?: error("Cannot write the backup file")
            out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            manga.size
        }
    }

    suspend fun restore(source: Uri): Result<RestoreSummary> = withContext(io) {
        runCatching {
            val text = context.contentResolver.openInputStream(source)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("Cannot read the backup file")
            val backup = BackupCodec.decode(text)
            val plan = BackupCodec.planRestore(db.mangaDao().getAll(), db.chapterDao().getAll(), backup.manga)
            db.withTransaction {
                plan.manga.forEach { db.mangaDao().updateFromBackup(it.id, it.favorite, it.category, it.readerMode, it.type) }
                plan.chapters.forEach { db.chapterDao().updateFromBackup(it.id, it.lastPage, it.lastReadAt, it.read, it.bookmark) }
            }
            settings.setDefaultReaderMode(backup.settings.defaultReaderMode)
            settings.setKeepScreenOn(backup.settings.keepScreenOn)
            RestoreSummary(matched = plan.manga.size, skipped = plan.skipped)
        }
    }
}
