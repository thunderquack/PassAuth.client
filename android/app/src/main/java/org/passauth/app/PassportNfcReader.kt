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
                ): ByteArray = iso.transceive(encodedData)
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
