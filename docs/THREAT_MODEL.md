# Apex Vault – STRIDE Security Threat Model

## Trust Boundaries
1. **TB-1 (User ↔ Application UI):** Master passphrase input, revealed secrets, screenshots (`FLAG_SECURE`), keyboard learning suppression.
2. **TB-2 (Unlocked Memory ↔ Encrypted Room Storage):** Plaintext decrypted entries live strictly in volatile memory while `VaultSessionState.Unlocked` and are cleared upon lock.
3. **TB-3 (Application ↔ Android Keystore / BiometricPrompt):** Biometric key material never leaves Android Keystore; `CryptoObject` enforces authentication binding.
4. **TB-4 (Application ↔ External Storage / SAF):** Portable `.apexvault` backups leave app-private storage only in Argon2id + AES-256-GCM encrypted form.
5. **TB-5 (ApexAutofillService ↔ Third-Party Apps / Browsers):** Untrusted calling packages and browser domains require package/origin verification before credential suggestions.

## STRIDE Threat Matrix

| Threat | Category | Protected Asset | Mitigation Implemented | Residual Risk / Next Step | Verification Test |
|---|---|---|---|---|---|
| Offline brute-force of vault config or backup | Tampering / Info Disclosure | Master Password, VEK | Argon2id (64 MiB default, random 256-bit salt, enforced minimums) | Weak user-chosen master passwords remain vulnerable to offline guessing | `VaultCryptoEngineTest.argon2idProducesDeterministicVector` |
| Ciphertext tampering or bit-flipping | Tampering | Encrypted Entries, TOTP Seeds | AES-256-GCM 128-bit authentication tag rejects any modification | None for ciphertext integrity under standard AES-GCM assumptions | `VaultCryptoEngineTest.modifiedCiphertextAndTagAreRejected` |
| Ciphertext substitution across records | Tampering / Elevation | Entry isolation | AAD binds `formatVersion | vaultId | recordId | recordType | keyVersion` | None for record-to-record swaps | `VaultCryptoEngineTest.recordSubstitutionWithDifferentAadFails` |
| Nonce reuse under AES-GCM | Info Disclosure | VEK Confidentiality | Fresh 96-bit `SecureRandom` nonce per encryption; HKDF domain separation | Managed runtime RNG relies on OS CSPRNG health | `VaultCryptoEngineTest.encryptingSamePlaintextProducesUniqueNonces` |
| Malicious backup DoS (excessive Argon2id RAM) | Denial of Service | App stability / RAM | Strict upper bounds on imported KDF parameters (`<= 256 MiB`, `<= 16` iterations) | Large malformed JSON payloads bounded by size checks | `VaultBackupEngineTest.oversizedKdfParametersAreRejected` |
| Screenshot / Recents preview leakage | Info Disclosure | Passwords, OTPs, API keys | `WindowManager.LayoutParams.FLAG_SECURE` active by default | External camera or rooted OS screenshot hooks cannot be blocked | Manual & diagnostics verification |
| Clipboard snooping | Info Disclosure | Copied secrets | Android 13+ `ClipDescription.EXTRA_IS_SENSITIVE` + timed ownership-checked clear | Background execution limits may delay clearing on some OEM ROMs | `SecureClipboardManager` unit coverage |
| Autofill phishing / lookalike domains | Spoofing | Login credentials | Strict host normalization, punycode awareness, explicit HTTPS preference, auth-gated locked state | Embedded WebViews with forged metadata require user confirmation | `ApexAutofillService` host matcher verification |
| Cloud auto-backup exfiltration | Info Disclosure | Encrypted DB / Key metadata | `android:allowBackup="false"`, explicit `backup_rules.xml` & `data_extraction_rules.xml` exclusions | Rooted physical access still reads app-private disk | Manifest & XML inspection |
| Compromised / rooted device | Elevation of Privilege | Runtime memory | Advisory indicators in Security Center; honest disclaimer (never claims immunity) | Full OS compromise defeats user-space protections; managed JVM cannot guarantee memory zeroization | `DeviceSecurityDiagnostics` |

## Explicit Security Disclaimers
- **Managed Runtime Memory:** Apex Vault clears `ByteArray`/`CharArray` key buffers after use and drops plaintext references on lock, but does not claim guaranteed physical RAM zeroization under Android ART garbage collection.
- **Recovery Reality:** There is no developer backdoor or cloud password reset. If the master password is forgotten and no verified backup exists, encrypted data is permanently unrecoverable.
- **Compromised Devices:** Root/debuggable indicators are advisory only and do not constitute a security boundary against kernel-level malware.
