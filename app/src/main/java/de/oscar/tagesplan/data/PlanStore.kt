package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.decodePlan
import de.oscar.tagesplan.logic.encodePlan

/** Speichert den bearbeiteten Tagesplan lokal; ohne Eintrag gilt [DefaultPlan]. */
class PlanStore(context: Context) {
    private val prefs = context.getSharedPreferences("plan", Context.MODE_PRIVATE)

    fun load(): List<PlanBlock> = prefs.getString("blocks", null)?.let(::decodePlan) ?: DefaultPlan

    fun save(plan: List<PlanBlock>) {
        prefs.edit().putString("blocks", encodePlan(plan.sortedBy { it.start })).apply()
    }

    fun reset() {
        prefs.edit().remove("blocks").apply()
    }
}
