package com.myjournal

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.myjournal.data.StagedPage
import com.myjournal.data.CaptureRepository

internal data class CoverArt(val id: String, val label: String, val drawable: Int)

internal val coverArts = listOf(
    CoverArt("landscape", "Lakeside", R.drawable.entry_landscape),
    CoverArt("morning", "Slow morning", R.drawable.entry_morning_mug),
    CoverArt("flowers", "Wildflowers", R.drawable.entry_wildflowers),
    CoverArt("journal", "Open journal", R.drawable.entry_open_journal),
    CoverArt("van_gogh_sunflowers", "Sunflowers", R.drawable.entry_van_gogh_sunflowers)
)

internal fun coverDrawable(id: String?): Int? = coverArts.firstOrNull { it.id == id }?.drawable

@Composable
internal fun CoverArtPicker(selectedArt: String?, coverPhoto: StagedPage?, capture: CaptureRepository,
    onSelectArt: (String) -> Unit, onPickPhoto: () -> Unit, onRemovePhoto: () -> Unit, enabled: Boolean) {
    PaperCardSurface(Modifier.fillMaxWidth()) {
        Text("A picture for this entry", style = MaterialTheme.typography.titleMedium, color = Ink)
        Text("Choose an illustration, artwork, or your own photo.", style = MaterialTheme.typography.bodySmall, color = MutedInk)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            coverArts.forEach { art ->
                val active = selectedArt == art.id && coverPhoto == null
                Surface(modifier = Modifier.width(96.dp).semantics { contentDescription = "${art.label} cover"; selected = active }
                    .clickable(enabled = enabled) { onSelectArt(art.id) }, shape = RoundedCornerShape(18.dp),
                    color = PaperCard, border = BorderStroke(if (active) 2.dp else 1.dp, if (active) Sage else SoftLine)) {
                    Column(Modifier.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource(art.drawable), null,
                            Modifier.size(82.dp).clip(RoundedCornerShape(13.dp)), contentScale = ContentScale.Crop)
                        Spacer(Modifier.height(4.dp))
                        Text(art.label, style = MaterialTheme.typography.labelSmall, color = if (active) Sage else MutedInk,
                            maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            JournalSoftButton(onClick = onPickPhoto, enabled = enabled) { Text(if (coverPhoto == null) "＋ Choose my photo" else "Change photo") }
            if (coverPhoto != null) JournalSoftButton(onClick = onRemovePhoto, enabled = enabled) { Text("Remove") }
        }
        if (coverPhoto != null) {
            Spacer(Modifier.height(10.dp))
            PreviewImage(capture.stagedFile(coverPhoto.thumbnail), "Selected cover photo",
                Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
        }
    }
}
