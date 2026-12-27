package com.magma.player.ui.components

import androidx.compose.ui.draw.drawBehind
import com.magma.player.ui.theme.MagmaPanel
import com.magma.player.ui.theme.MagmaTrack
import androidx.compose.ui.res.stringResource
import com.magma.player.ui.navigation.trackArtworkMotion
import androidx.compose.foundation.background
import com.magma.player.ui.atmosphere.magmaPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.DropdownMenu
import com.magma.player.ui.feedback.DropdownMenuItem
import androidx.compose.material3.Icon
import com.magma.player.ui.feedback.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.magma.player.ui.theme.MagmaDesign
import com.magma.player.ui.atmosphere.weatherSurface
import kotlin.random.Random
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.magma.player.ui.atmosphere.artworkDepth
import com.magma.player.R
import com.magma.player.data.model.Track
import com.magma.player.ui.theme.MagmaEmber
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaRed
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary
import com.magma.player.util.formatDuration

/** One entry of a track's overflow menu. */
data class MenuItem(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/**
 * Album artwork with a magma-flame placeholder while the cover loads
 * (or when the file has no embedded art).
 */
@Composable
fun AlbumArt(
    uri: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    contentDescription: String? = null,
    identity: String = uri.orEmpty(),
    shapeOverride: androidx.compose.ui.graphics.Shape? = null,
) {
    val shape = shapeOverride ?: RoundedCornerShape(cornerRadius)
    val seed = identity.hashCode()
    val palette = MagmaDesign.ArtworkShades
    val color = palette[Math.floorMod(seed, palette.size)]
    val localUri = uri?.takeIf { it.startsWith("content://") || it.startsWith("file://") }
    val description = if (contentDescription == null) Modifier else Modifier.semantics {
        this.contentDescription = contentDescription
    }
    Box(
        modifier = modifier.artworkDepth(strong = cornerRadius >= 18.dp)
            .clip(shape).weatherSurface(identity, detailed = cornerRadius >= 18.dp).then(description),
    ) {
        Box(Modifier.matchParentSize().drawWithCache {
            val random = Random(seed)
            val focus = Offset(size.width * (.3f + random.nextFloat() * .4f), size.height * .36f)
            val glow = Brush.radialGradient(listOf(color, MagmaDesign.ArtworkDark),
                center = focus, radius = size.maxDimension.coerceAtLeast(1f))
            val ridge = Path().apply {
                moveTo(0f, size.height * .72f)
                repeat(9) { index ->
                    lineTo(size.width * (index + 1) / 10f, size.height * (.44f + random.nextFloat() * .29f))
                }
                lineTo(size.width, size.height * .74f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            val flecks = List(12) {
                Offset(random.nextFloat() * size.width, random.nextFloat() * size.height * .68f)
            }
            val ash = lerp(color, MagmaDesign.ArtworkDark, .65f)
            onDrawBehind {
                drawRect(glow)
                drawPath(ridge, ash)
                flecks.forEach { drawCircle(MagmaEmber.copy(alpha = .57f), size.minDimension * .008f, it) }
            }
        })
        if (localUri != null) {
            AsyncImage(
                model = localUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * A single row of the library / queue lists.
 * Shows artwork, title, artist, duration and an overflow menu with the
 * actions that make sense for the current context.
 */
@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    isCurrent: Boolean = false,
    showArt: Boolean = true,
    menuItems: List<MenuItem> = emptyList(),
    trailing: @Composable (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .magmaPress(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Text(
                text = (index + 1).toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MagmaTextSecondary,
                modifier = Modifier.width(28.dp),
            )
        } else if (showArt) {
            AlbumArt(
                uri = track.albumArtUri,
                identity = track.uri,
                modifier = Modifier.size(44.dp).trackArtworkMotion(track.uri),
                cornerRadius = 6.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) MagmaOrange else MagmaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOf(track.artist, track.album)
                .filter { it.isNotBlank() && it != "Sconosciuto" }
                .joinToString(" · ")
                .ifBlank { stringResource(R.string.unknown_metadata) }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MagmaTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (track.durationMs > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = formatDuration(track.durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = MagmaTextSecondary,
            )
        }

        if (trailing != null) {
            Spacer(modifier = Modifier.width(4.dp))
            trailing()
        }

        if (menuItems.isNotEmpty()) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.media_more_options),
                        tint = MagmaTextSecondary,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    menuItems.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.label) },
                            leadingIcon = { Icon(item.icon, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                item.onClick()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Section title with an optional "show all" action. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = MagmaDesign.ScreenMargin, end = MagmaDesign.ScreenMargin - 8.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MagmaTextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MagmaOrange,
                modifier = Modifier
                    .magmaPress(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.MusicNote,
    hint: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MagmaRed.copy(alpha = 0.8f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MagmaTextPrimary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (hint != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MagmaTextSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** Small label chip used for technical values. */
@Composable
fun InfoChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MagmaPanel)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MagmaTextSecondary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MagmaTextPrimary,
        )
    }
}

/** Gradient bar used under the mini player to hint at the playback progress. */
@Composable
fun ProgressLine(position: () -> Float, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .drawBehind {
                drawRect(MagmaTrack)
                val done = size.width * position().coerceIn(0f, 1f)
                if (done >= 1f) drawRect(Brush.horizontalGradient(listOf(MagmaRed, MagmaOrange), endX = done), size = size.copy(width = done))
            }
    )
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularProgressIndicator(
            color = MagmaOrange,
            modifier = Modifier.size(36.dp),
        )
    }
}
