package net.vertexdezign.vdt.streamdeck

import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The manifest and the icons, written from [DeckActions] while the plugin is packed (`--write-files <folder> <version>`), so what
 * the deck software lists is always what the plugin can do.
 */
object PluginFiles {
  // Both are files in `src/plugin`. Elgato's software wants a PNG for the plugin, and one plain white glyph above its keys.
  private const val PLUGIN_ICON = "icons/plugin"
  private const val CATEGORY_ICON = "icons/category"

  /** The names OpenDeck looks for, by the system it runs on. */
  private val OPENDECK_MANIFESTS = listOf("linux", "windows", "macos").map { "manifest.$it.json" }

  /** [version] is four numbers, which is what Elgato's software wants; OpenDeck only shows it. */
  fun write(folder: String, version: String) {
    Fs.mkdirSync("$folder/icons", MkdirOptions(recursive = true))
    Fs.writeFileSync("$folder/manifest.json", manifest(version).toString())
    for (name in OPENDECK_MANIFESTS) Fs.writeFileSync("$folder/$name", openDeckManifest().toString())
    for (action in DeckActions.all) Fs.writeFileSync("$folder/${iconOf(action)}.svg", KeyArt.icon(action.icon))
  }

  /** The manifest as Elgato's software accepts it: its schema knows neither Linux nor OpenDeck's infobar. */
  private fun manifest(version: String) = buildJsonObject {
    put("\$schema", "https://schemas.elgato.com/streamdeck/plugins/manifest.json")
    put("UUID", PLUGIN_ID)
    put("Name", "VDTerminal")
    put("Author", "VertexDezign")
    put("Description", "Farming Simulator 25 on your Stream Deck, through VDTerminal.")
    put("Version", version)
    put("SDKVersion", 2)
    // The first with plugins on the Neo's infobar. Node 24 alone would do with 7.1.
    putJsonObject("Software") { put("MinimumVersion", "7.6") }
    put("Icon", PLUGIN_ICON)
    put("Category", "VDTerminal")
    put("CategoryIcon", CATEGORY_ICON)
    put("CodePath", "plugin.js")
    putJsonObject("Nodejs") { put("Version", "24") }
    putJsonArray("OS") {
      platform("windows", "10")
      platform("mac", "13")
    }
    actions(infobar = Controller.ELGATO_INFOBAR)
  }

  /** What OpenDeck reads over the manifest. It replaces whole lists, so both are given in full. */
  private fun openDeckManifest() = buildJsonObject {
    putJsonArray("OS") {
      platform("linux", "1")
      platform("windows", "10")
      platform("mac", "13")
    }
    actions(infobar = Controller.OPENDECK_INFOBAR)
  }

  private fun JsonArrayBuilder.platform(name: String, minimum: String) = addJsonObject {
    put("Platform", name)
    put("MinimumVersion", minimum)
  }

  private fun JsonObjectBuilder.actions(infobar: Controller) =
    putJsonArray("Actions") { for (action in DeckActions.all) addJsonObject { action(action, infobar) } }

  private fun JsonObjectBuilder.action(action: DeckAction, infobar: Controller) {
    put("Name", action.title)
    put("UUID", action.uuid)
    put("Tooltip", action.tooltip)
    put("Icon", iconOf(action))
    putJsonArray("Controllers") {
      add(Controller.KEY.id)
      if (action.fitsInfobar) add(infobar.id)
    }
    put("PropertyInspectorPath", action.inspector)
    // The software would flip the state by itself on every press; ours follows the game.
    if (action.states != null) put("DisableAutomaticStates", true)
    putJsonArray("States") {
      for (name in action.states?.let { listOf(it.off, it.on) } ?: listOf(null)) {
        addJsonObject {
          put("Image", iconOf(action))
          name?.let { put("Name", it) }
          put("ShowTitle", false)
        }
      }
    }
  }

  private fun iconOf(action: DeckAction) = "icons/${action.uuid.removePrefix("$PLUGIN_ID.")}"
}
