package com.example.tsuki.lyrics

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream

object LocalLyricsReader {

    private const val MAX_BLOCK = 512 * 1024
    private const val MAX_OGG_PACKET_SCAN = 64

    fun isLocalUri(uri: String?): Boolean =
        uri != null && (uri.startsWith("content://") || uri.startsWith("file://"))

    fun read(context: Context, uriString: String): String? = runCatching {
        val uri = Uri.parse(uriString)
        val path = if (uri.scheme == "file") uri.path else queryPath(context, uri)
        path?.let { readSidecar(File(it)) }
            ?: context.contentResolver.openInputStream(uri)?.use { readEmbedded(it.buffered()) }
    }.getOrNull()

    private fun queryPath(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    fun readSidecar(audioFile: File): String? = runCatching {
        val lrc = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
        if (!lrc.isFile || lrc.length() !in 1..MAX_BLOCK.toLong()) return null
        decodeText(lrc.readBytes()).clean()
    }.getOrNull()

    fun readEmbedded(input: InputStream): String? = runCatching {
        val data = DataInputStream(input)
        val magic = ByteArray(4)
        data.readFully(magic)
        when {
            magic.startsWith("ID3") -> readId3(data, magic[3].toInt())
            magic.startsWith("fLaC") -> readFlac(data)
            magic.startsWith("OggS") -> readOgg(data)
            else -> readMp4(data, magic)
        }?.clean()
    }.getOrNull()

    private fun String.clean(): String? = removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim().takeIf { it.isNotEmpty() }

    private fun ByteArray.startsWith(prefix: String): Boolean =
        size >= prefix.length && prefix.indices.all { this[it] == prefix[it].code.toByte() }

    private fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 2 && (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() || bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())) {
            return String(bytes, Charsets.UTF_16)
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun DataInputStream.skipFully(count: Long) {
        var left = count
        while (left > 0) {
            val skipped = skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                readByte()
                left--
            }
        }
    }

    private fun DataInputStream.readBlock(size: Int): ByteArray = ByteArray(size).also { readFully(it) }

    private fun syncSafe(value: Int): Int =
        (value and 0x7F) or ((value ushr 8 and 0x7F) shl 7) or ((value ushr 16 and 0x7F) shl 14) or ((value ushr 24 and 0x7F) shl 21)

    private fun readId3(data: DataInputStream, version: Int): String? {
        if (version !in 2..4) return null
        data.readByte()
        val flags = data.readByte().toInt()
        var left = syncSafe(data.readInt()).toLong()
        if (version > 2 && flags and 0x40 != 0) {
            val raw = data.readInt()
            val rest = if (version == 4) syncSafe(raw) - 4 else raw
            data.skipFully(rest.toLong())
            left -= rest + 4
        }
        val idSize = if (version == 2) 3 else 4
        val headerSize = if (version == 2) 6 else 10
        while (left >= headerSize) {
            val id = data.readBlock(idSize)
            if (id[0].toInt() == 0) return null
            val size = if (version == 2) {
                (data.readUnsignedByte() shl 16) or data.readUnsignedShort()
            } else {
                val raw = data.readInt()
                data.readShort()
                if (version == 4) syncSafe(raw) else raw
            }
            left -= headerSize + size.toLong()
            if (size < 0 || left < 0) return null
            val name = String(id, Charsets.ISO_8859_1)
            if ((name == "USLT" || name == "ULT") && size in 5..MAX_BLOCK) return parseUslt(data.readBlock(size))
            data.skipFully(size.toLong())
        }
        return null
    }

    private fun parseUslt(frame: ByteArray): String? {
        val encoding = frame[0].toInt()
        val wide = encoding == 1 || encoding == 2
        var start = 4
        while (start < frame.size) {
            if (frame[start].toInt() == 0 && (!wide || start + 1 < frame.size && frame[start + 1].toInt() == 0)) break
            start += if (wide) 2 else 1
        }
        start += if (wide) 2 else 1
        if (start >= frame.size) return null
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(frame, start, frame.size - start, charset).trimEnd('\u0000')
    }

    private fun readFlac(data: DataInputStream): String? {
        while (true) {
            val header = data.readInt()
            val type = header ushr 24 and 0x7F
            val size = header and 0xFFFFFF
            if (type == 4) {
                return if (size <= MAX_BLOCK) parseVorbisComments(data.readBlock(size), 0) else null
            }
            if (header < 0) return null
            data.skipFully(size.toLong())
        }
    }

    private fun readOgg(data: DataInputStream): String? {
        val packet = ByteArrayOutputStream()
        var pendingMagic = false
        repeat(MAX_OGG_PACKET_SCAN) {
            if (pendingMagic && !data.readBlock(4).startsWith("OggS")) return null
            pendingMagic = true
            data.skipFully(22)
            val lacing = data.readBlock(data.readUnsignedByte())
            for (value in lacing) {
                val length = value.toInt() and 0xFF
                if (packet.size() + length > MAX_BLOCK) return null
                packet.write(data.readBlock(length))
                if (length < 255) {
                    val bytes = packet.toByteArray()
                    packet.reset()
                    if (bytes.size > 7 && bytes[0].toInt() == 3 && String(bytes, 1, 6, Charsets.ISO_8859_1) == "vorbis") {
                        return parseVorbisComments(bytes, 7)
                    }
                    if (bytes.startsWith("OpusTags")) return parseVorbisComments(bytes, 8)
                }
            }
        }
        return null
    }

    private fun parseVorbisComments(bytes: ByteArray, offset: Int): String? {
        var position = offset
        fun nextLength(): Int {
            if (position + 4 > bytes.size) return -1
            var value = 0
            for (i in 3 downTo 0) value = value shl 8 or (bytes[position + i].toInt() and 0xFF)
            position += 4
            return value.takeIf { it >= 0 && it <= bytes.size - position } ?: -1
        }
        val vendor = nextLength()
        if (vendor < 0) return null
        position += vendor
        if (position + 4 > bytes.size) return null
        position += 4
        while (true) {
            val length = nextLength()
            if (length < 0) return null
            val comment = String(bytes, position, length, Charsets.UTF_8)
            position += length
            val key = comment.substringBefore('=').uppercase()
            if (key == "LYRICS" || key == "UNSYNCEDLYRICS") return comment.substringAfter('=', "")
        }
    }

    private fun readMp4(data: DataInputStream, firstFour: ByteArray): String? {
        var size = firstFour.fold(0L) { acc, b -> acc shl 8 or (b.toLong() and 0xFF) }
        var type = String(data.readBlock(4), Charsets.ISO_8859_1)
        if (type != "ftyp") return null
        while (true) {
            var header = 8L
            if (size == 1L) {
                size = data.readLong()
                header = 16L
            }
            if (size < header) return null
            val body = size - header
            when (type) {
                "moov", "udta", "ilst", "\u00A9lyr" -> Unit
                "meta" -> data.skipFully(4)
                "data" -> {
                    if (body !in 9..MAX_BLOCK.toLong()) return null
                    data.skipFully(8)
                    return String(data.readBlock((body - 8).toInt()), Charsets.UTF_8)
                }
                else -> data.skipFully(body)
            }
            size = data.readInt().toLong() and 0xFFFFFFFFL
            type = String(data.readBlock(4), Charsets.ISO_8859_1)
        }
    }
}
