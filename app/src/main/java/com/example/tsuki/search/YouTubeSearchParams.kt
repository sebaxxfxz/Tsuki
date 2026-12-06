package com.example.tsuki.search

import java.io.ByteArrayOutputStream

object YouTubeSearchParams {
    private const val BASE64_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encode(filters: VideoSearchFilters): String? {
        val sortCode = when (filters.order) {
            VideoOrder.RELEVANCE -> null
            VideoOrder.RATING -> 1
            VideoOrder.UPLOAD_DATE -> 2
            VideoOrder.VIEW_COUNT -> 3
        }
        val dateCode = when (filters.date) {
            null -> null
            VideoDateFilter.TODAY -> 2
            VideoDateFilter.THIS_WEEK -> 3
            VideoDateFilter.THIS_MONTH -> 4
            VideoDateFilter.THIS_YEAR -> 5
        }
        val effectiveTypeCode = when (filters.type) {
            VideoSearchType.ALL -> if (dateCode != null) 1 else null
            VideoSearchType.VIDEOS -> 1
            VideoSearchType.CHANNELS -> 2
            VideoSearchType.PLAYLISTS -> 3
        }
        val durationCode = when (filters.duration) {
            null -> null
            VideoDurationFilter.SHORT -> 1
            VideoDurationFilter.MEDIUM -> 2
            VideoDurationFilter.LONG -> 3
        }

        if (sortCode == null && dateCode == null && effectiveTypeCode == null && durationCode == null) {
            return null
        }

        val outer = ByteArrayOutputStream()
        if (sortCode != null) {
            writeVarintField(outer, fieldNumber = 1, value = sortCode)
        }

        val nested = ByteArrayOutputStream()
        if (dateCode != null) {
            writeVarintField(nested, fieldNumber = 1, value = dateCode)
        }
        if (effectiveTypeCode != null) {
            writeVarintField(nested, fieldNumber = 2, value = effectiveTypeCode)
        }
        if (durationCode != null) {
            writeVarintField(nested, fieldNumber = 3, value = durationCode)
        }
        val nestedBytes = nested.toByteArray()
        if (nestedBytes.isNotEmpty()) {
            writeLengthDelimitedField(outer, fieldNumber = 2, payload = nestedBytes)
        }

        val bytes = outer.toByteArray()
        if (bytes.isEmpty()) return null
        return encodeBase64(bytes)
    }

    private fun writeVarintField(out: ByteArrayOutputStream, fieldNumber: Int, value: Int) {
        writeVarint(out, (fieldNumber shl 3) or 0)
        writeVarint(out, value)
    }

    private fun writeLengthDelimitedField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        payload: ByteArray
    ) {
        writeVarint(out, (fieldNumber shl 3) or 2)
        writeVarint(out, payload.size)
        out.write(payload)
    }

    private fun writeVarint(out: ByteArrayOutputStream, rawValue: Int) {
        var value = rawValue
        while ((value and 0x7F.inv()) != 0) {
            out.write((value and 0x7F) or 0x80)
            value = value ushr 7
        }
        out.write(value and 0x7F)
    }

    private fun encodeBase64(data: ByteArray): String {
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0

            sb.append(BASE64_ALPHABET[(b0 ushr 2) and 0x3F])
            sb.append(BASE64_ALPHABET[((b0 and 0x03) shl 4) or ((b1 ushr 4) and 0x0F)])
            sb.append(
                if (hasB1) BASE64_ALPHABET[((b1 and 0x0F) shl 2) or ((b2 ushr 6) and 0x03)] else '='
            )
            sb.append(if (hasB2) BASE64_ALPHABET[b2 and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }
}
