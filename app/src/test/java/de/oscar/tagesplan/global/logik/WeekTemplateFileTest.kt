/* Unit-Tests zu WeekTemplateFile. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.TaskImportRules.parseTaskImport
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Die mitgelieferte Vorlage (Optionen → Wochenplan → Vorlage) muss sich selbst fehlerfrei einlesen lassen. */
class WeekTemplateFileTest {
    @Test fun bundledTemplateImports() {
        val text = File("src/main/res/raw/wochenplan_vorlage.json").readText()
        val r = parseWeekPlan(text)
        assertTrue(r.toString(), r is WeekImport.Ok)
        assertTrue((r as WeekImport.Ok).week.days.values.any { d -> d.template.orEmpty().any { it.alarm } })
        assertTrue(parseTaskImport(text).toString(), parseTaskImport(text) is TaskImport.Ok)
    }
}
