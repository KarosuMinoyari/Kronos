/*
 * Die festen Extra-Quests.
 */
package de.oscar.tagesplan.global.daten

import de.oscar.tagesplan.global.logik.XpKind

/** Extra-Quests auf der Quest-Seite. Anpassen: Zeile ändern, hinzufügen oder löschen. */
val ExtraQuests: List<Quest> = listOf(
    Quest("gym", "Ins Gym gehen", 30),
    Quest("pushups", "20 Liegestütze", 10),
    Quest("walk", "Spaziergang", 10, hint = "mindestens 30 Minuten"),
    Quest("read", "Ein Kapitel lesen", 10),
    Quest("tidy", "Zimmer aufräumen", 15),
    Quest("cold", "Kalt duschen", 5),
)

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
