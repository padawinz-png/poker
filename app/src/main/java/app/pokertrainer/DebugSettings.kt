package app.pokertrainer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class Rotation(val label: String) { AUTO("Auto"), PORTRAIT("Portrait"), LANDSCAPE("Landscape") }

data class Settings(
    val showLabels: Boolean = true,
    val showLegend: Boolean = true,
    val labelScale: Float = 1f,
    val chartScale: Float = 1f,
    val gridWidth: Float = 1f,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val rotation: Rotation = Rotation.AUTO,
    val keepScreenOn: Boolean = false,
    val checkOnStart: Boolean = true,
    val overlayScale: Float = 0.9f,
    val overlayOpacity: Float = 1f,
    val table: PokerTable = PokerTable(seats = 6, me = 0, dealer = 0),
)

/** The debug menu's settings, saved on the device. */
class DebugSettings(context: Context) {
    private val prefs = context.getSharedPreferences("debug_settings", Context.MODE_PRIVATE)

    var current by mutableStateOf(load())
        private set

    fun update(change: Settings.() -> Settings) {
        current = current.change()
        prefs.edit {
            with(current) {
                putBoolean("showLabels", showLabels)
                putBoolean("showLegend", showLegend)
                putFloat("labelScale", labelScale)
                putFloat("chartScale", chartScale)
                putFloat("gridWidth", gridWidth)
                putString("theme", theme.name)
                putString("rotation", rotation.name)
                putBoolean("keepScreenOn", keepScreenOn)
                putBoolean("checkOnStart", checkOnStart)
                putFloat("overlayScale", overlayScale)
                putFloat("overlayOpacity", overlayOpacity)
                putInt("tableSeats", table.seats)
                putInt("tableMe", table.me)
                putInt("tableDealer", table.dealer)
            }
        }
    }

    fun reset() = update { Settings() }

    private fun load(): Settings = Settings().run {
        Settings(
            showLabels = prefs.getBoolean("showLabels", showLabels),
            showLegend = prefs.getBoolean("showLegend", showLegend),
            labelScale = prefs.getFloat("labelScale", labelScale),
            chartScale = prefs.getFloat("chartScale", chartScale),
            gridWidth = prefs.getFloat("gridWidth", gridWidth),
            theme = prefs.getString("theme", null).let { saved -> ThemeMode.entries.find { it.name == saved } } ?: theme,
            rotation = prefs.getString("rotation", null).let { saved -> Rotation.entries.find { it.name == saved } } ?: rotation,
            keepScreenOn = prefs.getBoolean("keepScreenOn", keepScreenOn),
            checkOnStart = prefs.getBoolean("checkOnStart", checkOnStart),
            overlayScale = prefs.getFloat("overlayScale", overlayScale),
            overlayOpacity = prefs.getFloat("overlayOpacity", overlayOpacity),
            table = PokerTable(
                prefs.getInt("tableSeats", table.seats), prefs.getInt("tableMe", table.me), prefs.getInt("tableDealer", table.dealer),
            ),
        )
    }
}
