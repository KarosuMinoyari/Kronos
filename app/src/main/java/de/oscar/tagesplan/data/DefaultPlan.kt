package de.oscar.tagesplan.data

import androidx.compose.ui.graphics.Color
import java.time.LocalTime

// Blockfarben: gleiche Helligkeit und gedämpfte Sättigung, damit sie auf dem
// dunklen Grund ruhig wirken und keine Farbe heraussticht.
private val Indigo = Color(0xFF8C93D9)   // Schlafen
private val Sunrise = Color(0xFFE6B470)  // Aufstehen
private val Lilac = Color(0xFFC29CDB)    // Daily Rewards
private val Sage = Color(0xFF86C7A9)     // Lernen
private val Sky = Color(0xFF82B4DB)      // Uni
private val Clay = Color(0xFFDC9274)     // Mensa
private val Rose = Color(0xFFDB9BB6)     // Nap
private val Lime = Color(0xFFB6CF7E)     // Discord und frei
private val Brass = Color(0xFFBF9C70)    // Licht dimmen
private val Slate = Color(0xFF93A3B5)    // Handy weg

/**
 * Standard-Tagesplan, gilt für jeden Wochentag. Anpassen: Zeile ändern,
 * hinzufügen oder löschen. Jeder Block läuft bis zum Start des nächsten.
 */
val DefaultPlan: List<PlanBlock> = listOf(
    PlanBlock("Aufstehen und Licht an", LocalTime.of(5, 0), color = Sunrise),
    PlanBlock("Daily Rewards", LocalTime.of(6, 0), hint = "Petit Planet, höchstens 15 Minuten", color = Lilac),
    PlanBlock("Lernen", LocalTime.of(6, 15), color = Sage),
    PlanBlock("Uni", LocalTime.of(9, 0), hint = "bis 13:00", color = Sky),
    PlanBlock("Mensa", LocalTime.of(13, 0), color = Clay),
    PlanBlock("Nap", LocalTime.of(13, 30), hint = "20 Minuten, Wecker stellen", color = Rose),
    PlanBlock("Lernen", LocalTime.of(13, 50), color = Sage),
    PlanBlock("Discord und frei", LocalTime.of(18, 0), color = Lime),
    PlanBlock("Licht dimmen", LocalTime.of(20, 0), color = Brass),
    PlanBlock("Handy weg", LocalTime.of(21, 30), color = Slate),
    PlanBlock("Schlafen", LocalTime.of(22, 0), color = Indigo),
)
