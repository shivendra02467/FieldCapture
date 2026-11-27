package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

object FieldExtractor {
  private val brands =
      listOf(
          "AO Smith",
          "Bradford White",
          "Carrier",
          "Daikin",
          "Goodman",
          "Lennox",
          "Rheem",
          "Trane",
          "Whirlpool",
          "Bosch",
          "Samsung",
          "LG",
          "GE",
          "York",
      )
  private val serialPattern =
      Regex("""(?i)\b(?:serial(?:\s*(?:no|number))?|s/?n)\s*[:#-]?\s*([A-Z0-9][A-Z0-9-]{3,})""")
  private val modelPattern =
      Regex("""(?i)\bmodel(?:\s*(?:no|number))?\s*[:#-]?\s*([A-Z0-9][A-Z0-9-]{2,})""")
  private val datePattern =
      Regex(
          """(?i)\b(?:manufactured|mfg|date)\s*[:#-]?\s*((?:0?[1-9]|1[0-2])[/.-](?:19|20)?\d{2}|(?:19|20)\d{2}[-/](?:0?[1-9]|1[0-2]))\b""",
      )
  private val sizePattern =
      Regex("""(?i)\b(\d+(?:\.\d+)?)\s*(?:x|by)\s*(\d+(?:\.\d+)?)\s*(?:ft|feet|foot|in|inch(?:es)?)\b""")

  fun nameplate(ocrText: String): Map<String, ExtractedField> {
    val text = ocrText.trim()
    val normalized = text.replace(Regex("\\s+"), " ")
    val brand = brands.firstOrNull { normalized.contains(it, ignoreCase = true) }
    val serial = serialPattern.find(text)?.groupValues?.get(1)
    val model = modelPattern.find(text)?.groupValues?.get(1)
    val date = datePattern.find(text)?.groupValues?.get(1)
    return mapOf(
        "make" to field(brand, if (brand != null) 0.90 else 0.0, "brand_match"),
        "model" to field(model, if (model != null) 0.88 else 0.0, "labeled_ocr"),
        "serial_number" to field(serial, if (serial != null) 0.88 else 0.0, "labeled_ocr"),
        "manufacture_date" to field(date, if (date != null) 0.80 else 0.0, "labeled_ocr"),
    )
  }

  fun damage(room: String, surface: String, note: String = ""): Map<String, ExtractedField> {
    val normalized = note.lowercase()
    val damageType =
        when {
          listOf("mold", "mould").any(normalized::contains) -> "mold"
          listOf("stain", "water mark", "discolor").any(normalized::contains) -> "water staining"
          listOf("crack", "fracture").any(normalized::contains) -> "crack"
          listOf("soft", "sponge").any(normalized::contains) -> "soft or deteriorated material"
          listOf("swelling", "warped", "buckled").any(normalized::contains) -> "swelling or warping"
          listOf("leak", "wet", "water").any(normalized::contains) -> "water damage"
          else -> null
        }
    val size = sizePattern.find(note)?.value
    return mapOf(
        "room" to field(room, 0.96, "voice_command"),
        "surface" to field(surface, 0.94, "voice_command"),
        "damage_type" to field(damageType, if (damageType != null) 0.72 else 0.0, "note_keywords"),
        "rough_size" to field(size, if (size != null) 0.70 else 0.0, "note_dimensions"),
    )
  }

  fun note(text: String): Map<String, ExtractedField> {
    val normalized = text.trim()
    val lower = normalized.lowercase()
    val issue =
        when {
          listOf("mold", "mould").any(lower::contains) -> "possible mold"
          listOf("soft", "sponge").any(lower::contains) -> "soft material"
          listOf("stain", "discolor").any(lower::contains) -> "staining"
          listOf("crack", "fracture").any(lower::contains) -> "cracking"
          listOf("wet", "leak", "water").any(lower::contains) -> "water intrusion"
          else -> null
        }
    val severity =
        when {
          listOf("severe", "large", "extensive").any(lower::contains) -> "high"
          listOf("minor", "small", "slight").any(lower::contains) -> "low"
          issue != null -> "unassessed"
          else -> null
        }
    val location =
        listOf(
                "kitchen",
                "bathroom",
                "basement",
                "bedroom",
                "attic",
                "garage",
                "living room",
                "laundry room",
            )
            .firstOrNull(lower::contains)
    return mapOf(
        "summary" to field(normalized, 0.98, "voice_transcript"),
        "issue" to field(issue, if (issue != null) 0.70 else 0.0, "note_keywords"),
        "location" to field(location, if (location != null) 0.74 else 0.0, "note_keywords"),
        "severity" to field(severity, if (severity != null) 0.60 else 0.0, "note_keywords"),
    )
  }

  private fun field(value: String?, confidence: Double, source: String) =
      ExtractedField(value = value, confidence = confidence, source = source)
}

object EstimateLineItemCatalog {
  val items =
      listOf(
          CatalogItem("WTR-001", "Water extraction", "per hour", listOf("water", "wet", "leak")),
          CatalogItem("WTR-002", "Structural drying equipment", "per day", listOf("water", "wet", "leak")),
          CatalogItem("WTR-003", "Moisture inspection", "per room", listOf("water", "wet", "soft")),
          CatalogItem("DMO-001", "Remove damaged drywall", "per sq ft", listOf("drywall", "wall", "staining", "mold")),
          CatalogItem("DMO-002", "Remove damaged flooring", "per sq ft", listOf("floor", "subfloor", "water")),
          CatalogItem("CLN-001", "Clean and treat affected surface", "per sq ft", listOf("mold", "staining")),
          CatalogItem("CLN-002", "HEPA air filtration", "per day", listOf("mold", "dust")),
          CatalogItem("RPR-001", "Replace drywall", "per sq ft", listOf("drywall", "wall", "crack")),
          CatalogItem("RPR-002", "Replace baseboard", "per linear ft", listOf("baseboard", "wall")),
          CatalogItem("RPR-003", "Repair subfloor", "per sq ft", listOf("subfloor", "floor", "soft")),
          CatalogItem("RPR-004", "Seal and repaint surface", "per sq ft", listOf("staining", "wall", "ceiling")),
          CatalogItem("INS-001", "Protect contents and work area", "per room", listOf("water", "mold", "crack")),
      )

  init {
    require(items.size in 10..15)
    require(items.map { it.code }.distinct().size == items.size)
  }

  fun suggest(fields: Map<String, ExtractedField>): List<EstimateLineItem> {
    val observations =
        fields.values.mapNotNull { it.value }.joinToString(" ").lowercase()
    if (observations.isBlank()) return emptyList()
    return items
        .filter { item -> item.keywords.any(observations::contains) }
        .map { item ->
          EstimateLineItem(
              code = item.code,
              description = item.description,
              unit = item.unit,
              confidence = 0.55,
          )
        }
  }

  data class CatalogItem(
      val code: String,
      val description: String,
      val unit: String,
      val keywords: List<String>,
  )
}
