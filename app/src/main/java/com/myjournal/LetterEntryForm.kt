package com.myjournal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val letterDateFormat = DateTimeFormatter.ofPattern("MMMM d, yyyy")

@Composable
internal fun LetterEntryForm(
    date: LocalDate,
    onDateClick: (() -> Unit)?,
    title: String,
    onTitleChange: (String) -> Unit,
    body: String,
    onBodyChange: (String) -> Unit,
    showBody: Boolean = true,
    showAttachmentSection: Boolean = true,
    readOnly: Boolean = false,
    attachmentActions: @Composable ColumnScope.() -> Unit
) {
    PaperCardSurface(Modifier.fillMaxWidth()) {
        if (onDateClick == null) {
            Text(date.format(letterDateFormat).uppercase(), style = MaterialTheme.typography.labelSmall,
                color = Terracotta, letterSpacing = 1.5.sp)
        } else {
            JournalSoftButton(onClick = onDateClick, modifier = Modifier.fillMaxWidth()) {
                Text(date.format(letterDateFormat).uppercase(), style = MaterialTheme.typography.labelSmall, color = Terracotta,
                    letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
                Text("⌄", color = MutedInk)
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = SoftLine)
        Spacer(Modifier.height(16.dp))
        LetterTextField(title, onTitleChange, "A title for today", "Entry title",
            TextStyle(fontFamily = JournalHandwriting, fontSize = 31.sp, lineHeight = 38.sp, color = Ink),
            Modifier.fillMaxWidth().heightIn(min = 48.dp), readOnly = readOnly)
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = SoftLine)
        if (showBody) {
            Spacer(Modifier.height(18.dp))
            LetterTextField(body, onBodyChange, "Dear journal…", "Journal entry",
                TextStyle(fontFamily = JournalHandwriting, fontSize = 25.sp, lineHeight = 35.sp, color = Ink),
                Modifier.fillMaxWidth().heightIn(min = if (body.isEmpty()) 128.dp else 180.dp), readOnly = readOnly)
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = SoftLine)
        }
        if (showAttachmentSection) {
            Spacer(Modifier.height(18.dp))
            attachmentActions()
        }
    }
}

@Composable
private fun LetterTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    label: String,
    style: TextStyle,
    modifier: Modifier,
    singleLine: Boolean = false,
    readOnly: Boolean = false,
) {
    BasicTextField(value = value, onValueChange = onValueChange,
        modifier = modifier.semantics { contentDescription = label },
        textStyle = style, singleLine = singleLine, readOnly = readOnly,
        decorationBox = { inner ->
            Box(propagateMinConstraints = true) {
                if (value.isEmpty()) Text(placeholder, style = style.copy(color = MutedInk))
                inner()
            }
        })
}

@Composable
internal fun TypedEntryFields(
    title: String? = null,
    onTitleChange: (String) -> Unit = {},
    body: String,
    onBodyChange: (String) -> Unit,
    onWritingHelp: () -> Unit,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    bodyPlaceholder: String = "Dear journal…",
    bodyLabel: String = "Journal entry",
) {
    var tipDismissed by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    Column(modifier) {
        if (title != null) {
            LetterTextField(title, onTitleChange, "Title (optional)", "Entry title",
                TextStyle(fontFamily = JournalHandwriting, fontSize = 29.sp, color = Ink),
                Modifier.fillMaxWidth().heightIn(min = 44.dp), singleLine = true, readOnly = readOnly)
            HorizontalDivider(color = SoftLine)
            Spacer(Modifier.height(8.dp))
        }
        LetterTextField(body, onBodyChange, bodyPlaceholder, bodyLabel,
            TextStyle(fontFamily = JournalHandwriting, fontSize = 25.sp, lineHeight = 35.sp, color = Ink),
            Modifier.fillMaxWidth().weight(1f), readOnly = readOnly)
        if (!tipDismissed) {
            WritingTipBar(onOpen = {
                focusManager.clearFocus()
                onWritingHelp()
            }, onDismiss = { tipDismissed = true }, enabled = !readOnly)
            Spacer(Modifier.height(12.dp))
        }
    }
}
