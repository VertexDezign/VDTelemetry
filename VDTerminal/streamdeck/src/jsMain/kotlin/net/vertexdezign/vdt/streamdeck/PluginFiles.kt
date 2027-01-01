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
  private const val PLUGIN_ICON = "icons/plugin"

  /** [version] is four numbers, which is what Elgato's software wants; OpenDeck only shows it. */
  fun write(folder: String, version: String) {
    Fs.mkdirSync("$folder/icons", MkdirOptions(recursive = true))
    Fs.writeFileSync("$folder/manifest.json", manifest(version))
    Fs.writeFileSync("$folder/$PLUGIN_ICON.svg", KeyArt.icon(DisplayAction.icon))
    for (action in DeckActions.all) Fs.writeFileSync("$folder/${iconOf(action)}.svg", KeyArt.icon(action.icon))
  }

  private fun manifest(version: String): String = buildJsonObject {
    put("Name", "VDTerminal")
    put("Author", "VertexDezign")
    put("Description", "Farming Simulator 25 on your Stream Deck, through VDTerminal.")
    put("Version", version)
    put("SDKVersion", 2)
    putJsonObject("Software") { put("MinimumVersion", "6.6") }
    put("Icon", PLUGIN_ICON)
    put("Category", "VDTerminal")
    put("CategoryIcon", PLUGIN_ICON)
    put("CodePath", "plugin.js")
    putJsonObject("Nodejs") { put("Version", "24") }
    putJsonArray("OS") {
      platform("linux", "1")
      platform("windows", "10")
      platform("mac", "13")
    }
    putJsonArray("Actions") { for (action in DeckActions.all) addJsonObject { action(action) } }
  }.toString()

  private fun JsonArrayBuilder.platform(name: String, minimum: String) = addJsonObject {
    put("Platform", name)
    put("MinimumVersion", minimum)
  }

  private fun JsonObjectBuilder.action(action: DeckAction) {
    put("Name", action.title)
    put("UUID", action.uuid)
    put("Tooltip", action.tooltip)
    put("Icon", iconOf(action))
    putJsonArray("Controllers") { for (controller in action.controllers) add(controller) }
    put("PropertyInspectorPath", action.inspector)
    putJsonArray("States") {
      addJsonObject {
        put("Image", iconOf(action))
        put("ShowTitle", false)
      }
    }
  }

  private fun iconOf(action: DeckAction) = "icons/${action.uuid.removePrefix("$PLUGIN_ID.")}"
}
