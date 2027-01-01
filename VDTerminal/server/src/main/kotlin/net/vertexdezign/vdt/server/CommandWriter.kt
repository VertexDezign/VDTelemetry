package net.vertexdezign.vdt.server

import net.vertexdezign.vdt.ClientMessage
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText

/**
 * Writes app -> mod commands to `commands.xml` (a sibling of the telemetry file). The mod polls this
 * file via the engine `XMLFile.load` — it can only *read* files that way, since the FS25 Lua sandbox
 * restricts `io.open` to write mode. That's why the command channel is XML while telemetry is JSON.
 *
 * Each command gets a monotonically increasing id; the mod dedups by id and runs only ids greater
 * than the last it executed. We keep a small ring of recent commands in the file so a missed mod
 * poll doesn't drop intermediate commands, and write temp + atomic rename so the mod never reads a
 * torn file.
 *
 * Id lifetime tracks the file's lifetime. The mod deletes `commands.xml` at the start of every game
 * session (and zeroes its watermark); when [submit] then finds the file gone, it treats that as a
 * new session — resetting the id counter to 1 and dropping the stale ring (whose high ids would
 * otherwise replay against the mod's freshly-zeroed watermark). This also keeps ids from growing
 * without bound across sessions. On *server* startup (not per write) ids are seeded from the
 * existing file's max, so a server restart mid-session doesn't reissue ids the mod already ran.
 */
class CommandWriter(private val path: Path, private val ringSize: Int = 16) {
  private val log = LoggerFactory.getLogger(CommandWriter::class.java)

  private var nextId = seedNextId()

  // Rendered <command .../> elements, oldest first.
  private val ring = ArrayDeque<String>()

  private var closed = false

  /**
   * Hands the command file over: returns once no write of this writer is in flight, and every later
   * [submit] is dropped. A restarted server builds a new writer on the same file, which seeds its ids
   * from what is there — so an old write landing after that would reuse an id, and the mod, which
   * runs each id once, would skip whichever of the two it read second.
   */
  @Synchronized
  fun close() {
    closed = true
  }

  @Synchronized
  fun submit(message: ClientMessage) {
    if (closed) {
      log.info("Dropped command, this server has stopped: {}", message)
      return
    }
    // The mod deletes commands.xml at game start; if it's gone, this is a new session — restart ids
    // from 1 and drop the stale ring so its old high ids can't replay against the mod's zeroed
    // watermark. Also what keeps ids from growing without bound across sessions.
    if (!path.exists()) {
      nextId = 1
      ring.clear()
      log.info("Command file gone (new session) — resetting ids")
    }
    val id = nextId++
    ring.addLast(render(id, message))
    while (ring.size > ringSize) ring.removeFirst()
    write()
    log.info("Wrote command id={} {}", id, message)
  }

