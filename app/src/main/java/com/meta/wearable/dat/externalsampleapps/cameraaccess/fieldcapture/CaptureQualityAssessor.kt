package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import kotlin.math.max

object CaptureQualityAssessor {
  const val MIN_MEAN_LUMINANCE = 42.0
  const val MIN_LAPLACIAN_VARIANCE = 80.0
  const val MIN_CENTER_EDGE_DENSITY = 0.005
  const val MAX_BORDER_EDGE_FRACTION = 0.35

  fun assess(width: Int, height: Int, luminance: IntArray): CaptureQuality {
    require(width >= 3 && height >= 3) { "A frame must be at least 3 by 3 pixels." }
    require(luminance.size == width * height) {
      "Expected ${width * height} luminance samples, received ${luminance.size}."
    }

    var luminanceSum = 0L
    luminance.forEach { luminanceSum += it.coerceIn(0, 255) }
    val meanLuminance = luminanceSum.toDouble() / luminance.size

    var laplacianSum = 0.0
    var laplacianSquaredSum = 0.0
    var sampleCount = 0
    var centerEdges = 0
    var borderEdges = 0
    var allEdges = 0
    val borderWidth = max(1, minOf(width, height) / 10)

    for (y in 1 until height - 1) {
      for (x in 1 until width - 1) {
        val index = y * width + x
        val center = luminance[index]
        val laplacian =
            4 * center -
                luminance[index - 1] -
                luminance[index + 1] -
                luminance[index - width] -
                luminance[index + width]
        laplacianSum += laplacian
        laplacianSquaredSum += laplacian.toDouble() * laplacian
        sampleCount++

        val gradient =
            max(
                kotlin.math.abs(center - luminance[index + 1]),
                kotlin.math.abs(center - luminance[index + width]),
            )
        if (gradient >= EDGE_THRESHOLD) {
          allEdges++
          val isBorder =
              x < borderWidth ||
                  x >= width - borderWidth ||
                  y < borderWidth ||
                  y >= height - borderWidth
          if (isBorder) borderEdges++ else centerEdges++
        }
      }
    }

    val laplacianMean = laplacianSum / sampleCount
    val laplacianVariance = laplacianSquaredSum / sampleCount - laplacianMean * laplacianMean
    val centerArea = max(1, (width - 2 * borderWidth) * (height - 2 * borderWidth))
    val centerEdgeDensity = centerEdges.toDouble() / centerArea
    val borderEdgeFraction =
        if (allEdges == 0) 0.0 else borderEdges.toDouble() / allEdges

    val issues = buildList {
      if (meanLuminance < MIN_MEAN_LUMINANCE) add(QualityIssue.TOO_DARK)
      if (laplacianVariance < MIN_LAPLACIAN_VARIANCE) add(QualityIssue.BLURRY)
      if (
          centerEdgeDensity < MIN_CENTER_EDGE_DENSITY ||
              (allEdges > 0 && borderEdgeFraction > MAX_BORDER_EDGE_FRACTION)
      ) {
        add(QualityIssue.BAD_FRAMING)
      }
    }

    return CaptureQuality(
        meanLuminance = meanLuminance,
        laplacianVariance = laplacianVariance,
        centerEdgeDensity = centerEdgeDensity,
        borderEdgeFraction = borderEdgeFraction,
        issues = issues,
    )
  }

  private const val EDGE_THRESHOLD = 30
}
