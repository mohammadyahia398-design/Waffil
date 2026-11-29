package com.waffil.app.data.backup

import android.content.Context
import android.net.Uri
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.BookDao
import com.waffil.app.data.settings.SettingsRepository
import kotlinx.coroutines.withContext

data class RestoreSummary(val matched: Int, val skipped: Int)

class BackupRepository(
    private val context: Context,
    private val dao: BookDao,
    private val settings: SettingsRepository,
    dispatchers: DispatcherProvider,
) {
    private val io = dispatchers.io()

    suspend fun export(target: Uri): Result<Int> = withContext(io) {
        runCatching {
            val books = dao.getAll()
            val json = BackupCodec.encode(books, settings.current())
            val out = context.contentResolver.openOutputStream(target, "wt") ?: error("Cannot write the backup file")
            out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            books.size
        }
    }

    suspend fun restore(source: Uri): Result<RestoreSummary> = withContext(io) {
        runCatching {
            val text = context.contentResolver.openInputStream(source)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("Cannot read the backup file")
            val backup = BackupCodec.decode(text)
            val plan = BackupCodec.planRestore(dao.getAll(), backup.books)
            plan.updates.forEach { dao.updateFromBackup(it.id, it.lastPage, it.lastReadAt, it.readerMode, it.category, it.favorite) }
            settings.setDefaultReaderMode(backup.settings.defaultReaderMode)
            settings.setKeepScreenOn(backup.settings.keepScreenOn)
            RestoreSummary(matched = plan.updates.size, skipped = plan.skipped)
        }
    }
}
