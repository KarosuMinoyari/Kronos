/*
 * Griff-Symbol zum Verschieben.
 */
package de.oscar.tagesplan.global.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Drei kurze Striche: Zeichen für „hier anfassen und ziehen“ (Baukasten, To-do-Liste).
 *
 * @param color Farbe
 */
@Composable
internal fun GripLines(color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) { Box(Modifier.width(14.dp).height(2.dp).background(color)) }
    }
}
