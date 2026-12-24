package com.example.tsuki.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files

class LocalLyricsReaderTest {

    private fun bytes(block: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { DataOutputStream(it).block() }.toByteArray()

    private fun ascii(value: String) = value.toByteArray(Charsets.ISO_8859_1)

    private fun parse(data: ByteArray) = LocalLyricsReader.readEmbedded(data.inputStream())

    private fun atom(type: String, body: ByteArray) = bytes {
        writeInt(body.size + 8)
        write(ascii(type))
        write(body)
    }

    private fun vorbisComments(vararg comments: String) = bytes {
        writeInt(Integer.reverseBytes(3))
        write(ascii("enc"))
        writeInt(Integer.reverseBytes(comments.size))
        comments.forEach {
            val raw = it.toByteArray(Charsets.UTF_8)
            writeInt(Integer.reverseBytes(raw.size))
            write(raw)
        }
    }

    @Test
    fun readsId3v23Uslt() {
        val frame = byteArrayOf(3) + ascii("eng") + byteArrayOf(0) + "Línea uno\r\nLínea dos".toByteArray(Charsets.UTF_8)
        val body = bytes {
            write(ascii("TIT2"))
            writeInt(3)
            writeShort(0)
            write(byteArrayOf(3, 'h'.code.toByte(), 'i'.code.toByte()))
            write(ascii("USLT"))
            writeInt(frame.size)
            writeShort(0)
            write(frame)
        }
        val file = bytes {
            write(ascii("ID3"))
            write(byteArrayOf(3, 0, 0))
            writeInt(body.size)
            write(body)
        }
        assertEquals("Línea uno\nLínea dos", parse(file))
    }

    @Test
    fun readsId3Utf16Uslt() {
        val frame = byteArrayOf(1) + ascii("eng") + "d".toByteArray(Charsets.UTF_16) + byteArrayOf(0, 0) + "hola".toByteArray(Charsets.UTF_16)
        val body = bytes {
            write(ascii("USLT"))
            writeInt(frame.size)
            writeShort(0)
            write(frame)
        }
        val file = bytes {
            write(ascii("ID3"))
            write(byteArrayOf(3, 0, 0))
            writeInt(body.size)
            write(body)
        }
        assertEquals("hola", parse(file))
    }

    @Test
    fun readsMp4LyrAtomAfterOtherBoxes() {
        val data = atom("data", bytes { writeInt(1); writeInt(0); write("letra mp4".toByteArray()) })
        val ilst = atom("ilst", atom("\u00A9nam", ByteArray(12)) + atom("\u00A9lyr", data))
        val meta = atom("meta", ByteArray(4) + atom("hdlr", ByteArray(8)) + ilst)
        val moov = atom("moov", atom("mvhd", ByteArray(20)) + atom("udta", meta))
        val file = atom("ftyp", ByteArray(8)) + atom("mdat", ByteArray(5000)) + moov
        assertEquals("letra mp4", parse(file))
    }

    @Test
    fun readsFlacVorbisComment() {
        val comments = vorbisComments("TITLE=x", "lyrics=[00:01.00]flac")
        val file = bytes {
            write(ascii("fLaC"))
            writeInt(34)
            write(ByteArray(34))
            writeInt((0x84 shl 24) or comments.size)
            write(comments)
        }
        assertEquals("[00:01.00]flac", parse(file))
    }

    @Test
    fun readsOggCommentPacketSpanningSegments() {
        val lyrics = "a".repeat(400)
        val packet = byteArrayOf(3) + ascii("vorbis") + vorbisComments("LYRICS=$lyrics")
        fun page(payload: ByteArray) = bytes {
            write(ascii("OggS"))
            write(ByteArray(22))
            val full = payload.size / 255
            writeByte(full + 1)
            repeat(full) { writeByte(255) }
            writeByte(payload.size % 255)
            write(payload)
        }
        assertEquals(lyrics, parse(page(ByteArray(30)) + page(packet)))
    }

    @Test
    fun returnsNullForUnknownOrTruncatedData() {
        assertNull(parse(ByteArray(64)))
        assertNull(parse(ascii("ID3") + byteArrayOf(3, 0, 0, 0, 0, 0, 100)))
        assertNull(parse(ascii("fLaC")))
    }

    @Test
    fun readsSidecarNextToAudio() {
        val dir = Files.createTempDirectory("lrc").toFile()
        try {
            val audio = File(dir, "song.mp3").apply { writeBytes(ByteArray(1)) }
            assertNull(LocalLyricsReader.readSidecar(audio))
            File(dir, "song.lrc").writeText("\uFEFF[00:01.00]hola\r\n")
            assertEquals("[00:01.00]hola", LocalLyricsReader.readSidecar(audio))
        } finally {
            dir.deleteRecursively()
        }
    }
}
