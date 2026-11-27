package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureQualityAssessorTest {
  @Test
  fun flagsDarkFrameForRetake() {
    val result = CaptureQualityAssessor.assess(32, 32, IntArray(32 * 32))
    assertEquals(listOf(QualityIssue.TOO_DARK, QualityIssue.BLURRY, QualityIssue.BAD_FRAMING), result.issues)
  }

  @Test
  fun acceptsBrightSharpSubjectInsideFrame() {
    val width = 64
    val height = 64
    val pixels = IntArray(width * height) { 120 }
    for (y in 18..45) {
      for (x in 18..45) {
        pixels[y * width + x] = if ((x + y) % 2 == 0) 20 else 230
      }
    }

    val result = CaptureQualityAssessor.assess(width, height, pixels)
    assertTrue(result.isUsable)
    assertTrue(result.meanLuminance >= CaptureQualityAssessor.MIN_MEAN_LUMINANCE)
  }

  @Test
  fun rejectsSmoothBrightFrameAsBlurry() {
    val pixels = IntArray(64 * 64) { index -> 120 + (index % 64) }
    val result = CaptureQualityAssessor.assess(64, 64, pixels)
    assertTrue(QualityIssue.BLURRY in result.issues)
    assertFalse(result.isUsable)
  }
}
