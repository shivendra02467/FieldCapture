package com.meta.wearable.dat.externalsampleapps.cameraaccess

import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.CaptureKind
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.CaptureRecord
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.FieldCaptureJson
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.FieldCapturePublicExporter
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.JobRecord
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FieldCapturePublicExporterTest {
  private val context =
      InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

  @Test
  fun publishesEvidenceAndJobJsonToVisibleMediaStoreFolders() {
    val captureId = UUID.randomUUID().toString()
    val jobId = UUID.randomUUID().toString()
    val sourceFile = File.createTempFile("fieldcapture-", ".jpg", context.cacheDir)
    val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    var imageUri: android.net.Uri? = null
    var jobUri: android.net.Uri? = null

    try {
      FileOutputStream(sourceFile).use { output ->
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
      }
      val exporter = FieldCapturePublicExporter(context.contentResolver)
      val job =
          JobRecord(
              jobId = jobId,
              createdAt = Instant.now().toString(),
              updatedAt = Instant.now().toString(),
              captures =
                  listOf(
                      CaptureRecord(
                          id = captureId,
                          kind = CaptureKind.NAMEPLATE,
                          capturedAt = Instant.now().toString(),
                          evidenceFile = "evidence/$captureId.jpg",
                          quality = null,
                          fields = emptyMap(),
                      ),
                  ),
              lineItems = emptyList(),
          )

      imageUri = exporter.publishEvidence(sourceFile, jobId)
      jobUri = exporter.publishJob(job)

      assertEquals(
          "Pictures/FieldCapture/$jobId/",
          relativePath(imageUri!!),
      )
      assertEquals(
          "Download/FieldCapture/$jobId/",
          relativePath(jobUri!!),
      )
      val exportedJson =
          context.contentResolver.openInputStream(jobUri!!)?.bufferedReader()?.use { it.readText() }
      assertNotNull(exportedJson)
      assertEquals(
          "Pictures/FieldCapture/$jobId/$captureId.jpg",
          FieldCaptureJson.gson
              .fromJson(exportedJson, JobRecord::class.java)
              .captures
              .single()
              .evidenceFile,
      )
    } finally {
      imageUri?.let { context.contentResolver.delete(it, null, null) }
      jobUri?.let { context.contentResolver.delete(it, null, null) }
      bitmap.recycle()
      sourceFile.delete()
    }
  }

  private fun relativePath(uri: android.net.Uri): String? {
    val cursor =
        context.contentResolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.RELATIVE_PATH),
            null,
            null,
            null,
        ) ?: return null
    return cursor.use { if (it.moveToFirst()) it.getString(0) else null }
  }
}
