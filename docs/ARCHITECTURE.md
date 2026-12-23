# Architecture

1. Android scans MRZ and opens the passport NFC chip using PACE or BAC.
2. Android reads original EF.SOD, DG1, DG2 and optional DG14/DG15 bytes.
3. A future ASP.NET Core 11 backend receives passport evidence over HTTPS, verifies SOD signature and signed data group hashes against trusted CSCA anchors.
4. Where supported, backend-controlled Chip Authentication establishes a cryptographic proof of a genuine chip. Android must not be trusted to assert CA success.
5. Backend alone determines the final verification result, with session binding and replay protection.

Backend API, cryptographic verification and secure Android transport are not implemented yet.
No Telegram components are part of the system.

Do not log, place in URLs or otherwise expose passport numbers, MRZ, DG data, biometrics, credentials or session secrets.
Chip authenticity does not by itself establish the identity of the human presenting the passport.