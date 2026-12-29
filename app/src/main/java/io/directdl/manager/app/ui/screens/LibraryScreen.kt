package io.directdl.manager.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.directdl.manager.app.data.DownloadEntity
import io.directdl.manager.app.data.DownloadStatus
import io.directdl.manager.app.util.ContentKind
import io.directdl.manager.app.util.FormatUtils
import io.directdl.manager.app.util.MediaCategory

@Composable
fun LibraryScreen(
    downloads: List<DownloadEntity>,
    onPlayVideo: (DownloadEntity) -> Unit,
    onEditMetadata: (DownloadEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val completedVideos = remember(downloads) {
        downloads.filter {
            it.status == DownloadStatus.COMPLETED && it.category == MediaCategory.VIDEO.name
        }
    }

    val seriesGroups = remember(completedVideos) {
        completedVideos
            .filter { it.contentKind == ContentKind.SERIES.name }
            .groupBy { it.seriesTitle.ifBlank { "مسلسل غير معروف" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    val movies = remember(completedVideos) {
        completedVideos
            .filter { it.contentKind != ContentKind.SERIES.name }
            .sortedBy { it.seriesTitle.lowercase() }
    }

    val expandedSeries = remember { mutableStateMapOf<String, Boolean>() }

    if (completedVideos.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Filled.VideoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "مكتبة المسلسلات والأفلام فارغة",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "عند تنزيل أي حلقة أو فيلم، سيتم تنظيمه تلقائياً هنا حسب المسلسل والموسم",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (seriesGroups.isNotEmpty()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.Tv, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "المسلسلات (${seriesGroups.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            seriesGroups.forEach { (seriesName, episodes) ->
                item(key = "series_$seriesName") {
                    val isExpanded = expandedSeries.getOrPut(seriesName) { true }
                    val seasons = episodes.groupBy { it.seasonNumber ?: 1 }.toSortedMap()

                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedSeries[seriesName] = !isExpanded }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        seriesName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${seasons.size} موسم • ${episodes.size} حلقة",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = null
                                )
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                                    seasons.forEach { (seasonNum, seasonEps) ->
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
                                        Text(
                                            text = "الموسم $seasonNum",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                        )
                                        seasonEps
                                            .sortedWith(compareBy({ it.episodeNumber ?: Int.MAX_VALUE }, { it.createdAt }))
                                            .forEach { ep ->
                                                EpisodeRow(
                                                    episode = ep,
                                                    onPlay = { onPlayVideo(ep) },
                                                    onEdit = { onEditMetadata(ep) }
                                                )
                                            }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (movies.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.Movie, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "الأفلام (${movies.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            items(movies, key = { "movie_${it.id}" }) { movie ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    EpisodeRow(
                        episode = movie,
                        isMovie = true,
                        onPlay = { onPlayVideo(movie) },
                        onEdit = { onEditMetadata(movie) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: DownloadEntity,
    isMovie: Boolean = false,
    onPlay: () -> Unit,
    onEdit: () -> Unit
) {
    val hasSub = !episode.linkedSubtitlePath.isNullOrBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    isMovie -> episode.seriesTitle.ifBlank { episode.fileName }
                    episode.episodeNumber != null -> buildString {
                        append("الحلقة ${episode.episodeNumber}")
                        if (!episode.seriesTitle.isNullOrBlank()) append(" — ${episode.seriesTitle}")
                    }
                    else -> episode.fileName
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    FormatUtils.formatBytes(episode.totalBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasSub) {
                    Surface(
                        color = Color(0xFFE0F2F1),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Subtitles, null,
                                tint = Color(0xFF00695C),
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                "فيديو + ترجمة ✓",
                                color = Color(0xFF00695C),
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = "تعديل",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(onClick = onPlay, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "تشغيل",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
