package org.passauth.app

import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import org.jmrtd.APDULevelEACCACapable
import org.jmrtd.CardServiceProtocolException
import org.jmrtd.lds.ChipAuthenticationInfo
import org.jmrtd.lds.ChipAuthenticationPublicKeyInfo
import org.jmrtd.lds.icao.DG14File
import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import net.sf.scuba.smartcards.APDUWrapper
import javax.crypto.spec.DHPublicKeySpec

class ChipAuthenticationSuitesTest {
    @Test
    fun suiteRegistryMatchesAllEightVersionOneChipAuthenticationOids() {
        val expectedOids = listOf(
            "0.4.0.127.0.7.2.2.3.1.1",
            "0.4.0.127.0.7.2.2.3.1.2",
            "0.4.0.127.0.7.2.2.3.1.3",
            "0.4.0.127.0.7.2.2.3.1.4",
            "0.4.0.127.0.7.2.2.3.2.1",
            "0.4.0.127.0.7.2.2.3.2.2",
            "0.4.0.127.0.7.2.2.3.2.3",
            "0.4.0.127.0.7.2.2.3.2.4"
        )

        assertEquals(expectedOids, ChipAuthenticationSuites.all.map { it.protocolOid })
        assertEquals(expectedOids.size, ChipAuthenticationSuites.all.map { it.protocolOid }.toSet().size)
        for (suite in ChipAuthenticationSuites.all) {
            assertNotNull(ChipAuthenticationSuites.find(suite.protocolOid))
            assertEquals(suite.keyAgreement.name, ChipAuthenticationInfo.toKeyAgreementAlgorithm(suite.protocolOid))
            assertEquals(if (suite.cipher == ChipCipherSuite.TRIPLE_DES_2_KEY) "DESede" else "AES",
                ChipAuthenticationInfo.toCipherAlgorithm(suite.protocolOid))
            assertEquals(suite.cipher.keyLengthBits, ChipAuthenticationInfo.toKeyLength(suite.protocolOid))
            assertEquals(suite.cipher.kdfDigest, ChipAuthenticationInfo.toDigestAlgorithm(suite.protocolOid))
        }
        assertNull(ChipAuthenticationSuites.find("1.2.3.4"))
    }

    @Test
    fun jmrtdUsesTheExpectedApduSequenceForEverySuite() {
        for (suite in ChipAuthenticationSuites.all) {
            val transport = RecordingTransport()
            val chipKeyId = 195

            sendChipAuthenticationPublicKey(
                transport,
                wrapper = null,
                suite = suite,
                keyId = chipKeyId,
                terminalPublicKey = publicKeyFor(suite)
            )

            if (suite.cipher == ChipCipherSuite.TRIPLE_DES_2_KEY) {
                assertEquals(listOf("MSE KAT"), transport.commands.map { it.name })
                assertArrayEquals(byteArrayOf(0x84.toByte(), 0x01, 0xC3.toByte()), transport.commands.single().keyIdData)
                assertNull(transport.commands.single().protocolOid)
            } else {
                assertEquals(listOf("MSE Set AT", "General Authenticate"), transport.commands.map { it.name })
                assertEquals(suite.protocolOid, transport.commands[0].protocolOid)
                assertEquals(BigInteger.valueOf(chipKeyId.toLong()), transport.commands[0].keyId)
                assertEquals(0x80, transport.commands[1].data?.first()?.toInt()?.and(0xff))
                assertEquals(true, transport.commands[1].isLast)
            }
        }
    }

