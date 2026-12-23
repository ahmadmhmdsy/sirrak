package app.sirrak.isolation

import java.io.DataOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.10 step 13 (X4, AC-12): JVM checks for the auxiliary-engine protocol ids and the staging wire
 * codec. The device evidence lives in app/src/androidTest/java/app/sirrak/AuxEngineIsolationDeviceTest.kt.
 */
class AuxEngineWireTest {

    @Test
    fun protocolMessageIdsAreDistinct() {
        val ids = AuxEngineProtocol.allMessageIds
        assertEquals("duplicate message id: " + ids.groupBy { it }.filterValues { it.size > 1 }.keys, ids.size, ids.distinct().size)
        assertTrue(ids.all { it > 0 && it <= 0xFF })
        // Every reply id starts at 100; every request id stays below it, so a reply can never be
        // mistaken for a request by the router.
        val requests = ids.filter { it < 100 }
        val replies = ids.filter { it >= 100 }
        assertEquals(8, requests.size)
        assertEquals(12, replies.size)
    }

    @Test
    fun embeddingVectorsRoundTripThroughTheWire() {
        val file = File.createTempFile("aux-wire-vectors", ".bin")
        try {
            val vectors = listOf(floatArrayOf(0.5f, -1.25f, 0f), floatArrayOf(3f))
            AuxEngineWire.writeVectors(file, vectors)
            val read = AuxEngineWire.readVectors(file)
            assertEquals(vectors.size, read.size)
            vectors.indices.forEach { index ->
                assertTrue("vector " + index + " differs", vectors[index].contentEquals(read[index]))
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun embeddingTextsDecodeUtf8AndRejectAnOverlargeCount() {
        val file = File.createTempFile("aux-wire-texts", ".bin")
        try {
            DataOutputStream(file.outputStream().buffered()).use { out ->
                out.writeInt(2)
                for (text in listOf("الماء نعمة", "water")) {
                    val bytes = text.toByteArray(Charsets.UTF_8)
                    out.writeInt(bytes.size)
                    out.write(bytes)
                }
            }
            assertEquals(listOf("الماء نعمة", "water"), AuxEngineWire.readTexts(file))

            DataOutputStream(file.outputStream().buffered()).use { out -> out.writeInt(5000) }
            val failure = assertThrows(IllegalArgumentException::class.java) { AuxEngineWire.readTexts(file) }
            assertTrue(failure.message.orEmpty().contains("batch size"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun embeddingReplyRejectsAnOversizeVector() {
        val file = File.createTempFile("aux-wire-reply", ".bin")
        try {
            DataOutputStream(file.outputStream().buffered()).use { out ->
                out.writeInt(1)
                out.writeInt(70_000)
            }
            assertThrows(IllegalStateException::class.java) { AuxEngineWire.readVectors(file) }
        } finally {
            file.delete()
        }
    }
}
