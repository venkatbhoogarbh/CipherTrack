package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.KeyGenerator

object DatabaseKeyManager {
    private const val KEY_ALIAS = "CipherTrack_DB_Key"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_SIZE = 256
    private const val TAG = "DatabaseKeyManager"
    private const val NEW_PREFS_NAME = "cipher_track_db_keys"
    private const val LEGACY_PREFS_NAME = "cipher_track_secure_prefs"
    private const val KEY_DB_PASSPHRASE = "encrypted_db_passphrase"

    internal fun checkIsFirstInstall(context: Context): Boolean {
        val dbFile = context.getDatabasePath("CipherTrack_db")
        val dbDir = dbFile.parentFile ?: context.filesDir
        val bakFile = File(dbFile.absolutePath + ".bak")
        val incomingStaged = File(dbDir, "incoming_portable_staged.db")
        val restoredStaged = File(dbDir, "final_restored_staged.db")
        val exportStaged = File(dbDir, "portable_export_staged.db")
        val journalFile = File(dbFile.absolutePath + "-journal")
        val walFile = File(dbFile.absolutePath + "-wal")
        val shmFile = File(dbFile.absolutePath + "-shm")

        val newPrefs = context.getSharedPreferences(NEW_PREFS_NAME, Context.MODE_PRIVATE)
        val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        val restoreState = DatabaseBackupUtil.getRestoreState(context)

        val hasArtifacts = dbFile.exists() ||
                           bakFile.exists() ||
                           incomingStaged.exists() ||
                           restoredStaged.exists() ||
                           exportStaged.exists() ||
                           journalFile.exists() ||
                           walFile.exists() ||
                           shmFile.exists() ||
                           restoreState != DatabaseBackupUtil.RestoreState.NONE

        return !hasArtifacts &&
               !newPrefs.contains(KEY_DB_PASSPHRASE) &&
               !legacyPrefs.contains(KEY_DB_PASSPHRASE) &&
               !SecureStorage.isOnboardingComplete()
    }

    /**
     * Initializes the hardware-backed encryption key if it doesn't already exist and it is positively first install.
     * Fails explicitly if an existing installation has lost its Keystore alias.
     */
    @Synchronized
    fun initializeKey(context: Context) {
        try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)

            val isFirstInstall = checkIsFirstInstall(context)

            if (keyStore.containsAlias(KEY_ALIAS)) {
                return
            }

