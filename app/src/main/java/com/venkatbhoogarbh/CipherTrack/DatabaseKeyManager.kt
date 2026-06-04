package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import javax.crypto.KeyGenerator

object DatabaseKeyManager {
    private const val KEY_ALIAS = "CipherTrack_DB_Key"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_SIZE = 256
    private const val TAG = "DatabaseKeyManager"

    /**
     * Initializes the hardware-backed encryption key if it doesn't already exist.
     * This should be called once during app initialization.
     */
    @Synchronized
    fun initializeKey(context: Context) {
        try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)

            // Check if key already exists
            if (keyStore.containsAlias(KEY_ALIAS)) {
                
                return
            }

            
            generateHardwareBackedKey()
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize key: ${e.message}", e)
            throw e
        }
    }

    /**
     * Generates a hardware-backed 256-bit AES key using AndroidKeyStore.
     * Includes fallback logic for devices without StrongBox.
     */
    private fun generateHardwareBackedKey() {
        // 1. Try StrongBox-backed key (Highest Security)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                
                generateKeyInternal(useStrongBox = true)
                
                return
            } catch (e: Exception) {
                // Catching generic Exception because StrongBoxUnavailableException might be 
                // wrapped or reported as a ProviderException/Keystore error -68.
                Log.w(TAG, "StrongBox unavailable or failed: ${e.message}. Falling back to TEE.")
            }
        }

        // 2. Try TEE-backed hardware key (Standard Hardware Security)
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
     * Safely retrieves the hardware-backed key as a ByteArray passphrase.
     * This can be used with SQLCipher or Room database factory.
     *
     * @return The key material as ByteArray, or null if key doesn't exist
     */
    /**
     * Safely retrieves the database encryption key by decrypting a locally stored passphrase
     * using the hardware-backed AndroidKeyStore key.
     *
     * @return The 32-byte database passphrase, or null if initialization fails.
     */
    fun getKeyAsPassphrase(context: Context): ByteArray? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)

            if (!keyStore.containsAlias(KEY_ALIAS)) {
                Log.w(TAG, "Master key not found in AndroidKeyStore")
                return null
            }

            val secretKeyEntry = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
            val secretKey = secretKeyEntry?.secretKey

            if (secretKey == null) {
                Log.e(TAG, "Failed to retrieve master secret key entry")
                return null
            }

            val sharedPrefs = context.getSharedPreferences("cipher_track_secure_prefs", Context.MODE_PRIVATE)
            val encryptedKeyData = sharedPrefs.getString("encrypted_db_passphrase", null)

            if (encryptedKeyData == null) {
                

                // 1. Generate a strong, random 256-bit (32 bytes) passphrase for SQLCipher
                val randomPassphrase = ByteArray(32).apply { java.security.SecureRandom().nextBytes(this) }

                // 2. Encrypt the random passphrase using the Android KeyStore master key
                val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, secretKey)
                val encryptedBytes = cipher.doFinal(randomPassphrase)
                val iv = cipher.iv

                // 3. Stringify the IV and Encrypted payload to safely store them together
                val ivString = android.util.Base64.encodeToString(iv, android.util.Base64.DEFAULT)
                val encryptedString = android.util.Base64.encodeToString(encryptedBytes, android.util.Base64.DEFAULT)

                sharedPrefs.edit()
                    .putString("encrypted_db_passphrase", "$ivString:$encryptedString")
                    .apply()

                
                randomPassphrase
            } else {
                // 4. Split and decode the stored IV and encrypted ciphertext
                val parts = encryptedKeyData.split(":")
                val iv = android.util.Base64.decode(parts[0], android.util.Base64.DEFAULT)
                val encryptedBytes = android.util.Base64.decode(parts[1], android.util.Base64.DEFAULT)

                // 5. Decrypt the database passphrase using the hardware key
                val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                val spec = javax.crypto.spec.GCMParameterSpec(128, iv)
                cipher.init(javax.crypto.Cipher.DECRYPT_MODE, secretKey, spec)

                val decryptedPassphrase = cipher.doFinal(encryptedBytes)
                
                decryptedPassphrase
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to retrieve or decrypt database passphrase: ${e.message}", e)
            null
        }
    }

    /**
     * Checks if the hardware-backed key exists in AndroidKeyStore.
     *
     * @return true if key exists, false otherwise
     */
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

    /**
     * Deletes the hardware-backed key from AndroidKeyStore and the encrypted passphrase from SharedPreferences.
     * Warning: This will make existing encrypted data unreadable and is intended for recovery from corruption.
     */
    @Synchronized
    fun deleteKey(context: Context) {
        try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)
            
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
                
            }
            
            val sharedPrefs = context.getSharedPreferences("cipher_track_secure_prefs", Context.MODE_PRIVATE)
            sharedPrefs.edit().remove("encrypted_db_passphrase").apply()
            
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete key/passphrase: ${e.message}", e)
        }
    }

    /**
     * Gets detailed information about the hardware-backed key.
     *
     * @return A string with key information for debugging
     */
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

