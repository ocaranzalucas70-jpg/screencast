
package com.screencast.app

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import okhttp3.*
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

object FileTransferManager {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    data class FileInfo(
        val name: String,
        val mimeType: String,
        val size: Long
    )

    fun getFileInfo(
        context: Context,
        uri: Uri
    ): FileInfo? {
        val resolver = context.contentResolver

        var name = "archivo"
        var size = -1L

        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(
                    android.provider.OpenableColumns.DISPLAY_NAME
                )

                val sizeIndex = cursor.getColumnIndex(
                    android.provider.OpenableColumns.SIZE
                )

                if (nameIndex >= 0) {
                    name = cursor.getString(nameIndex) ?: name
                }

                if (sizeIndex >= 0) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }

        val mimeType = resolver.getType(uri)
            ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(
                    name.substringAfterLast(".", "")
                )
            ?: "application/octet-stream"

        return FileInfo(name, mimeType, size)
    }

    fun copyTo(
        context: Context,
        uri: Uri,
        output: OutputStream
    ): Boolean {
        return try {
            val input = context.contentResolver
                .openInputStream(uri) ?: return false

            input.use { source ->
                source.copyTo(output)
                output.flush()
            }

            true
        } catch (e: IOException) {
            false
        }
    }

    fun openInput(
        context: Context,
        uri: Uri
    ): InputStream? {
        return try {
            context.contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            null
        }
    }

    fun upload(
        url: String,
        fileName: String,
        mimeType: String,
        uri: Uri,
        context: Context,
        onResult: (Boolean, String) -> Unit
    ) {
        val info = getFileInfo(context, uri)

        if (info == null) {
            onResult(false, "No se pudo leer el archivo")
            return
        }

        val body = object : RequestBody() {

    override fun contentType(): MediaType? {
        return null
    }

    override fun writeTo(sink: okio.BufferedSink) {
        val input = context.contentResolver
            .openInputStream(uri)
            ?: throw IOException("No se pudo abrir el archivo")

        input.use {
            val buffer = ByteArray(8192)
            var bytesRead: Int

            while (it.read(buffer).also { count ->
                bytesRead = count
            } != -1) {
                sink.write(buffer, 0, bytesRead)
            }
        }
    }
 }

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                fileName,
                body
            )
            .build()

        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(
            object : Callback {

                override fun onFailure(
                    call: Call,
                    e: IOException
                ) {
                    onResult(false, e.message ?: "Error de transferencia")
                }

                override fun onResponse(
                    call: Call,
                    response: Response
                ) {
                    response.use {
                        if (it.isSuccessful) {
                            onResult(true, "Archivo enviado")
                        } else {
                            onResult(
                                false,
                                "Error HTTP ${it.code}"
                            )
                        }
                    }
                }
            }
        )
    }

    fun cancelAll() {
        client.dispatcher.cancelAll()
    }
}
