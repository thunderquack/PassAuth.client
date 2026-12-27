<p align="center">
  <img src="assets/passauth-icon.svg" alt="PassAuth logo" width="104">
</p>

<h1 align="center">PassAuth</h1>

<p align="center"><strong>Remote biometric passport verification</strong></p>
<p align="center">Based on ICAO Doc 9303</p>

PassAuth is a client-server platform for remote verification of electronic passports, combining document recognition, NFC chip communication, cryptographic document authentication and operator-assisted identity verification.

This repository contains the native Android client of PassAuth.

## Live demonstration

End-to-end passport verification showing the interaction between the Android application and the operator dashboard in real time.

https://github.com/user-attachments/assets/17e0b7a4-f74d-44d9-b3f3-e9c149880807

## Verification workflow

1. **Verification session.** The operator creates a session, and the user opens it on an Android device using a QR code.
2. **MRZ recognition.** The application captures the machine-readable zone (MRZ) of the passport. The server recognizes and validates it.
3. **NFC chip reading.** The application establishes access to the electronic passport using Password Authenticated Connection Establishment (PACE) or Basic Access Control (BAC) and retrieves the signed passport data.
4. **Passive Authentication.** The server verifies the digital signature, document signer trust and data-group integrity.
5. **Chip Authentication.** Where supported by the document, the server verifies the responding chip using a cryptographic exchange relayed by the Android client.
6. **Visual identity verification.** The operator compares the passport chip portrait with the person being verified and records the result.
7. **Verification report.** The operator dashboard presents the verification outcome, individual check results, warnings and detailed cryptographic evidence.

## System architecture

```mermaid
flowchart TB
    P["Electronic passport"] <-->|NFC| A["Android client"]
    A <-->|HTTPS| S
    O["Web-based operator dashboard"] <-->|HTTPS| S
    K["ICAO PKD / CSCA certificates"] --> T

    subgraph S["PassAuth Server"]
        direction TB
        V["Verification session management"]
        M["MRZ recognition engine"]
        C["Cryptographic verification engine"]
        T["PKI trust management"]
        D[("Data storage")]
        V --> M
        V --> C
        C --> T
        V --- D
        T --- D
    end
```

The Android client handles camera capture, NFC communication and the user-facing verification flow. The server manages verification sessions, performs document recognition and cryptographic checks, and provides a web-based operator dashboard with real-time progress and detailed verification results.

The server supports containerized deployment.

## Security architecture

The mobile client is not the authority that decides whether a passport is authentic. The verification decision is based on server-side checks of the cryptographic evidence received from the document.

- **Session-bound verification.** Document evidence and cryptographic exchanges are associated with an individual verification session.
- **Independent document authentication.** The server validates the signed passport data against its PKI trust infrastructure.
- **Server-controlled Chip Authentication.** The server generates fresh key-agreement material and independently checks the protected chip response. The Android application relays APDUs between the server and the passport.
- **Separation of concerns.** MRZ recognition, NFC access, document authentication and visual identity verification are distinct checks. Successful OCR or NFC access alone does not establish document authenticity.
- **Operator review.** Cryptographic verification of an electronic passport is distinct from verifying that the person presenting it is its rightful holder.

## Cryptographic verification

### Passive Authentication

Passive Authentication checks whether the passport data was signed by a trusted issuing authority and whether the received data groups match the signed information.

The server:

1. Verifies the CMS signature of the Document Security Object (EF.SOD) using the embedded Document Signer Certificate.
2. Validates the Document Signer Certificate signature against an imported, trusted Country Signing Certification Authority (CSCA) certificate.
3. Extracts the signed data-group hashes from EF.SOD.
4. Recomputes the hashes of the received data groups and compares them with the signed values, including the identity data (DG1), facial image (DG2) and Chip Authentication public-key information (DG14), when present.

```mermaid
flowchart TD
    CSCA["Trusted CSCA certificate"] -->|Validates certificate signature| DSC["Document Signer Certificate"]
    DSC -->|Verifies CMS signature| SOD["EF.SOD"]
    SOD -->|Signed reference hashes| Compare{"Hash comparison"}
    DG["Received data groups"] --> H["Independent hash calculation"]
    H --> Compare
    Compare -->|Match| OK["Data integrity verified"]
    Compare -->|Mismatch| FAIL["Verification failed"]
```

A successful Passive Authentication check establishes the authenticity and integrity of the verified signed data under the configured trust anchors. It does not by itself establish that the responding chip possesses the original private key. Chip Authentication addresses that separate question.

### Chip Authentication

The chip has a permanent key pair. Its private key never leaves the chip; its
public key is read from DG14. The server creates a temporary key pair for the
verification session. Android relays the key-agreement APDUs between the server
and the chip; the server and chip perform the cryptographic calculations.

For ECDH, the server computes the shared secret from its ephemeral private key
and the chip public key. The chip independently computes it from its private
key and the server public key:

$$
Z = x(d_T Q_C) = x(d_C Q_T)
$$

Here, $d_T$ and $Q_T$ are the server's temporary private and public keys, while
$d_C$ and $Q_C$ are the chip's permanent private and public keys. Neither side
transmits its private key. For DH suites, both sides derive the same shared
secret using the corresponding finite-field operation.

