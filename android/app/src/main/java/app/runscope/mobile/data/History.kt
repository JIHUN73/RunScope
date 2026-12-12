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
    val directory: File? = null,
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
        return SavedReport(id, date, name, memo, result, images.orEmpty(), directory)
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

internal data class ActiveAnalysis(val jobId: String, val name: String, val conditions: String)

internal data class PendingDeletes(val images: Int = 0, val jobs: List<String> = emptyList())

internal class History(
    context: Context,
    name: String = "runscope.db",
    private val images: ReportImageStore = ReportImageStore(File(context.filesDir, "reports")),
) : SQLiteOpenHelper(context, name, null, 4) {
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
        createRecovery(db)
    }

    private fun createRecovery(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE active_analysis (
            slot INTEGER PRIMARY KEY CHECK(slot = 1), job_id TEXT NOT NULL,
            name TEXT NOT NULL, conditions TEXT NOT NULL
        )""")
    }

    fun rememberJob(job: ActiveAnalysis) {
        require(job.jobId.matches(Regex("[a-f0-9]{32}")))
        writableDatabase.execSQL("INSERT INTO active_analysis VALUES(1,?,?,?)",
            arrayOf(job.jobId, job.name, job.conditions))
    }

    fun activeJob(): ActiveAnalysis? = readableDatabase.rawQuery(
        "SELECT job_id, name, conditions FROM active_analysis WHERE slot=1", null
    ).use { if (it.moveToFirst()) ActiveAnalysis(it.getString(0), it.getString(1), it.getString(2)) else null }

    fun discardJob(id: String) {
        writableDatabase.transaction {
            execSQL("INSERT OR IGNORE INTO pending_remote SELECT job_id FROM active_analysis WHERE job_id=?", arrayOf(id))
            delete("active_analysis", "job_id=?", arrayOf(id))
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE reports ADD COLUMN remote_job_id TEXT")
            db.execSQL("ALTER TABLE reports ADD COLUMN is_demo INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE reports ADD COLUMN image_dir TEXT")
        }
        if (oldVersion < 3) createDeletionQueues(db)
        if (oldVersion < 4) {
            createRecovery(db)
            db.execSQL("""INSERT OR IGNORE INTO pending_remote(job_id)
                SELECT remote_job_id FROM reports WHERE is_demo=0 AND remote_job_id IS NOT NULL""")
        }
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

    fun add(name: String, memo: String, payload: AnalysisPayload, finishJob: Boolean = false): SavedReport {
        val result = payload.result
        require(!result.illustratedExample)
        val date = System.currentTimeMillis()
        val fields = ContentValues().apply {
            put("created", date)
            put("name", name)
            put("memo", memo)
            put("result", payload.rawJson)
            put("is_demo", result.isDemo)
            if (!result.isDemo && !payload.remoteCleared) put("remote_job_id", result.jobId)
        }
        val db = writableDatabase
        var folderId: Long? = null
        try {
            return db.transaction {
                if (finishJob) {
                    check(!result.isDemo && db.delete("active_analysis", "job_id=?",
                        arrayOf(requireNotNull(result.jobId))) == 1)
                }
                if (!result.isDemo && !payload.remoteCleared && result.jobId != null) {
                    db.execSQL("INSERT OR IGNORE INTO pending_remote VALUES(?)", arrayOf(result.jobId))
                }
                val id = db.insertOrThrow("reports", null, fields)
                if (payload.phaseImages.isNotEmpty()) {
                    folderId = id
                    images.save(id, payload.phaseImages, payload.strideImages)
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

    fun update(record: SavedReport, name: String, memo: String): SavedReport {
        val title = name.trim()
        require(title.isNotEmpty() && title.length <= maxOf(100, record.name.length))
        require(memo.length <= maxOf(160, record.editableMemo.length))
        val conditions = listOfNotNull(record.speedLabel, memo.trim().ifBlank { null }).joinToString(" · ")
        val fields = ContentValues().apply { put("name", title); put("memo", conditions) }
        check(writableDatabase.update("reports", fields, "id = ?", arrayOf(record.id.toString())) == 1)
        return record.copy(name = title, memo = conditions)
    }

    fun removeAll(expectedCount: Int) {
        require(expectedCount > 0)
        writableDatabase.transaction {
            execSQL("""INSERT OR IGNORE INTO pending_remote(job_id)
                SELECT remote_job_id FROM reports WHERE is_demo = 0 AND remote_job_id IS NOT NULL""")
            execSQL("INSERT OR IGNORE INTO pending_images(report_id) SELECT id FROM reports")
            check(delete("reports", null, null) == expectedCount)
        }
    }

    fun storageBytes(): Long {
        val file = File(readableDatabase.path)
        return file.length() + File(file.path + "-wal").length() + images.bytes()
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
        writableDatabase.transaction {
            execSQL("UPDATE reports SET remote_job_id=NULL WHERE remote_job_id=?", arrayOf(jobId))
            delete("pending_remote", "job_id = ?", arrayOf(jobId))
        }
    }
}
