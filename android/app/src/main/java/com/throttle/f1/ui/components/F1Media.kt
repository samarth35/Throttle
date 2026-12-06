package com.throttle.f1.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.throttle.f1.ui.theme.parseHexColor

fun nationalityToFlag(raw: String?): String {
    val s = raw.orEmpty().trim()
    if (s.isEmpty()) return "🏁"
    if (s.codePoints().anyMatch { it in 0x1F1E6..0x1F1FF }) return s

    // Convert 2-letter ISO code ("GB", "IT", "MC", etc.) directly to Unicode regional flag
    if (s.length == 2 && s[0].isLetter() && s[1].isLetter()) {
        val up = s.uppercase()
        val code = if (up == "UK") "GB" else up
        val cp1 = 0x1F1E6 + (code[0].code - 'A'.code)
        val cp2 = 0x1F1E6 + (code[1].code - 'A'.code)
        return String(intArrayOf(cp1, cp2), 0, 2)
    }

    return when (s.lowercase()) {
        "british", "uk", "united kingdom", "great britain", "england" -> "🇬🇧"
        "dutch", "netherlands" -> "🇳🇱"
        "monegasque", "monaco" -> "🇲🇨"
        "spanish", "spain" -> "🇪🇸"
        "australian", "australia" -> "🇦🇺"
        "italian", "italy" -> "🇮🇹"
        "french", "france" -> "🇫🇷"
        "german", "germany" -> "🇩🇪"
        "japanese", "japan" -> "🇯🇵"
        "mexican", "mexico" -> "🇲🇽"
        "canadian", "canada" -> "🇨🇦"
        "thai", "thailand" -> "🇹🇭"
        "brazilian", "brazil" -> "🇧🇷"
        "argentine", "argentinian", "argentina" -> "🇦🇷"
        "new zealander", "new zealand" -> "🇳🇿"
        "finnish", "finland" -> "🇫🇮"
        "american", "usa", "united states", "miami", "las vegas", "austin" -> "🇺🇸"
        "chinese", "china" -> "🇨🇳"
        "danish", "denmark" -> "🇩🇰"
        "austrian", "austria" -> "🇦🇹"
        "swiss", "switzerland" -> "🇨🇭"
        "belgian", "belgium" -> "🇧🇪"
        "polish", "poland" -> "🇵🇱"
        "swedish", "sweden" -> "🇸🇪"
        "irish", "ireland" -> "🇮🇪"
        "indian", "india" -> "🇮🇳"
        "emirati", "uae", "united arab emirates", "abu dhabi" -> "🇦🇪"
        "bahraini", "bahrain" -> "🇧🇭"
        "saudi", "saudi arabia" -> "🇸🇦"
        "azerbaijani", "azerbaijan" -> "🇦🇿"
        "singaporean", "singapore" -> "🇸🇬"
        "hungarian", "hungary" -> "🇭🇺"
        "qatari", "qatar" -> "🇶🇦"
        else -> "🏁"
    }
}

@Composable
fun NationalityBadge(
    nationality: String?,
    label: String? = null,
    modifier: Modifier = Modifier,
) {
    val flag = nationalityToFlag(nationality)
    val cleanNat = nationality?.trim().orEmpty()
    val displayText = label ?: cleanNat.takeIf {
        it.isNotBlank() && !it.codePoints().anyMatch { cp -> cp in 0x1F1E6..0x1F1FF }
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = flag, fontSize = 13.sp)
        if (!displayText.isNullOrBlank()) {
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
            )
        }
    }
}

@Composable
fun DriverAvatarBadge(
    headshotUrl: String?,
    tla: String,
    teamColour: String,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val accent = parseHexColor(teamColour)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.24f))
            .border(1.5.dp, accent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tla.take(3),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = (size.value * 0.28f).sp,
            fontWeight = FontWeight.Bold,
        )
        if (!headshotUrl.isNullOrBlank()) {
            AsyncImage(
                model = headshotUrl,
                contentDescription = tla,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        }
    }
}

/**
 * F1 team logo URLs are white (`*logowhite.webp`), so rendering them inside a rich dark
 * obsidian + team-tinted badge ensures bright, vivid crest contrast in BOTH Dark Black and White modes.
 */
@Composable
fun TeamLogoBadge(
    logoUrl: String?,
    teamColour: String,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    val accent = parseHexColor(teamColour)
    val badgeBg = lerp(Color(0xFF121622), accent, 0.22f)
    if (!logoUrl.isNullOrBlank()) {
        Box(
            modifier = modifier
                .size(size + 8.dp)
                .clip(RoundedCornerShape(percent = 32))
                .background(badgeBg)
                .border(1.2.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(percent = 32))
                .padding(3.5.dp),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size),
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(size * 0.65f)
                .clip(CircleShape)
                .background(accent)
        )
    }
}
