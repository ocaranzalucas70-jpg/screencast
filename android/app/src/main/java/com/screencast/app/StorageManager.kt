package com.screencast.app

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import java.io.OutputStream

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

    data class ReceivedFileItem(
        val name: String,
        val uri: Uri,
        val mimeType: String,
        val category: String
    )

    fun saveFolder(context: Context, uri: Uri) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(TREE_URI, uri.toString())
            .apply()
    }

    fun getFolder(context: Context): Uri? {
        val value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(TREE_URI, null)

        return value?.let { Uri.parse(it) }
    }

    fun isConfigured(context: Context): Boolean {
        return getFolder(context) != null
    }

    fun createScreenCastFolder(context: Context): Uri? {
        val treeUri = getFolder(context) ?: return null

        return try {
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)

            val rootUri = DocumentsContract.buildDocumentUriUsingTree(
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

    fun listReceivedFiles(context: Context): List<ReceivedFileItem> {
        val treeUri = getFolder(context) ?: return emptyList()
        val screenCastUri = createScreenCastFolder(context) ?: return emptyList()

        val result = mutableListOf<ReceivedFileItem>()

        for (category in folders) {
            val categoryUri = findDirectory(
                context,
                treeUri,
                screenCastUri,
                category
            ) ?: continue

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getDocumentId(categoryUri)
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
                        val docId = it.getString(0)
                        val name = it.getString(1) ?: "archivo"
                        val mime = it.getString(2) ?: "application/octet-stream"

                        if (mime == Document.MIME_TYPE_DIR) continue

                        val docUri = DocumentsContract.buildDocumentUriUsingTree(
                            treeUri,
                            docId
                        )

                        result.add(
                            ReceivedFileItem(
                                name = name,
                                uri = docUri,
                                mimeType = mime,
                                category = category
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error listando archivos en $category", e)
            }
        }

        return result
    }

    fun createReceivedFile(
        context: Context,
        fileName: String,
        mimeType: String
    ): Uri? {

        val treeUri = getFolder(context) ?: return null

        return try {
            val screenCastUri = createScreenCastFolder(context)
                ?: return null

            val category = getCategory(mimeType)

            val categoryUri = findOrCreateDirectory(
                context,
                treeUri,
                screenCastUri,
                category
            ) ?: return null

            val safeName = sanitizeFileName(fileName)
            val uniqueName = getUniqueName(
                context,
                treeUri,
                categoryUri,
                safeName
            )

            DocumentsContract.createDocument(
                context.contentResolver,
                categoryUri,
                mimeType.ifBlank { "application/octet-stream" },
                uniqueName
            )

        } catch (e: Exception) {
            Log.e(TAG, "Error creando archivo recibido", e)
            null
        }
    }

    fun openOutput(
        context: Context,
        uri: Uri
    ): OutputStream? {
        return try {
            context.contentResolver.openOutputStream(uri, "w")
        } catch (e: Exception) {
            Log.e(TAG, "Error abriendo archivo", e)
            null
        }
    }

    private fun getCategory(mimeType: String): String {
        return when {
            mimeType.startsWith("video/") -> "Videos"
            mimeType.startsWith("audio/") -> "Musica"
            mimeType.startsWith("image/") -> "Fotos"

            mimeType == "application/pdf" ||
            mimeType.startsWith("text/") ||
            mimeType.contains("document") ||
            mimeType.contains("word") ||
            mimeType.contains("spreadsheet") ||
            mimeType.contains("presentation") ||
            mimeType.contains("msword") ||
            mimeType.contains("officedocument") -> "Documentos"

            else -> "Otros"
        }
    }

    private fun sanitizeFileName(name: String): String {
        val cleaned = name
            .replace("/", "_")
            .replace("\\", "_")
            .replace(Regex("[\\u0000-\\u001F]"), "_")
            .trim()

        return cleaned.ifBlank { "archivo_recibido" }
    }

    private fun getUniqueName(
        context: Context,
        treeUri: Uri,
        parentUri: Uri,
        fileName: String
    ): String {

        val existingNames = mutableSetOf<String>()

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getDocumentId(parentUri)
        )

        var cursor: Cursor? = null

        try {
            cursor = context.contentResolver.query(
                childrenUri,
                arrayOf(Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )

            cursor?.use {
                while (it.moveToNext()) {
                    existingNames.add(it.getString(0))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error consultando archivos existentes", e)
        }

        if (!existingNames.contains(fileName)) {
            return fileName
        }

        val dot = fileName.lastIndexOf(".")

        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val extension = if (dot > 0) fileName.substring(dot) else ""

        var number = 1
        var candidate: String

        do {
            candidate = "${base}_$number$extension"
            number++
        } while (existingNames.contains(candidate))

        return candidate
    }

    private fun findDirectory(
        context: Context,
        treeUri: Uri,
        parentUri: Uri,
        name: String
    ): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getDocumentId(parentUri)
        )

        return try {
            val cursor = context.contentResolver.query(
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
                        return DocumentsContract.buildDocumentUriUsingTree(
                            treeUri,
                            documentId
                        )
                    }
                }
            }
            null
        } catch (e: Exception) {
            Log.e(TAG, "Error buscando carpeta $name", e)
            null
        }
    }

    private fun findOrCreateDirectory(
        context: Context,
        treeUri: Uri,
        parentUri: Uri,
        name: String
    ): Uri? {
        val existing = findDirectory(context, treeUri, parentUri, name)
        if (existing != null) return existing

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getDocumentId(parentUri)
        )

        return try {
            DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                Document.MIME_TYPE_DIR,
                name
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error creando carpeta $name", e)
            null
        }
    }
}
