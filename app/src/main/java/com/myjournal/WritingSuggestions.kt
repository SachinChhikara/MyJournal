package com.myjournal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun WritingTipBar(onOpen: () -> Unit, onDismiss: () -> Unit, enabled: Boolean) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = PaleSage) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onOpen, enabled = enabled, modifier = Modifier.weight(1f)) {
                Text("Need help writing?", modifier = Modifier.fillMaxWidth())
            }
            IconButton(onClick = onDismiss, modifier = Modifier.semantics {
                contentDescription = "Dismiss writing tip"
            }) {
                Text("×", style = MaterialTheme.typography.titleLarge, color = Ink)
            }
        }
    }
}

private val writingPrompts = listOf(
    "Remember a moment" to "What happened today that you want to remember? Describe one small detail.",
    "Check in with yourself" to "What feeling kept coming up today? What might it be telling you?",
    "Notice something good" to "What made you smile, feel relieved, or feel cared for today?",
    "Look ahead" to "What would make tomorrow a little easier? What can you do to make that happen?",
)

private val gratitudePrompts = listOf(
    "A small pleasure" to "What ordinary thing made today a little better?",
    "Someone who helped" to "Who made your day easier or brighter? What did they do?",
    "A moment of relief" to "What went better than you expected today?",
    "Something you often overlook" to "What would you miss if it were absent from your day?",
)

@Composable
internal fun WritingSuggestionsScreen(gratitude: Boolean) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (gratitude) "Gratitude suggestions" else "Writing suggestions",
            style = MaterialTheme.typography.headlineLarge, color = Ink)
        Text("Pick a prompt and start with one sentence.", color = MutedInk)
        (if (gratitude) gratitudePrompts else writingPrompts).forEach { (title, prompt) ->
            PaperCardSurface(Modifier.fillMaxWidth()) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(prompt, style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
        }
    }
}
