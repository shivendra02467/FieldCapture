package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldExtractorTest {
  @Test
  fun extractsLabeledNameplateFieldsAndScoresThem() {
    val fields =
        FieldExtractor.nameplate(
            """
            Rheem
            Model: XE50T10H45U0
            Serial Number: 1234567890
            Manufactured: 03/2022
            """.trimIndent(),
        )

    assertEquals("Rheem", fields.getValue("make").value)
    assertEquals("XE50T10H45U0", fields.getValue("model").value)
    assertEquals("1234567890", fields.getValue("serial_number").value)
    assertEquals("03/2022", fields.getValue("manufacture_date").value)
    assertTrue(fields.values.all { it.confidence in 0.0..1.0 })
  }

  @Test
  fun missingOcrFieldsHaveZeroConfidence() {
    val fields = FieldExtractor.nameplate("Unreadable label")
    assertNull(fields.getValue("serial_number").value)
    assertEquals(0.0, fields.getValue("serial_number").confidence, 0.0)
  }

  @Test
  fun structuresDamageAndNoteObservations() {
    val damage = FieldExtractor.damage("kitchen", "north wall", "water staining about 2x3 ft")
    assertEquals("water staining", damage.getValue("damage_type").value)
    assertEquals("2x3 ft", damage.getValue("rough_size").value)
    assertEquals(0.96, damage.getValue("room").confidence, 0.0)

    val note = FieldExtractor.note("subfloor soft by the cabinet in kitchen")
    assertNotNull(note.getValue("summary").value)
    assertEquals("soft material", note.getValue("issue").value)
    assertEquals("kitchen", note.getValue("location").value)
  }

  @Test
  fun estimatesSquareFeetAndUsesItForDraftPerSquareFootQuantities() {
    val fields = FieldExtractor.note("water staining about 2 by 3 feet")

    assertEquals("2 by 3 feet", fields.getValue("rough_size").value)
    assertEquals("6", fields.getValue("estimated_area_sq_ft").value)
    assertEquals(
        "calculated_from_reported_dimensions",
        fields.getValue("estimated_area_sq_ft").source,
    )
    val squareFootItems =
        EstimateLineItemCatalog.suggest(fields).filter { it.unit == "per sq ft" }
    assertTrue(squareFootItems.isNotEmpty())
    squareFootItems.forEach { assertEquals(6.0, it.quantity!!, 0.0) }
  }

  @Test
  fun convertsInchesToSquareFeet() {
    val fields = FieldExtractor.note("damage is 6 in by 12 in")

    assertEquals("0.5", fields.getValue("estimated_area_sq_ft").value)
  }

  @Test
  fun doesNotEstimateAreaWithoutAnExplicitUnit() {
    val fields = FieldExtractor.note("damage is about 2 x 3")

    assertNull(fields.getValue("rough_size").value)
    assertNull(fields.getValue("estimated_area_sq_ft").value)
  }

  @Test
  fun dimensionNoteEnrichesDamageFields() {
    val fields = FieldExtractor.damage("kitchen", "north wall", "2 ft x 3 ft")

    assertEquals("6", fields.getValue("estimated_area_sq_ft").value)
  }

  @Test
  fun lineItemCatalogHasTenToFifteenUniqueCodesAndSuggestsRelevantItems() {
    assertTrue(EstimateLineItemCatalog.items.size in 10..15)
    assertEquals(
        EstimateLineItemCatalog.items.size,
        EstimateLineItemCatalog.items.map { it.code }.toSet().size,
    )

    val suggestions =
        EstimateLineItemCatalog.suggest(FieldExtractor.damage("kitchen", "wall", "water stain"))
    assertTrue(suggestions.any { it.code == "WTR-001" })
    assertTrue(suggestions.all { it.confidence in 0.0..1.0 })
  }
}
