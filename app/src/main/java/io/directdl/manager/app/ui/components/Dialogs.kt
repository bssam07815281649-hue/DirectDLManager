package io.directdl.manager.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.directdl.manager.app.data.DownloadEntity
import io.directdl.manager.app.util.ContentKind
import io.directdl.manager.app.util.MediaCategory
import io.directdl.manager.app.util.UrlValidationResult
import io.directdl.manager.app.util.UrlValidator

@Composable
fun AddUrlDialog(
    initialUrl: String = "",
    onDismiss: () -> Unit,
    onAdd: (url: String, isSubtitle: Boolean) -> Unit
) {
    var url by remember { mutableStateOf(initialUrl) }
    var isSubtitle by remember { mutableStateOf(false) }
    val validation = remember(url) { UrlValidator.validate(url) }
    val errorText = if (url.isNotBlank() && validation is UrlValidationResult.Invalid) validation.reasonArabic else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة رابط تنزيل مباشر") },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("الرابط المباشر") },
                    placeholder = { Text("https://example.com/episode1.mp4") },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = {
                        if (errorText != null) Text(errorText)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                FilterChip(
                    selected = isSubtitle,
                    onClick = { isSubtitle = !isSubtitle },
                    label = { Text("هذا الملف هو ملف ترجمة (SRT/VTT)") }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = validation is UrlValidationResult.Valid,
                onClick = { onAdd(url.trim(), isSubtitle) }
            ) {
                Text("بدء التنزيل")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun EditMetadataDialog(
    item: DownloadEntity,
    availableSubtitles: List<DownloadEntity>,
    onDismiss: () -> Unit,
    onSave: (
        kind: ContentKind,
        title: String,
        season: Int?,
        episode: Int?,
        linkedSubtitle: DownloadEntity?
    ) -> Unit
) {
    var kind by remember {
        mutableStateOf(runCatching { ContentKind.valueOf(item.contentKind) }.getOrDefault(ContentKind.SERIES))
    }
    var title by remember { mutableStateOf(item.seriesTitle) }
    var seasonText by remember { mutableStateOf(item.seasonNumber?.toString().orEmpty()) }
    var episodeText by remember { mutableStateOf(item.episodeNumber?.toString().orEmpty()) }
    var selectedSubId by remember { mutableStateOf(item.linkedSubtitleId) }
    val isVideo = item.category == MediaCategory.VIDEO.name

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تنظيم الحلقة والترجمة") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContentKind.entries.forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = { kind = option },
                            label = { Text(option.arabicLabel) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (kind == ContentKind.SERIES) "اسم المسلسل" else "الاسم / العنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (kind == ContentKind.SERIES) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = seasonText,
                            onValueChange = { seasonText = it.filter(Char::isDigit) },
                            label = { Text("الموسم") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = episodeText,
                            onValueChange = { episodeText = it.filter(Char::isDigit) },
                            label = { Text("الحلقة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (isVideo && availableSubtitles.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "ربط ملف ترجمة:",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSubId = null }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedSubId == null, onClick = { selectedSubId = null })
                        Text("بدون ترجمة مرفقة", style = MaterialTheme.typography.bodySmall)
                    }
                    availableSubtitles.forEach { sub ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSubId = sub.id }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedSubId == sub.id, onClick = { selectedSubId = sub.id })
                            Column {
                                Text(
                                    sub.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    sub.extension.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosenSub = availableSubtitles.firstOrNull { it.id == selectedSubId }
                    onSave(
                        kind,
                        title.trim().ifEmpty { item.seriesTitle },
                        if (kind == ContentKind.SERIES) seasonText.toIntOrNull() else null,
                        if (kind == ContentKind.SERIES) episodeText.toIntOrNull() else null,
                        chosenSub
                    )
                }
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        },
        shape = RoundedCornerShape(16.dp)
    )
}
