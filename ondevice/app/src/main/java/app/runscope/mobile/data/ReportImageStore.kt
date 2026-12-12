package app.runscope.mobile.data

import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException
import java.util.Locale

internal class ReportImageStore(private val root: File) {
    fun bytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun directory(id: Long) = File(root, id.toString())

    fun save(id: Long, images: Map<Phase, ByteArray>, extra: Map<String, ByteArray> = emptyMap()) {
        val dir = directory(id)
        if (dir.exists()) delete(id)
        if (!dir.mkdirs()) throw IOException("이미지 폴더 생성 실패")
        fun saveImage(key: String, bytes: ByteArray, jpegOnly: Boolean) {
            val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
            val ext = when (info.outMimeType) {
                "image/webp" -> "webp"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                else -> throw IOException("이미지 형식 오류")
            }
            if (info.outWidth <= 0 || info.outHeight <= 0) throw IOException("이미지 크기 오류")
            if (jpegOnly && ext != "jpg") throw IOException("JPEG 형식 오류")
            File(dir, "$key.$ext").writeBytes(bytes)
        }
        for ((phase, bytes) in images) saveImage(phase.key, bytes, false)
        val keyPattern = Regex("T[0-9]{3,6}-[1-4]")
        for ((key, bytes) in extra) {
            require(keyPattern.matches(key))
            saveImage(key, bytes, true)
        }
    }

    fun delete(id: Long) {
        if (!directory(id).deleteRecursively()) throw IOException("이미지 삭제 실패")
    }

    companion object {
        private val Phase.key get() = name.lowercase(Locale.ROOT)
        fun image(dir: File, phase: Phase): SceneImage {
            val file = listOf("webp", "jpg", "png")
                .firstNotNullOfOrNull { ext -> File(dir, "${phase.key}.$ext").takeIf { it.isFile } }
            return file?.let { SceneImage.LocalFile(it.absolutePath) } ?: SceneImage.Missing
        }
    }
}
