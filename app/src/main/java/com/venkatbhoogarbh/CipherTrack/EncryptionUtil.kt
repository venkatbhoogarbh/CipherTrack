package com.venkatbhoogarbh.CipherTrack

import android.util.Base64
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encryption utility focused on file-based AES-256-GCM backup encryption.
 * Key derivation: PBKDF2WithHmacSHA256, 16-byte salt, 10_000 iterations.
 * Encrypted file format: [16-byte salt][12-byte IV][ciphertext+authTag]
 */
object EncryptionUtil {

    private const val ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_DERIVATION_ALGORITHM = "PBKDF2WithHmacSHA256"

    // Key derivation parameters
    private const val KEY_LENGTH = 256 // bits
    private const val SALT_LENGTH = 16 // bytes (128 bits)
    private const val ITERATION_COUNT = 210_000

    // GCM parameters
    private const val GCM_TAG_LENGTH = 128 // bits
    private const val GCM_IV_LENGTH = 12 // bytes (96 bits)

    private const val BUFFER_SIZE = 4 * 1024

    private val secureRandom = SecureRandom()

    /**
     * Encrypts an input file and writes the encrypted result to outputFile.
     * The resulting file contains: salt (16) || iv (12) || ciphertext+tag
     * This method is exception-safe and uses buffered streams.
     *
     * @throws Exception on failure
     */
    @Throws(Exception::class)
    fun encryptBackup(inputFile: File, outputFile: File, password: String) {
        if (!inputFile.exists()) throw IllegalArgumentException("Input file does not exist: ${inputFile.path}")
        if (password.isEmpty()) throw IllegalArgumentException("Password cannot be empty")

        val salt = generateRandomBytes(SALT_LENGTH)
        val iv = generateRandomBytes(GCM_IV_LENGTH)

        val secretKey = deriveKey(password, salt)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, gcmSpec)

        FileInputStream(inputFile).use { fis ->
            BufferedInputStream(fis).use { bis ->
                FileOutputStream(outputFile).use { fos ->
                    BufferedOutputStream(fos).use { bos ->
                        // Write salt + iv first
                        bos.write(salt)
                        bos.write(iv)

                        val buffer = ByteArray(BUFFER_SIZE)
                        var read: Int
                        while (bis.read(buffer).also { read = it } != -1) {
                            if (read > 0) {
                                val out = cipher.update(buffer, 0, read)
                                if (out != null && out.isNotEmpty()) bos.write(out)
                            }
                        }

                        // Finalize and write remaining bytes (includes auth tag)
                        val finalBytes = cipher.doFinal()
                        if (finalBytes != null && finalBytes.isNotEmpty()) bos.write(finalBytes)
                        bos.flush()
                    }
                }
            }
        }
    }

    /**
     * Decrypts an encrypted backup file (salt||iv||ciphertext) and writes
     * the plaintext to outputFile. Exception-safe, uses buffered streams.
     *
     * @throws Exception on failure (including authentication failure)
     */
    @Throws(Exception::class)
    fun decryptBackup(inputFile: File, outputFile: File, password: String) {
        if (!inputFile.exists()) throw IllegalArgumentException("Input file does not exist: ${inputFile.path}")
        if (password.isEmpty()) throw IllegalArgumentException("Password cannot be empty")

        FileInputStream(inputFile).use { fis ->
            BufferedInputStream(fis).use { bis ->
                // Read salt and IV from the beginning
                val salt = ByteArray(SALT_LENGTH)
                val iv = ByteArray(GCM_IV_LENGTH)

                val readSalt = bis.read(salt)
                val readIv = bis.read(iv)
                if (readSalt != SALT_LENGTH || readIv != GCM_IV_LENGTH) {
                    throw Exception("Encrypted file is too small or truncated")
                }

                val secretKey = deriveKey(password, salt)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)

                FileOutputStream(outputFile).use { fos ->
                    BufferedOutputStream(fos).use { bos ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var read: Int
                        try {
                            while (bis.read(buffer).also { read = it } != -1) {
                                if (read > 0) {
                                    val out = cipher.update(buffer, 0, read)
                                    if (out != null && out.isNotEmpty()) bos.write(out)
                                }
                            }

                            // Finalize (this will verify auth tag)
                            val finalBytes = cipher.doFinal()
                            if (finalBytes != null && finalBytes.isNotEmpty()) bos.write(finalBytes)
                            bos.flush()
                        } catch (e: javax.crypto.AEADBadTagException) {
                            // Authentication failed - wrong password or corrupted file
                            throw Exception("Authentication failed: wrong password or corrupted backup file", e)
                        }
                    }
                }
            }
        }
    }

    // --- Legacy string helpers (keep for compatibility) ---
    // Keep old method names for compatibility with existing code
    fun encrypt(plaintext: String, password: String): String = encryptString(plaintext, password)

    fun decrypt(encryptedData: String, password: String): String = decryptString(encryptedData, password)
    /**
     * Encrypts a short string and returns a Base64-encoded combined blob (salt||iv||ciphertext)
     */
    fun encryptString(plaintext: String, password: String): String {
        val salt = generateRandomBytes(SALT_LENGTH)
        val iv = generateRandomBytes(GCM_IV_LENGTH)
        val secretKey = deriveKey(password, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, gcmSpec)
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = salt + iv + ciphertext
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    /**
     * Decrypts a Base64-encoded blob produced by encryptString()
     */
    fun decryptString(encryptedData: String, password: String): String {
        val combined = try {
            Base64.decode(encryptedData, Base64.NO_WRAP)
        } catch (e: IllegalArgumentException) {
            throw Exception("Invalid Base64 format in encrypted data: ${e.message}")
        }
        if (combined.size < SALT_LENGTH + GCM_IV_LENGTH + 16) throw Exception("Encrypted data too small or truncated")
        val salt = combined.copyOfRange(0, SALT_LENGTH)
        val iv = combined.copyOfRange(SALT_LENGTH, SALT_LENGTH + GCM_IV_LENGTH)
        val ciphertext = combined.copyOfRange(SALT_LENGTH + GCM_IV_LENGTH, combined.size)
        val secretKey = deriveKey(password, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)
        val plaintext = try {
            cipher.doFinal(ciphertext)
        } catch (e: javax.crypto.AEADBadTagException) {
            throw Exception("Authentication failed: wrong password or data corruption")
        }
        return String(plaintext, Charsets.UTF_8)
    }

    /**
     * Derives a cryptographic key from a password using PBKDF2 with SHA-256.
     */
    private fun deriveKey(password: String, salt: ByteArray): SecretKey {
        val factory = SecretKeyFactory.getInstance(KEY_DERIVATION_ALGORITHM)
        val spec: KeySpec = PBEKeySpec(password.toCharArray(), salt, ITERATION_COUNT, KEY_LENGTH)
        val secretKey = factory.generateSecret(spec)
        return SecretKeySpec(secretKey.encoded, ALGORITHM)
    }

    private fun generateRandomBytes(length: Int): ByteArray {
        val bytes = ByteArray(length)
        secureRandom.nextBytes(bytes)
        return bytes
    }
}