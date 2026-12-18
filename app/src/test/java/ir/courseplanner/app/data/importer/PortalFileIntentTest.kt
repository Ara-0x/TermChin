package ir.courseplanner.app.data.importer

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Contract for opening saved portal HTML/MHTML files with TermChin:
 * manifest filters present TermChin in "Open with", and the activity's
 * intent gate accepts only local portal files (never remote links or other
 * document types).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PortalFileIntentTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun view(content: Uri, mime: String) = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(content, mime)
    }

    private fun resolvesToTermChin(intent: Intent): Boolean =
        context.packageManager.queryIntentActivities(
            intent,
            PackageManager.MATCH_DEFAULT_ONLY
        ).any { it.activityInfo.name == "ir.courseplanner.app.MainActivity" }

    @Test
    fun `extracts local html and mhtml uris from view intents`() {
        val html = Uri.parse("content://com.android.providers.downloads.documents/document/42")
        assertEquals(html, PortalFileIntent.extractPortalUri(view(html, "text/html")))
        assertEquals(html, PortalFileIntent.extractPortalUri(view(html, "application/xhtml+xml")))
        assertEquals(html, PortalFileIntent.extractPortalUri(view(html, "multipart/related")))
        assertEquals(
            html,
            PortalFileIntent.extractPortalUri(view(html, "application/x-mimearchive"))
        )
        assertEquals(html, PortalFileIntent.extractPortalUri(view(html, "message/rfc822")))

        val octetMht = Uri.parse("content://com.example.files/document/page.MHT")
        assertEquals(
            octetMht,
            PortalFileIntent.extractPortalUri(view(octetMht, "application/octet-stream"))
        )
        val fileMhtml = Uri.fromFile(File("/storage/emulated/0/Download/courses.mhtml"))
        assertEquals(
            fileMhtml,
            PortalFileIntent.extractPortalUri(view(fileMhtml, "application/octet-stream"))
        )
    }

    @Test
    fun `rejects other documents links and non view actions`() {
        val uri = Uri.parse("content://com.example.files/document/page.html")
        assertNull(PortalFileIntent.extractPortalUri(view(Uri.parse("content://x/document/a.pdf"), "application/pdf")))
        assertNull(PortalFileIntent.extractPortalUri(view(Uri.parse("content://x/document/a.png"), "image/png")))
        assertNull(PortalFileIntent.extractPortalUri(view(Uri.parse("https://example.com/page.html"), "text/html")))
        assertNull(PortalFileIntent.extractPortalUri(Intent(Intent.ACTION_SEND).apply { data = uri; type = "text/html" }))
        assertNull(PortalFileIntent.extractPortalUri(Intent(Intent.ACTION_MAIN)))
        assertNull(PortalFileIntent.extractPortalUri(null))
    }

    @Test
    fun `manifest registers html and mime typed portal files`() {
        val content = Uri.parse("content://com.android.providers.downloads.documents/document/42")
        assertTrue(resolvesToTermChin(view(content, "text/html")))
        assertTrue(resolvesToTermChin(view(content, "application/xhtml+xml")))
        assertTrue(resolvesToTermChin(view(content, "multipart/related")))
        assertTrue(resolvesToTermChin(view(content, "message/rfc822")))
        assertTrue(resolvesToTermChin(view(content, "application/x-mimearchive")))
        assertFalse(resolvesToTermChin(view(content, "application/pdf")))
        assertFalse(resolvesToTermChin(view(Uri.parse("https://example.com/page.html"), "text/html")))
    }

    @Test
    fun `manifest registers extension fallback for generic mht files`() {
        val file = Uri.fromFile(File("/storage/emulated/0/Download/portal.mht"))
        assertTrue(resolvesToTermChin(view(file, "application/octet-stream")))
        val fileMhtml = Uri.fromFile(File("/storage/emulated/0/Download/portal.mhtml"))
        assertTrue(resolvesToTermChin(view(fileMhtml, "application/octet-stream")))
        val fileHtml = Uri.fromFile(File("/storage/emulated/0/Download/portal.html"))
        assertTrue(resolvesToTermChin(view(fileHtml, "application/octet-stream")))
        val filePdf = Uri.fromFile(File("/storage/emulated/0/Download/portal.pdf"))
        assertFalse(resolvesToTermChin(view(filePdf, "application/octet-stream")))
    }

    @Test
    fun `reader returns raw bytes and falls back to uri display name`() {
        val file = File(context.cacheDir, "saved-courses.mhtml")
        val expected = byteArrayOf(0x4D, 0x49, 0x4D, 0x45, 0x0D, 0x0A, 0x00, 0x7F, 0x41)
        file.writeBytes(expected)
        val uri = Uri.fromFile(file)

        assertTrue(PortalFileReader.readBytes(context, uri).contentEquals(expected))
        assertEquals("saved-courses.mhtml", PortalFileReader.displayName(context, uri))
    }
}
