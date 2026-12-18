package za.kilowatch.ultimatefilemanager.util

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Lightweight, zero-dependency character encoding detector and ZIP filename charset
 * resolver supporting UTF-8, GB18030/GBK, Big5, Shift_JIS, UTF-16 and ISO-8859-1.
 */
object CharsetDetectorHelper {

    data class EncodingOption(
        val id: String,
        val charset: Charset,
        val displayLabel: String,
        val shortLabel: String
    )

    val GB18030: Charset = runCatching { Charset.forName("GB18030") }.getOrElse {
        runCatching { Charset.forName("GBK") }.getOrDefault(Charsets.UTF_8)
    }
    val GBK: Charset = runCatching { Charset.forName("GBK") }.getOrDefault(GB18030)
    val BIG5: Charset = runCatching { Charset.forName("Big5") }.getOrDefault(Charsets.UTF_8)
    val SHIFT_JIS: Charset = runCatching { Charset.forName("Shift_JIS") }.getOrDefault(Charsets.UTF_8)

    val TEXT_OPTIONS: List<EncodingOption> = listOf(
        EncodingOption("UTF-8", Charsets.UTF_8, "UTF-8", "UTF-8"),
        EncodingOption("GB18030", GB18030, "GB18030 (兼容 GBK / GB2312)", "GB18030"),
        EncodingOption("GBK", GBK, "GBK", "GBK"),
        EncodingOption("Big5", BIG5, "Big5 (繁体中文)", "Big5"),
        EncodingOption("Shift_JIS", SHIFT_JIS, "Shift_JIS (日文)", "SJIS"),
        EncodingOption("UTF-16LE", Charsets.UTF_16LE, "UTF-16 LE", "UTF16"),
        EncodingOption("UTF-16BE", Charsets.UTF_16BE, "UTF-16 BE", "UTF16"),
        EncodingOption("ISO-8859-1", Charsets.ISO_8859_1, "ISO-8859-1 (Latin-1)", "Latin1")
    )

    val ZIP_OPTIONS: List<EncodingOption> = listOf(
        EncodingOption("UTF-8", Charsets.UTF_8, "UTF-8", "UTF-8"),
        EncodingOption("GB18030", GB18030, "GB18030 / GBK", "GBK"),
        EncodingOption("Big5", BIG5, "Big5", "Big5"),
        EncodingOption("Shift_JIS", SHIFT_JIS, "Shift_JIS", "SJIS")
    )

    fun shortLabel(charset: Charset): String {
        val name = charset.name().uppercase()
        return when {
            name == "UTF-8" -> "UTF-8"
            name == "GB18030" -> "GB18030"
            name == "GBK" || name == "GB2312" -> "GBK"
            name.startsWith("BIG5") -> "Big5"
            name.contains("SHIFT") || name == "SJIS" -> "SJIS"
            name.startsWith("UTF-16") -> "UTF16"
            name.startsWith("ISO-8859") -> "Latin1"
            else -> name.take(7)
        }
    }

    fun stripBom(text: String): String =
        if (text.startsWith("\uFEFF")) text.substring(1) else text

