package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldCaptureJsonTest {
  @Test
  fun serializesNullValuesAndConfidenceForEveryOutputField() {
    val job =
        JobRecord(
            jobId = "job-1",
            createdAt = "2026-01-01T10:00:00Z",
            updatedAt = "2026-01-01T10:00:00Z",
            captures =
                listOf(
                    CaptureRecord(
                        id = "capture-1",
                        kind = CaptureKind.NAMEPLATE,
                        capturedAt = "2026-01-01T10:00:01Z",
                        evidenceFile = "/private/evidence.jpg",
                        quality =
                            CaptureQuality(
                                meanLuminance = 120.0,
                                laplacianVariance = 95.0,
                                centerEdgeDensity = 0.1,
                                borderEdgeFraction = 0.05,
                                issues = emptyList(),
                            ),
                        fields =
                            mapOf(
                                "serial_number" to
                                    ExtractedField(value = null, confidence = 0.0, source = "not_found"),
                            ),
                    ),
                ),
            lineItems = emptyList(),
        )

    val json = FieldCaptureJson.gson.toJson(job)
    assertTrue(json.contains("\"serial_number\""))
    assertTrue(json.contains("\"value\": null"))
    assertTrue(json.contains("\"confidence\": 0.0"))
    assertEquals(job, FieldCaptureJson.gson.fromJson(json, JobRecord::class.java))
  }
}
