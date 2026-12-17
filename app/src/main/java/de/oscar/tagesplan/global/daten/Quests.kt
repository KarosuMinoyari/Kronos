/*
 * Die festen Extra-Quests.
 */
package de.oscar.tagesplan.global.daten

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
 * Freiwillige Extra-Quest: einmal pro Tag erledigbar, bringt [points]. Die [id] nie ändern (gespeichert).
 *
 * @property id eindeutige ID
 * @property title Titel
 * @property points Punkte
 * @property hint kurzer Hinweistext
 */
data class Quest(val id: String, val title: String, val points: Int, val hint: String? = null)
