/*
 * Eingabefelder und Einstellungszeilen.
 */
package de.oscar.tagesplan.global.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type

/**
 * Zeile mit Text links, kurzem Wert rechts, darunter Trennlinie.
 *
 * @param label Beschriftung
 * @param value angezeigter Text
 * @param valueColor Farbe des Werts
 * @param modifier Compose-Modifier
 * @param hint kurzer Hinweistext
 */
@Composable
internal fun SettingRow(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier, hint: String? = null) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = Type.RowTitle, color = Ink.Primary)
                hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
            }
            Spacer(Modifier.width(12.dp))
            Text(value, style = Type.Clock, color = valueColor)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/**
 * Beschriftetes Eingabefeld.
 *
 * @param label Beschriftung
 * @param value angezeigter Text
 * @param onChange wird mit dem neuen Wert aufgerufen
 * @param keyboard Tastaturart
 * @param mono true = Ziffernschrift
 */
@Composable
internal fun Field(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, mono: Boolean = false) {
    Label(label)
    Spacer(Modifier.height(6.dp))
    val style: TextStyle = (if (mono) Type.Countdown.copy(fontSize = Type.RowTitle.fontSize) else Type.RowTitle).copy(color = Ink.Primary)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Ink.Primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Track))
    Spacer(Modifier.height(18.dp))
}

/**
 * Antippbarer Text als Knopf.
 *
 * @param text Text
 * @param color Farbe
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
internal fun TextAction(text: String, color: Color, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
        Label(text, color = color)
    }
}

/**
 * Gefährliche Aktion: erster Tipp fragt nach, zweiter führt aus.
 *
 * @param label Beschriftung
 * @param detail Zusatztext
 * @param confirmText Text der Rückfrage
 * @param onConfirm wird nach der Bestätigung aufgerufen
 */
@Composable
internal fun ConfirmRow(label: String, detail: String, confirmText: String, onConfirm: () -> Unit) {
    // true = erster Tipp erfolgt, der zweite führt aus
    var armed by remember { mutableStateOf(false) }
    SettingRow(
        label = label,
        hint = if (armed) confirmText else null,
        value = detail,
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable {
            if (armed) onConfirm()
            armed = !armed
        },
    )
}
