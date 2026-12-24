package org.passauth.app

import android.util.Base64
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.jmrtd.PassportService
import org.jmrtd.lds.ChipAuthenticationInfo
import org.jmrtd.lds.ChipAuthenticationPublicKeyInfo
import org.jmrtd.lds.icao.DG14File
import org.jmrtd.protocol.EACCAProtocol
import org.jmrtd.protocol.SecureMessagingWrapper
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import org.json.JSONObject

internal data class ChipAuthenticationChallenge(
    val protocolOid: String,
    val keyId: Int?,
    val terminalPublicKey: String
)

internal object ChipAuthenticationClient {
    fun begin(sessionId: UUID): ChipAuthenticationChallenge {
        val connection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
            "/api/sessions/$sessionId/chip-authentication/begin").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Server did not issue a Chip Authentication challenge (HTTP $code).")
            }
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            return ChipAuthenticationChallenge(
                protocolOid = json.getString("protocolOid"),
                keyId = if (json.isNull("keyId")) null else json.getInt("keyId"),
                terminalPublicKey = json.getString("terminalPublicKey")
            )
        } finally {
            connection.disconnect()
        }
    }

    @Throws(Exception::class)
    fun sendToChip(service: PassportService, document: PassportDocument, challenge: ChipAuthenticationChallenge) {
        val dg14Bytes = document.rawFiles["DG14"]
            ?: throw IllegalStateException("DG14 is required for Chip Authentication.")
        val dg14 = DG14File(ByteArrayInputStream(dg14Bytes))
        val securityInfos = dg14.securityInfos
        val protocol = securityInfos.filterIsInstance<ChipAuthenticationInfo>().firstOrNull {
            it.protocolOIDString == challenge.protocolOid && it.keyId?.toInt() == challenge.keyId
        } ?: throw IllegalStateException("Server challenge does not match a Chip Authentication entry in DG14.")
        val chipPublicKeyInfo = securityInfos.filterIsInstance<ChipAuthenticationPublicKeyInfo>().firstOrNull {
            it.keyId?.toInt() == challenge.keyId
        } ?: throw IllegalStateException("Matching Chip Authentication public key is missing from DG14.")

        val point = Base64.decode(challenge.terminalPublicKey, Base64.NO_WRAP)
        require(point.size >= 3 && point[0] == 4.toByte() && point.size % 2 == 1) {
            "Invalid terminal EC public key in challenge."
        }

        val chipSubjectPublicKeyInfo = chipPublicKeyInfo.subjectPublicKey
        val terminalSubjectPublicKeyInfo = SubjectPublicKeyInfo(
            chipSubjectPublicKeyInfo.algorithm,
            DERBitString(point)
        )
        val terminalPublicKey = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(terminalSubjectPublicKeyInfo.encoded))

        val wrapper = service.wrapper as? SecureMessagingWrapper
            ?: throw IllegalStateException("NFC secure messaging is not established.")
        EACCAProtocol.sendPublicKey(
            service,
            wrapper,
            challenge.protocolOid,
            challenge.keyId?.let { BigInteger.valueOf(it.toLong()) },
            terminalPublicKey
        )
    }
}
