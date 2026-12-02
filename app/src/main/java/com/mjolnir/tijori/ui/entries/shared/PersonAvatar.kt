package com.mjolnir.tijori.ui.entries.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import com.mjolnir.tijori.ui.theme.TijoriTheme

/** First letter of [name], upper-cased; "?" for a blank name. */
fun personInitial(name: String): String =
    name.trim().firstOrNull()?.uppercase() ?: "?"

/** The person's initial in a tonal circle. Decorative: the name is shown next to it by callers. */
@Composable
fun PersonAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = TijoriTheme.spacing.xxl,
) {
    val initial = remember(name) { personInitial(name) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.tertiaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}