            if (isFirstInstall) {
                generateHardwareBackedKey()
            } else {
                Log.e(TAG, "Critical: Keystore key alias '$KEY_ALIAS' is missing for an existing installation!")
                throw DatabaseRecoveryRequiredException("Encryption key missing for existing installation. Recovery required.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize key: ${e.message}", e)
            if (e is DatabaseRecoveryRequiredException) throw e
            throw e
        }
    }

    private fun generateHardwareBackedKey() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                generateKeyInternal(useStrongBox = true)
                return
            } catch (e: Exception) {
                Log.w(TAG, "StrongBox unavailable or failed: ${e.message}. Falling back to TEE.")
            }
        }

        try {
            generateKeyInternal(useStrongBox = false)
        } catch (e: Exception) {
            Log.e(TAG, "Critical failure: TEE key generation failed: ${e.message}", e)
            throw e
        }
    }

    private fun generateKeyInternal(useStrongBox: Boolean) {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(KEY_SIZE)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && useStrongBox) {
            builder.setIsStrongBoxBacked(true)
        }

        keyGenerator.init(builder.build())
        keyGenerator.generateKey()
    }

    /**
     * Safely retrieves the database encryption key with strict first-install verification
     * and fail-closed protection against key/passphrase regeneration when data exists.
     */
    @Synchronized
    fun getKeyAsPassphrase(context: Context): ByteArray? {
        val isFirstInstall = checkIsFirstInstall(context)
        val newPrefs = context.getSharedPreferences(NEW_PREFS_NAME, Context.MODE_PRIVATE)
        val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)

        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)

            val hasKeyAlias = keyStore.containsAlias(KEY_ALIAS)
            if (!hasKeyAlias) {
                if (isFirstInstall) {
                    generateHardwareBackedKey()
                } else {
                    Log.e(TAG, "Critical: Keystore key alias '$KEY_ALIAS' is missing for an existing installation!")
                    throw DatabaseRecoveryRequiredException("Encryption key missing for existing database. Recovery required.")
                }
            }

            val secretKeyEntry = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
            val secretKey = secretKeyEntry?.secretKey ?: if (isFirstInstall) {
                generateHardwareBackedKey()
                (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
            } else {
                throw DatabaseRecoveryRequiredException("Master secret key entry missing for existing installation.")
            }

            if (secretKey == null) {
                throw DatabaseRecoveryRequiredException("Failed to retrieve master secret key entry.")
            }

            var encryptedKeyData = newPrefs.getString(KEY_DB_PASSPHRASE, null)

            // Crash-safe, idempotent migration from legacy shared preferences namespace with decryption verification and plaintext clearance
            if (encryptedKeyData == null && legacyPrefs.contains(KEY_DB_PASSPHRASE)) {
                val legacyData = legacyPrefs.getString(KEY_DB_PASSPHRASE, null)
                if (legacyData != null) {
                    try {
                        val parts = legacyData.split(":")
                        if (parts.size == 2) {
                            val iv = android.util.Base64.decode(parts[0], android.util.Base64.DEFAULT)
                            val encryptedBytes = android.util.Base64.decode(parts[1], android.util.Base64.DEFAULT)
                            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                            val spec = javax.crypto.spec.GCMParameterSpec(128, iv)
                            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, secretKey, spec)
                            val decryptedLegacy = cipher.doFinal(encryptedBytes)
                            try {
                                // Test decryption successful
                            } finally {
                                decryptedLegacy.fill(0)
                            }

                            if (!newPrefs.edit().putString(KEY_DB_PASSPHRASE, legacyData).commit()) {
                                throw IOException("Failed to commit migrated passphrase to new preferences.")
                            }
                            if (newPrefs.getString(KEY_DB_PASSPHRASE, null) == legacyData) {
                                if (!legacyPrefs.edit().remove(KEY_DB_PASSPHRASE).commit()) {
                                    Log.w(TAG, "Failed to clear legacy passphrase entry; maintaining redundancy.")
                                }
                                encryptedKeyData = legacyData
                                Log.i(TAG, "Successfully migrated and verified database passphrase to dedicated namespace ($NEW_PREFS_NAME).")
                            } else {
                                encryptedKeyData = legacyData
                            }
                        } else {
                            Log.e(TAG, "Legacy passphrase format invalid; preserving legacy record.")
                        }
                    } catch (migEx: Exception) {
                        Log.e(TAG, "Failed to verify legacy passphrase decryption during migration; preserving both records.", migEx)
                    }
                }
            }

            if (encryptedKeyData == null) {
                if (isFirstInstall) {
                    val randomPassphrase = ByteArray(32).apply { SecureRandom().nextBytes(this) }

                    val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, secretKey)
                    val encryptedBytes = cipher.doFinal(randomPassphrase)
                    val iv = cipher.iv

                    val ivString = android.util.Base64.encodeToString(iv, android.util.Base64.DEFAULT)
                    val encryptedString = android.util.Base64.encodeToString(encryptedBytes, android.util.Base64.DEFAULT)

                    if (!newPrefs.edit().putString(KEY_DB_PASSPHRASE, "$ivString:$encryptedString").commit()) {
                        throw IOException("Failed to commit new database passphrase.")
                    }

                    randomPassphrase
                } else {
                    throw DatabaseRecoveryRequiredException("Encrypted database passphrase record missing for existing installation.")
                }
            } else {
                val parts = encryptedKeyData.split(":")
                if (parts.size != 2) {
                    throw DatabaseRecoveryRequiredException("Corrupted encrypted database passphrase record format.")
                }
                val iv = android.util.Base64.decode(parts[0], android.util.Base64.DEFAULT)
                val encryptedBytes = android.util.Base64.decode(parts[1], android.util.Base64.DEFAULT)

                val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                val spec = javax.crypto.spec.GCMParameterSpec(128, iv)
                cipher.init(javax.crypto.Cipher.DECRYPT_MODE, secretKey, spec)

                cipher.doFinal(encryptedBytes)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to retrieve or decrypt database passphrase: ${e.message}", e)
            if (e is DatabaseRecoveryRequiredException) throw e
            if (!isFirstInstall) {
                throw DatabaseRecoveryRequiredException("Key derivation/decryption failed for existing installation: ${e.message}", e)
            }
            throw e
        }
    }

    fun keyExists(): Boolean {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)
            keyStore.containsAlias(KEY_ALIAS)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking key existence: ${e.message}", e)
            false
        }
    }

    @Synchronized
    fun deleteKey(context: Context) {
        try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)
            
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }

            val newPrefs = context.getSharedPreferences(NEW_PREFS_NAME, Context.MODE_PRIVATE)
            val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)

            newPrefs.edit().remove(KEY_DB_PASSPHRASE).apply()
            legacyPrefs.edit().remove(KEY_DB_PASSPHRASE).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete key/passphrase: ${e.message}", e)
        }
    }

    fun getKeyInfo(): String {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)

            if (!keyStore.containsAlias(KEY_ALIAS)) {
                return "Key does not exist"
            }

            val secretKeyEntry = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
            val secretKey = secretKeyEntry?.secretKey

            if (secretKey != null) {
                val keyMaterial = secretKey.encoded
                val info = """
                    Key Alias: $KEY_ALIAS
                    Algorithm: ${secretKey.algorithm}
                    Key Size: ${if (keyMaterial != null) keyMaterial.size * 8 else "Unknown"} bits
                    Format: ${secretKey.format}
                    Hardware-Backed: Yes (AndroidKeyStore)
                """.trimIndent()
                info
            } else {
                "Failed to retrieve key information"
            }
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }
}
