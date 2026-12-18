package ir.courseplanner.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Copies document attachments in and out of the backup archive.
 *
 * On export each attached file is read through the persisted content URI the
 * user granted in the document picker; if the permission was revoked or the
 * file is gone the attachment is simply skipped (metadata stays in the backup).
 *
 * On restore the bytes are written to app-private storage
 * (`filesDir/backup_attachments/`) and exposed through the app's existing
 * non-exported [FileProvider], so opening a restored document needs no new
 * storage permission and never exposes a raw file path.
 */
class BackupAttachmentStore(context: Context) {

    private val appContext = context.applicationContext
    private val attachmentsDir = File(appContext.filesDir, DIR_NAME)
    private val authority = "${appContext.packageName}.fileprovider"

    /** Reads one attachment, bounded by [BackupCodec.MAX_ATTACHMENT_BYTES]. */
    fun readAttachment(uriString: String?): ByteArray? {
        if (uriString.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(uriString)
            val input = appContext.contentResolver.openInputStream(uri) ?: return null
            input.use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > BackupCodec.MAX_ATTACHMENT_BYTES) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Stores restored attachment bytes in app-private storage and returns the
     * content:// URI to persist on the restored document row, or null when the
     * bytes could not be written (caller then keeps the original URI string).
     */
    fun restoreAttachment(documentId: Long, fileName: String?, bytes: ByteArray): String? {
        var file: File? = null
        return try {
            if (!attachmentsDir.exists() && !attachmentsDir.mkdirs()) return null
            val extension = sanitizeExtension(fileName)
            val unique = UUID.randomUUID().toString().take(8)
            file = File(attachmentsDir, "doc_${documentId}_${System.currentTimeMillis()}_$unique.$extension")
            file.writeBytes(bytes)
            FileProvider.getUriForFile(appContext, authority, file).toString()
        } catch (_: Exception) {
            try {
                file?.delete()
            } catch (_: Exception) {
                // Best effort cleanup of a half-written attachment.
            }
            null
        }
    }

    /** Deletes restored attachment files no document points at anymore. */
    fun pruneUnused(usedUris: Set<String>) {
        try {
            val files = attachmentsDir.listFiles() ?: return
            for (file in files) {
                if (!file.isFile) continue
                val uri = try {
                    FileProvider.getUriForFile(appContext, authority, file).toString()
                } catch (_: Exception) {
                    continue
                }
                if (uri !in usedUris) {
                    try {
                        file.delete()
                    } catch (_: Exception) {
                        // Leaving an orphan file is safer than failing restore.
                    }
                }
            }
        } catch (_: Exception) {
            // Cleanup is best effort.
        }
    }

    private fun sanitizeExtension(fileName: String?): String {
        val raw = fileName?.substringAfterLast('.', "")?.trim()?.lowercase().orEmpty()
        val safe = raw.filter { it.isLetterOrDigit() }.take(12)
        return safe.ifBlank { "bin" }
    }

    companion object {
        const val DIR_NAME = "backup_attachments"
    }
}
