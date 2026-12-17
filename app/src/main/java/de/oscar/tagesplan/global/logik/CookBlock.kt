/*
 * Erkennt den Koch-Block im Plan.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock

/** Erkennt den Koch-Block im Plan. */
object CookBlocks {
    /** Koch-Block am Namensanfang erkannt („Kochen …“). */
    fun isCookBlock(block: PlanBlock) = block.title.trim().startsWith("Kochen", ignoreCase = true)
}
