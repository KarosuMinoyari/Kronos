/*
 * Das Quest-Modell: alles, was XP bringt (Tagesquests, Aufgaben, Blöcke, Mahlzeiten, Wecker), siehe QuestState.kt.
 */
package de.oscar.tagesplan.global.daten

import de.oscar.tagesplan.global.logik.XpKind

/** IDs der früheren festen Extra-Quests: zählen im Tages-Rating vergangener Tage weiter als erledigte Quest. */
val LegacyExtraQuestIds = setOf("gym", "pushups", "walk", "read", "tidy", "cold")

/**
 * Etwas, das XP und Punkte bringt, einmal pro Tag. Die [id] nie ändern (gespeichert).
 * Gezahlt wird höchstens das freie Budget von [kind] (siehe Xp.kt).
 *
 * @property id eindeutige ID
 * @property title Titel
 * @property points volle XP (= Punkte)
 * @property hint kurzer Hinweistext
 * @property kind Herkunft, bestimmt das Budget
 * @property refund Punkte, die eine vor dem XP-System abgehakte Quest (ohne Protokoll) bei der Rücknahme abzieht
 */
data class Quest(val id: String, val title: String, val points: Int, val hint: String? = null, val kind: XpKind = XpKind.Daily, val refund: Int = points)
