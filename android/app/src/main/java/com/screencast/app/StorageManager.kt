
package com.screencast.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.database.Cursor
import android.provider.DocumentsContract.Document
import android.util.Log

object StorageManager {

    private const val PREFS = "screencast_storage"
    private const val TREE_URI = "tree_uri"
    private const val TAG = "ScreenCastStorage"

    private val folders = listOf(
        "Videos",
        "Musica",
        "Fotos",
        "Documentos",
        "Otros"
    )

    fun saveFolder(context: Context, uri: Uri) {
        context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).edit()
            .putString(TREE_URI, uri.toString())
            .apply()
    }

    fun getFolder(context: Context): Uri? {
        val value = context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).getString(TREE_URI, null)

        return value?.let { Uri.parse(it) }
    }

    fun isConfigured(context: Context): Boolean {
        return getFolder(context) != null
    }

    fun createScreenCastFolder(context: Context): Uri? {
        val treeUri = getFolder(context) ?: return null

        return try {
            val rootId =
                DocumentsContract.getTreeDocumentId(treeUri)

            val rootUri =
                DocumentsContract.buildDocumentUriUsingTree(
                    treeUri,
                    rootId
                )

            val screenCastUri = findOrCreateDirectory(
                context,
                treeUri,
                rootUri,
                "ScreenCast"
            ) ?: return null

            folders.forEach { name ->
                findOrCreateDirectory(
                    context,
                    treeUri,
                    screenCastUri,
                    name
                )
            }

            screenCastUri

        } catch (e: Exception) {
            Log.e(TAG, "Error creando carpeta", e)
            null
        }
    }

    private fun findOrCreateDirectory(
        context: Context,
        treeUri: Uri,
        parentUri: Uri,
        name: String
    ): Uri? {

        val childrenUri =
            DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getDocumentId(parentUri)
            )

        var cursor: Cursor? = null

        try {
            cursor = context.contentResolver.query(
                childrenUri,
                arrayOf(
                    Document.COLUMN_DOCUMENT_ID,
                    Document.COLUMN_DISPLAY_NAME,
                    Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )

            cursor?.use {
                while (it.moveToNext()) {
                    val existingName = it.getString(1)
                    val mimeType = it.getString(2)

                    if (
                        existingName == name &&
                        mimeType == Document.MIME_TYPE_DIR
                    ) {
                        val documentId = it.getString(0)

                        return DocumentsContract
                            .buildDocumentUriUsingTree(
                                treeUri,
                                documentId
                            )
                    }
                }
            }

            return DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                Document.MIME_TYPE_DIR,
                name
            )

        } catch (e: Exception) {
            Log.e(TAG, "Error creando $name", e)
            return null
        }
    }
}