The selected DG14 protocol OID determines the KDF digest, key length, cipher,
and MAC. The two Secure Messaging keys are derived independently using
counters 1 and 2:

$$
K_{ENC} = \mathrm{Trunc}_{n}(H(Z \parallel \texttt{00000001}))
$$

$$
K_{MAC} = \mathrm{Trunc}_{n}(H(Z \parallel \texttt{00000002}))
$$

For 2-key 3DES and AES-128, $H$ is SHA-1 and $n=16$ bytes. For AES-192 and
AES-256, $H$ is SHA-256 and $n$ is 24 and 32 bytes respectively. The 3DES keys
receive the required odd-parity adjustment. 3DES suites use Retail MAC; AES
suites use AES-CMAC.

After key agreement, the server sends a protected GET CHALLENGE command (INS
`84`) through Android. The chip creates an eight-byte random challenge and
returns a protected response. The response includes DO99 (status) and DO8E
(response MAC), and may include DO87 (encrypted data). The server checks the
status and independently recomputes the response MAC with its session key. A
matching MAC proves that the responding chip participated in this exchange
with the negotiated keys. Passive Authentication validates the signed DG14
data and binds its public key to the passport's signed data.

```mermaid
sequenceDiagram
    autonumber
    participant S as PassAuth server
    participant A as Android NFC relay
    participant C as Passport chip

    C->>A: DG14 with chip public key and supported protocol OIDs
    A->>S: Upload DG14 and EF.SOD
    S->>S: Validate EF.SOD and select the strongest supported suite
    S->>A: Protocol OID, keyId, temporary public key Q_T
    A->>C: Chip Authentication key-agreement APDUs and Q_T
    rect rgba(100, 149, 237, 0.2)
    note right of S: Shared Key generation
    C->>C: Derive Z = x(d_C Q_T)
    S->>S: Derive Z = x(d_T Q_C)
    S->>S: Derive K_ENC and K_MAC from Z
    C->>C: Derive K_ENC and K_MAC from Z
    end
    S->>A: Protected GET CHALLENGE command with command MAC
    A->>C: Forward protected command
    C->>C: Generate random challenge, protect response, calculate MAC
    C->>A: Protected response with DO99, DO8E, optional DO87
    A->>S: Forward protected response
    S->>S: Check status and compare expected and received response MAC
```

### Active Authentication

Active Authentication is deliberately not implemented. Although the Android client can read DG15, PassAuth does not use its public key for Active Authentication.

ICAO Doc 9303, Part 11, Section 6.1.2.1 specifies an eight-byte (64-bit) challenge for Active Authentication. PassAuth considers this challenge length insufficient for its remote verification assurance policy. If a particular passport offers only Active Authentication, PassAuth does not present its chip authenticity check as successful. Instead, it informs the operator that this passport provides a chip authentication mechanism that does not meet the verification assurance policy, allowing the operator to make an explicit decision to continue with a warning or reject the document.

DG15 may be read and its integrity checked through Passive Authentication, but this does not constitute a successful Active Authentication check.

## Standards and protocols

| Standard or protocol | Application in PassAuth |
| --- | --- |
| ICAO Doc 9303 | Machine-readable travel documents and electronic passport security mechanisms |
| ISO/IEC 14443 | Contactless communication with the passport chip |
| ISO/IEC 7816 | Smart card commands and APDU communication |
| PACE / BAC | Establishing access to electronic passport data |
| X.509 / CMS | Certificate trust and signed document data |
| DH / ECDH | Chip Authentication key agreement |
| 3DES / AES | Secure Messaging cryptographic suites |

## Android client

The native Android application implements the user-facing document verification workflow and communicates with an electronic passport through NFC.

### Capabilities

- QR-based session initiation.
- Camera-guided capture of the machine-readable zone.
- NFC reading of EF.SOD and passport data groups DG1 and DG2, as well as DG14 and DG15 when available.
- PACE and BAC chip access.
- Chip Authentication APDU relay.
- JPEG 2000 passport portrait decoding.
- English, German, Russian and Kazakh interface localization.

The client is written in Kotlin and uses Android CameraX, JMRTD and the Android NFC stack.

### Requirements

- Android 7.0 (API 24) or later.
- NFC-compatible Android device with a camera.
- Access to a running PassAuth server.

### Build the Android APK

The simplest build method uses Docker with Buildx and does not require a locally installed Android SDK or JDK.

Copy `.env.example` to `.env` and configure `PASSAUTH_BACKEND_URL` for your PassAuth server.

**Windows (PowerShell):**

```powershell
Copy-Item .env.example .env
# Configure PASSAUTH_BACKEND_URL in .env before building.
pwsh ./build-apk-docker.ps1
```

**Linux:**

```bash
cp .env.example .env
# Configure PASSAUTH_BACKEND_URL in .env before building.
bash ./build-apk-docker.sh
```

The resulting debug APK is written to:

```text
dist/android-apk/out/passauth-debug.apk
```

For development in Android Studio, open the [android](android/) directory. The project uses JDK 17 and Android SDK 37.

## License

PassAuth.client is licensed under the [PolyForm Noncommercial License 1.0.0](LICENSE).

Commercial use requires a separate license. See [COMMERCIAL-LICENSE.md](COMMERCIAL-LICENSE.md).
