package com.habitat.companion.core.theme

import android.content.Context
import android.net.Uri
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.habitat.companion.R
import java.io.File

/**
 * Validated private-storage vault for user-imported `.ttf` / `.otf` custom fonts via SAF
 * (`ActivityResultContracts.OpenDocument`). Never requests broad storage permissions and always
 * falls back cleanly to built-in pairings when the file is missing or unreadable.
 */
object CustomFontVault {

    private const val DIR_NAME = "custom_fonts"
    private const val ACTIVE_FONT_FILE = "active_user_font.ttf"
    private const val MAX_FONT_BYTES = 12L * 1024L * 1024L // 12 MB safety ceiling

    private val TTF_MAGIC = byteArrayOf(0x00, 0x01, 0x00, 0x00)
    private val OTF_MAGIC = byteArrayOf('O'.code.toByte(), 'T'.code.toByte(), 'T'.code.toByte(), 'O'.code.toByte())
    private val TTC_MAGIC = byteArrayOf('t'.code.toByte(), 't'.code.toByte(), 'c'.code.toByte(), 'f'.code.toByte())

    sealed class ImportResult {
        data class Success(val path: String, val displayName: String, val byteSize: Long) : ImportResult()
        data class Failure(val reason: String) : ImportResult()
    }

    /** Returns true when [header] starts with a valid OpenType / TrueType / TTC signature. */
    fun hasValidFontHeader(header: ByteArray): Boolean {
        if (header.size < 4) return false
        return matchesMagic(header, TTF_MAGIC) ||
            matchesMagic(header, OTF_MAGIC) ||
            matchesMagic(header, TTC_MAGIC)
    }

    private fun matchesMagic(bytes: ByteArray, magic: ByteArray): Boolean =
        bytes[0] == magic[0] && bytes[1] == magic[1] && bytes[2] == magic[2] && bytes[3] == magic[3]

    /** Copies a validated font from [uri] into `filesDir/custom_fonts/` safely off the UI thread. */
    fun importFont(context: Context, uri: Uri, displayName: String): ImportResult {
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val tmp = File(dir, "import_${System.currentTimeMillis()}.tmp")
        val target = File(dir, ACTIVE_FONT_FILE)
        return try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return ImportResult.Failure("Could not open selected font file.")
            var totalBytes = 0L
            val header = ByteArray(4)
            var headerFilled = 0
            input.use { stream ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        if (headerFilled < 4) {
                            val need = (4 - headerFilled).coerceAtMost(read)
                            System.arraycopy(buf, 0, header, headerFilled, need)
                            headerFilled += need
                        }
                        totalBytes += read
                        if (totalBytes > MAX_FONT_BYTES) {
                            tmp.delete()
                            return ImportResult.Failure("Font exceeds the 12 MB safety limit.")
                        }
                        out.write(buf, 0, read)
                    }
                }
            }
            if (headerFilled < 4 || !hasValidFontHeader(header)) {
                tmp.delete()
                return ImportResult.Failure("Unsupported file. Choose a valid .ttf or .otf font.")
            }
            // Verify Android Typeface parser accepts it before replacing the active font
            val parsed = Typeface.createFromFile(tmp)
            if (parsed == null) {
                tmp.delete()
                return ImportResult.Failure("Android could not decode this font file.")
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            ImportResult.Success(target.absolutePath, displayName.ifBlank { "Custom Font" }, totalBytes)
        } catch (ex: Exception) {
            tmp.delete()
            ImportResult.Failure(ex.message?.take(80) ?: "Font import failed.")
        }
    }

    /** Clears any imported custom font file from app-private storage. */
    fun clearCustomFont(context: Context) {
        val dir = File(context.filesDir, DIR_NAME)
        val target = File(dir, ACTIVE_FONT_FILE)
        if (target.exists()) target.delete()
    }

    /** Safely loads a [FontFamily] from [path], falling back to the bundled font if missing/corrupt. */
    fun loadFontFamilyOrFallback(path: String?, fallback: FontFamily): FontFamily {
        if (path.isNullOrBlank()) return fallback
        return try {
            val file = File(path)
            if (!file.exists() || file.length() < 64L || file.length() > MAX_FONT_BYTES) {
                fallback
            } else {
                val tf = Typeface.createFromFile(file)
                if (tf != null) FontFamily(tf) else fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }

    /** Resolves body & display [FontFamily] pair for [pairing] plus optional custom font path. */
    fun resolvePairing(pairing: TypographyPairing, customFontPath: String?): Pair<FontFamily, FontFamily> {
        val custom = loadFontFamilyOrFallback(customFontPath, FontFamily.SansSerif)
        if (!customFontPath.isNullOrBlank() && custom != FontFamily.SansSerif) {
            return custom to custom
        }
        return when (pairing) {
            TypographyPairing.SYSTEM -> FontFamily.Default to FontFamily.Default
            TypographyPairing.ARCHIVAL_SERIF -> FontFamily(Font(R.font.cinzel, FontWeight.Medium)) to FontFamily.SansSerif
            TypographyPairing.TECHNICAL_MONO -> FontFamily(Font(R.font.jetbrains_mono, FontWeight.Medium)) to FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
            TypographyPairing.CLEAN_SANS -> FontFamily.SansSerif to FontFamily.SansSerif
            TypographyPairing.EDITORIAL_MIXED -> FontFamily(Font(R.font.cinzel, FontWeight.SemiBold)) to FontFamily.SansSerif
        }
    }
}
