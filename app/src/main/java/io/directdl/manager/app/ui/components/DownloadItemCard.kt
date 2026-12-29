package io.directdl.manager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
fun DownloadItemCard(
    item: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit,
    onEditMetadata: () -> Unit,
    modifier: Modifier = Modifier
) {
    val category = runCatching { MediaCategory.valueOf(item.category) }.getOrDefault(MediaCategory.OTHER)
    val contentKind = runCatching { ContentKind.valueOf(item.contentKind) }.getOrDefault(ContentKind.OTHER)
    val icon: ImageVector = when (category) {
        MediaCategory.VIDEO -> Icons.Filled.VideoFile
        MediaCategory.AUDIO -> Icons.Filled.AudioFile
        MediaCategory.SUBTITLE -> Icons.Filled.Subtitles
        MediaCategory.ARCHIVE -> Icons.Filled.FolderZip
        MediaCategory.DOCUMENT, MediaCategory.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
    val iconBg = when (category) {
        MediaCategory.VIDEO -> MaterialTheme.colorScheme.primaryContainer
        MediaCategory.SUBTITLE -> MaterialTheme.colorScheme.secondaryContainer
        MediaCategory.AUDIO -> Color(0xFFFFE0B2)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val iconTint = when (category) {
        MediaCategory.VIDEO -> MaterialTheme.colorScheme.primary
        MediaCategory.SUBTITLE -> MaterialTheme.colorScheme.secondary
        MediaCategory.AUDIO -> Color(0xFFE65100)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val progress = if (item.totalBytes > 0L) {
        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = category.arabicLabel,
                        tint = iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Format badge (e.g., "ترجمة • SRT", "فيديو • MP4")
                        Surface(
                            color = iconBg,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = FormatUtils.badgeLabel(category, item.extension),
                                style = MaterialTheme.typography.labelSmall,
                                color = iconTint,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 10.sp
                            )
                        }

                        // Series / Season / Episode badge
                        if (contentKind == ContentKind.SERIES && (item.seasonNumber != null || item.episodeNumber != null)) {
                            val epLabel = buildString {
                                append(item.seriesTitle.take(18))
                                if (item.seasonNumber != null) append(" م${item.seasonNumber}")
                                if (item.episodeNumber != null) append(" ح${item.episodeNumber}")
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = epLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Linked subtitle badge for videos
                        if (category == MediaCategory.VIDEO && !item.linkedSubtitlePath.isNullOrBlank()) {
                            Surface(
                                color = Color(0xFFE0F2F1),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "ترجمة ✓",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF00695C),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.QUEUED) {
                Spacer(modifier = Modifier.height(8.dp))
                if (item.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                } else if (item.status == DownloadStatus.DOWNLOADING) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val statusText = when (item.status) {
                        DownloadStatus.QUEUED -> "في قائمة الانتظار..."
                        DownloadStatus.DOWNLOADING -> {
                            val pct = if (item.totalBytes > 0L) " (${(progress * 100).toInt()}%)" else ""
                            val spd = if (item.speedBytesPerSec > 0L) " • ${FormatUtils.formatBytes(item.speedBytesPerSec)}/ث" else ""
                            "${FormatUtils.formatBytes(item.downloadedBytes)} / ${FormatUtils.formatBytes(item.totalBytes)}$pct$spd"
                        }
                        DownloadStatus.PAUSED -> "متوقف مؤقتاً • ${FormatUtils.formatBytes(item.downloadedBytes)}"
                        DownloadStatus.COMPLETED -> "مكتمل • ${FormatUtils.formatBytes(item.totalBytes)}"
                        DownloadStatus.FAILED -> item.errorMessage ?: "فشل التنزيل"
                        else -> item.status
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (item.status) {
                            DownloadStatus.COMPLETED -> Icon(
                                Icons.Filled.CheckCircle, null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            DownloadStatus.FAILED -> Icon(
                                Icons.Filled.ErrorOutline, null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp)
                            )
                            else -> Unit
                        }
                        if (item.status == DownloadStatus.COMPLETED || item.status == DownloadStatus.FAILED) {
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.status == DownloadStatus.COMPLETED && category == MediaCategory.VIDEO) {
                        IconButton(onClick = onPlay, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "تشغيل مع الترجمة",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                        IconButton(onClick = onPause, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.Pause, contentDescription = "إيقاف مؤقت")
                        }
                    }
                    if (item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.FAILED) {
                        IconButton(onClick = onResume, modifier = Modifier.size(34.dp)) {
                            Icon(
                                if (item.status == DownloadStatus.FAILED) Icons.Filled.Refresh else Icons.Filled.PlayArrow,
                                contentDescription = "استئناف",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (item.status == DownloadStatus.COMPLETED) {
                        IconButton(onClick = onEditMetadata, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "تعديل التصنيف والترجمة",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "حذف",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
