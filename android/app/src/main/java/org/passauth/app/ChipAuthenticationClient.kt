package org.passauth.app

import android.util.Base64
import android.nfc.tech.IsoDep
import org.jmrtd.PassportService
import org.jmrtd.APDULevelEACCACapable
import org.jmrtd.lds.ChipAuthenticationInfo
import org.jmrtd.lds.ChipAuthenticationPublicKeyInfo
import org.jmrtd.lds.SecurityInfo
import org.jmrtd.lds.icao.DG14File
import org.jmrtd.protocol.EACCAAPDUSender
import org.jmrtd.protocol.EACCAProtocol
import org.jmrtd.protocol.SecureMessagingWrapper
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.PublicKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.interfaces.DHPublicKey
import javax.crypto.spec.DHPublicKeySpec
import java.util.UUID
import org.json.JSONObject

internal data class ChipAuthenticationChallenge(
    val protocolOid: String,
    val keyId: Int?,
    val terminalPublicKey: String
)

internal enum class ChipKeyAgreement { DH, ECDH }

internal enum class ChipCipherSuite(val keyLengthBits: Int, val kdfDigest: String) {
    TRIPLE_DES_2_KEY(128, "SHA-1"),
    AES_128(128, "SHA-1"),
    AES_192(192, "SHA-256"),
    AES_256(256, "SHA-256")
}

internal data class ChipAuthenticationSuite(
    val protocolOid: String,
    val keyAgreement: ChipKeyAgreement,
    val cipher: ChipCipherSuite
)

internal object ChipAuthenticationSuites {
    val all: List<ChipAuthenticationSuite> = listOf(
        ChipAuthenticationSuite("0.4.0.127.0.7.2.2.3.1.1", ChipKeyAgreement.DH, ChipCipherSuite.TRIPLE_DES_2_KEY),
        ChipAuthenticationSuite("0.4.0.127.0.7.2.2.3.1.2", ChipKeyAgreement.DH, ChipCipherSuite.AES_128),
        ChipAuthenticationSuite("0.4.0.127.0.7.2.2.3.1.3", ChipKeyAgreement.DH, ChipCipherSuite.AES_192),
        ChipAuthenticationSuite("0.4.0.127.0.7.2.2.3.1.4", ChipKeyAgreement.DH, ChipCipherSuite.AES_256),
        ChipAuthenticationSuite("0.4.0.127.0.7.2.2.3.2.1", ChipKeyAgreement.ECDH, ChipCipherSuite.TRIPLE_DES_2_KEY),
        ChipAuthenticationSuite("0.4.0.127.0.7.2.2.3.2.2", ChipKeyAgreement.ECDH, ChipCipherSuite.AES_128),
        ChipAuthenticationSuite("0.4.0.127.0.7.2.2.3.2.3", ChipKeyAgreement.ECDH, ChipCipherSuite.AES_192),
        ChipAuthenticationSuite("0.4.0.127.0.7.2.2.3.2.4", ChipKeyAgreement.ECDH, ChipCipherSuite.AES_256)
    )

    private val byOid = all.associateBy(ChipAuthenticationSuite::protocolOid)

    fun find(protocolOid: String): ChipAuthenticationSuite? = byOid[protocolOid]
}

internal fun resolveChipAuthenticationPublicKeyInfo(
    securityInfos: Iterable<SecurityInfo>,
    keyId: Int?
): ChipAuthenticationPublicKeyInfo {
    val matches = securityInfos.filterIsInstance<ChipAuthenticationPublicKeyInfo>()
        .filter { it.keyId?.toInt() == keyId }
    return when (matches.size) {
        1 -> matches.single()
        0 -> throw IllegalStateException("No Chip Authentication public key matches keyId $keyId.")
        else -> throw IllegalStateException("More than one Chip Authentication public key matches keyId $keyId.")
    }
}

