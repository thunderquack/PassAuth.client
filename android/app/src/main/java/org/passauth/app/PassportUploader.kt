package org.passauth.app

import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

internal object PassportUploader {
    // Отправляем исходные DG1, DG2, DG14, DG15, EF.SOD и JPEG-представление портрета.
    // Данные паспорта не попадают в диагностический журнал.
    fun send(sessionId: java.util.UUID, document: PassportDocument, portrait: Bitmap): Int {
        val imageStream = ByteArrayOutputStream()
        require(portrait.compress(Bitmap.CompressFormat.JPEG, 85, imageStream)) {
            "Portrait JPEG encoding failed"
        }
        val files = JSONObject()
        for ((key, bytes) in document.rawFiles) {
            files.put(key, Base64.encodeToString(bytes, Base64.NO_WRAP))
        }
        val fields = JSONObject()
        for ((key, value) in document.fields) fields.put(key, value)
        val body = JSONObject()
            .put("files", files)
            .put("portraitJpeg", Base64.encodeToString(imageStream.toByteArray(), Base64.NO_WRAP))
            .put("fields", fields)
            .toString()
        val connection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
            "/api/sessions/$sessionId/passport").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }
}