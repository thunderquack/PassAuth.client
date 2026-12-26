# Android companion

Open android/ in Android Studio. Requires JDK 17 and Android SDK 37.

It handles passauth://scan?session=<UUID>, captures a passport photo for server-side MRZ OCR, reads passport data through PACE/BAC, uploads the original data groups and sends a server-generated ECDH Chip Authentication public-key challenge to the chip when supported. The server-side response verification and Passive Authentication are not implemented yet.

Custom schemes are interceptable. Plan verified HTTPS Android App Links for a production deployment.
