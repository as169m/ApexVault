# Apex Vault – Security & System Architecture (Phase 0 & Phase 1)

> **Security Review Notice:** This application has NOT yet undergone an independent third-party cryptographic and security audit. Do not treat experimental builds as production-secure before formal independent review and physical-device restore verification.

## 1. System Architecture & Module Boundaries
Apex Vault is built as an **offline-first**, **zero-telemetry**, native Android application using Clean Architecture + MVVM with strict security boundaries:

```
UI Layer (Jetpack Compose + Material 3 AMOLED)
  ├── Onboarding / Master Password Setup
  ├── Unlock (Master Password + BiometricPrompt CryptoObject)
  ├── Vault Dashboard, Entry CRUD, Search, Folders, Trash
  ├── Authenticator (RFC 6238 TOTP / RFC 4226 HOTP)
  ├── Password, Passphrase & Developer Token Generator
  ├── Developer Vault & Local Password Health Analyzer
  └── Security Center, Audit History, Portable Backup & Settings
         ↓
Session & Policy Layer (core.security)
  ├── VaultSessionManager (8-state machine, auto-lock, background lock)
  ├── SecureClipboardManager (EXTRA_IS_SENSITIVE + ownership-checked clear)
  ├── ScreenPrivacyManager (FLAG_SECURE control)
  └── DeviceSecurityDiagnostics (Keystore/StrongBox/Biometric/Autofill/Root advisory)
         ↓
Cryptographic & Protocol Engines (core.crypto)
  ├── VaultCryptoEngine (Argon2id + HKDF-SHA256 + AES-256-GCM + AAD)
  ├── KeystoreManager (AndroidKeyStore hardware-backed biometric wrapping)
  ├── TotpHotpEngine (RFC 4226 HOTP + RFC 6238 TOTP + Base32 + otpauth://)
  ├── PasswordGeneratorEngine (Unbiased SecureRandom rejection sampling)
  ├── PasswordStrengthAnalyzer (Local offline entropy & pattern evaluator)
  └── VaultBackupEngine (.apexvault v1 versioned portable encrypted container)
         ↓
Encrypted Persistence & System Providers
  ├── Room SQLite (AES-256-GCM record-level encrypted payloads; zero plaintext secrets)
  ├── Jetpack DataStore (Non-sensitive UI & timeout preferences only)
  └── ApexAutofillService (Android Autofill Framework + origin/package verification)
```

## 2. Cryptographic Key Hierarchy
The master password is NEVER stored in plaintext and NEVER used directly as a database or record encryption key.

```
Master Password (UTF-8, spaces & Unicode supported)
       │
       ▼  Argon2id (Bouncy Castle RFC 9106, 256-bit random salt)
Key Encryption Key (KEK, 256-bit)
       │
       ▼  AES-256-GCM Authenticated Unwrap (AAD = "apex-vault-vek-wrap|v1|<vaultId>|<keyVersion>")
Random Vault Encryption Key (VEK, 256-bit CSPRNG)
       │
       ├──► HKDF-SHA256(info="apex.vault.v1.records")  ──► Record Encryption Key (AES-256-GCM)
       ├──► HKDF-SHA256(info="apex.vault.v1.totp")     ──► Authenticator Seed Key (AES-256-GCM)
       ├──► HKDF-SHA256(info="apex.vault.v1.audit")    ──► Audit Log Encryption Key (AES-256-GCM)
       └──► HKDF-SHA256(info="apex.vault.v1.history")  ──► Password History Key (AES-256-GCM)
```

### Optional Biometric Wrapping (Device-Bound)
- Android Keystore generates an `AES/GCM/NoPadding` 256-bit key (`PURPOSE_ENCRYPT | PURPOSE_DECRYPT`, `setUserAuthenticationRequired(true)`, `setInvalidatedByBiometricEnrollment(true)`).
- StrongBox (`setIsStrongBoxBacked(true)`) is attempted when available and cleanly falls back to hardware TEE / Keystore with transparent status shown in Security Center.
- The VEK is wrapped using `BiometricPrompt.CryptoObject(cipher)` only after master password verification. It is never stored unwrapped.

## 3. Key Derivation Configuration (Argon2id)
| Profile | Memory (KiB) | Iterations | Parallelism | Target Use |
|---|---|---|---|---|
| Standard | 32,768 (32 MiB) | 3 | 1 | Balanced mobile performance |
| Strong (Default) | 65,536 (64 MiB) | 3 | 2 | Recommended everyday security |
| Maximum Protection | 131,072 (128 MiB) | 4 | 2 | High-security devices |

