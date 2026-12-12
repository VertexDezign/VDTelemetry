package net.vertexdezign.vdt.app.panels

import net.vertexdezign.vdt.app.i18n.en.English
import net.vertexdezign.vdt.model.MapData
import net.vertexdezign.vdt.model.MapField
import net.vertexdezign.vdt.model.RcrConflict
import net.vertexdezign.vdt.model.RcrCrop
import net.vertexdezign.vdt.model.RcrField
import net.vertexdezign.vdt.model.RcrNextStep
import net.vertexdezign.vdt.model.RcrOutbreak
import net.vertexdezign.vdt.model.RcrRisk
import net.vertexdezign.vdt.model.RealisticCropRotationData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** FS25_RealisticCropRotation in the Crop Rotation app, the Fields app and the popup. */
class RealisticRotationModelTest {
  private val wheat = RcrCrop("WHEAT", "Wheat", "CEREAL")
  private val canola = RcrCrop("CANOLA", "Canola", "OILSEED")
  private val fallow = RcrCrop("__FALLOW", "Fallow", RcrCrop.FAMILY_FALLOW)
  private val empty = RcrCrop()
  private val plan = listOf(wheat, canola, fallow, empty)

  private fun field(id: Int, plan: List<RcrCrop> = emptyList(), area: Float = 2f) = RcrField(
    id = id,
    name = "Field $id",
    areaHa = area,
    plan = plan,
    scoreStatus = if (plan.isEmpty()) "NONE" else "GOOD",
    score = if (plan.isEmpty()) null else 72,
  )

  @Test
  fun fieldsOnOnePlanAreOneGroupAndTheUnplannedComeLast() {
    val data =
      RealisticCropRotationData(
        fields = listOf(
          field(1),
          field(2, plan, 3f),
          field(3, plan, 1.5f),
          field(4, listOf(canola, wheat, empty, empty)),
        ),
      )
    val groups = rotationGroups(data)
    assertEquals(listOf(listOf(2, 3), listOf(4), listOf(1)), groups.map { g -> g.fields.map { it.id } })
    assertEquals(4.5f, groups.first().areaHa)
    assertTrue(!groups.last().planned)
  }

  @Test
  fun theGradeIsAWordFirstAndTheNumberSecond() {
    assertEquals("Good · 72", gradeLabel(English, field(1, plan)))
    assertEquals("No plan", gradeLabel(English, field(1)))
    assertEquals("Incomplete", gradeLabel(English, field(1).copy(scoreStatus = "INCOMPLETE")))
    // A plan the mod gave no grade for is not "No plan".
    assertEquals("No grade", gradeLabel(English, field(1, plan).copy(scoreStatus = null)))
    assertEquals("No plan", gradeLabel(English, field(1).copy(scoreStatus = null)))
  }

  @Test
  fun aPlanThePlannerGaveNoAnswerForIsNotAMissingPlan() {
    assertEquals(English.realisticRotation.adviceUnavailable, adviceFor(English, field(1, plan)).text)
    assertEquals(English.realisticRotation.noPlan, adviceFor(English, field(1)).text)
  }

  @Test
  fun aStandingCropInAPlanTooShortToWalkIsIncompleteWithTheFamilyTip() {
    val short = field(1, listOf(canola, empty, empty, empty))
      .copy(crop = canola, nextStep = RcrNextStep("INCOMPLETE_SHORT", after = canola))
    val advice = adviceFor(English, short)
    assertEquals(AdviceTone.Warning, advice.tone)
    assertTrue(advice.text.startsWith(English.realisticRotation.planIncomplete), advice.text)
    assertTrue(advice.text.endsWith(English.realisticRotation.familyTip("OILSEED")), advice.text)
  }

  @Test
  fun anOutbreakOutranksEverythingElseOnTheCard() {
    val f = field(1, plan).copy(
      fallowYear = true,
      outbreaks = listOf(
        RcrOutbreak("RUST", "Rust", 30, "FUNGICIDE"),
        RcrOutbreak("TAKEALL", "Take-all", 55, "NONE"),
      ),
    )
    val advice = adviceFor(English, f)
    assertEquals(AdviceTone.Danger, advice.tone)
    assertTrue(advice.text.startsWith("Take-all at 55 %"), advice.text)
    assertTrue("only rotation" in advice.text, "take-all has no product: say so")
  }

  @Test
  fun aFallowYearIsReady() {
    assertEquals(AdviceTone.Ready, adviceFor(English, field(1, plan).copy(fallowYear = true)).tone)
  }

