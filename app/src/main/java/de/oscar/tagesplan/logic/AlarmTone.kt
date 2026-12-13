package de.oscar.tagesplan.logic

/**
 * Was nach einer Auswahl gespeichert wird: null = Standard-Weckton des Handys.
 * Die Auswahl „Standard“ (Systemverweis [systemDefault]) wird ebenfalls als null gespeichert, damit sie Änderungen am Handy folgt.
 */
fun storedTone(picked: String?, systemDefault: String?): String? =
    picked?.trim()?.takeIf { it.isNotEmpty() && it != systemDefault }

/** Ton, der wirklich klingelt: der gespeicherte, falls noch lesbar, sonst null (= Standard-Weckton). */
fun effectiveTone(saved: String?, available: (String) -> Boolean): String? =
    saved?.takeIf(available)

/** Abspielreihenfolge im Wecker: gewählter Ton, dann die Standard-Töne; der erste abspielbare gewinnt. */
fun toneCandidates(saved: String?, defaults: List<String?>): List<String> =
    (listOf(saved) + defaults).filterNotNull().filter { it.isNotBlank() }.distinct()
