package net.vertexdezign.vdt

import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.model.RcrCrop
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The `realisticCropRotation.json` channel (FS25_RealisticCropRotation,
 * `src/integrations/RealisticCropRotation.lua`).
 *
 * One real capture, `examples/json/realisticCropRotation/realisticCropRotation_client.json` (a German
 * game on a multiplayer client, a fresh farm: plans, risk and every next-step status, but no harvest yet,
 * so no history, outbreak or treatment). What it lacks is decoded inline below; what is worth pinning there is the tolerance: a
 * bare field with no plan must decode with empty lists and nulls, not zeroes and placeholder crops.
 */
class RealisticCropRotationModelTest {
  private fun example(name: String): String {
    var dir: File? = File(".").absoluteFile
    while (dir != null) {
      val candidate = File(dir, "examples/json/realisticCropRotation/$name")
      if (candidate.exists()) return candidate.readText()
      dir = dir.parentFile
    }
    error("Could not locate examples/json/realisticCropRotation/$name from ${File(".").absolutePath}")
  }

  @Test
  fun decodesTheClientCapture() {
    val data = VdtParser.parseRealisticCropRotation(example("realisticCropRotation_client.json"))
    assertEquals("1", data.version)
    assertEquals(listOf(13, 35, 43, 47, 48, 49, 50, 68), data.fields.map { it.id })
    assertTrue(data.crops.size > 20, "the plan editor's catalogue came along")
    assertEquals(listOf("OILSEEDRADISH", "FLOWERINGCATCHCROP"), data.coverCrops.map { it.name })

    // A graded four-year plan with a cover plan whose empty slots are kept, slot for slot.
    val f13 = assertNotNull(data.field(13))
    assertEquals("EXCELLENT", f13.scoreStatus)
    assertEquals(100, f13.score)
    assertEquals(listOf("POTATO", "WINTERBARLEY", "ONION", "TRITICALE"), f13.plan.map { it.name })
    assertEquals(listOf(false, true, true, false), f13.coverPlan.map { it.isEmpty })
    assertEquals("Winterweizen", f13.crop?.title, "titles are the game's, in its language")

    // The standing crop's next step, out of the plan.
    val f35 = assertNotNull(data.field(35))
    assertEquals("OK", f35.nextStep?.status)
    assertEquals("WHEAT", f35.nextStep?.crop?.name)
    assertEquals(2, f35.nextStep?.year)
    assertEquals(1, f35.risk?.band)
    assertEquals("RUST", f35.risk?.group)

    // A standing crop the plan has no slot for: no next step, the crop it would follow instead.
    val f49 = assertNotNull(data.field(49))
    assertEquals("CROP_NOT_IN_PLAN", f49.nextStep?.status)
    assertEquals("BARLEY", f49.nextStep?.after?.name)
    assertNull(f49.nextStep?.crop)
    assertEquals(listOf(true, true, true, false), f49.coverPlan.map { it.isEmpty })

    // A bare field without a plan: the planner's own reason, from the history path.
    val f47 = assertNotNull(data.field(47))
    assertNull(f47.crop)
    assertTrue(f47.plan.isEmpty())
    assertEquals("NONE", f47.scoreStatus)
    assertEquals("NO_PLAN", f47.nextStep?.status)
    assertEquals(true, f47.nextStep?.fromHistory)

    // Grass with no plan: a crop, no pathogen to speak of, and the grass as what a plan would follow.
    val f48 = assertNotNull(data.field(48))
    assertEquals(0, f48.risk?.band)
    assertEquals("NO_PLAN", f48.nextStep?.status)
    assertEquals("GRASS", f48.nextStep?.after?.name)
    assertFalse(f48.nextStep?.fromHistory ?: true)
    assertTrue(data.fields.all { it.history.isEmpty() && it.outbreaks.isEmpty() && it.treatment == null })
  }

