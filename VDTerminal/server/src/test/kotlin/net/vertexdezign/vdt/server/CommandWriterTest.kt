package net.vertexdezign.vdt.server

import net.vertexdezign.vdt.AutoDriveSlot
import net.vertexdezign.vdt.BalePart
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.CruiseAction
import net.vertexdezign.vdt.HarvesterAction
import net.vertexdezign.vdt.HarvesterAssist
import net.vertexdezign.vdt.InvoiceLineInput
import net.vertexdezign.vdt.OutputMode
import net.vertexdezign.vdt.TaskInput
import net.vertexdezign.vdt.TirePressureScope
import net.vertexdezign.vdt.model.AutoDriveMode
import net.vertexdezign.vdt.model.BaleUnloadAction
import net.vertexdezign.vdt.model.HarvesterStrategy
import java.nio.file.Files
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommandWriterTest {
  @Test
  fun `a closed writer leaves the file to its successor`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val old = CommandWriter(path)
    old.submit(ClientMessage.SetMotorState(on = true))
    old.close()
    // The restarted server's writer seeds from the file; nothing the old one is still asked to send
    // may land after that, or both would hand the mod the same id.
    val next = CommandWriter(path)
    old.submit(ClientMessage.SetMotorState(on = false))
    next.submit(ClientMessage.SetMotorState(on = false))
    val ids = Regex("""id="(\d+)"""").findAll(path.readText()).map { it.groupValues[1] }.toList()
    assertEquals(listOf("2"), ids)
  }

  @Test
  fun `writes a finite cruise speed`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    CommandWriter(path).submit(ClientMessage.SetCruiseControl(CruiseAction.SET_SPEED, speed = 15.5f))
    assertTrue(path.readText().contains("""type="setCruiseControl" action="setSpeed" speed="15.5""""))
  }

  @Test
  fun `speed-less cruise actions are unaffected`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetCruiseControl(CruiseAction.ENABLE))
    writer.submit(ClientMessage.SetCruiseControl(CruiseAction.DISABLE))
    assertEquals(2, Regex("<command ").findAll(path.readText()).count())
  }

  @Test
  fun `writes the steering assist commands`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetGpsSteering(true))
    writer.submit(ClientMessage.SetGpsLinesVisible(false))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setGpsSteering" on="true""""), xml)
    assertTrue(xml.contains("""type="setGpsLinesVisible" on="false""""), xml)
  }

  @Test
  fun `writes the AutoDrive commands, the marker under its own attribute and its name escaped`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetAutoDriveActive(true))
    writer.submit(ClientMessage.SetAutoDriveMode(AutoDriveMode.PICKUP_AND_DELIVER))
    writer.submit(ClientMessage.SetAutoDriveTarget(AutoDriveSlot.UNLOAD, 12, "Silo \"North\" & Co"))
    writer.submit(ClientMessage.SetAutoDriveFillType("WHEAT"))
    writer.submit(ClientMessage.SetAutoDriveLoops(5))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setAutoDriveActive" active="true""""), xml)
    assertTrue(xml.contains("""type="setAutoDriveMode" mode="PICKUP_AND_DELIVER""""), xml)
    // `markerId`, never a second `id` on the element, which would make the whole file unreadable.
    assertTrue(
      xml.contains("""type="setAutoDriveTarget" slot="unload" markerId="12" name="Silo &quot;North&quot; &amp; Co""""),
      xml,
    )
    assertTrue(xml.contains("""type="setAutoDriveFillType" fillType="WHEAT""""), xml)
    assertTrue(xml.contains("""type="setAutoDriveLoops" loops="5""""), xml)
  }

  @Test
  fun `writes the harvester settings, a profile's name escaped`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetHarvesterParameter(ControlTarget.VEHICLE, "rotor", 65))
    writer.submit(ClientMessage.TuneHarvester(ControlTarget.VEHICLE, HarvesterAction.PREVIOUS_CROP))
    writer.submit(ClientMessage.SetHarvesterStrategy(ControlTarget.VEHICLE, HarvesterStrategy.THROUGHPUT))
    writer.submit(ClientMessage.SetHarvesterAssist(ControlTarget.VEHICLE, HarvesterAssist.ANTI_SLUG, on = true))
    writer.submit(ClientMessage.SetHarvesterReversing(ControlTarget.VEHICLE, on = true))
    writer.submit(ClientMessage.LoadHarvesterProfile(ControlTarget.BACK, "1234_277"))
    writer.submit(ClientMessage.SaveHarvesterProfile(ControlTarget.VEHICLE, "Wet & \"late\""))
    writer.submit(ClientMessage.DeleteHarvesterProfile("1234_277"))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setHarvesterParameter" target="vehicle" parameter="rotor" value="65""""), xml)
    assertTrue(xml.contains("""type="tuneHarvester" target="vehicle" action="previousCrop""""), xml)
    assertTrue(xml.contains("""type="setHarvesterStrategy" target="vehicle" strategy="throughput""""), xml)
    assertTrue(xml.contains("""type="setHarvesterAssist" target="vehicle" assist="antiSlug" on="true""""), xml)
    assertTrue(xml.contains("""type="setHarvesterReversing" target="vehicle" on="true""""), xml)
    assertTrue(xml.contains("""type="loadHarvesterProfile" target="back" profileId="1234_277""""), xml)
    assertTrue(xml.contains("""type="saveHarvesterProfile" target="vehicle" name="Wet &amp; &quot;late&quot;""""), xml)
    assertTrue(xml.contains("""type="deleteHarvesterProfile" profileId="1234_277""""), xml)
  }

  @Test
  fun `writes the speed sync as an absolute state`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    CommandWriter(path).submit(ClientMessage.SetSpeedSync(active = true))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setSpeedSync" active="true""""), xml)
  }

  @Test
  fun `writes the tyre pressure as a scope and an absolute mode`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    CommandWriter(path).submit(ClientMessage.SetTirePressure(TirePressureScope.IMPLEMENTS, road = false))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setTirePressure" scope="implements" road="false""""), xml)
  }

  @Test
  fun `writes complete and delete task commands with their ids`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.CompleteTask("group-1", "task-1"))
    writer.submit(ClientMessage.DeleteTask("group-1", "task-2"))
    val xml = path.readText()
    assertTrue(xml.contains("""type="completeTask" groupId="group-1" taskId="task-1""""), xml)
    assertTrue(xml.contains("""type="deleteTask" groupId="group-1" taskId="task-2""""), xml)
  }

  @Test
  fun `writes the precision farming rate commands as absolute values`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetSprayAmountAuto(false))
    // The step is the target, not an increment: a `+` tap sends the value it computed from what it
    // rendered, so a dropped or doubled command settles back rather than drifting the rate.
    writer.submit(ClientMessage.SetSprayAmountStep(4))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setSprayAmountAuto" auto="false""""), xml)
    assertTrue(xml.contains("""type="setSprayAmountStep" step="4""""), xml)
  }

  @Test
  fun `writes the ground-layer subscription as a comma-separated set`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetMapLayers(listOf("crops", "growth")))
    assertTrue(path.readText().contains("type=\"setMapLayers\" ids=\"crops,growth\""), path.readText())

    // The empty set is the "nobody is looking" state, not a missing attribute -- the mod parses it as
    // an explicit "sweep nothing".
    writer.submit(ClientMessage.SetMapLayers(emptyList()))
    assertTrue(path.readText().contains("type=\"setMapLayers\" ids=\"\""), path.readText())
  }

  @Test
  fun `writes crop rotation slot edits with int attributes`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetRotationCrop(rotationIndex = 2, slot = 3, state = 5))
    writer.submit(ClientMessage.SetRotationCatchCrop(rotationIndex = 2, slot = 3, catchCropState = 1))
    writer.submit(ClientMessage.RemoveRotationSlot(rotationIndex = 2))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setRotationCrop" rotationIndex="2" slot="3" state="5""""), xml)
    assertTrue(xml.contains("""type="setRotationCatchCrop" rotationIndex="2" slot="3" catchCropState="1""""), xml)
    assertTrue(xml.contains("""type="removeRotationSlot" rotationIndex="2""""), xml)
  }

  @Test
  fun `writes a biogas plant's setpoints, and leaves a missing separator off`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(
      ClientMessage.SetBgaSettings("bga-1", 40, silage = 5400, liquid = 4000, agitator = 90, recirculation = 10),
    )
    writer.submit(ClientMessage.SetBgaSettings("bga-1", 42, 0, 0, 0, 0, separator = 1200))
    val xml = path.readText()
    assertTrue(
      xml.contains(
        """type="setBgaSettings" constructionId="bga-1" temperature="40" silage="5400" liquid="4000" """ +
          """agitator="90" recirculation="10"/>""",
      ),
      xml,
    )
    assertTrue(xml.contains("""recirculation="0" separator="1200"/>"""), xml)
  }

  @Test
  fun `writes production control commands`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetProductionEnabled("biogas-1", "mist", enabled = false))
    writer.submit(ClientMessage.SetProductionOutputMode("biogas-1", "FERMENTERMANURE", OutputMode.AUTO_DELIVER))
    val xml = path.readText()
    assertTrue(
      xml.contains("""type="setProductionEnabled" pointId="biogas-1" productionId="mist" enabled="false""""),
      xml,
    )
    assertTrue(
      xml.contains(
        """type="setProductionOutputMode" pointId="biogas-1" fillType="FERMENTERMANURE" mode="autoDeliver"""",
      ),
      xml,
    )
  }

  @Test
  fun `writes an object-storage unload command with escaped title`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    CommandWriter(path).submit(
      ClientMessage.UnloadObjectStorage("barn-1", index = 2, title = "Round bale <Straw>", amount = 10),
    )
    val xml = path.readText()
    assertTrue(
      xml.contains(
        """type="unloadObjectStorage" storageId="barn-1" index="2" title="Round bale &lt;Straw&gt;" amount="10"""",
      ),
      xml,
    )
  }

  @Test
  fun `writes the realistic crop rotation plan edits with the attributes the mod parses`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetRealisticRotationSlot(farmlandId = 12, year = 3, crop = "__FALLOW"))
    writer.submit(ClientMessage.SetRealisticRotationSlot(farmlandId = 12, year = 1, crop = "", cover = true))
    writer.submit(ClientMessage.ClearRealisticRotation(farmlandId = 12))
    val xml = path.readText()
    assertTrue(
      xml.contains("""type="setRealisticRotationSlot" farmlandId="12" year="3" crop="__FALLOW" cover="false""""),
    )
    assertTrue(xml.contains("""type="setRealisticRotationSlot" farmlandId="12" year="1" crop="" cover="true""""))
    assertTrue(xml.contains("""type="clearRealisticRotation" farmlandId="12""""))
  }

  @Test
  fun `drops characters XML cannot carry, so one bad value cannot sink the whole file`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.ClearRealisticRotation(farmlandId = 12))
    // A control character, a lone surrogate, and a real astral character that must survive.
    writer.submit(ClientMessage.SetRealisticRotationSlot(farmlandId = 12, year = 1, crop = "WH\u0001EAT\uD800"))
    writer.submit(ClientMessage.CreateRotation("Mais \uD83C\uDF3D"))
    val xml = path.readText()

    // The file is what the mod's loader needs above all: well-formed, every command in it readable.
    val doc = javax.xml.parsers.DocumentBuilderFactory
      .newInstance()
      .newDocumentBuilder()
      .parse(path.toFile())
    assertEquals(3, doc.getElementsByTagName("command").length)
    assertTrue(xml.contains("""crop="WHEAT""""), xml)
    assertTrue(xml.contains("name=\"Mais \uD83C\uDF3D\""), xml)
  }

  @Test
  fun `xml-escapes the rotation name`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    CommandWriter(path).submit(ClientMessage.CreateRotation("""Heavy & "wet" <soil>"""))
    val xml = path.readText()
    assertTrue(xml.contains("""name="Heavy &amp; &quot;wet&quot; &lt;soil&gt;""""), xml)
    assertFalse(xml.contains("Heavy & "), "the raw ampersand must not survive: $xml")
  }

  @Test
  fun `xml-escapes user text in task commands`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    // A detail with all five special chars would otherwise produce a file the mod's XMLFile.load
    // rejects (silently dropping the command).
    CommandWriter(path).submit(ClientMessage.CreateTask("g&1", TaskInput(detail = """A & B <tag> "q" 'x'""")))
    val xml = path.readText()
    assertTrue(xml.contains("""detail="A &amp; B &lt;tag&gt; &quot;q&quot; &apos;x&apos;""""), xml)
    assertTrue(xml.contains("""groupId="g&amp;1""""), xml)
    assertFalse(xml.contains("A & B"), "the raw ampersand must not survive: $xml")
  }

  @Test
  fun `writes the id-addressed invoice commands`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.PayInvoice(7))
    writer.submit(ClientMessage.CancelInvoice(8))
    writer.submit(ClientMessage.ValidateProposal(9))
    writer.submit(ClientMessage.RefuseProposal(10))
    val xml = path.readText()
    assertTrue(xml.contains("""type="payInvoice" invoiceId="7""""), xml)
    assertTrue(xml.contains("""type="cancelInvoice" invoiceId="8""""), xml)
    assertTrue(xml.contains("""type="validateProposal" invoiceId="9""""), xml)
    assertTrue(xml.contains("""type="refuseProposal" invoiceId="10""""), xml)
  }

  @Test
  fun `writes createInvoice as an element with child lines`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    // The only command in the channel that carries a list, and so the only one that is not
    // self-closing. The mod reads the children off its own key.
    CommandWriter(path).submit(
      ClientMessage.CreateInvoice(
        farmId = 2,
        lines =
        listOf(
          InvoiceLineInput(workTypeId = 2, quantity = 3.5, fieldId = 12, note = "north field"),
          InvoiceLineInput(workTypeId = 44, quantity = 2.0, price = 1320.0, discount = 0.1),
        ),
      ),
    )
    val xml = path.readText()
    assertTrue(xml.contains("""type="createInvoice" farmId="2" proposal="false">"""), xml)
    assertTrue(xml.contains("""<line workTypeId="2" quantity="3.5" fieldId="12" note="north field"/>"""), xml)
    assertTrue(xml.contains("""<line workTypeId="44" quantity="2" price="1320" discount="0.1"/>"""), xml)
    assertTrue(xml.contains("</command>"), xml)
  }

  @Test
  fun `omits the optional line attributes rather than sending zeros`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    // An absent price means "use the catalogue's", which is not the same as a price of 0 — the mod
    // reads the difference, so the writer must not flatten it.
    CommandWriter(path).submit(
      ClientMessage.CreateInvoice(farmId = 3, lines = listOf(InvoiceLineInput(workTypeId = 2, quantity = 1.0))),
    )
    val xml = path.readText()
    assertTrue(xml.contains("""<line workTypeId="2" quantity="1"/>"""), xml)
  }

  @Test
  fun `writes a large litre quantity as plain digits`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    // Double.toString() would render this as 1.0E7, which the engine's XML float reader would not
    // read back as ten million litres.
    CommandWriter(path).submit(
      ClientMessage.CreateInvoice(farmId = 2, lines = listOf(InvoiceLineInput(workTypeId = 53, quantity = 1.0e7))),
    )
    val xml = path.readText()
    assertTrue(xml.contains("""quantity="10000000""""), xml)
    assertFalse(xml.contains("E7"), "scientific notation must not reach the mod: $xml")
  }

  @Test
  fun `xml-escapes an invoice line note`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    // The one user-typed value on the whole command.
    CommandWriter(path).submit(
      ClientMessage.CreateInvoice(
        farmId = 2,
        lines = listOf(InvoiceLineInput(workTypeId = 2, quantity = 1.0, note = """A & B <tag> "q"""")),
      ),
    )
    val xml = path.readText()
    assertTrue(xml.contains("""note="A &amp; B &lt;tag&gt; &quot;q&quot;""""), xml)
    assertFalse(xml.contains("A & B"), "the raw ampersand must not survive: $xml")
  }

  @Test
  fun `seeds the next id past a createInvoice without tripping over its line attributes`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    CommandWriter(path).submit(
      ClientMessage.CreateInvoice(
        farmId = 2,
        // fieldId/workTypeId end in `Id="..."` with a capital I, so the id-seeding regex cannot
        // mistake one for a command id -- which would otherwise jump the counter to a field number.
        lines = listOf(InvoiceLineInput(workTypeId = 99, quantity = 1.0, fieldId = 4242)),
      ),
    )
    // A fresh writer over the same file re-seeds from the highest command id, which is 1.
    CommandWriter(path).submit(ClientMessage.PayInvoice(1))
    val xml = path.readText()
    assertTrue(xml.contains("""<command id="2" type="payInvoice""""), xml)
  }

  @Test
  fun `writes the machine commands with the attributes the mod parses`() {
    // The attribute names are the contract with the mod's own parse, and a typo fails *silently*
    // there: `xml:getString(key.."#target")` on a misspelled attribute returns nil, the resolver
    // finds nothing, and the command is dropped without a word.
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.SetPipeState(ControlTarget.BACK, state = 2))
    writer.submit(ClientMessage.SetCoverState(ControlTarget.BACK, state = 0))
    writer.submit(ClientMessage.SetTipSide(ControlTarget.BACK, side = 3))
    writer.submit(ClientMessage.SetWorkMode(ControlTarget.SELECTED, mode = 2))
    writer.submit(ClientMessage.SetDischarging(ControlTarget.VEHICLE, on = true))
    // The fourth token (#120). The mod matches it as a literal string in TargetResolver and in
    // ImplementControl's vdAI table, so it fails the same silent way if the spelling drifts.
    writer.submit(ClientMessage.SetLowered(ControlTarget.SELECTED, on = true))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setPipeState" target="back" state="2""""), xml)
    assertTrue(xml.contains("""type="setCoverState" target="back" state="0""""), xml)
    assertTrue(xml.contains("""type="setTipSide" target="back" side="3""""), xml)
    assertTrue(xml.contains("""type="setWorkMode" target="selected" mode="2""""), xml)
    assertTrue(xml.contains("""type="setDischarging" target="vehicle" on="true""""), xml)
    assertTrue(xml.contains("""type="setLowered" target="selected" on="true""""), xml)
  }

  @Test
  fun `writes the baler commands with the attributes the mod parses`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    writer.submit(ClientMessage.ResetBaleCounter(ControlTarget.BACK))
    writer.submit(ClientMessage.SetBaleType(ControlTarget.BACK, index = 3))
    writer.submit(ClientMessage.SetBaleAutoDrop(ControlTarget.SELECTED, BalePart.WRAPPER, on = false))
    writer.submit(ClientMessage.UnloadBale(ControlTarget.VEHICLE, BaleUnloadAction.UNLOAD_UNFINISHED))
    writer.submit(ClientMessage.DropWrappedBale(ControlTarget.BACK))
    val xml = path.readText()
    assertTrue(xml.contains("""type="resetBaleCounter" target="back"/>"""), xml)
    assertTrue(xml.contains("""type="setBaleType" target="back" index="3""""), xml)
    assertTrue(xml.contains("""type="setBaleAutoDrop" target="selected" part="wrapper" on="false""""), xml)
    // The mod compares this against its own `unload` verdict token for token.
    assertTrue(xml.contains("""type="unloadBale" target="vehicle" action="UNLOAD_UNFINISHED""""), xml)
    assertTrue(xml.contains("""type="dropWrappedBale" target="back"/>"""), xml)
  }

  @Test
  fun `writes the loader reference by node path, both ways`() {
    val path = Files.createTempDirectory("vdt-cmd").resolve("commands.xml")
    val writer = CommandWriter(path)
    // Tractor -> loader -> shovel: two levels down, which is why it is a path and not a target.
    writer.submit(ClientMessage.SetLoaderReference("0/0/0", on = true))
    writer.submit(ClientMessage.SetLoaderReference("0/0/0", on = false))
    val xml = path.readText()
    assertTrue(xml.contains("""type="setLoaderReference" node="0/0/0" on="true""""), xml)
    assertTrue(xml.contains("""type="setLoaderReference" node="0/0/0" on="false""""), xml)
  }
}
