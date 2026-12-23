# Architecture

1. Mini App creates a pending five-minute session on Telegram Serverless, bound to a verified Telegram user.
2. Mini App directly launches the Android companion through passauth://scan?session=<opaque-id>.
3. Android will later capture MRZ, read the chip over NFC, verify EF.SOD and trusted CSCA path, and perform AA or CA when available.
4. Android -> Mini App secure result return: NOT IMPLEMENTED. An Android deep link cannot invoke JavaScript inside an existing Telegram WebView.
5. Future relying-party callback: NOT IMPLEMENTED.

The session ID is a correlation value, not an authorization credential. Never put passport data or signed assertions into a URI. Client-supplied status is untrusted. There is no successful verification state in the scaffold.

A production app should use verified HTTPS Android App Links instead of a custom URI scheme. MRZ and NFC access are not evidence of authenticity, and chip authenticity is not the same as holder identification.
