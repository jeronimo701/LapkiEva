# QA 1.1.17
- Full release Gradle 196/196 actions, lintVitalRelease, verifyKeyboardRelease. Incremental exact stripped native packaging repeated, 7 actions/189 up to date.
- Signed APK 134615157 B, SHA256 06c5ecfbc485361f97e2cab23f529ddbb345120d91885165883cd1624c801d5d. Existing certificate SHA256 3a37ea3125032361ce32634241611cc217f7b167369487be575abf166db62d24. ARM64, code35/name1.1.17, min31,target35. CRC, zipalign, resource table verify.
- All 15 native libs and 156 existing assets byte-identical to exact signed 1.1.16; only generated baseline profile differs as expected, Phosphor MIT/source notices added. No RNNT/IT binary bundled.
- Source code change: IT_DICTATION enum resource only; toolbar/customization use same enum resource, tint and content description untouched. Original dictionary icon untouched. Physical visual check pending.
