package app.dayfolder.system

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import app.dayfolder.R
import app.dayfolder.data.DayStore
import java.io.File
import java.io.FileNotFoundException

/**
 * Adds "Day Folder" to the system file picker's sidebar and reports its files as recent,
 * so they show under Recent when a website asks you to choose a file.
 */
class DayFolderProvider : DocumentsProvider() {

    private val rootProjection = arrayOf(
        Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE, Root.COLUMN_SUMMARY,
        Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_AVAILABLE_BYTES, Root.COLUMN_MIME_TYPES,
    )
    private val docProjection = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE,
        Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
    )

    override fun onCreate(): Boolean = true

    private val base: File get() = DayStore.baseDir()

    private fun fileFor(docId: String): File {
        if (docId == ROOT) return base
        if (!docId.startsWith("$ROOT/")) throw FileNotFoundException(docId)
        val f = File(base, docId.removePrefix("$ROOT/"))
        val inside = f.canonicalPath == base.canonicalPath || f.canonicalPath.startsWith(base.canonicalPath + File.separator)
        if (!inside) throw FileNotFoundException(docId)
        return f
    }

    private fun idFor(file: File): String {
        val rel = file.canonicalPath.removePrefix(base.canonicalPath).trimStart(File.separatorChar)
        return if (rel.isEmpty()) ROOT else "$ROOT/$rel"
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: rootProjection)
        c.newRow()
            .add(Root.COLUMN_ROOT_ID, ROOT)
            .add(Root.COLUMN_DOCUMENT_ID, ROOT)
            .add(Root.COLUMN_TITLE, context!!.getString(R.string.app_name))
            .add(Root.COLUMN_SUMMARY, "Today's temporary folders")
            .add(
                Root.COLUMN_FLAGS,
                Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_RECENTS or Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD
            )
            .add(Root.COLUMN_ICON, R.drawable.ic_launcher)
            .add(Root.COLUMN_AVAILABLE_BYTES, DayStore.downloadsDir().freeSpace)
            .add(Root.COLUMN_MIME_TYPES, "*/*")
        c.setNotificationUri(context!!.contentResolver, android.provider.DocumentsContract.buildRootsUri(DayStore.DOCS_AUTHORITY))
        return c
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: docProjection)
        addRow(c, fileFor(documentId))
        return c
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val c = MatrixCursor(projection ?: docProjection)
        fileFor(parentDocumentId).listFiles()
            ?.filter { !it.name.startsWith(".") }
            ?.sortedByDescending { it.lastModified() }
            ?.forEach { addRow(c, it) }
        c.setNotificationUri(
            context!!.contentResolver,
            android.provider.DocumentsContract.buildChildDocumentsUri(DayStore.DOCS_AUTHORITY, parentDocumentId)
        )
        return c
    }

    override fun queryRecentDocuments(rootId: String, projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: docProjection)
        if (base.isDirectory) {
            base.walkTopDown().onEnter { it == base || !it.name.startsWith(".") }.maxDepth(3)
                .filter { it.isFile && !it.name.startsWith(".") }
                .sortedByDescending { it.lastModified() }
                .take(64)
                .forEach { addRow(c, it) }
        }
        return c
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        documentId.startsWith("$parentDocumentId/")

    override fun getDocumentType(documentId: String): String {
        val f = fileFor(documentId)
        return if (f.isDirectory) Document.MIME_TYPE_DIR else DayStore.mimeOf(f)
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val f = fileFor(documentId)
        if (!f.isFile) throw FileNotFoundException(documentId)
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode))
    }

    /** Lets "Save as" dialogs save straight into a day folder. Deleting is only done inside the app. */
    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val parent = fileFor(parentDocumentId)
        if (!parent.isDirectory) throw FileNotFoundException(parentDocumentId)
        val safe = displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val target = DayStore.uniqueFile(parent, safe)
        val ok = if (mimeType == Document.MIME_TYPE_DIR) target.mkdirs() else target.createNewFile()
        if (!ok) throw FileNotFoundException("Could not create $displayName")
        context?.let { DayStore.notifyPickers(it) }
        return idFor(target)
    }

    private fun addRow(c: MatrixCursor, f: File) {
        val dir = f.isDirectory
        var flags = 0
        if (dir) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        else flags = flags or Document.FLAG_SUPPORTS_WRITE
        c.newRow()
            .add(Document.COLUMN_DOCUMENT_ID, idFor(f))
            .add(Document.COLUMN_DISPLAY_NAME, if (f == base) context!!.getString(R.string.app_name) else f.name)
            .add(Document.COLUMN_SIZE, if (dir) null else f.length())
            .add(Document.COLUMN_MIME_TYPE, if (dir) Document.MIME_TYPE_DIR else DayStore.mimeOf(f))
            .add(Document.COLUMN_LAST_MODIFIED, f.lastModified())
            .add(Document.COLUMN_FLAGS, flags)
    }

    companion object {
        const val ROOT = "root"
    }
}
