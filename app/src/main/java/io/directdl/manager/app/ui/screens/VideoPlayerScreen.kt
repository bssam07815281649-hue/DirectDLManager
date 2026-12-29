package io.directdl.manager.app.ui.screens

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.util.TypedValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import io.directdl.manager.app.data.DownloadEntity
import io.directdl.manager.app.util.FormatUtils
import java.io.File

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    video: DownloadEntity,
    availableSubtitles: List<DownloadEntity>,
    onBack: () -> Unit,
    onSubtitleSelected: (subPath: String?, subId: Long?) -> Unit
) {
    val context = LocalContext.current
    var activeSubtitleUri by remember {
        mutableStateOf(
            video.linkedSubtitlePath?.takeIf { File(it).exists() }?.let { Uri.fromFile(File(it)) }
        )
    }
    var activeSubtitleLabel by remember {
        mutableStateOf(
            video.linkedSubtitlePath?.let { File(it).name }.orEmpty()
        )
    }
    var showSubtitlePicker by remember { mutableStateOf(false) }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                // Copy picked subtitle into cache as UTF-8 so ExoPlayer reads Arabic cleanly
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    val sniffed = FormatUtils.sniffSubtitleFormat(bytes)
                    val ext = sniffed?.extension ?: "srt"
                    val cached = File(context.cacheDir, "picked_sub_${video.id}.$ext")
                    cached.writeText(FormatUtils.decodeSubtitleText(bytes))
                    activeSubtitleUri = Uri.fromFile(cached)
                    activeSubtitleLabel = cached.name
                    onSubtitleSelected(cached.absolutePath, null)
                }
            } catch (_: Exception) {
                activeSubtitleUri = uri
                activeSubtitleLabel = uri.lastPathSegment ?: "ترجمة خارجية"
            }
        }
    }

    val videoUri = remember(video) {
        val local = video.localPath?.let { File(it) }
        if (local != null && local.exists()) {
            Uri.fromFile(local)
        } else {
            video.publicUri?.let { Uri.parse(it) } ?: Uri.parse(video.url)
        }
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(videoUri, activeSubtitleUri) {
        val lastPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val mediaItemBuilder = MediaItem.Builder().setUri(videoUri)

        val subUri = activeSubtitleUri
        if (subUri != null) {
            val subExt = FormatUtils.extractExtension(activeSubtitleLabel.ifEmpty { subUri.toString() })
            val subMime = when (subExt) {
                "vtt" -> MimeTypes.TEXT_VTT
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(subMime)
                .setLanguage("ar")
                .setLabel(activeSubtitleLabel.ifEmpty { "ترجمة" })
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }

        exoPlayer.setMediaItem(mediaItemBuilder.build())
        exoPlayer.prepare()
        if (lastPos > 0L) exoPlayer.seekTo(lastPos)
        exoPlayer.playWhenReady = true

        onDispose { }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    subtitleView?.apply {
                        setStyle(
                            CaptionStyleCompat(
                                AndroidColor.WHITE,
                                AndroidColor.argb(170, 0, 0, 0),
                                AndroidColor.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                AndroidColor.BLACK,
                                null
                            )
                        )
                        setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    }
                }
            }
        )

        // Overlay top bar with back button & subtitle selector
        Surface(
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(video.seriesTitle.ifBlank { video.fileName })
                            if (video.seasonNumber != null) append(" • م${video.seasonNumber}")
                            if (video.episodeNumber != null) append(" ح${video.episodeNumber}")
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeSubtitleLabel.isNotBlank()) {
                        Text(
                            text = "الترجمة: $activeSubtitleLabel",
                            color = Color(0xFF80CBC4),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { showSubtitlePicker = true }) {
                    Icon(
                        Icons.Filled.Subtitles,
                        contentDescription = "اختيار الترجمة",
                        tint = if (activeSubtitleUri != null) Color(0xFF64FFDA) else Color.White
                    )
                }
            }
        }
    }

    if (showSubtitlePicker) {
        ModalBottomSheet(onDismissRequest = { showSubtitlePicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("اختيار ملف الترجمة", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        showSubtitlePicker = false
                        openDocLauncher.launch(arrayOf("*/*"))
                    }) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("من الجهاز")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            activeSubtitleUri = null
                            activeSubtitleLabel = ""
                            onSubtitleSelected(null, null)
                            showSubtitlePicker = false
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = activeSubtitleUri == null,
                        onClick = {
                            activeSubtitleUri = null
                            activeSubtitleLabel = ""
                            onSubtitleSelected(null, null)
                            showSubtitlePicker = false
                        }
                    )
                    Text("إيقاف الترجمة")
                }

                availableSubtitles.forEach { sub ->
                    val subPath = sub.localPath
                    val isSelected = subPath != null && activeSubtitleUri?.path == subPath
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (subPath != null && File(subPath).exists()) {
                                    activeSubtitleUri = Uri.fromFile(File(subPath))
                                    activeSubtitleLabel = sub.fileName
                                    onSubtitleSelected(subPath, sub.id)
                                }
                                showSubtitlePicker = false
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    if (subPath != null && File(subPath).exists()) {
                                        activeSubtitleUri = Uri.fromFile(File(subPath))
                                        activeSubtitleLabel = sub.fileName
                                        onSubtitleSelected(subPath, sub.id)
                                    }
                                    showSubtitlePicker = false
                                }
                            )
                            Column {
                                Text(
                                    sub.fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    FormatUtils.badgeLabel(
                                        io.directdl.manager.app.util.MediaCategory.SUBTITLE,
                                        sub.extension
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
