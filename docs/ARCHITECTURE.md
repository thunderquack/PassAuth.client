# Architecture

1. Android photographs the MRZ and sends the JPEG to the server. The server's private Tesseract OCR container recognizes and validates the TD3 MRZ, then returns the BAC/PACE fields to Android.
2. Android opens the passport NFC chip using PACE or BAC.
3. Android reads original EF.SOD, DG1, DG2 and optional DG14/DG15 bytes and uploads them to the ASP.NET Core 11 backend over HTTPS.
4. For supported ECDH Chip Authentication suites in DG14, the backend creates an ephemeral terminal key pair bound to the short-lived verification session.
5. Android retrieves the terminal public key and sends it to the chip through the existing JMRTD secure-messaging session before closing NFC.
6. The backend sends a one-time Secure Messaging probe through Android and verifies the response MAC using the server-held Chip Authentication session keys. Only the server records Chip Authentication as successful.
7. Passive Authentication, including EF.SOD signature, signed data group hash and CSCA trust-chain validation, is planned for a later phase.

Server session and transport APIs, the server-generated Chip Authentication challenge, and server-side verification of the probe response are implemented. Passive Authentication remains unimplemented.
No Telegram bot or Mini App is part of the system; Telegram is used only for admin sign-in.

Do not log, place in URLs or otherwise expose passport numbers, MRZ, DG data, biometrics, credentials or session secrets.
Chip authenticity does not by itself establish the identity of the human presenting the passport.