    /**
     * Detects the most likely text encoding from [bytes].
     * Pure ASCII and valid UTF-8 always return UTF-8; otherwise checks GB18030, Big5, Shift_JIS.
     */
    fun detectTextCharset(bytes: ByteArray, length: Int = bytes.size): Charset {
        val len = length.coerceIn(0, bytes.size)
        if (len == 0) return Charsets.UTF_8

        // BOM checks
        if (len >= 3 && (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB && (bytes[2].toInt() and 0xFF) == 0xBF
        ) {
            return Charsets.UTF_8
        }
        if (len >= 2 && (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xFE) {
            return Charsets.UTF_16LE
        }
        if (len >= 2 && (bytes[0].toInt() and 0xFF) == 0xFE && (bytes[1].toInt() and 0xFF) == 0xFF) {
            return Charsets.UTF_16BE
        }

        val sampleLimit = minOf(len, 65_536)
        var hasHighBit = false
        for (i in 0 until sampleLimit) {
            if (bytes[i] < 0) {
                hasHighBit = true
                break
            }
        }
        if (!hasHighBit) return Charsets.UTF_8

        // Trim potential truncated trailing UTF-8 sequence when sampling a larger buffer
        var utf8Len = sampleLimit
        if (sampleLimit < len) {
            var back = 0
            while (back < 3 && utf8Len > 0 && (bytes[utf8Len - 1].toInt() and 0xC0) == 0x80) {
                utf8Len--
                back++
            }
            if (utf8Len > 0 && (bytes[utf8Len - 1].toInt() and 0xC0) == 0xC0) {
                utf8Len--
            }
        }
        if (canDecodeStrictly(bytes, utf8Len, Charsets.UTF_8)) {
            return Charsets.UTF_8
        }

        val sampleLen = if (sampleLimit < len && (bytes[sampleLimit - 1].toInt() and 0x80) != 0) {
            (sampleLimit - 1).coerceAtLeast(1)
        } else {
            sampleLimit
        }

        if (GB18030 != Charsets.UTF_8 && canDecodeStrictly(bytes, sampleLen, GB18030)) {
            val decoded = decodeSample(bytes, minOf(sampleLen, 8192), GB18030)
            if (countCjk(decoded) > 0) return GB18030
        }
        if (BIG5 != Charsets.UTF_8 && canDecodeStrictly(bytes, sampleLen, BIG5)) {
            val decoded = decodeSample(bytes, minOf(sampleLen, 8192), BIG5)
            if (countCjk(decoded) > 0) return BIG5
        }
        if (SHIFT_JIS != Charsets.UTF_8 && canDecodeStrictly(bytes, sampleLen, SHIFT_JIS)) {
            val decoded = decodeSample(bytes, minOf(sampleLen, 8192), SHIFT_JIS)
            if (countCjkOrKana(decoded) > 0) return SHIFT_JIS
        }
        // Fallback: prefer GB18030 when it decodes cleanly or matches CJK bytes; else ISO-8859-1
        return if (GB18030 != Charsets.UTF_8 && countCjk(decodeSample(bytes, minOf(sampleLen, 8192), GB18030)) > 0) {
            GB18030
        } else {
            Charsets.ISO_8859_1
        }
    }

    /**
     * Resolves the filename charset for a ZIP archive. If any entry lacks the UTF-8 flag (bit 11)
     * and contains non-ASCII bytes that fail strict UTF-8 decoding, falls back to GB18030 (or Big5/Shift_JIS).
     */
    fun resolveZipFilenameCharset(archiveFile: File, overrideCharset: Charset? = null): Charset {
        if (overrideCharset != null) return overrideCharset
        if (!archiveFile.exists() || !archiveFile.isFile) return Charsets.UTF_8
        return runCatching {
            val rawNames = mutableListOf<ByteArray>()
            org.apache.commons.compress.archivers.zip.ZipFile.builder()
                .setFile(archiveFile)
                .setCharset(Charsets.ISO_8859_1)
                .setUseUnicodeExtraFields(false)
                .get()
                .use { ccZip ->
                    val entries = ccZip.entries
                    var inspected = 0
                    while (entries.hasMoreElements() && inspected < 400) {
                        val entry = entries.nextElement()
                        inspected++
                        if (entry.generalPurposeBit?.usesUTF8ForNames() == true) continue
                        val raw = entry.rawName ?: continue
                        if (raw.any { it < 0 }) {
                            rawNames.add(raw)
                        }
                    }
                }
            if (rawNames.isEmpty()) return@runCatching Charsets.UTF_8
            if (rawNames.all { canDecodeStrictly(it, it.size, Charsets.UTF_8) }) {
                return@runCatching Charsets.UTF_8
            }
            if (GB18030 != Charsets.UTF_8 && rawNames.all { canDecodeStrictly(it, it.size, GB18030) }) {
                return@runCatching GB18030
            }
            if (BIG5 != Charsets.UTF_8 && rawNames.all { canDecodeStrictly(it, it.size, BIG5) }) {
                return@runCatching BIG5
            }
            if (SHIFT_JIS != Charsets.UTF_8 && rawNames.all { canDecodeStrictly(it, it.size, SHIFT_JIS) }) {
                return@runCatching SHIFT_JIS
            }
            GB18030
        }.getOrDefault(Charsets.UTF_8)
    }

    private fun canDecodeStrictly(bytes: ByteArray, length: Int, charset: Charset): Boolean {
        return try {
            charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, 0, length))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun decodeSample(bytes: ByteArray, length: Int, charset: Charset): String {
        return try {
            String(bytes, 0, length, charset)
        } catch (_: Exception) {
            ""
        }
    }

    private fun countCjk(text: String): Int {
        var count = 0
        for (ch in text) {
            val code = ch.code
            if (code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF || code in 0x3000..0x303F || code in 0xFF00..0xFFEF) {
                count++
            }
        }
        return count
    }

    private fun countCjkOrKana(text: String): Int {
        var count = 0
        for (ch in text) {
            val code = ch.code
            if (code in 0x4E00..0x9FFF || code in 0x3040..0x30FF) {
                count++
            }
        }
        return count
    }
}
