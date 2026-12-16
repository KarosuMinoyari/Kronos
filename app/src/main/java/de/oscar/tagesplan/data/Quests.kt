package de.oscar.tagesplan.data

import de.oscar.tagesplan.logic.XpKind

/**
 * Etwas, das XP bringt: [points] = volle XP (gezahlt wird höchstens das freie Budget von [kind]). Die [id] nie ändern (gespeichert).
 * Seit 1.46.0 sind die früheren festen Extra-Quests Teil der zufälligen Tagesquests (`logic/DailyQuests.kt`).
 */
data class Quest(val id: String, val title: String, val points: Int, val hint: String? = null, val kind: XpKind = XpKind.Auto)

/** IDs der früheren Extra-Quests (bis 1.45): zählen im Tages-Rating vergangener Tage weiter als erledigte Quest. */
val LegacyExtraQuestIds = setOf("gym", "pushups", "walk", "read", "tidy", "cold")
