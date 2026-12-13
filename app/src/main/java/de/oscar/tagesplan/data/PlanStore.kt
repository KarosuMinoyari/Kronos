package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.decodePlan
import de.oscar.tagesplan.logic.encodePlan
import de.oscar.tagesplan.logic.isAutoScored

/** Speichert den bearbeiteten Tagesplan lokal; ohne Eintrag gilt [DefaultPlan]. */
class PlanStore(context: Context) {
    private val prefs = context.getSharedPreferences("plan", Context.MODE_PRIVATE)

    fun load(): List<PlanBlock> {
        val plan = prefs.getString("blocks", null)?.let(::decodePlan) ?: return DefaultPlan
        // Einmalig (1.11.0): Aufstehen und Schlafen bekommen ihre Standard-Punkte, falls dort noch 0 steht.
        if (prefs.getBoolean("autoPoints", false)) return plan
        val migrated = plan.map { if (it.points == 0 && isAutoScored(it)) it.copy(points = defaultPointsFor(it.title)) else it }
        prefs.edit().putBoolean("autoPoints", true).apply()
        if (migrated != plan) save(migrated)
        return migrated
    }

    fun save(plan: List<PlanBlock>) {
        prefs.edit().putString("blocks", encodePlan(plan.sortedBy { it.start })).apply()
    }

    fun reset() {
        prefs.edit().remove("blocks").apply()
    }
}
