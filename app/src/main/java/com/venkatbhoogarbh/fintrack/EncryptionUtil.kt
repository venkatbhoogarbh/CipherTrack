package com.venkatbhoogarbh.CipherTrack

import android.util.Base64
import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Utility class for AES-256-GCM encryption and decryption.
 * Uses PBKDF2 with SHA-512 for key derivation from a user password.
 */
object EncryptionUtil {

    private const val ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_DERIVATION_ALGORITHM = "PBKDF2WithHmacSHA512"
    
    // Key derivation parameters
    private const val KEY_LENGTH = 256 // bits
    private const val SALT_LENGTH = 16 // bytes (128 bits)
    private const val ITERATION_COUNT = 210000
    
    // GCM parameters
    private const val GCM_TAG_LENGTH = 128 // bits
    private const val GCM_IV_LENGTH = 12 // bytes (96 bits)
    
    private val secureRandom = SecureRandom()

    /**
     * Encrypts plaintext data using AES-256-GCM with PBKDF2 key derivation.
     * 
     * @param plaintext The data to encrypt
     * @param password The user password for key derivation
     * @return Base64-encoded string containing salt, IV, and ciphertext
     * @throws Exception if encryption fails
     */
    fun encrypt(plaintext: String, password: String): String {
        // Generate random salt and IV
        val salt = generateRandomBytes(SALT_LENGTH)
        val iv = generateRandomBytes(GCM_IV_LENGTH)
        
        // Derive key from password
        val secretKey = deriveKey(password, salt)
        
        // Initialize cipher for encryption
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, gcmSpec)
        
        // Encrypt the plaintext
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        
        // Combine salt + IV + ciphertext and encode as Base64
        val combined = salt + iv + ciphertext
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    /**
     * Decrypts data that was encrypted using AES-256-GCM with PBKDF2 key derivation.
     * 
     * @param encryptedData Base64-encoded string containing salt, IV, and ciphertext
     * @param password The user password for key derivation
     * @return The decrypted plaintext
     * @throws Exception if decryption fails
     */
    fun decrypt(encryptedData: String, password: String): String {
        // Decode Base64
        val combined = Base64.decode(encryptedData, Base64.NO_WRAP)
        
        // Extract salt, IV, and ciphertext
        val salt = combined.copyOfRange(0, SALT_LENGTH)
        val iv = combined.copyOfRange(SALT_LENGTH, SALT_LENGTH + GCM_IV_LENGTH)
        val ciphertext = combined.copyOfRange(SALT_LENGTH + GCM_IV_LENGTH, combined.size)
        
        // Derive key from password using the extracted salt
        val secretKey = deriveKey(password, salt)
        
        // Initialize cipher for decryption
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)
        
        // Decrypt the ciphertext
        val plaintext = cipher.doFinal(ciphertext)
        
        return String(plaintext, Charsets.UTF_8)
    }

    /**
     * Derives a cryptographic key from a password using PBKDF2 with SHA-512.
     * 
     * @param password The user password
     * @param salt The salt for key derivation
     * @return The derived secret key
     * @throws Exception if key derivation fails
     */
    private fun deriveKey(password: String, salt: ByteArray): SecretKey {
        val factory = SecretKeyFactory.getInstance(KEY_DERIVATION_ALGORITHM)
        val spec: KeySpec = PBEKeySpec(
            password.toCharArray(),
            salt,
            ITERATION_COUNT,
            KEY_LENGTH
        )
        val secretKey = factory.generateSecret(spec)
        return SecretKeySpec(secretKey.encoded, ALGORITHM)
    }

    /**
     * Generates cryptographically secure random bytes.
     * 
     * @param length The number of bytes to generate
     * @return Random byte array
     */
    private fun generateRandomBytes(length: Int): ByteArray {
        val bytes = ByteArray(length)
        secureRandom.nextBytes(bytes)
        return bytes
    }
}
