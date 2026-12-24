/*
 * Gespeicherter Wecker-Zustand und Protokoll Bildschirm an/aus.
 */
package de.oscar.tagesplan.alarm

import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.daten.FeatureStore
import android.content.Context
import de.oscar.tagesplan.global.logik.AlarmTones.DEFAULT_ALARM_VOLUME
import de.oscar.tagesplan.global.logik.AlarmTones.alarmVolume
import de.oscar.tagesplan.global.logik.ScreenSession
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_OFFSET_MAX
import de.oscar.tagesplan.nachtmodus.ui.NightClockActivity
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Was der nächste gesetzte Wecker ist. */
enum class AlarmKind { Wake, Repeat, Test, BlockEnd }

/**
 * Zustand des Weckers (SharedPreferences „alarm“). Zeiten als Text, nur lokal.
 *
 * @param context Android-Context
 */
class AlarmStore(context: Context) {
    private val features = FeatureStore(context)
    private val prefs = context.getSharedPreferences("alarm", Context.MODE_PRIVATE)

    /**
     * Liest einen gespeicherten Zeitpunkt.
     *
     * @param key Schlüssel
     * @return Zeitpunkt oder null
     */
    private fun time(key: String) = prefs.getString(key, null)?.let(LocalDateTime::parse)
    /**
     * Speichert einen Wert als Text; null löscht ihn.
     *
     * @param key Schlüssel
     * @param value zu speichernder Wert
     */
    private fun put(key: String, value: Any?) = prefs.edit().putString(key, value?.toString()).apply()

    /** Notbremse: aus = kein Wecker, keine Wiederholung, keine Schlaf-Erfassung. Standard aus. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) = prefs.edit().putBoolean("enabled", v).apply()

    /** Funktion „Wecker“ (Optionen → Funktionen): aus = gar kein Wecker, auch kein Nap- und Probe-Wecker. */
    val featureOn: Boolean get() = features.isOn(Feature.Alarm)
    /** Morgenwecker wirkt: Schalter und Funktion an. Die Schalter selbst bleiben gespeichert. */
    val wakeActive: Boolean get() = enabled && featureOn

    /** „Nap-Wecker“: alle Block-Wecker aus dem Wochenplan an/aus. Standard an (wirkt nur, wo eine Vorlage „wecker“ setzt). */
    var napEnabled: Boolean
        get() = prefs.getBoolean("napEnabled", true)
        set(v) = prefs.edit().putBoolean("napEnabled", v).apply()

    /** Nap-Wecker wirkt: Schalter und Funktion an. */
    val napActive: Boolean get() = napEnabled && featureOn

    /** Verschiebung der Weckzeit gegenüber dem Block „Aufstehen“ in Minuten (negativ = früher), -120 bis 120, Standard 0. */
    var wakeOffset: Int
        get() = prefs.getInt("wakeOffset", 0).coerceIn(-WAKE_OFFSET_MAX, WAKE_OFFSET_MAX)
        set(v) = prefs.edit().putInt("wakeOffset", v.coerceIn(-WAKE_OFFSET_MAX, WAKE_OFFSET_MAX)).apply()

    /**
     * Einmalige Weckzeit für einen bestimmten Morgen (Drehrad am Abend), samt Datum. Gilt nur an diesem Datum; danach
     * ist sie wirkungslos und die Standard-Weckzeit gilt wieder (Zurückstellen ohne weiteres Zutun).
     */
    var wakeOverride: LocalDateTime? get() = time("wakeOverride"); set(v) = put("wakeOverride", v)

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
    /** So lange bleiben Zeitpunkte von Bildschirm an/aus gespeichert (deckt eine Nacht sicher ab) */
    private const val KEEP_HOURS = 36L
    /**
     * Öffnet die Preferences des Protokolls.
     *
     * @param context Android-Context
     * @return SharedPreferences „screen“
     */
    private fun prefs(context: Context) = context.getSharedPreferences("screen", Context.MODE_PRIVATE)
    /**
     * Wandelt Millisekunden in lokale Zeit.
     *
     * @param ms Zeit in Millisekunden
     * @return Zeitpunkt
     */
    private fun toTime(ms: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())

    /**
     * Vermerkt „Bildschirm an“.
     *
     * @param context Android-Context
     */
    fun on(context: Context) {
        val p = prefs(context)
        // Die Nachtuhr hält den Bildschirm an, ohne dass jemand am Handy ist.
        if (NightClockActivity.visible || !AlarmStore(context).wakeActive || p.getLong("onSince", 0) > 0) return
        p.edit().putLong("onSince", System.currentTimeMillis()).apply()
    }

    /**
     * Schließt den offenen Zeitraum bei „Bildschirm aus“.
     *
     * @param context Android-Context
     */
    fun off(context: Context) {
        val p = prefs(context)
        val since = p.getLong("onSince", 0)
        if (since == 0L) return
        val now = System.currentTimeMillis()
        val keepFrom = now - Duration.ofHours(KEEP_HOURS).toMillis()
        val kept = raw(p.getString("sessions", "")).filter { it.second > keepFrom } + (since to now)
        p.edit().putLong("onSince", 0).putString("sessions", kept.joinToString(";") { "${it.first},${it.second}" }).apply()
    }

    /**
     * Dienst neu gestartet, Bildschirm ist aus: ein offenes „an“ wurde verpasst und wird verworfen, nicht gezählt.
     *
     * @param context Android-Context
     */
    fun dropOpen(context: Context) = prefs(context).edit().putLong("onSince", 0).apply()

    /**
     * Alle Sitzungen; eine noch offene zählt bis jetzt.
     *
     * @param context Android-Context
     * @return Zeiträume mit Beginn und Ende
     */
    fun sessions(context: Context): List<ScreenSession> {
        val p = prefs(context)
        val since = p.getLong("onSince", 0)
        val all = raw(p.getString("sessions", "")) + if (since > 0) listOf(since to System.currentTimeMillis()) else emptyList()
        return all.map { ScreenSession(toTime(it.first), toTime(it.second)) }
    }

    /**
     * Zerlegt den gespeicherten Text.
     *
     * @param text Text, null = keiner
     * @return Paare aus an und aus in Millisekunden
     */
    private fun raw(text: String?): List<Pair<Long, Long>> =
        text.orEmpty().split(';').mapNotNull { s -> s.split(',').takeIf { it.size == 2 }?.let { (a, b) -> a.toLongOrNull()?.let { x -> b.toLongOrNull()?.let { x to it } } } }
}
