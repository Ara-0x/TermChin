package ir.courseplanner.app.data.importer

import android.content.Intent
import android.net.Uri

/**
 * Recognises an explicit "Open with TermChin" / "Open with" request for a saved
 * portal HTML or single-file MHTML page.
 *
 * Only local `content://` and `file://` URIs are accepted: the manifest filters
 * cover HTML/MHTML MIME types and common file extensions (some file managers
 * report `.mht`/`.mhtml` as `application/octet-stream`), while remote
 * `http(s)` links stay in the browser.
 */
object PortalFileIntent {

    private val PORTAL_MIME_TYPES = setOf(
        "text/html",
        "application/xhtml+xml",
        "multipart/related",
        "message/rfc822",
        "application/x-mimearchive",
        "application/mhtml",
        "text/mhtml"
    )

    private val PORTAL_EXTENSIONS = setOf("html", "htm", "mht", "mhtml")

    /** The portal-file URI carried by [intent], or null for any other launch. */
    fun extractPortalUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val uri = intent.data ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "content" && scheme != "file") return null
        val mime = intent.type
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
        if (mime != null && mime in PORTAL_MIME_TYPES) return uri
        val path = uri.path ?: uri.toString()
        val extension = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return if (extension in PORTAL_EXTENSIONS) uri else null
    }
}
