package de.oscar.tagesplan.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.formatRemaining
import de.oscar.tagesplan.logic.planStatusAt
import de.oscar.tagesplan.ui.theme.TagesplanTheme
import kotlinx.coroutines.delay
import java.time.LocalTime

/**
 * @param active nur solange true, wird die Uhrzeit aktualisiert – einmal pro Minute,
 * genau zum Minutenwechsel. Beim Wechsel auf true wird sofort neu berechnet.
 */
@Composable
fun StartScreen(active: Boolean = true) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            val t = LocalTime.now()
            now = t
            val msIntoMinute = t.second * 1_000L + t.nano / 1_000_000L
            delay(60_000L - msIntoMinute)
        }
    }
    val status = remember(now) { planStatusAt(now, DefaultPlan) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            NowCard(
                current = status.current.title,
                remaining = formatRemaining(status.remaining),
                next = status.next.title,
                nextStart = formatClock(status.next.start),
                remainingFraction = 1f - status.progress,
            )
        }
    }
}

@Composable
private fun NowCard(
    current: String,
    remaining: String,
    next: String,
    nextStart: String,
    remainingFraction: Float,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .height(IntrinsicSize.Min)
                .padding(28.dp),
        ) {
            DrainingBar(
                remainingFraction = remainingFraction,
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight(),
            )
            Spacer(Modifier.width(24.dp))
            Column {
                Text(
                    text = "Jetzt",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = current,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "noch $remaining",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(40.dp))
                Text(
                    text = "Danach: $next um $nextStart",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Schlanke senkrechte Leiste. Der gefüllte Teil ist die Restzeit und sitzt unten,
 * sodass die Leiste von oben nach unten abläuft.
 */
@Composable
private fun DrainingBar(
    remainingFraction: Float,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(remainingFraction.coerceIn(0f, 1f))
                .background(MaterialTheme.colorScheme.primary, shape),
        )
    }
}

@Preview(name = "Hell", showBackground = true)
@Preview(name = "Dunkel", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StartScreenPreview() {
    TagesplanTheme {
        StartScreen()
    }
}
