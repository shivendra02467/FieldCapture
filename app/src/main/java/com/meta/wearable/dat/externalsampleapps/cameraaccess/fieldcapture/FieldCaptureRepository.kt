package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import android.graphics.Bitmap
import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class FieldCaptureRepository(private val root: File) {
  private val gson = FieldCaptureJson.gson
  private val lock = STORAGE_LOCK

  fun readAll(): List<JobRecord> =
      synchronized(lock) {
        ensureDirectory()
        root.listFiles { file -> file.extension == "json" }
            .orEmpty()
            .sortedBy(File::getName)
            .map { file ->
              val record = file.bufferedReader().use { gson.fromJson(it, JobRecord::class.java) }
              record ?: throw IOException("Job record ${file.name} is empty or invalid.")
            }
      }

  fun saveEvidence(bitmap: Bitmap, captureId: String): File =
      synchronized(lock) {
        ensureDirectory()
        val evidenceDirectory = File(root, "evidence")
        if (!evidenceDirectory.exists() && !evidenceDirectory.mkdirs()) {
          throw IOException("Could not create the evidence directory.")
        }
        val file = File(evidenceDirectory, "$captureId.jpg")
        FileOutputStream(file).use { output ->
          if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 96, output)) {
            throw IOException("Could not encode captured evidence.")
          }
          output.fd.sync()
        }
        file
      }

  fun evidenceFile(relativePath: String): File =
      synchronized(lock) {
        if (!EVIDENCE_PATH.matches(relativePath)) {
          throw IOException("Job contains an invalid evidence path.")
        }
        val evidenceDirectory = File(root, "evidence").canonicalFile
        val evidenceFile = File(root, relativePath).canonicalFile
        if (evidenceFile.parentFile != evidenceDirectory || !evidenceFile.isFile) {
          throw IOException("FieldCapture evidence file is missing or outside its directory.")
        }
        evidenceFile
      }

  fun saveJob(record: JobRecord) {
    synchronized(lock) {
      ensureDirectory()
      val atomicFile = AtomicFile(File(root, "${record.jobId}.json"))
      var stream: FileOutputStream? = null
      try {
        stream = atomicFile.startWrite()
        stream.write(gson.toJson(record).toByteArray(Charsets.UTF_8))
        atomicFile.finishWrite(stream)
      } catch (error: IOException) {
        stream?.let(atomicFile::failWrite)
        throw error
      }
    }
  }

  fun updateJob(jobId: String, update: (JobRecord) -> JobRecord): JobRecord =
      synchronized(lock) {
        val atomicFile = AtomicFile(File(root, "$jobId.json"))
        val current =
            atomicFile.openRead().bufferedReader().use {
              gson.fromJson(it, JobRecord::class.java)
            } ?: throw IOException("Job record $jobId is empty or invalid.")
        update(current).also { saveJob(it) }
      }

  fun pendingUploads(): List<JobRecord> = readAll().filter { it.syncState != SYNCED }

  fun markUploaded(jobId: String) {
    updateJob(jobId) { it.copy(syncState = SYNCED) }
  }

  fun markUploadedIfUnchanged(jobId: String, expectedRevision: Int): Boolean =
      synchronized(lock) {
        val atomicFile = AtomicFile(File(root, "$jobId.json"))
        val current =
            atomicFile.openRead().bufferedReader().use {
              gson.fromJson(it, JobRecord::class.java)
            } ?: throw IOException("Job record $jobId is empty or invalid.")
        if (current.revision != expectedRevision) return@synchronized false
        saveJob(current.copy(syncState = SYNCED))
        true
      }

  private fun ensureDirectory() {
    if (!root.exists() && !root.mkdirs()) {
      throw IOException("Could not create the FieldCapture data directory.")
    }
    if (!root.isDirectory) throw IOException("FieldCapture data path is not a directory.")
  }

  companion object {
    const val SYNCED = "uploaded"
    private val STORAGE_LOCK = Any()
    private val EVIDENCE_PATH = Regex("""evidence/[0-9a-fA-F-]{36}\.jpg""")
  }
}