  private val sample =
    """
    {
      "version": "1",
      "fields": [
        {
          "id": 12, "name": "Field 12", "areaHa": 4.57,
          "crop": { "name": "WHEAT", "title": "Wheat", "family": "CEREAL" },
          "history": [ { "name": "CANOLA", "title": "Canola", "family": "OILSEED" } ],
          "plan": [ { "name": "WHEAT", "title": "Wheat", "family": "CEREAL" },
                    { "name": "CANOLA", "title": "Canola", "family": "OILSEED" },
                    { "name": "__FALLOW", "title": "Fallow", "family": "FALLOW" },
                    { "name": "" } ],
          "scoreStatus": "GOOD", "score": 72, "plannedResidue": 50,
          "nextStep": { "status": "OK", "crop": { "name": "CANOLA", "title": "Canola", "family": "OILSEED" },
                        "year": 2, "conflict": { "kind": "DISEASE", "label": "Sclerotinia",
                                                 "yearsRemaining": 1, "minInterval": 3 } },
          "outbreaks": [ { "group": "SEPTORIA", "title": "Septoria", "severity": 62, "treatment": "FUNGICIDE" } ],
          "risk": { "band": 2, "group": "SEPTORIA", "title": "Septoria" },
          "treatment": { "fungicide": 95, "nematicide": 0 }
        },
        { "id": 13, "name": "Field 13", "scoreStatus": "NONE", "fallowYear": true,
          "nextStep": { "status": "NO_PLAN", "fromHistory": true } }
      ],
      "crops": [ { "name": "__FALLOW", "title": "Fallow", "family": "FALLOW" },
                 { "name": "WHEAT", "title": "Wheat", "family": "CEREAL" } ],
      "coverCrops": [ { "name": "OILSEEDRADISH", "title": "Oilseed radish", "family": "COVER" } ]
    }
    """.trimIndent()

  @Test
  fun decodesAPlannedDiseasedField() {
    val data = VdtParser.parseRealisticCropRotation(sample)
    val field = assertNotNull(data.field(12))
    assertEquals(4.57f, field.areaHa)
    assertEquals("WHEAT", field.crop?.name)
    assertEquals(4, field.plan.size)
    assertTrue(field.plan[2].isFallow)
    assertTrue(field.plan[3].isEmpty)
    assertEquals(72, field.score)
    val step = assertNotNull(field.nextStep)
    assertEquals(2, step.year)
    assertFalse(step.fromHistory)
    assertEquals("DISEASE", step.conflict?.kind)
    assertEquals(62, field.outbreaks.single().severity)
    assertEquals(95, field.treatment?.fungicide)
    assertNull(field.treatment?.nematicidePeriods)
    assertEquals(RcrCrop.FAMILY_COVER, data.coverCrops.single().family)
  }

  @Test
  fun aBareUnplannedFieldDecodesToEmptiesAndNulls() {
    val field = assertNotNull(VdtParser.parseRealisticCropRotation(sample).field(13))
    assertNull(field.crop)
    assertTrue(field.fallowYear)
    assertTrue(field.plan.isEmpty())
    assertTrue(field.history.isEmpty())
    assertNull(field.score)
    assertNull(field.risk)
    assertTrue(field.outbreaks.isEmpty())
    assertEquals("NO_PLAN", field.nextStep?.status)
  }

  @Test
  fun fieldsSharingAPlanShareAKey() {
    val data = VdtParser.parseRealisticCropRotation(sample)
    val planned = assertNotNull(data.field(12))
    assertEquals(planned.planKey, planned.copy(id = 99, crop = null).planKey)
    assertTrue(planned.planKey != assertNotNull(data.field(13)).planKey)
  }

  @Test
  fun ridesTheServerMessageDiscriminatorAndCarriesTheNotInstalledNull() {
    val json = Json { encodeDefaults = false }
    val message: ServerMessage = ServerMessage.RealisticCropRotation(VdtParser.parseRealisticCropRotation(sample))
    val encoded = json.encodeToString(ServerMessage.serializer(), message)
    assertTrue(encoded.contains("\"type\":\"realisticCropRotation\""))
    assertEquals(message, json.decodeFromString(ServerMessage.serializer(), encoded))
    val absent = json.decodeFromString(
      ServerMessage.serializer(),
      json.encodeToString(ServerMessage.serializer(), ServerMessage.RealisticCropRotation(null)),
    )
    assertNull((absent as ServerMessage.RealisticCropRotation).data)
  }

  @Test
  fun anEmptyChannelDecodes() {
    val data = VdtParser.parseRealisticCropRotation("""{ "version": "1" }""")
    assertTrue(data.fields.isEmpty())
    assertTrue(data.crops.isEmpty())
    assertNull(data.field(1))
  }
}
