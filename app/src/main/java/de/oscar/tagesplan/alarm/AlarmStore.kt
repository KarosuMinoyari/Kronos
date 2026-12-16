package de.oscar.tagesplan.alarm

import android.content.Context
import de.oscar.tagesplan.logic.DEFAULT_ALARM_VOLUME
import de.oscar.tagesplan.logic.ScreenSession
import de.oscar.tagesplan.logic.alarmVolume
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Was der nächste gesetzte Wecker ist. */
enum class AlarmKind { Wake, Repeat, Test, BlockEnd }

/** Zustand des Weckers (SharedPreferences „alarm“). Zeiten als Text, nur lokal. */
class AlarmStore(context: Context) {
    private val prefs = context.getSharedPreferences("alarm", Context.MODE_PRIVATE)
    private val features = de.oscar.tagesplan.data.FeatureStore(context)

    private fun time(key: String) = prefs.getString(key, null)?.let(LocalDateTime::parse)
    private fun put(key: String, value: Any?) = prefs.edit().putString(key, value?.toString()).apply()

    /** Notbremse: aus = kein Wecker, keine Wiederholung, keine Schlaf-Erfassung. Standard aus. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) = prefs.edit().putBoolean("enabled", v).apply()

    /** „Nap-Wecker“: alle Block-Wecker aus dem Wochenplan an/aus. Standard an (wirkt nur, wo eine Vorlage „wecker“ setzt). */
    var napEnabled: Boolean
        get() = prefs.getBoolean("napEnabled", true)
        set(v) = prefs.edit().putBoolean("napEnabled", v).apply()

    /** Funktion „Wecker“ (Optionen → Funktionen, seit 1.45.0): aus = gar kein Wecker, auch kein Nap- und Probe-Wecker. */
    val featureOn: Boolean get() = features.isOn(de.oscar.tagesplan.logic.Feature.Alarm)
    /** Was wirklich gilt: Schalter hier und Funktion an. Die Schalter selbst bleiben gespeichert. */
    val wakeActive: Boolean get() = enabled && featureOn
    val napActive: Boolean get() = napEnabled && featureOn

    /** Gewählter Weckton als URI (null = Standard-Weckton des Handys) und sein Name für die Anzeige. */
    var tone: String? get() = prefs.getString("tone", null); set(v) = put("tone", v)
    var toneName: String? get() = prefs.getString("toneName", null); set(v) = put("toneName", v)

    /** Lautstärke in Prozent der System-Alarmlautstärke, 10–100, Standard 80. */
    var volume: Int
        get() = alarmVolume(if (prefs.contains("volume")) prefs.getInt("volume", DEFAULT_ALARM_VOLUME) else null)
        set(v) = prefs.edit().putInt("volume", alarmVolume(v)).apply()

    /** Weckzeit des laufenden Morgens (für Aufsteh-Punkte und Grenze der Wiederholungen). */
    var morning: LocalDateTime? get() = time("morning"); set(v) = put("morning", v)
    var repeatAt: LocalDateTime? get() = time("repeatAt"); set(v) = put("repeatAt", v)
    var testAt: LocalDateTime? get() = time("testAt"); set(v) = put("testAt", v)

    /** Zuletzt beim System gesetzter Wecker. */
    var pendingAt: LocalDateTime? get() = time("pendingAt"); set(v) = put("pendingAt", v)
    var pendingKind: AlarmKind?
        get() = prefs.getString("pendingKind", null)?.let { runCatching { AlarmKind.valueOf(it) }.getOrNull() }
        set(v) = put("pendingKind", v?.name)

    /** Tag, an dem der Morgen gewertet wurde, und die Zusammenfassung dazu. */
    var scoredOn: LocalDate?
        get() = prefs.getString("scoredOn", null)?.let(LocalDate::parse)
        set(v) = put("scoredOn", v)
    var summary: String? get() = prefs.getString("summary", null); set(v) = put("summary", v)
}

/**
 * Bildschirm an/aus, nur Zeitpunkte (keine Inhalte), nur bei eingeschaltetem Wecker; älter als 36 Stunden wird gelöscht.
 * Grundlage der Schlaf-Wertung.
 */
object ScreenLog {
    private const val KEEP_HOURS = 36L
    private fun prefs(context: Context) = context.getSharedPreferences("screen", Context.MODE_PRIVATE)
    private fun toTime(ms: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())

    fun on(context: Context) {
        val p = prefs(context)
        if (!AlarmStore(context).wakeActive || p.getLong("onSince", 0) > 0) return
        p.edit().putLong("onSince", System.currentTimeMillis()).apply()
    }

    fun off(context: Context) {
        val p = prefs(context)
        val since = p.getLong("onSince", 0)
        if (since == 0L) return
        val now = System.currentTimeMillis()
        val keepFrom = now - Duration.ofHours(KEEP_HOURS).toMillis()
        val kept = raw(p.getString("sessions", "")).filter { it.second > keepFrom } + (since to now)
        p.edit().putLong("onSince", 0).putString("sessions", kept.joinToString(";") { "${it.first},${it.second}" }).apply()
    }

    /** Dienst neu gestartet, Bildschirm ist aus: ein offenes „an“ wurde verpasst und wird verworfen, nicht gezählt. */
    fun dropOpen(context: Context) = prefs(context).edit().putLong("onSince", 0).apply()

    /** Alle Sitzungen; eine noch offene zählt bis jetzt. */
    fun sessions(context: Context): List<ScreenSession> {
        val p = prefs(context)
        val since = p.getLong("onSince", 0)
        val all = raw(p.getString("sessions", "")) + if (since > 0) listOf(since to System.currentTimeMillis()) else emptyList()
        return all.map { ScreenSession(toTime(it.first), toTime(it.second)) }
    }

    private fun raw(text: String?): List<Pair<Long, Long>> =
        text.orEmpty().split(';').mapNotNull { s -> s.split(',').takeIf { it.size == 2 }?.let { (a, b) -> a.toLongOrNull()?.let { x -> b.toLongOrNull()?.let { x to it } } } }
}
