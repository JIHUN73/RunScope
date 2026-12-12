package app.runscope.mobile

import app.runscope.mobile.data.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class UploadProgressTest {
    @Test fun progressCountsOnlyWrittenVideoBytesAndWaitsForReceipt() = runBlocking {
        val bytes = ByteArray(3 * 65536 + 19) { it.toByte() }
        val out = ByteArrayOutputStream()
        val steps = mutableListOf<Float>()
        writeVideo(bytes.inputStream(), out, bytes.size.toLong()) { value ->
            val expected = (100L * out.size() / bytes.size).coerceAtMost(99).toInt()
            assertEquals(expected / 100f, value, 0f)
            steps.add(value)
        }
        assertArrayEquals(bytes, out.toByteArray())
        assertEquals(listOf(0f, .33f, .66f, .99f), steps)
    }

    @Test fun truncatedFileCannotComplete() = runBlocking {
        try {
            writeVideo(byteArrayOf(1).inputStream(), ByteArrayOutputStream(), 2) { check(it < 1f) }
            fail("Short read")
        } catch (e: AnalysisFailure) { assertEquals(AnalysisErrorCode.VIDEO_CORRUPTED, e.code) }
    }

    @Test fun failedWriteDoesNotAdvanceProgress() = runBlocking {
        val output = object : OutputStream() { override fun write(b: Int) { throw IOException() } }
        val seen = mutableListOf<Float>()
        try {
            writeVideo(byteArrayOf(1).inputStream(), output, 1) { seen.add(it) }
            fail("Expected write failure")
        } catch (_: IOException) { assertEquals(listOf(0f), seen) }
    }

    @Test fun cancellationStopsAtChunkBoundary() = runBlocking {
        val output = ByteArrayOutputStream()
        val job = launch {
            writeVideo(ByteArray(200000).inputStream(), output, 200000) { if (it > 0) cancel() }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(65536, output.size())
    }
}