internal fun sendChipAuthenticationPublicKey(
    transport: APDULevelEACCACapable,
    wrapper: SecureMessagingWrapper?,
    suite: ChipAuthenticationSuite,
    keyId: Int?,
    terminalPublicKey: PublicKey
) {
    EACCAProtocol.sendPublicKey(
        transport,
        wrapper,
        suite.protocolOid,
        keyId?.let { BigInteger.valueOf(it.toLong()) },
        terminalPublicKey
    )
}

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
                throw serverFailure(connection, "Chip Authentication challenge", code)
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

    fun requestProbe(sessionId: UUID): ByteArray {
        val probeConnection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
            "/api/sessions/$sessionId/chip-authentication/probe").openConnection() as HttpURLConnection
        try {
            probeConnection.requestMethod = "POST"
            probeConnection.connectTimeout = 15000
            probeConnection.readTimeout = 15000
            probeConnection.instanceFollowRedirects = false
            val code = probeConnection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw serverFailure(probeConnection, "Chip Authentication probe", code)
            }
            val json = probeConnection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            return Base64.decode(json.getString("apdu"), Base64.NO_WRAP)
        } finally {
            probeConnection.disconnect()
        }
    }

    fun submitResponse(sessionId: UUID, responseApdu: ByteArray) {
        val responseConnection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
            "/api/sessions/$sessionId/chip-authentication/response").openConnection() as HttpURLConnection
        try {
            val body = JSONObject()
                .put("responseApdu", Base64.encodeToString(responseApdu, Base64.NO_WRAP))
                .toString()
            responseConnection.requestMethod = "POST"
            responseConnection.connectTimeout = 15000
            responseConnection.readTimeout = 15000
            responseConnection.instanceFollowRedirects = false
            responseConnection.doOutput = true
            responseConnection.setRequestProperty("Content-Type", "application/json")
            responseConnection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = responseConnection.responseCode
            if (code != HttpURLConnection.HTTP_NO_CONTENT) {
                throw serverFailure(responseConnection, "Chip Authentication response", code)
            }
        } finally {
            responseConnection.disconnect()
        }
    }

    private fun serverFailure(connection: HttpURLConnection, operation: String, statusCode: Int): IllegalStateException {
        val errorBody = try {
            connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (_: Exception) {
            null
        }
        val serverMessage = try {
            errorBody?.let { body ->
                val json = JSONObject(body)
                val code = json.optString("code").takeIf { it.isNotBlank() }
                val message = json.optString("message").takeIf { it.isNotBlank() }
                listOfNotNull(code, message).joinToString(": ").takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
        return IllegalStateException(
            "$operation failed with HTTP $statusCode" + (serverMessage?.let { ": $it" } ?: ".")
        )
    }

    @Throws(Exception::class)
    fun sendToChip(
        service: PassportService,
        document: PassportDocument,
        challenge: ChipAuthenticationChallenge,
        diagnostic: (String) -> Unit
    ) {
        val dg14Bytes = document.rawFiles["DG14"]
            ?: throw IllegalStateException("DG14 is required for Chip Authentication.")
        val dg14 = DG14File(ByteArrayInputStream(dg14Bytes))
        val securityInfos = dg14.securityInfos
        val protocols = securityInfos.filterIsInstance<ChipAuthenticationInfo>()
        val suite = ChipAuthenticationSuites.find(challenge.protocolOid)
            ?: throw IllegalStateException("Server selected unsupported Chip Authentication protocol ${challenge.protocolOid}.")
        // The server pairs ChipAuthenticationInfo and ChipAuthenticationPublicKeyInfo
        // by keyId. JMRTD may expose the optional protocol keyId differently, so use
        // the numeric OID/version for the protocol and the server keyId for the public key.
        if (protocols.none {
                it.version == 1 && it.objectIdentifier == suite.protocolOid
        }) throw IllegalStateException(
            "Server challenge protocol ${challenge.protocolOid}, version 1 was not found in DG14. " +
                "Parsed Chip Authentication entries: " + protocols.joinToString { info ->
                    "OID=${info.objectIdentifier} (${info.protocolOIDString}), version=${info.version}, keyId=${info.keyId?.toString() ?: "null"}"
                }
        )
        val chipPublicKeyInfo = resolveChipAuthenticationPublicKeyInfo(securityInfos, challenge.keyId)

        val point = Base64.decode(challenge.terminalPublicKey, Base64.NO_WRAP)
        val terminalPublicKey: PublicKey = when (val chipPublicKey = chipPublicKeyInfo.subjectPublicKey) {
            is ECPublicKey -> {
                require(suite.keyAgreement == ChipKeyAgreement.ECDH) {
                    "DG14 has an EC key but the server selected a non-ECDH protocol."
                }
                val coordinateLength = (chipPublicKey.params.curve.field.fieldSize + 7) / 8
                require(point.size == 1 + coordinateLength * 2 && point[0] == 4.toByte()) {
                    "Invalid terminal EC public key in challenge."
                }
                val x = BigInteger(1, point.copyOfRange(1, 1 + coordinateLength))
                val y = BigInteger(1, point.copyOfRange(1 + coordinateLength, point.size))
                diagnostic("TEST Chip ECDH public key SPKI=${chipPublicKey.encoded.toHexString()}; fieldBits=${chipPublicKey.params.curve.field.fieldSize}; X=${chipPublicKey.w.affineX.toString(16)}; Y=${chipPublicKey.w.affineY.toString(16)}")
                diagnostic("TEST Terminal ECDH public point sent to chip=${point.toHexString()}")
                KeyFactory.getInstance("EC")
                    .generatePublic(ECPublicKeySpec(ECPoint(x, y), chipPublicKey.params))
            }
            is DHPublicKey -> {
                require(suite.keyAgreement == ChipKeyAgreement.DH) {
                    "DG14 has a DH key but the server selected a non-DH protocol."
                }
                require(point.isNotEmpty()) { "Invalid terminal DH public key in challenge." }
                val y = BigInteger(1, point)
                require(y >= BigInteger.TWO && y <= chipPublicKey.params.p - BigInteger.TWO) {
                    "Terminal DH public key is outside the valid range."
                }
                diagnostic("TEST Chip DH key: p=${chipPublicKey.params.p.toString(16)}; g=${chipPublicKey.params.g.toString(16)}; y=${chipPublicKey.y.toString(16)}")
                diagnostic("TEST Terminal DH public value sent to chip=${point.toHexString()}")
                KeyFactory.getInstance("DH").generatePublic(
                    DHPublicKeySpec(y, chipPublicKey.params.p, chipPublicKey.params.g)
                )
            }
            else -> throw IllegalStateException(
                "Unsupported Chip Authentication public key type: ${chipPublicKey.algorithm}"
            )
        }

        val wrapper = service.wrapper as? SecureMessagingWrapper
            ?: throw IllegalStateException("NFC secure messaging is not established.")
        val secureMessagingSender = service.secureMessagingAPDUSender
            ?: throw IllegalStateException("NFC APDU sender is not available.")
        sendChipAuthenticationPublicKey(
            EACCAAPDUSender(secureMessagingSender),
            wrapper,
            suite,
            challenge.keyId,
            terminalPublicKey
        )
        val chipSecureMessagingWrapper = service.wrapper as? SecureMessagingWrapper
            ?: throw IllegalStateException("JMRTD did not install the post-Chip Authentication Secure Messaging wrapper.")
        diagnostic("TEST JMRTD post-Chip Authentication wrapper: type=${chipSecureMessagingWrapper.javaClass.name}; SSC=${chipSecureMessagingWrapper.getSendSequenceCounter()}; checkMAC=${chipSecureMessagingWrapper.shouldCheckMAC()}")
        diagnostic("TEST JMRTD post-Chip Authentication ENC key=${chipSecureMessagingWrapper.getEncryptionKey().encoded.toHexString()}; MAC key=${chipSecureMessagingWrapper.getMACKey().encoded.toHexString()}")
    }

    private fun ByteArray.toHexString(): String = joinToString("") { "%02X".format(it) }
}
