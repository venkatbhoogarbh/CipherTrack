# CipherTrack 🔒

**CipherTrack** is a high-privacy, offline-first personal finance Android application built around a **zero-footprint** security philosophy. Every financial record, receipt scan, and AI interaction stays strictly on your device—encrypted at rest with hardware-backed keys and zero cloud dependency.

## 📥 Download & How to Use

### 1. Download the APK
Download the latest release of CipherTrack directly to your Android device:

> **[⬇️ Download CipherTrack APK (v1.0)](YOUR_APK_DOWNLOAD_LINK_HERE)**

*(Replace `YOUR_APK_DOWNLOAD_LINK_HERE` with your GitHub Releases, Google Drive, or direct APK URL.)*

### 2. Installation Steps
1. Open the downloaded `.apk` file on your Android device.
2. If prompted, enable **"Install from unknown sources"** for your browser or file manager.
3. Complete the installation and launch **CipherTrack**.

### 3. Quick Start Guide
1. **Initial Setup:** On first launch, create your master **PIN** using the randomized keypad and securely save your **40-character Recovery Key** (`ciphertrack_backup_key.txt`).
2. **Track Finances:** Add income and expenses manually, via voice input, or by scanning English receipts with the in-memory OCR scanner.
3. **Use the Smart Console / FinBot:**
   * **All Android Versions:** Use instant, 0 MB commands like `\add`, `\monthsum`, or `\weeksummary`.
   * **Android 15+:** Optionally download the local **Gemma 3 1B IT** model for private, conversational AI finance assistance (stored locally on your device, with RAM-only chat history).
4. **Backup Regularly:** Go to **Settings > Backup & Restore** to export a password-encrypted backup file. You can customize your backup reminder interval (default: every 10 days).

> **Important Note:** Because CipherTrack has **no cloud sync**, uninstalling the app or clearing app data in Android Settings permanently wipes your local vault. Always keep an exported encrypted backup and your recovery key in a safe place.

## ✨ Key Features

* **100% Offline & Private:** No remote servers, no cloud syncing, and zero external telemetry.
* **Encrypted Financial Tracking:** Log daily income and expenses manually, via voice input, or through local receipt scanning.
* **On-Device AI Assistant (FinBot):** Powered by **Gemma 3 1B IT** running locally via LiteRT-LM / MediaPipe GenAI. Strictly constrained to personal finance topics and supports macro commands (e.g., `\add`, `\monthsum`) with **RAM-only ephemeral chat sessions** that shred history the moment you leave the screen.
* **Local OCR Receipt Scanning:** Extracts text from bills directly in memory using **Google ML Kit**—images are never written to disk or uploaded.
* **Self-Contained PIN Lock:** Custom in-app PIN authentication with a **randomized keypad layout** (`ScrambledKeypadEngine`) to prevent shoulder-surfing and pattern analysis.
* **Encrypted Portable Backups:** Export and restore your database across devices using a user-provided password protected by **PBKDF2-HMAC-SHA512** (210,000 iterations) and **AES-256-GCM**.
* **40-Character Recovery Key:** Cryptographically secure alphanumeric recovery key (`XXXXX-...` formatted and downloadable as `ciphertrack_backup_key.txt`) for resetting your PIN safely.

## 🛡️ Security Architecture

CipherTrack is designed with defense-in-depth layers aligned with modern mobile security standards:

| Layer | Implementation | 
| ----- | ----- | 
| **Database Encryption** | **SQLCipher (AES-256)** integrated with Room (`CipherTrack_db`). Every database page is encrypted and HMAC-verified before touching disk. | 
| **Key Management** | **Android Keystore System** (`DatabaseKeyManager`). Attempts hardware-isolated **StrongBox Keymaster** with fallback to **TEE** (Trusted Execution Environment). | 
| **Sensitive Metadata** | **EncryptedSharedPreferences** (`androidx.security:security-crypto`) using `AES256-SIV` for keys and `AES256-GCM` for values. | 
| **Anti-Tampering & Root Defense** | `RootDetectionUtil` checks for `su` binaries, `test-keys`, and root manager packages (Magisk, SuperSU). On compromised environments, CipherTrack switches to an **In-Memory Database** so sensitive data never touches physical storage. | 
| **UI & Screen Protection** | Global `WindowManager.LayoutParams.FLAG_SECURE` blocks screenshots, screen recordings, and blanks out Recents previews. Includes a 30-second background auto-lock timeout. | 
| **Backup Isolation** | `android:allowBackup="false"` prevents unauthorized OS/Google Drive cloud backups. | 

## 🛠️ Tech Stack

* **Language:** Kotlin
* **UI:** Jetpack Compose / Android XML & ViewModel
* **Database:** Room Persistence Library + SQLCipher
* **Security:** Android Keystore (StrongBox/TEE), EncryptedSharedPreferences, PBKDF2-HMAC-SHA512, AES-256-GCM
* **On-Device AI & ML:** MediaPipe Tasks GenAI / LiteRT-LM (`Gemma 3 1B IT`), Google ML Kit Text Recognition
* **Build Optimization:** R8 / ProGuard minification (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`)

## 🚀 Build from Source (For Developers)

### Prerequisites

* **Android Studio** (Ladybug or newer recommended)
* **Android SDK:** Target/Compile SDK matching project Gradle config
* **Device:** Physical Android device (recommended for StrongBox/TEE hardware testing and on-device AI performance). *Note: Advanced on-device AI analysis requires **Android 14+ / 15+** depending on the model engine.*

### Build & Run

1. Clone the repository:
   ```bash
   git clone https://github.com/your-username/CipherTrack.git
   cd CipherTrack
   ```

2. Open the project in **Android Studio** and allow Gradle to sync.

3. Build a **Release APK** (to test R8 shrinking and real production size):
   ```bash
   ./gradlew assembleRelease
   ```
   Or use **Build > Build Bundle(s) / APK(s) > Build APK(s)** in Android Studio.

## 📦 Project Structure (Core Security & AI)

* `DatabaseKeyManager.kt` – Hardware-backed AES-256 key generation and lifecycle management.
* `SecureStorage.kt` – `EncryptedSharedPreferences` wrapper for PIN and security metadata.
* `AppLockActivity.kt` & `PinSetupViewModel.kt` – Custom PIN gatekeeper, setup, and recovery flow.
* `ScrambledKeypadEngine.kt` – Randomized numeric keypad generator.
* `RootDetectionUtil.kt` – Multi-vector root and compromise detection.
* `AIViewModel.kt` – On-device LLM inference, strict financial system prompt guardrails, and `\add` command parsing.
* `BackupRestoreActivity.kt` – Password-encrypted AES-256-GCM database export and restore.

## 🔍 Release Hardening Checklist

Before shipping a production build:

* [ ] Verify `android:allowBackup="false"` and `android:debuggable="false"` in `AndroidManifest.xml`.
* [ ] Confirm all internal activities (except the launcher `AppLockActivity`) have `android:exported="false"`.
* [ ] Remove any legacy storage permissions (such as `READ_EXTERNAL_STORAGE`) in favor of the Android Photo Picker / SAF.
* [ ] Verify `abiFilters` in `app/build.gradle.kts` (`armeabi-v7a`, `arm64-v8a`) to keep the release APK compact.
* [ ] Inspect the signed release APK with **JADX** to confirm R8 obfuscation and zero hardcoded secrets.

## 📄 License

This project is intended for personal and educational use. Update this section with your preferred open-source or proprietary license (e.g., MIT).