  private fun render(id: Int, message: ClientMessage): String = when (message) {
    // Tokens are fixed enum values and ids are ints, so the fixed-shape commands below need no
    // escaping. The TaskList commands do — they carry user-typed ids/detail — so those attribute
    // values go through esc() (the mod reads via XMLFile.load, which unescapes on its side).
    is ClientMessage.SetLight -> {
      """<command id="$id" type="setLight" light="${message.light.token}" on="${message.on}"/>"""
    }

    is ClientMessage.SetTurnLight -> {
      """<command id="$id" type="setTurnLight" state="${message.state.token}"/>"""
    }

    is ClientMessage.SetLowered -> {
      """<command id="$id" type="setLowered" target="${message.target.token}" on="${message.on}"/>"""
    }

    is ClientMessage.SetFolded -> {
      """<command id="$id" type="setFolded" target="${message.target.token}" on="${message.on}"/>"""
    }

    is ClientMessage.SetActivated -> {
      """<command id="$id" type="setActivated" target="${message.target.token}" on="${message.on}"/>"""
    }

    is ClientMessage.SetPipeState -> {
      """<command id="$id" type="setPipeState" target="${message.target.token}" state="${message.state}"/>"""
    }

    is ClientMessage.SetCoverState -> {
      """<command id="$id" type="setCoverState" target="${message.target.token}" state="${message.state}"/>"""
    }

    is ClientMessage.SetSwath -> {
      """<command id="$id" type="setSwath" target="${message.target.token}" on="${message.on}"/>"""
    }

    // The parameter and profile ids are the mod's own strings, the profile's name the player's.
    is ClientMessage.SetHarvesterParameter -> {
      """<command id="$id" type="setHarvesterParameter" target="${message.target.token}" """ +
        """parameter="${esc(message.parameter)}" value="${message.value}"/>"""
    }

    is ClientMessage.TuneHarvester -> {
      """<command id="$id" type="tuneHarvester" target="${message.target.token}" action="${message.action.token}"/>"""
    }

    is ClientMessage.SetHarvesterStrategy -> {
      """<command id="$id" type="setHarvesterStrategy" target="${message.target.token}" """ +
        """strategy="${message.strategy.token}"/>"""
    }

    is ClientMessage.SetHarvesterAssist -> {
      """<command id="$id" type="setHarvesterAssist" target="${message.target.token}" """ +
        """assist="${message.assist.token}" on="${message.on}"/>"""
    }

    is ClientMessage.SetHarvesterReversing -> {
      """<command id="$id" type="setHarvesterReversing" target="${message.target.token}" on="${message.on}"/>"""
    }

    is ClientMessage.LoadHarvesterProfile -> {
      """<command id="$id" type="loadHarvesterProfile" target="${message.target.token}" """ +
        """profileId="${esc(message.profileId)}"/>"""
    }

    is ClientMessage.SaveHarvesterProfile -> {
      """<command id="$id" type="saveHarvesterProfile" target="${message.target.token}" name="${esc(message.name)}"/>"""
    }

    is ClientMessage.DeleteHarvesterProfile -> {
      """<command id="$id" type="deleteHarvesterProfile" profileId="${esc(message.profileId)}"/>"""
    }

    is ClientMessage.SetWorkMode -> {
      """<command id="$id" type="setWorkMode" target="${message.target.token}" mode="${message.mode}"/>"""
    }

    is ClientMessage.ResetBaleCounter -> {
      """<command id="$id" type="resetBaleCounter" target="${message.target.token}"/>"""
    }

    is ClientMessage.SetBaleType -> {
      """<command id="$id" type="setBaleType" target="${message.target.token}" index="${message.index}"/>"""
    }

    is ClientMessage.SetBaleAutoDrop -> {
      """<command id="$id" type="setBaleAutoDrop" target="${message.target.token}" part="${message.part.token}" on="${message.on}"/>"""
    }

    // The action's enum name is the mod's token, exactly as the export spells it.
    is ClientMessage.UnloadBale -> {
      """<command id="$id" type="unloadBale" target="${message.target.token}" action="${message.action.name}"/>"""
    }

    is ClientMessage.DropWrappedBale -> {
      """<command id="$id" type="dropWrappedBale" target="${message.target.token}"/>"""
    }

    is ClientMessage.SetTipSide -> {
      """<command id="$id" type="setTipSide" target="${message.target.token}" side="${message.side}"/>"""
    }

    is ClientMessage.SetDischarging -> {
      """<command id="$id" type="setDischarging" target="${message.target.token}" on="${message.on}"/>"""
    }

    is ClientMessage.SetSelected -> {
      // `node` is a path the app built out of array indices, so in practice it is digits and
      // slashes -- but it is the one attribute here that arrives as free-form text over the
      // WebSocket rather than as an enum token, so it is escaped like the task ids are.
      val groupAttr = message.controlGroup?.let { " controlGroup=\"$it\"" } ?: ""
      """<command id="$id" type="setSelected" node="${esc(message.node)}"$groupAttr/>"""
    }

    // A node path like setSelected's, escaped for the same reason.
    is ClientMessage.SetLoaderReference -> {
      """<command id="$id" type="setLoaderReference" node="${esc(message.node)}" on="${message.on}"/>"""
    }

    is ClientMessage.SetMotorState -> {
      """<command id="$id" type="setMotorState" on="${message.on}"/>"""
    }

    is ClientMessage.SetSprayAmountAuto -> {
      """<command id="$id" type="setSprayAmountAuto" auto="${message.auto}"/>"""
    }

    is ClientMessage.SetSprayAmountStep -> {
      """<command id="$id" type="setSprayAmountStep" step="${message.step}"/>"""
    }

    is ClientMessage.SetCruiseControl -> {
      val speedAttr = message.speed?.let { " speed=\"$it\"" } ?: ""
      """<command id="$id" type="setCruiseControl" action="${message.action.token}"$speedAttr/>"""
    }

    is ClientMessage.SetSpeedSync -> {
      """<command id="$id" type="setSpeedSync" active="${message.active}"/>"""
    }

    is ClientMessage.SetTirePressure -> {
      """<command id="$id" type="setTirePressure" scope="${message.scope.token}" road="${message.road}"/>"""
    }

    is ClientMessage.SetAutoDriveActive -> {
      """<command id="$id" type="setAutoDriveActive" active="${message.active}"/>"""
    }

    is ClientMessage.SetAutoDriveMode -> {
      """<command id="$id" type="setAutoDriveMode" mode="${message.mode.name}"/>"""
    }

    // `markerId`, not `id`: that attribute is the command's own. The marker's name is a player's own
    // text, so it is escaped; it is compared against AutoDrive's list on arrival (see
    // ClientMessage.SetAutoDriveTarget).
    is ClientMessage.SetAutoDriveTarget -> {
      """<command id="$id" type="setAutoDriveTarget" slot="${message.slot.token}" markerId="${message.id}" """ +
        """name="${esc(message.name)}"/>"""
    }

    is ClientMessage.SetAutoDriveFillType -> {
      """<command id="$id" type="setAutoDriveFillType" fillType="${esc(message.fillType)}"/>"""
    }

    is ClientMessage.SetAutoDriveLoops -> {
      """<command id="$id" type="setAutoDriveLoops" loops="${message.loops}"/>"""
    }

    is ClientMessage.SetGpsLinesVisible -> {
      """<command id="$id" type="setGpsLinesVisible" on="${message.on}"/>"""
    }

    is ClientMessage.SetGpsSteering -> {
      """<command id="$id" type="setGpsSteering" on="${message.on}"/>"""
    }

    is ClientMessage.CompleteTask -> {
      """<command id="$id" type="completeTask" groupId="${esc(message.groupId)}" taskId="${esc(message.taskId)}"/>"""
    }

    is ClientMessage.DeleteTask -> {
      """<command id="$id" type="deleteTask" groupId="${esc(message.groupId)}" taskId="${esc(message.taskId)}"/>"""
    }

    is ClientMessage.CreateTask -> {
      """<command id="$id" type="createTask" groupId="${esc(message.groupId)}"${taskAttrs(message.task)}/>"""
    }

    is ClientMessage.EditTask -> {
      """<command id="$id" type="editTask" groupId="${esc(
        message.groupId,
      )}" taskId="${esc(message.taskId)}"${taskAttrs(message.task)}/>"""
    }

    // CropRotation writes. Only createRotation carries user text (name → escaped); the rest are ints.
    is ClientMessage.SetRotationCrop -> {
      """<command id="$id" type="setRotationCrop" rotationIndex="${message.rotationIndex}" slot="${message.slot}" state="${message.state}"/>"""
    }

    is ClientMessage.SetRotationCatchCrop -> {
      """<command id="$id" type="setRotationCatchCrop" rotationIndex="${message.rotationIndex}" slot="${message.slot}" catchCropState="${message.catchCropState}"/>"""
    }

    is ClientMessage.AddRotationSlot -> {
      """<command id="$id" type="addRotationSlot" rotationIndex="${message.rotationIndex}"/>"""
    }

    is ClientMessage.RemoveRotationSlot -> {
      """<command id="$id" type="removeRotationSlot" rotationIndex="${message.rotationIndex}"/>"""
    }

    is ClientMessage.CreateRotation -> {
      """<command id="$id" type="createRotation" name="${esc(message.name)}"/>"""
    }

    is ClientMessage.DeleteRotation -> {
      """<command id="$id" type="deleteRotation" rotationIndex="${message.rotationIndex}"/>"""
    }

    // RealisticCropRotation writes. The crop is the mod's own key, escaped like any text.
    is ClientMessage.SetRealisticRotationSlot -> {
      """<command id="$id" type="setRealisticRotationSlot" farmlandId="${message.farmlandId}" year="${message.year}" crop="${esc(
        message.crop,
      )}" cover="${message.cover}"/>"""
    }

    is ClientMessage.ClearRealisticRotation -> {
      """<command id="$id" type="clearRealisticRotation" farmlandId="${message.farmlandId}"/>"""
    }

    // Productions writes. pointId is a placeable uniqueId and fillType an internal name (escaped for
    // safety); productionId is likewise passed through esc(). enabled is a bool, mode a fixed token.
    is ClientMessage.SetProductionEnabled -> {
      """<command id="$id" type="setProductionEnabled" pointId="${esc(
        message.pointId,
      )}" productionId="${esc(message.productionId)}" enabled="${message.enabled}"/>"""
    }

    // constructionId is a placeable uniqueId (escaped); everything else is an int. The separator is
    // left off when the plant has none, which the mod reads as "leave it alone".
    is ClientMessage.SetBgaSettings -> {
      val separator = message.separator?.let { """ separator="$it"""" } ?: ""
      """<command id="$id" type="setBgaSettings" constructionId="${esc(message.constructionId)}" """ +
        """temperature="${message.temperature}" silage="${message.silage}" liquid="${message.liquid}" """ +
        """agitator="${message.agitator}" recirculation="${message.recirculation}"$separator/>"""
    }

    is ClientMessage.SetProductionOutputMode -> {
      """<command id="$id" type="setProductionOutputMode" pointId="${esc(
        message.pointId,
      )}" fillType="${esc(message.fillType)}" mode="${message.mode.token}"/>"""
    }

    // storageId is a placeable uniqueId and title the object dialog text (both escaped); index and
    // amount are ints.
    // The ground-layer subscription -- the union across connected dashboards, computed by
    // MapLayerSubscriptions. The ids come from the mod's own catalogue by way of the app, but they
    // are still mod-authored strings, so they go through esc() like any other non-fixed value.
    is ClientMessage.SetMapLayers -> {
      """<command id="$id" type="setMapLayers" ids="${esc(message.ids.joinToString(","))}"/>"""
    }

    // Contract actions: the id is the mission's network object id, an int, so no escaping needed.
    is ClientMessage.AcceptMission -> {
      """<command id="$id" type="acceptMission" missionId="${message.missionId}" lease="${message.lease}"/>"""
    }

    is ClientMessage.CancelMission -> {
      """<command id="$id" type="cancelMission" missionId="${message.missionId}"/>"""
    }

    is ClientMessage.DismissMission -> {
      """<command id="$id" type="dismissMission" missionId="${message.missionId}"/>"""
    }

    is ClientMessage.UnloadObjectStorage -> {
      """<command id="$id" type="unloadObjectStorage" storageId="${esc(
        message.storageId,
      )}" index="${message.index}" title="${esc(message.title)}" amount="${message.amount}"/>"""
    }

    // The target loan, a non-negative int (the type's own require), so no escaping needed. The mod
    // turns it into the delta ChangeLoanEvent wants, and clamps/refuses against the live farm.
    is ClientMessage.SetLoan -> {
      """<command id="$id" type="setLoan" amount="${message.amount}"/>"""
    }

    // Enhanced Loan System writes. All ints (positives by the types' own requires, and loanId is a
    // network object id), so nothing here needs escaping. Every bound is re-derived mod-side.
    is ClientMessage.TakeLoan -> {
      """<command id="$id" type="takeLoan" amount="${message.amount}" durationYears="${message.durationYears}"/>"""
    }

    is ClientMessage.RepayLoan -> {
      """<command id="$id" type="repayLoan" loanId="${message.loanId}" amount="${message.amount}"/>"""
    }

    // FS25_Invoices writes. The four id-addressed ones are a single int; the mod re-derives who may
    // do what from the live invoice, so nothing here needs to be trusted.
    is ClientMessage.PayInvoice -> {
      """<command id="$id" type="payInvoice" invoiceId="${message.invoiceId}"/>"""
    }

    is ClientMessage.CancelInvoice -> {
      """<command id="$id" type="cancelInvoice" invoiceId="${message.invoiceId}"/>"""
    }

    is ClientMessage.ValidateProposal -> {
      """<command id="$id" type="validateProposal" invoiceId="${message.invoiceId}"/>"""
    }

    is ClientMessage.RefuseProposal -> {
      """<command id="$id" type="refuseProposal" invoiceId="${message.invoiceId}"/>"""
    }

    // The one command with children, and so the only one rendered as an open/close pair rather than
    // a self-closing element. The mod's parse reads `<line/>` under its own key, so the nesting is
    // private to that command — the envelope reader never looks inside.
    is ClientMessage.CreateInvoice -> {
      renderCreateInvoice(id, message)
    }
  }

  /**
   * `createInvoice` with one `<line/>` per line item. `note` is the only user-typed value on the whole
   * command, so it is the only one escaped; everything else is a number the types already constrained.
   */
  private fun renderCreateInvoice(id: Int, message: ClientMessage.CreateInvoice): String = buildString {
    append("""<command id="$id" type="createInvoice" farmId="${message.farmId}" proposal="${message.proposal}">""")
    for (line in message.lines) {
      append("\n        <line")
      append(""" workTypeId="${line.workTypeId}"""")
      append(""" quantity="${num(line.quantity)}"""")
      line.price?.let { append(""" price="${num(it)}"""") }
      line.discount?.let { append(""" discount="${num(it)}"""") }
      line.fieldId?.let { append(""" fieldId="$it"""") }
      line.note?.takeIf { it.isNotBlank() }?.let { append(""" note="${esc(it)}"""") }
      append("/>")
    }
    append("\n    </command>")
  }

  /**
   * A double as plain digits. `Double.toString` switches to scientific notation past seven digits
   * (`1.0E7`), which the engine's XML reader would not parse back into the litre count somebody meant
   * — so this goes through BigDecimal, which also drops the `.0` off a whole number.
   */
  private fun num(value: Double): String = java.math.BigDecimal
    .valueOf(value)
    .stripTrailingZeros()
    .toPlainString()

  /** The shared `TaskInput` attributes for createTask / editTask (detail is user text → escaped). */
  private fun taskAttrs(task: net.vertexdezign.vdt.TaskInput): String =
    """ detail="${esc(task.detail)}" priority="${task.priority}" effort="${task.effort}"""" +
      """ recurMode="${task.recurMode}" n="${task.n}" month="${task.month}""""

  /**
   * XML-escape an attribute value. `&` first so the entities it introduces aren't re-escaped. Characters
   * XML 1.0 does not allow at all (control characters, lone surrogates, U+FFFE/U+FFFF) are dropped first:
   * no escape makes them legal, and one in any attribute makes the whole file unparseable, so the mod
   * would run none of the commands in it -- not this one, nor any queued beside it.
   */
  private fun esc(value: String): String = xmlChars(value)
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&apos;")

  private fun xmlChars(value: String): String {
    if (value.all { isXmlChar(it.code) }) return value
    val out = StringBuilder(value.length)
    var i = 0
    while (i < value.length) {
      val cp = value.codePointAt(i)
      if (isXmlChar(cp)) out.appendCodePoint(cp)
      i += Character.charCount(cp)
    }
    return out.toString()
  }

  /** XML 1.0's Char production. A lone surrogate never decodes to a code point in range. */
  private fun isXmlChar(cp: Int): Boolean = cp == 0x9 ||
    cp == 0xA ||
    cp == 0xD ||
    cp in 0x20..0xD7FF ||
    cp in 0xE000..0xFFFD ||
    cp in 0x10000..0x10FFFF

  private fun write() {
    path.parent?.createDirectories()
    val xml =
      buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"no\"?>\n")
        append("<commands>\n")
        for (element in ring) append("    ").append(element).append("\n")
        append("</commands>\n")
      }
    val tmp = path.resolveSibling("${path.fileName}.tmp")
    Files.writeString(tmp, xml)
    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
  }

  private fun seedNextId(): Int = try {
    if (!path.exists()) {
      1
    } else {
      val maxId =
        Regex("""id="(\d+)"""")
          .findAll(path.readText())
          .mapNotNull { it.groupValues[1].toIntOrNull() }
          .maxOrNull() ?: 0
      maxId + 1
    }
  } catch (e: Exception) {
    log.warn("Could not seed command id from {}; starting at 1", path, e)
    1
  }
}
