package blbl.cat3399.aerial.subtitle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Zero-GPU-blur translucent rounded black subtitle overlay.
 * Updated purely via Compose state from O(log n) binary search on the playback ticker;
 * never rebuilds ExoPlayer MediaSource.
 */
@Composable
fun SubtitleOverlay(
    text: String?,
    fontSize: SubtitleFontSize,
    modifier: Modifier = Modifier,
) {
    if (text.isNullOrBlank()) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xB8000000))
                .padding(horizontal = 16.dp, vertical = 7.dp),
        ) {
            BasicText(
                text = text,
                style = TextStyle(
                    color = Color.White,
                    fontSize = fontSize.sp.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = (fontSize.sp * 1.32f).sp,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}
