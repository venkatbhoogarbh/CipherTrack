package com.venkatbhoogarbh.CipherTrack

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SecurityUtils {

    fun saveKeyToFile(context: Context, key: String) {
        val sdf = SimpleDateFormat("dd.MM.yyyy_HH.mm", Locale.getDefault())
        val formattedDate = sdf.format(Date())
        val fileName = "CipherTrack_recovery_key_$formattedDate.txt"
        val content = "CipherTrack Recovery Key\n\nGenerated on: ${Date()}\nKey: $key\n\nKeep this file safe!"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }

            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            uri?.let {
                resolver.openOutputStream(it)?.use { outputStream ->
                    outputStream.write(content.toByteArray())
                }
                Toast.makeText(context, "Key saved to Downloads", Toast.LENGTH_SHORT).show()
            }
        } else {
            try {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val file = File(downloadsDir, fileName)
                file.writeText(content)
                Toast.makeText(context, "Key saved to Downloads folder", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to save key: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
