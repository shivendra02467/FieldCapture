package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.OutputStream

class FieldCapturePublicExporter(private val contentResolver: ContentResolver) {
  fun publishEvidence(file: File): Uri {
    if (!file.isFile) throw IOException("FieldCapture evidence file is missing.")
    return publish(
        collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        displayName = file.name,
        mimeType = MIME_TYPE_JPEG,
        relativePath = PICTURES_PATH,
    ) { output ->
      file.inputStream().use { input -> input.copyTo(output) }
    }
  }

  fun publishJob(job: JobRecord): Uri {
    val publicJob =
        job.copy(
            captures =
                job.captures.map { capture ->
                  val evidenceFile = capture.evidenceFile ?: return@map capture
                  if (!EVIDENCE_PATH.matches(evidenceFile)) {
                    throw IOException("Job contains an invalid evidence path.")
                  }
                  capture.copy(
                      evidenceFile = "$PICTURES_DIRECTORY/${File(evidenceFile).name}",
                  )
                },
        )
    val json = FieldCaptureJson.gson.toJson(publicJob).toByteArray(Charsets.UTF_8)
    return publish(
        collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
        displayName = "${job.jobId}.json",
        mimeType = MIME_TYPE_JSON,
        relativePath = DOWNLOADS_PATH,
    ) { output ->
      output.write(json)
    }
  }

  private fun publish(
      collection: Uri,
      displayName: String,
      mimeType: String,
      relativePath: String,
      write: (OutputStream) -> Unit,
  ): Uri {
    var targetUri: Uri? = null
    var inserted = false
    try {
      val outputUri =
          findExisting(collection, displayName, relativePath)
              ?: contentResolver.insert(
                  collection,
                  ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                  },
              ).also { inserted = true }
              ?: throw IOException("Could not create a public FieldCapture file.")
      targetUri = outputUri

      contentResolver.openOutputStream(outputUri, "wt")?.use(write)
          ?: throw IOException("Could not open a public FieldCapture file.")
      val published =
          contentResolver.update(
              outputUri,
              ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
              null,
              null,
          )
      if (published != 1) throw IOException("Could not publish a FieldCapture file.")
      return outputUri
    } catch (error: IOException) {
      if (inserted) targetUri?.let { discardIncomplete(it, error) }
      throw error
    } catch (error: SecurityException) {
      if (inserted) targetUri?.let { discardIncomplete(it, error) }
      throw IOException("Android denied access to public FieldCapture storage.", error)
    }
  }

  private fun findExisting(collection: Uri, displayName: String, relativePath: String): Uri? {
    val cursor =
        contentResolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
            arrayOf(displayName, relativePath),
            null,
        ) ?: throw IOException("Could not look up a public FieldCapture file.")
    cursor.use {
      if (!it.moveToFirst()) return null
      return ContentUris.withAppendedId(collection, it.getLong(0))
    }
  }

  private fun discardIncomplete(uri: Uri, cause: Exception) {
    try {
      contentResolver.delete(uri, null, null)
    } catch (error: SecurityException) {
      cause.addSuppressed(error)
    }
  }

  companion object {
    const val PICTURES_DIRECTORY = "Pictures/FieldCapture"
    const val DOWNLOADS_DIRECTORY = "Download/FieldCapture"
    private const val MIME_TYPE_JPEG = "image/jpeg"
    private const val MIME_TYPE_JSON = "application/json"
    private val PICTURES_PATH = "${Environment.DIRECTORY_PICTURES}/FieldCapture/"
    private val DOWNLOADS_PATH = "${Environment.DIRECTORY_DOWNLOADS}/FieldCapture/"
    private val EVIDENCE_PATH = Regex("""evidence/[0-9a-fA-F-]{36}\.jpg""")
  }
}
