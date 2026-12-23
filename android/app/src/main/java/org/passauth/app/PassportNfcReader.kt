package org.passauth.app

import android.nfc.tech.IsoDep
import io.github.gmrtd.mobile.Mobile
import io.github.gmrtd.mobile.ReaderStatus
import io.github.gmrtd.mobile.Transceiver
import java.security.SecureRandom

internal object PassportNfcReader {
    fun read(
        iso: IsoDep,
        number: String,
        birth: String,
        expiry: String,
        progress: (String) -> Unit
    ): String {
        iso.connect()
        try {
            iso.timeout = 10000
            val password = Mobile.newPasswordMrzi(number, birth, expiry)
            val transport = object : Transceiver {
                override fun transceive(
                    cla: Long, ins: Long, p1: Long, p2: Long,
                    data: ByteArray?, le: Long, encodedData: ByteArray
                ): ByteArray {
                    // Log APDU headers and response status only. Never log command or response payloads.
                    val command = "APDU CLA=%02X INS=%02X P1=%02X P2=%02X".format(
                        cla and 0xFF, ins and 0xFF, p1 and 0xFF, p2 and 0xFF
                    )
                    return try {
                        val response = iso.transceive(encodedData)
                        val sw = if (response.size >= 2) {
                            "%02X%02X".format(
                                response[response.size - 2].toInt() and 0xFF,
                                response[response.size - 1].toInt() and 0xFF
                            )
                        } else "short-response"
                        progress("$command SW=$sw")
                        response
                    } catch (e: Exception) {
                        progress("$command transport=${e.javaClass.simpleName}")
                        throw e
                    }
                }
            }
            val status = object : ReaderStatus {
                override fun status(phase: Long, dataGroup: Long) {
                    progress("Reading: phase $phase" + if (dataGroup > 0) ", DG$dataGroup" else "")
                }
            }
            val reader = Mobile.newReader(status, transport)
            reader.requireAuthenticDocument()
            val challenge = ByteArray(8).also { SecureRandom().nextBytes(it) }
            reader.withAAChallenge(challenge)
            return String(reader.readDocument(password, byteArrayOf(), byteArrayOf()).summaryJson())
        } finally {
            iso.close()
        }
    }
}
