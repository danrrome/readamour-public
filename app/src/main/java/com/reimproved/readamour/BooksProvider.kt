package com.reimproved.readamour

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import java.io.File

/** Presents only imported EPUBs in Android Files; database and credentials are never exposed. */
class BooksProvider : DocumentsProvider() {
    private val columns=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE,Document.COLUMN_FLAGS)
    override fun onCreate()=true
    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(projection ?: arrayOf(Root.COLUMN_ROOT_ID,Root.COLUMN_TITLE,Root.COLUMN_FLAGS,Root.COLUMN_DOCUMENT_ID,Root.COLUMN_MIME_TYPES,Root.COLUMN_ICON)).apply {
        newRow().add(Root.COLUMN_ROOT_ID,"readamour").add(Root.COLUMN_TITLE,context!!.getString(R.string.app_name))
            .add(Root.COLUMN_FLAGS,Root.FLAG_LOCAL_ONLY).add(Root.COLUMN_DOCUMENT_ID,"root").add(Root.COLUMN_MIME_TYPES,"application/epub+zip").add(Root.COLUMN_ICON,R.drawable.ic_readamour)
    }
    private fun MatrixCursor.addDoc(id: String) {
        if(id=="root" || id=="books") newRow().add(Document.COLUMN_DOCUMENT_ID,id).add(Document.COLUMN_DISPLAY_NAME,if(id=="root") context!!.getString(R.string.app_name) else "Imported Books").add(Document.COLUMN_MIME_TYPE,Document.MIME_TYPE_DIR).add(Document.COLUMN_FLAGS,0).add(Document.COLUMN_SIZE,0)
        else { val f=resolve(id); newRow().add(Document.COLUMN_DOCUMENT_ID,id).add(Document.COLUMN_DISPLAY_NAME,f.name).add(Document.COLUMN_MIME_TYPE,"application/epub+zip").add(Document.COLUMN_SIZE,f.length()).add(Document.COLUMN_FLAGS,0) }
    }
    private fun resolve(id: String): File {
        require(id.startsWith("book:") && !id.substring(5).contains('/') && !id.contains(".."))
        val root=File(context!!.filesDir,"Imported Books").canonicalFile
        return File(root,id.substring(5)).canonicalFile.also { require(it.parentFile==root && it.isFile) }
    }
    override fun queryDocument(documentId: String, projection: Array<out String>?)=MatrixCursor(projection ?: columns).apply { addDoc(documentId) }
    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?)=MatrixCursor(projection ?: columns).apply {
        if(parentDocumentId=="root") addDoc("books")
        else if(parentDocumentId=="books") File(context!!.filesDir,"Imported Books").listFiles()?.filter { it.extension=="epub" }?.sortedBy { it.name }?.forEach { addDoc("book:"+it.name) }
    }
    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        require(mode=="r")
        return ParcelFileDescriptor.open(resolve(documentId),ParcelFileDescriptor.MODE_READ_ONLY)
    }
}
