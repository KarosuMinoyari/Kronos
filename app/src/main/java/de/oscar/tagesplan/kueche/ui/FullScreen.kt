/*
 * Vollbild-Dialog mit Kopfzeile.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type

/**
 * Vollbild über der App (Einkaufsliste, Recap): Titel, „Schließen“ und scrollbarer Inhalt; Zurück schließt.
 *
 * @param title Titel
 * @param onClose wird beim Schließen aufgerufen
 * @param content Inhalt
 */
@Composable
internal fun FullScreen(title: String, onClose: () -> Unit, content: LazyListScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Ink.Background).safeDrawingPadding()) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
                item {
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = Type.NextTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(16.dp))
                        TextAction("Schließen", Ink.Secondary, onClose)
                    }
                    Spacer(Modifier.height(12.dp))
                }
                content()
                item { Spacer(Modifier.height(32.dp)) }
            }
        }
    }
}
