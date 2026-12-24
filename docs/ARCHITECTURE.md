# Architecture

1. Android scans MRZ and opens the passport NFC chip using PACE or BAC.
2. Android reads original EF.SOD, DG1, DG2 and optional DG14/DG15 bytes and uploads them to the ASP.NET Core 11 backend over HTTPS.
3. For supported ECDH Chip Authentication suites in DG14, the backend creates an ephemeral terminal key pair bound to the short-lived verification session.
4. Android retrieves the terminal public key and sends it to the chip through the existing JMRTD secure-messaging session before closing NFC.
5. The backend does not yet verify the chip's response under the resulting Secure Messaging channel. Challenge transmission is not a completed Chip Authentication proof, and client-reported statuses are not authenticity evidence.
6. Passive Authentication, including EF.SOD signature, signed data group hash and CSCA trust-chain validation, is planned for a later phase.

Server session and transport APIs and the server-generated CA challenge are implemented. Passive Authentication and server-side verification of the CA response remain unimplemented.
No Telegram bot or Mini App is part of the system; Telegram is used only for admin sign-in.

Do not log, place in URLs or otherwise expose passport numbers, MRZ, DG data, biometrics, credentials or session secrets.
Chip authenticity does not by itself establish the identity of the human presenting the passport.
