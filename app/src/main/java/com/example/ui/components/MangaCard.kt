package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.IntRect
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.source.MangaModel
import com.example.ui.theme.CrimsonRed

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaCard(
    manga: MangaModel,
    onClick: () -> Unit,
    isFavorite: Boolean = false,
    onFavoriteToggle: (() -> Unit)? = null,
    isMarkedRead: Boolean = false,
    onMarkReadToggle: (() -> Unit)? = null,
    isNotInterested: Boolean = false,
    onNotInterestedToggle: (() -> Unit)? = null,
    showSource: Boolean = true,
    badgeText: String? = null,
    subtitle: String? = null,
    progressFraction: Float? = null,
    modifier: Modifier = Modifier
) {
    val preview = LocalSynopsisPreview.current
    val haptic = LocalHapticFeedback.current
    var bounds by remember(manga.url) { mutableStateOf(IntRect.Zero) }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .onGloballyPositioned { coordinates ->
                val rect = coordinates.boundsInWindow()
                bounds = IntRect(rect.left.roundToInt(), rect.top.roundToInt(), rect.right.roundToInt(), rect.bottom.roundToInt())
            }
            .combinedClickable(onClick = onClick, onLongClickLabel = if (preview != null) "Ver sinopse em português" else null,
                onLongClick = preview?.let { show -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    show(manga, bounds)
                } })
            .testTag("manga_card_${manga.id}"),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.7f)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                AsyncImage(
                    model = manga.coverUrl,
                    contentDescription = manga.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Badges
                if (showSource || !badgeText.isNullOrBlank()) Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    if (showSource) {
                        Text(
                            text = manga.sourceId.uppercase(),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (!badgeText.isNullOrBlank()) {
                        if (showSource) Spacer(Modifier.size(4.dp))
                        Text(
                            text = badgeText,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("manga_badge_${manga.id}")
                        )
                    }
                }

                // Favorite heart and "Já lido" book icon overlay
                if (onFavoriteToggle != null || onMarkReadToggle != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (onFavoriteToggle != null) {
                            val favScale by animateFloatAsState(
                                targetValue = if (isFavorite) 1.2f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "card_fav_scale"
                            )

                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onFavoriteToggle()
                                },
                                modifier = Modifier
                                    .graphicsLayer {
                                        scaleX = favScale
                                        scaleY = favScale
                                    }
                                    .testTag("favorite_button_${manga.id}")
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                        .padding(5.dp)
                                )
                            }
                        }

                        if (onMarkReadToggle != null) {
                            val readScale by animateFloatAsState(
                                targetValue = if (isMarkedRead) 1.15f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "card_read_scale"
                            )

                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onMarkReadToggle()
                                },
                                modifier = Modifier
                                    .graphicsLayer {
                                        scaleX = readScale
                                        scaleY = readScale
                                    }
                                    .testTag("mark_read_button_${manga.id}")
                            ) {
                                Icon(
                                    imageVector = if (isMarkedRead) Icons.AutoMirrored.Filled.MenuBook else Icons.AutoMirrored.Outlined.MenuBook,
                                    contentDescription = if (isMarkedRead) "Desmarcar como já lido" else "Marcar como já lido",
                                    tint = if (isMarkedRead) Color.White else Color.White,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .background(
                                            if (isMarkedRead) MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f)
                                            else Color.Black.copy(alpha = 0.5f),
                                            RoundedCornerShape(16.dp)
                                        )
                                        .padding(5.dp)
                                )
                            }
                        }
                    }
                }

                if (onNotInterestedToggle != null) {
                    val blockScale by animateFloatAsState(
                        targetValue = if (isNotInterested) 1.15f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "card_block_scale"
                    )
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onNotInterestedToggle()
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 2.dp, bottom = if (progressFraction != null) 4.dp else 2.dp)
                            .graphicsLayer {
                                scaleX = blockScale
                                scaleY = blockScale
                            }
                            .testTag("not_interested_button_${manga.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = if (isNotInterested) "Remover de sem interesse" else "Marcar como sem interesse",
                            tint = Color.White,
                            modifier = Modifier
                                .size(28.dp)
                                .background(
                                    if (isNotInterested) MaterialTheme.colorScheme.error.copy(alpha = 0.92f)
                                    else Color.Black.copy(alpha = 0.5f),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(5.dp)
                        )
                    }
                }

                // Optional bottom reading progress bar
                if (progressFraction != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                .height(4.dp)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                Text(
                    text = manga.title,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
