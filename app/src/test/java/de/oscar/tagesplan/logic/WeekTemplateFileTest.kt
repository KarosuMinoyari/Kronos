package de.oscar.tagesplan.logic

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Die mitgelieferte Vorlage (Optionen → Wochenplan → Vorlage) muss sich selbst fehlerfrei einlesen lassen. */
class WeekTemplateFileTest {
    @Test fun bundledTemplateImports() {
        val text = File("src/main/res/raw/wochenplan_vorlage.json").readText()
        val r = parseWeekPlan(text)
        assertTrue(r.toString(), r is WeekImport.Ok)
        assertTrue((r as WeekImport.Ok).week.days.values.any { d -> d.template.orEmpty().any { it.alarm } })
    }
}