    @Test
    fun syntheticDg14IsParsedAndPublicKeyIsSelectedByServerKeyId() {
        val suite = ChipAuthenticationSuites.find("0.4.0.127.0.7.2.2.3.2.4")!!
        val key195 = ChipAuthenticationPublicKeyInfo(publicKeyFor(suite), BigInteger.valueOf(195))
        val key196 = ChipAuthenticationPublicKeyInfo(publicKeyFor(suite), BigInteger.valueOf(196))
        val fixture = DG14File(
            ChipAuthenticationSuites.all.map { ChipAuthenticationInfo(it.protocolOid, 1) } + listOf(key195, key196)
        ).encoded
        val parsed = DG14File(ByteArrayInputStream(fixture))
        val parsedInfos = parsed.securityInfos

        assertEquals(ChipAuthenticationSuites.all.map { it.protocolOid }.toSet(),
            parsedInfos.filterIsInstance<ChipAuthenticationInfo>().map { it.objectIdentifier }.toSet())
        assertEquals(2, parsedInfos.filterIsInstance<ChipAuthenticationPublicKeyInfo>().size)
        assertEquals(BigInteger.valueOf(195),
            resolveChipAuthenticationPublicKeyInfo(parsedInfos, 195).keyId)
        assertEquals(BigInteger.valueOf(196),
            resolveChipAuthenticationPublicKeyInfo(parsedInfos, 196).keyId)
        assertThrows(IllegalStateException::class.java) {
            resolveChipAuthenticationPublicKeyInfo(parsedInfos, 197)
        }
        val duplicateKeyId = ChipAuthenticationPublicKeyInfo(publicKeyFor(suite), BigInteger.valueOf(195))
        assertThrows(IllegalStateException::class.java) {
            resolveChipAuthenticationPublicKeyInfo(listOf(key195, duplicateKeyId), 195)
        }
    }

    @Test
    fun optionalKeyIdIsOmittedFromTheLegacyThreeDesCommand() {
        val transport = RecordingTransport()
        val suite = ChipAuthenticationSuites.find("0.4.0.127.0.7.2.2.3.2.1")!!

        sendChipAuthenticationPublicKey(transport, null, suite, null, publicKeyFor(suite))

        assertEquals(listOf("MSE KAT"), transport.commands.map { it.name })
        assertNull(transport.commands.single().keyIdData)
    }

    @Test
    fun apduFailureDoesNotRetryOrSelectAnotherSuite() {
        val transport = RecordingTransport(failAt = "MSE KAT")
        val suite = ChipAuthenticationSuites.find("0.4.0.127.0.7.2.2.3.2.1")!!

        assertThrows(CardServiceProtocolException::class.java) {
            sendChipAuthenticationPublicKey(transport, null, suite, null, publicKeyFor(suite))
        }

        assertEquals(listOf("MSE KAT"), transport.commands.map { it.name })
    }

    private fun publicKeyFor(suite: ChipAuthenticationSuite): PublicKey = when (suite.keyAgreement) {
        ChipKeyAgreement.ECDH -> KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair().public
        ChipKeyAgreement.DH -> KeyFactory.getInstance("DH").generatePublic(
            DHPublicKeySpec(BigInteger.valueOf(8), BigInteger.valueOf(23), BigInteger.valueOf(5))
        )
    }

    private data class ApduCall(
        val name: String,
        val keyIdData: ByteArray? = null,
        val protocolOid: String? = null,
        val keyId: BigInteger? = null,
        val data: ByteArray? = null,
        val isLast: Boolean? = null
    )

    private class RecordingTransport(private val failAt: String? = null) : APDULevelEACCACapable {
        val commands = mutableListOf<ApduCall>()

        override fun sendMSEKAT(wrapper: APDUWrapper?, keyData: ByteArray, idData: ByteArray?) {
            commands += ApduCall("MSE KAT", keyIdData = idData?.copyOf())
            failIfRequested("MSE KAT")
        }

        override fun sendMSESetATIntAuth(wrapper: APDUWrapper?, oid: String, keyId: BigInteger?) {
            commands += ApduCall("MSE Set AT", protocolOid = oid, keyId = keyId)
            failIfRequested("MSE Set AT")
        }

        @Suppress("DEPRECATION")
        override fun sendGeneralAuthenticate(wrapper: APDUWrapper?, data: ByteArray, isLast: Boolean): ByteArray {
            commands += ApduCall("General Authenticate", data = data.copyOf(), isLast = isLast)
            failIfRequested("General Authenticate")
            return byteArrayOf()
        }

        private fun failIfRequested(command: String) {
            if (failAt == command) throw IllegalStateException("Synthetic APDU failure")
        }
    }
}
