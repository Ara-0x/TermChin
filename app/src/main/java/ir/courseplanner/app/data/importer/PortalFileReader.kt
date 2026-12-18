package ir.courseplanner.app.data.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/**
 * Reads a user-selected/unwrapped portal page file (HTML or single-file MHTML)
 * from a SAF `content://` URI or a `file://` URI.
 *
 * Shared by the Settings picker and MainActivity's "Open with TermChin" flow
 * so both read bytes with the same size cap and the same display-name lookup.
 */
object PortalFileReader {

    /** Byte cap for portal files: single-file (.mht) archives embed images. */
    const val MAX_BYTES = 24_000_000

    /**
     * Reads raw bytes without decoding as text, so binary MHTML parts survive
     * until [MhtHtmlExtractor] handles each part with its own charset.
     *
     * Throws when the content could not be opened at all: an unreadable file
     * must not look like an empty file.
     */
    fun readBytes(context: Context, uri: Uri): ByteArray {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw java.io.IOException("input stream unavailable for $uri")
        return stream.use { input ->
            val out = java.io.ByteArrayOutputStream(65536)
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= MAX_BYTES) { "فایل انتخاب‌شده بزرگ‌تر از حد مجاز است." }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    /** Display name of an opened document (best effort; never throws). */
    fun displayName(context: Context, uri: Uri): String? {
        val queried = try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (_: Exception) {
            null
        }
        if (!queried.isNullOrBlank()) return queried
        return uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.takeIf { it.isNotBlank() }
    }
}
