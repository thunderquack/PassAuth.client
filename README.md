# PassAuth

PassAuth consists of a native Android passport scanner and a verification server.

- `android/`: passport photo capture, NFC access, PACE/BAC and passport data acquisition. MRZ OCR runs in the server's private OCR container.
- `server/`: verification sessions and HTTPS API.

The Android app reads passport data, relays server-selected Chip Authentication key-agreement and protected probe APDUs over NFC, and returns the chip's response for server-side MAC verification. The server also performs Passive Authentication against the imported ICAO CSCA certificates.

## Chip Authentication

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
K_{ENC} = \operatorname{Trunc}_{n}(H(Z \parallel \texttt{00000001}))
$$

$$
K_{MAC} = \operatorname{Trunc}_{n}(H(Z \parallel \texttt{00000002}))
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
    C->>C: Derive Z = x(d_C Q_T)
    S->>S: Derive Z = x(d_T Q_C)
    S->>S: Derive K_ENC and K_MAC from Z
    C->>C: Derive K_ENC and K_MAC from Z
    S->>A: Protected GET CHALLENGE command with command MAC
    A->>C: Forward protected command
    C->>C: Generate random challenge; protect response and calculate MAC
    C->>A: Protected response with DO99, DO8E, optional DO87
    A->>S: Forward protected response
    S->>S: Check status and compare expected and received response MAC
```

## Android APK

Build with `pwsh ./build-apk-docker.ps1` on Windows or `./build-apk-docker.sh` on Linux. See `docs/ANDROID-BUILD.md`.

## License

PolyForm Noncommercial License 1.0.0. Commercial use requires a separate license. See LICENSE and COMMERCIAL-LICENSE.md.
