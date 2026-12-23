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
import org.json.JSONObject

internal object PassportNfcReader {
    fun read(
        iso: IsoDep,
        number: String,
        birth: String,
        expiry: String,
        progress: (String) -> Unit
    ): String {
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
            progress("DG1, DG2 and EF.SOD read. Passive authentication not yet implemented.")
            return JSONObject()
                .put("nfcRead", true)
                .put("accessProtocol", if (paceSucceeded) "PACE" else "BAC")
                .put("dg1Read", dg1.mrzInfo != null)
                .put("faceImageCount", faceCount)
                .put("sodRead", sod.docSigningCertificate != null)
                .put("passiveAuthentication", "NOT_IMPLEMENTED")
                .put("chipAuthentication", "NOT_IMPLEMENTED")
                .put("verified", false)
                .toString(2)
        } finally {
            service.close()
        }
    }
}
