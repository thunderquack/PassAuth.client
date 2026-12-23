package org.passauth.app

import android.nfc.tech.IsoDep
import net.sf.scuba.smartcards.CardService
import org.jmrtd.BACKey
import org.jmrtd.PassportService
import org.jmrtd.lds.CardAccessFile
import org.jmrtd.lds.PACEInfo
import org.jmrtd.lds.icao.DG1File
import org.jmrtd.lds.icao.DG2File
import org.jmrtd.lds.SODFile
import java.io.ByteArrayOutputStream

internal data class PassportDocument(
    val fields: List<Pair<String, String>>,
    val photo: ByteArray?,
    val photoMime: String?,
    val accessProtocol: String,
    val faceCount: Int
)

internal object PassportNfcReader {
    fun read(
        iso: IsoDep,
        number: String,
        birth: String,
        expiry: String,
        progress: (String) -> Unit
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

            progress("Reading DG1.")
            val dg1 = DG1File(service.getInputStream(PassportService.EF_DG1))
            progress("Reading DG2.")
            val dg2 = DG2File(service.getInputStream(PassportService.EF_DG2))
            progress("Reading EF.SOD.")
            val sod = SODFile(service.getInputStream(PassportService.EF_SOD))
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
            return PassportDocument(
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
                faceCount = faceCount
            )
        } finally {
            service.close()
        }
    }
}