- **Enforced Minimums:** `memory >= 16,384 KiB`, `iterations >= 2`, `parallelism >= 1`.
- **Backup Import DoS Bounds:** Rejects containers requesting `memory > 262,144 KiB`, `iterations > 16`, or `parallelism > 8`.

## 4. Authenticated Record Encryption Format
Every encrypted payload uses:
- **Cipher:** `AES/GCM/NoPadding` (256-bit key, 96-bit random `SecureRandom` IV per write, 128-bit authentication tag).
- **AAD Binding:** `v1|<vaultId>|<recordId>|<recordType>|<keyVersion>` prevents ciphertext substitution across vaults, records, or types.

## 5. Portable `.apexvault` Backup Container Specification (v1)
JSON-framed binary-safe envelope:
- **Public Header (Authenticated via AAD):** `magic = "APEXVAULT"`, `formatVersion = 1`, `kdfAlgorithm = "ARGON2ID"`, `kdfMemoryKiB`, `kdfIterations`, `kdfParallelism`, `saltBase64`, `cipher = "AES-256-GCM"`.
- **Encrypted Payload:** Random 96-bit nonce + AES-256-GCM ciphertext over UTF-8 manifest JSON (vault metadata, entries, folders, TOTP/HOTP accounts, checksums).
- **Verification:** Dry-run decryption + manifest integrity validation before any restore commit. Active vault is never overwritten prior to verified decryption.

## 6. Master Password Change & Key Rotation
- **Master Password Change:** Verifies current password → unwraps VEK → generates new 256-bit random salt → derives new KEK via Argon2id → rewraps VEK transactionally. Existing records remain intact without unnecessary re-encryption.
- **Full Key Rotation:** Generates a fresh VEK with incremented `keyVersion`, re-encrypts records/TOTP seeds under new derived subkeys, verifies decryption, then commits atomically.

## 7. Android Permission Matrix & Privacy Inventory
| Permission | Purpose | Scope |
|---|---|---|
| `USE_BIOMETRIC` | Hardware-backed biometric unlock via `BiometricPrompt` | Optional, user-configured |
| `BIND_AUTOFILL_SERVICE` | System-bound `ApexAutofillService` | System Autofill framework only |
| `INTERNET` | **OMITTED** | Offline-first build guarantees zero network transmission |

- `android:allowBackup="false"` with explicit exclusions in `backup_rules.xml` and `data_extraction_rules.xml`.
- Zero analytics, zero crash telemetry uploads, zero ads, zero remote favicon fetches.

## 8. Implementation Roadmap & Status
- **Phase 0 (Architecture & Threat Model):** Complete (`docs/ARCHITECTURE.md`, `docs/THREAT_MODEL.md`).
- **Phase 1 (Core Encrypted Vault):** Complete (Argon2id, HKDF, AES-256-GCM, Keystore Biometrics, Session State Machine, Room Encrypted Storage, Login/Dev/Note/Card/Identity CRUD, Folders, Memory-Only Search, Auto-lock, Trash, Password History).
- **Phase 2 (Portable Encrypted Backups):** Complete (`.apexvault` v1 export/verify/restore via SAF, Master Password Change).
- **Phase 3 (Offline Authenticator):** Complete (RFC 6238 TOTP & RFC 4226 HOTP, SHA-1/256/512, 6/8 digits, `otpauth://` URI import & validation, single shared ticker, hide-until-tap).
- **Phase 4 (Generators & Password Health):** Complete (Unbiased Password, Passphrase, API/Hex/Base64URL/UUID/PIN generators; offline strength evaluator; local Password Health analyzer for weak/reused/HTTP/missing credentials; Secure Clipboard).
- **Phase 5 (Autofill Foundation):** Complete (`ApexAutofillService`, AssistStructure parsing, origin/package verification, authentication-gated datasets).
- **Remaining Hardening Phases (6–10):** Streaming chunked large-file document encryption & PdfRenderer viewer, CameraX/ML Kit live QR scanning, full SQLCipher DB-level wrapping, Credential Manager provider & FIDO2 passkeys, Apex Core SDK IPC capability contracts, independent third-party security audit, and physical-device cross-restore verification.
