package org.passauth.app

import android.nfc.tech.IsoDep
import net.sf.scuba.smartcards.CardService
import org.jmrtd.BACKey
import org.jmrtd.PassportService
import org.jmrtd.lds.CardAccessFile
import org.jmrtd.lds.PACEInfo
import org.jmrtd.lds.icao.DG1File
import org.jmrtd.lds.icao.DG2File
import org.jmrtd.lds.icao.DG14File
import org.jmrtd.lds.icao.DG15File
import org.jmrtd.lds.SODFile
import java.io.ByteArrayOutputStream

internal data class PassportDocument(
    val fields: List<Pair<String, String>>,
    val photo: ByteArray?,
    val photoMime: String?,
    val accessProtocol: String,
    val faceCount: Int,
    val rawFiles: Map<String, ByteArray>,
    val chipAuthenticationAvailable: Boolean,
    val activeAuthenticationAvailable: Boolean
)

internal object PassportNfcReader {
    fun read(
        iso: IsoDep,
        number: String,
        birth: String,
        expiry: String,
        progress: (String) -> Unit,
        afterRead: (PassportService, PassportDocument) -> Unit = { _, _ -> }
    ): PassportDocument {
        iso.timeout = 15000
        val cardService = CardService.getInstance(iso)
        val service = PassportService(
            cardService,
            PassportService.NORMAL_MAX_TRANCEIVE_LENGTH,
            PassportService.DEFAULT_MAX_BLOCKSIZE,
            false,
            false
        )
        try {
            service.open()
            val key = BACKey(number, birth, expiry)
            val paceInfos = try {
                progress("Reading EF.CardAccess for PACE discovery.")
                CardAccessFile(service.getInputStream(PassportService.EF_CARD_ACCESS))
                    .securityInfos.filterIsInstance<PACEInfo>()
            } catch (e: net.sf.scuba.smartcards.CardServiceException) {
                // Some BAC-only passports deny unauthenticated EF.CardAccess reads.
                progress("EF.CardAccess unavailable: ${e.javaClass.simpleName}; trying BAC.")
                emptyList()
            }
            var paceSucceeded = false
            if (paceInfos.isNotEmpty()) {
                val info = paceInfos.first()
                progress("PACE advertised; authenticating.")
                // A failed advertised PACE exchange is not silently downgraded to BAC.
                service.doPACE(key, info.objectIdentifier, PACEInfo.toParameterSpec(info.parameterId), null)
                paceSucceeded = true
                progress("PACE succeeded.")
            }
            service.sendSelectApplet(paceSucceeded)
            if (!paceSucceeded) {
                progress("Authenticating with BAC.")
                service.doBAC(key)
                progress("BAC succeeded.")
            }

            // Keep original encoded data groups for backend verification.
            progress("Reading DG1.")
            val dg1Bytes = service.getInputStream(PassportService.EF_DG1).use { it.readBytes() }
            val dg1 = DG1File(dg1Bytes.inputStream())
            progress("Reading DG2.")
            val dg2Bytes = service.getInputStream(PassportService.EF_DG2).use { it.readBytes() }
            val dg2 = DG2File(dg2Bytes.inputStream())
            progress("Reading EF.SOD.")
            val sodBytes = service.getInputStream(PassportService.EF_SOD).use { it.readBytes() }
            SODFile(sodBytes.inputStream())
            fun readOptional(name: String, fid: Short): ByteArray? {
                progress("Reading $name (optional).")
                return try {
                    service.getInputStream(fid).use { it.readBytes() }
                } catch (e: net.sf.scuba.smartcards.CardServiceException) {
                    progress("$name unavailable.")
                    null
                }
            }
            val dg14Bytes = readOptional("DG14", PassportService.EF_DG14)
            val dg15Bytes = readOptional("DG15", PassportService.EF_DG15)
            val caAvailable = dg14Bytes?.let {
                DG14File(it.inputStream()).securityInfos.any { security ->
                    security is org.jmrtd.lds.ChipAuthenticationInfo
                }
            } ?: false
            val aaAvailable = dg15Bytes?.let {
                DG15File(it.inputStream())
                true
            } ?: false
            progress("Chip capabilities: Chip Authentication=$caAvailable, Active Authentication=$aaAvailable.")
            val faceCount = dg2.faceInfos.sumOf { it.faceImageInfos.size }
            val image = dg2.faceInfos.firstOrNull()?.faceImageInfos?.firstOrNull()
            val photo = image?.let { face ->
                val output = ByteArrayOutputStream()
                face.imageInputStream.use { input -> input.copyTo(output) }
                output.toByteArray()
            }
            val info = dg1.mrzInfo
            progress("DG1, DG2 and EF.SOD read.")
            progress("Cryptographic verification not yet implemented.")
            val document = PassportDocument(
                fields = listOf(
                    "Surname" to info.primaryIdentifier.replace("<", " ").trim(),
                    "Given names" to info.secondaryIdentifier.replace("<", " ").trim(),
                    "Document number" to info.documentNumber,
                    "Nationality" to info.nationality,
                    "Date of birth" to info.dateOfBirth,
                    "Sex" to info.gender.toString(),
                    "Date of expiry" to info.dateOfExpiry,
                    "Issuing state" to info.issuingState,
                    "Document type" to info.documentCode
                ),
                photo = photo,
                photoMime = image?.mimeType,
                accessProtocol = if (paceSucceeded) "PACE" else "BAC",
                faceCount = faceCount,
                rawFiles = buildMap {
                    put("EF.SOD", sodBytes)
                    put("DG1", dg1Bytes)
                    put("DG2", dg2Bytes)
                    if (dg14Bytes != null) put("DG14", dg14Bytes)
                    if (dg15Bytes != null) put("DG15", dg15Bytes)
                },
                chipAuthenticationAvailable = caAvailable,
                activeAuthenticationAvailable = aaAvailable
            )
            // Продолжаем работу с NFC в том же PassportService.
            afterRead(service, document)
            return document
        } finally {
            service.close()
        }
    }
}
