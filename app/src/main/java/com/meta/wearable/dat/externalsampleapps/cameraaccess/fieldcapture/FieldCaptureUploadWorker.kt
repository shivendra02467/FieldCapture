package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.gson.JsonParseException
import com.meta.wearable.dat.externalsampleapps.cameraaccess.BuildConfig
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FieldCaptureUploadWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
  override suspend fun doWork(): Result =
      withContext(Dispatchers.IO) {
        val endpoint = BuildConfig.FIELD_CAPTURE_UPLOAD_URL
        if (endpoint.isBlank()) {
          Log.e(TAG, "Upload URL is not configured; FieldCapture records remain queued locally.")
          return@withContext Result.failure()
        }
        val repository =
            FieldCaptureRepository(File(applicationContext.filesDir, FIELD_CAPTURE_DIRECTORY))
        try {
          for (job in repository.pendingUploads()) {
            upload(endpoint, job)
            if (!repository.markUploadedIfUnchanged(job.jobId, job.revision)) {
              return@withContext Result.retry()
            }
          }
          Result.success()
        } catch (error: IOException) {
          Log.e(TAG, "FieldCapture upload failed; WorkManager will retry.", error)
          Result.retry()
        } catch (error: JsonParseException) {
          Log.e(TAG, "A queued FieldCapture job contains invalid JSON.", error)
          Result.failure()
        }
      }

  private fun upload(endpoint: String, job: JobRecord) {
    val boundary = "FieldCapture-${UUID.randomUUID()}"
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
      connection.requestMethod = "POST"
      connection.connectTimeout = CONNECT_TIMEOUT_MS
      connection.readTimeout = READ_TIMEOUT_MS
      connection.doOutput = true
      connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
      connection.setRequestProperty("Accept", "application/json")
      DataOutputStream(connection.outputStream).use { output ->
        output.writeBytes("--$boundary\r\n")
        output.writeBytes("Content-Disposition: form-data; name=\"job\"\r\n")
        output.writeBytes("Content-Type: application/json; charset=utf-8\r\n\r\n")
        output.write(FieldCaptureJson.gson.toJson(job).toByteArray(Charsets.UTF_8))
        output.writeBytes("\r\n")

        val dataDirectory = File(applicationContext.filesDir, FIELD_CAPTURE_DIRECTORY).canonicalFile
        val evidenceDirectory = File(dataDirectory, "evidence").canonicalFile
        job.captures.mapNotNull { it.evidenceFile }.distinct().forEachIndexed { index, path ->
          if (!path.matches(Regex("""evidence/[0-9a-fA-F-]{36}\.jpg"""))) {
            throw IOException("Job contains an invalid evidence path.")
          }
          val evidence = File(dataDirectory, path).canonicalFile
          if (evidence.parentFile != evidenceDirectory || !evidence.isFile) {
            throw IOException("Evidence file is missing or outside the evidence directory.")
          }
          output.writeBytes("--$boundary\r\n")
          output.writeBytes(
              "Content-Disposition: form-data; name=\"evidence$index\"; filename=\"${evidence.name}\"\r\n",
          )
          output.writeBytes("Content-Type: image/jpeg\r\n\r\n")
          evidence.inputStream().use { it.copyTo(output) }
          output.writeBytes("\r\n")
        }
        output.writeBytes("--$boundary--\r\n")
      }
      val responseCode = connection.responseCode
      if (responseCode !in 200..299) {
        throw IOException("Upload endpoint returned HTTP $responseCode.")
      }
      connection.inputStream.close()
    } finally {
      connection.disconnect()
    }
  }

  companion object {
    private const val TAG = "FieldCaptureUpload"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val FIELD_CAPTURE_DIRECTORY = "field-capture"
    const val UNIQUE_WORK_NAME = "fieldcapture-upload"

    fun enqueue(context: Context) {
      if (BuildConfig.FIELD_CAPTURE_UPLOAD_URL.isBlank()) return
      val request =
          OneTimeWorkRequestBuilder<FieldCaptureUploadWorker>()
              .setConstraints(
                  Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
              )
              .build()
      WorkManager.getInstance(context)
          .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
  }
}