  @Test
  fun aConflictingNextCropIsAWarningThatSaysWhatReturnsTooSoon() {
    val f = field(1, plan).copy(
      crop = wheat,
      nextStep = RcrNextStep("OK", crop = wheat, year = 2, conflict = RcrConflict("FAMILY", "Cereal", 1, 2)),
      risk = RcrRisk(3, "SEPTORIA", "Septoria"),
    )
    val advice = adviceFor(English, f)
    assertEquals(AdviceTone.Warning, advice.tone)
    assertTrue(
      advice.text.startsWith("Wheat brings Cereal back too soon — 1 more year needed (at least 2)."),
      advice.text,
    )
    assertTrue(advice.text.endsWith("Septoria pressure is high."), "the pressure tip rides along")
  }

  @Test
  fun aNextStepFromHistoryNamesWhatItFollows() {
    val f = field(
      1,
      plan,
    ).copy(nextStep = RcrNextStep("OK", crop = canola, year = 2, fromHistory = true, after = wheat))
    assertEquals("After Wheat comes Canola.", adviceFor(English, f).text)
    val toFallow = field(1, plan).copy(nextStep = RcrNextStep("OK", crop = fallow, year = 3))
    assertEquals("Next: a fallow year (year 3).", adviceFor(English, toFallow).text)
  }

  @Test
  fun thePlannersReasonsBecomeSentences() {
    val noHistory = field(1, plan).copy(nextStep = RcrNextStep("NO_HISTORY", fromHistory = true))
    assertEquals(AdviceTone.Neutral, adviceFor(English, noHistory).tone)
    val notAligned = field(1, plan).copy(nextStep = RcrNextStep("NOT_ALIGNED", fromHistory = true, after = canola))
    assertEquals("Canola, the last crop, is not in the plan.", adviceFor(English, notAligned).text)
    assertEquals(
      AdviceTone.Warning,
      adviceFor(English, field(1, plan).copy(nextStep = RcrNextStep("INCOMPLETE_GAP"))).tone,
    )
  }

  @Test
  fun aStandingCropThePlanDoesNotContinueGetsTheFamilyTip() {
    val notInPlan = field(1, plan).copy(crop = canola, nextStep = RcrNextStep("CROP_NOT_IN_PLAN", after = canola))
    val advice = adviceFor(English, notInPlan)
    assertEquals(AdviceTone.Neutral, advice.tone)
    assertTrue(advice.text.startsWith("Canola is not in this field's plan"), advice.text)
    assertTrue(advice.text.endsWith(English.realisticRotation.familyTip("OILSEED")), advice.text)

    val grass = RcrCrop("GRASS", "Grass", "FORAGE")
    val unplanned = field(1).copy(crop = grass, nextStep = RcrNextStep("NO_PLAN", after = grass))
    assertEquals(
      "No plan for this field. " + English.realisticRotation.familyTip("FORAGE"),
      adviceFor(English, unplanned).text,
    )

    // From the history (a bare field), the newest entry is not a standing crop: no tip.
    val bare = field(1).copy(nextStep = RcrNextStep("NO_PLAN", fromHistory = true, after = canola))
    assertEquals("No plan for this field.", adviceFor(English, bare).text)
  }

  @Test
  fun theFieldsRowWearsAnOutbreakOrAHighRiskAsAWord() {
    val map =
      MapData(
        fields = listOf(
          MapField(id = 7, farmlandId = 7, ownerFarmId = 1),
          MapField(id = 8, farmlandId = 8, ownerFarmId = 1),
        ),
      )
    val data = RealisticCropRotationData(
      fields = listOf(
        field(7).copy(outbreaks = listOf(RcrOutbreak("SEPTORIA", "Septoria", 40, "FUNGICIDE"))),
        field(8).copy(risk = RcrRisk(2, "RUST", "Rust")),
      ),
    )
    val rows = fieldRows(map, null, null, null, null, playerFarmId = 1, realistic = data)
    assertTrue("SEPTORIA OUTBREAK" in fieldBadges(English, rows[0]))
    assertTrue("MODERATE DISEASE RISK" in fieldBadges(English, rows[1]))
    // A plain row from a farm without the mod keeps its badges as they were.
    val plain = fieldRows(map, null, null, null, null, playerFarmId = 1)
    assertTrue(plain.all { it.realistic == null })
  }

  @Test
  fun theOneLineSummaryPrefersTheOutbreak() {
    assertEquals("Good · 72", rotationSummary(English, field(1, plan)))
    assertEquals(
      "Rust outbreak",
      rotationSummary(English, field(1, plan).copy(outbreaks = listOf(RcrOutbreak("RUST", "Rust", 30, "FUNGICIDE")))),
    )
  }
}
