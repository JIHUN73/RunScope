package app.runscope.mobile.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class SavedReport(
    val id: Long, val date: Long, val name: String, val memo: String,
    val result: AnalysisResult, val images: Map<Phase, SceneImage> = emptyMap(),
) {
    val timestamp get() = SimpleDateFormat("yyyy.MM.dd HH:mm:ss", Locale.KOREA).format(Date(date))

    fun asReport(): SampleReport {
        val scenes = result.measurements.map { item ->
            val image = images[item.phase] ?: if (result.isDemo && result.jobId == null)
                SampleReports.form.scenes.first { it.phase == item.phase }.image else SceneImage.Missing
            Scene(item.phase, image, Evidence.Form(item.rating, item.metric, item.display,
                item.note, item.reference, illustrative = result.isDemo, hasColorLegend = false))
        }
        // Live reports already store the eligible count at the end of the server label.
        val eligible = if (result.isDemo) null else result.label.substringAfterLast(" · 판독 가능 ", "")
            .removeSuffix("개").toIntOrNull()?.takeIf { it in 1..result.strides }
        val title = if (eligible == null) result.title else result.title.substringBeforeLast(" · 판독 가능 ")
        val subtitle = when {
            eligible != null -> "검출 ${result.strides}개 · 판독 가능 ${eligible}개"
            result.isDemo -> "${result.strides}보폭의 단계별 측정 결과"
            else -> "검출 ${result.strides}개"
        }
        return SampleReport("saved-$id", title, subtitle, scenes = scenes)
    }
}

internal data class HistoryLoadResult(val reports: List<SavedReport>, val corruptedCount: Int)
internal data class HistoryRow(val id: Long, val date: Long, val name: String, val memo: String,
    val json: String, val directory: File? = null) {
    fun report(result: AnalysisResult): SavedReport {
        val images = directory?.let { dir -> Phase.entries.associateWith { ReportImageStore.image(dir, it) } }
        return SavedReport(id, date, name, memo, result, images.orEmpty())
    }
}

internal fun loadRows(rows: Sequence<HistoryRow>): HistoryLoadResult {
    var corrupted = 0
    val reports = rows.mapNotNull { row ->
        val result = runCatching { parseResult(row.json) }.getOrElse {
            corrupted++
            return@mapNotNull null
        }
        row.report(result)
    }.toList()
    return HistoryLoadResult(reports, corrupted)
}

internal data class PendingDeletes(val images: Int = 0, val jobs: List<String> = emptyList())

internal class History(
    context: Context,
    name: String = "runscope.db",
    private val images: ReportImageStore = ReportImageStore(File(context.filesDir, "reports")),
) : SQLiteOpenHelper(context, name, null, 3) {
    private fun createDeletionQueues(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE pending_images (report_id INTEGER PRIMARY KEY)")
        db.execSQL("CREATE TABLE pending_remote (job_id TEXT PRIMARY KEY NOT NULL)")
    }


    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE reports (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            created INTEGER NOT NULL, name TEXT NOT NULL, memo TEXT NOT NULL, result TEXT NOT NULL,
            remote_job_id TEXT, is_demo INTEGER NOT NULL DEFAULT 1, image_dir TEXT
        )""")
        createDeletionQueues(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE reports ADD COLUMN remote_job_id TEXT")
            db.execSQL("ALTER TABLE reports ADD COLUMN is_demo INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE reports ADD COLUMN image_dir TEXT")
        }
        if (oldVersion < 3) createDeletionQueues(db)
    }

    fun list(): HistoryLoadResult = readableDatabase.rawQuery(
        "SELECT id, created, name, memo, result, image_dir FROM reports ORDER BY id DESC", null
    ).use { cursor ->
        loadRows(sequence {
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                yield(HistoryRow(id, cursor.getLong(1), cursor.getString(2), cursor.getString(3),
                    cursor.getString(4), if (cursor.isNull(5)) null else images.directory(id)))
            }
        })
    }

    fun add(name: String, memo: String, payload: AnalysisPayload): SavedReport {
        val result = payload.result
        val date = System.currentTimeMillis()
        val fields = ContentValues().apply {
            put("created", date)
            put("name", name)
            put("memo", memo)
            put("result", payload.rawJson)
            put("is_demo", result.isDemo)
            if (!result.isDemo) put("remote_job_id", result.jobId)
        }
        val db = writableDatabase
        var folderId: Long? = null
        try {
            return db.transaction {
                val id = db.insertOrThrow("reports", null, fields)
                if (payload.phaseImages.isNotEmpty()) {
                    folderId = id
                    images.save(id, payload.phaseImages)
                    val update = ContentValues().apply { put("image_dir", "reports/$id") }
                    check(db.update("reports", update, "id = ?", arrayOf(id.toString())) == 1)
                }
                HistoryRow(id, date, name, memo, payload.rawJson,
                    folderId?.let(images::directory)).report(result)
            }
        } catch (e: Exception) {
            folderId?.let { runCatching { images.delete(it) } }
            throw e
        }
    }

    // Commit the deletion and its cleanup obligations together. Never unlink a live report.
    fun remove(id: Long) {
        writableDatabase.transaction {
            val args = arrayOf(id.toString())
            execSQL("""INSERT OR IGNORE INTO pending_remote(job_id)
                SELECT remote_job_id FROM reports
                WHERE id = ? AND is_demo = 0 AND remote_job_id IS NOT NULL""", args)
            check(delete("reports", "id = ?", args) == 1)
            execSQL("INSERT INTO pending_images(report_id) VALUES (?)", arrayOf(id))
        }
    }

    fun cleanImagesAndListPending(): PendingDeletes {
        val db = writableDatabase
        val ids = db.rawQuery("SELECT report_id FROM pending_images", null).use { rows ->
            buildList { while (rows.moveToNext()) add(rows.getLong(0)) }
        }
        var remaining = 0
        for (id in ids) {
            try {
                images.delete(id)
                db.delete("pending_images", "report_id = ?", arrayOf(id.toString()))
            } catch (_: java.io.IOException) {
                remaining++
            }
        }
        val jobs = db.rawQuery("SELECT job_id FROM pending_remote", null).use { rows ->
            buildList { while (rows.moveToNext()) add(rows.getString(0)) }
        }
        return PendingDeletes(remaining, jobs)
    }

    fun confirmRemoteDelete(jobId: String) {
        writableDatabase.delete("pending_remote", "job_id = ?", arrayOf(jobId))
    }
}
