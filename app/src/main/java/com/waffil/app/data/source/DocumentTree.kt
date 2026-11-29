package com.waffil.app.data.source

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

data class DocEntry(val uri: Uri, val name: String, val isDirectory: Boolean)

/** Minimal Storage Access Framework helpers for folders picked with OpenDocumentTree. */
object DocumentTree {

    /** The document uri of the folder the user picked. */
    fun rootDocument(treeUri: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))

    fun isTreeDocument(uri: Uri): Boolean = runCatching { DocumentsContract.getTreeDocumentId(uri) }.isSuccess

    fun displayName(context: Context, documentUri: Uri): String? = runCatching {
        context.contentResolver.query(documentUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    /** Lists a folder document. Throws when the folder can no longer be read (moved, or access revoked). */
    fun listChildren(context: Context, documentUri: Uri): List<DocEntry> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(documentUri, DocumentsContract.getDocumentId(documentUri))
        val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val cursor = context.contentResolver.query(children, projection, null, null, null)
            ?: error("Cannot read folder: $documentUri")
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    if (name.startsWith(".")) continue
                    add(DocEntry(DocumentsContract.buildDocumentUriUsingTree(documentUri, id), name, c.getString(2) == Document.MIME_TYPE_DIR))
                }
            }
        }
    }
}
