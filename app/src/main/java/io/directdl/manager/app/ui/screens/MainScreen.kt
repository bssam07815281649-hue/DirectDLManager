package io.directdl.manager.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.directdl.manager.app.data.AppDatabase
import io.directdl.manager.app.data.DownloadEntity
import io.directdl.manager.app.data.DownloadStatus
import io.directdl.manager.app.download.DownloadScheduler
import io.directdl.manager.app.download.EnqueueRequest
import io.directdl.manager.app.ui.components.AddUrlDialog
import io.directdl.manager.app.ui.components.EditMetadataDialog
import io.directdl.manager.app.util.MediaCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class AppTab(val label: String) {
    DOWNLOADS("التنزيلات"),
    LIBRARY("المكتبة"),
    BROWSER("المتصفح")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    incomingUrl: String? = null,
    onIncomingUrlConsumed: () -> Unit = {},
    incomingBrowserUrl: String? = null,
    onIncomingBrowserUrlConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { AppDatabase.getInstance(context).downloadDao() }
    val downloads by dao.observeAll().collectAsState(initial = emptyList())
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTabIndex by remember { mutableIntStateOf(0) }
    val currentTab = AppTab.entries[currentTabIndex]
    var browserEverOpened by remember { mutableStateOf(false) }
    if (currentTab == AppTab.BROWSER) {
        browserEverOpened = true
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var addDialogInitialUrl by remember { mutableStateOf("") }
    var editingItem by remember { mutableStateOf<DownloadEntity?>(null) }
    var playingVideo by remember { mutableStateOf<DownloadEntity?>(null) }

    val availableSubtitles = remember(downloads) {
        downloads.filter {
            it.status == DownloadStatus.COMPLETED && it.category == MediaCategory.SUBTITLE.name
        }
    }

    LaunchedEffect(incomingUrl) {
        if (!incomingUrl.isNullOrBlank()) {
            addDialogInitialUrl = incomingUrl
            showAddDialog = true
            currentTabIndex = 0
            onIncomingUrlConsumed()
        }
    }

    LaunchedEffect(incomingBrowserUrl) {
        if (!incomingBrowserUrl.isNullOrBlank()) {
            browserEverOpened = true
            currentTabIndex = 2
        }
    }

    val activeVideo = playingVideo
    if (activeVideo != null) {
        VideoPlayerScreen(
            video = activeVideo,
            availableSubtitles = availableSubtitles,
            onBack = { playingVideo = null },
            onSubtitleSelected = { subPath, subId ->
                scope.launch {
                    dao.linkSubtitle(activeVideo.id, subPath, subId)
                }
            }
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            // Hide outer top bar on Browser tab to maximize web page space (44dp compact bar inside BrowserScreen)
            if (currentTab != AppTab.BROWSER) {
                TopAppBar(
                    title = {
                        Text(
                            if (currentTab == AppTab.DOWNLOADS) "التنزيلات المباشرة" else "مكتبة المسلسلات والأفلام"
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        },
        floatingActionButton = {
            if (currentTab == AppTab.DOWNLOADS) {
                FloatingActionButton(
                    onClick = {
                        addDialogInitialUrl = ""
                        showAddDialog = true
                    }
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "إضافة رابط")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == AppTab.DOWNLOADS,
                    onClick = { currentTabIndex = 0 },
                    icon = { Icon(Icons.Filled.Download, contentDescription = null) },
                    label = { Text(AppTab.DOWNLOADS.label) }
                )
                NavigationBarItem(
                    selected = currentTab == AppTab.LIBRARY,
                    onClick = { currentTabIndex = 1 },
                    icon = { Icon(Icons.Filled.VideoLibrary, contentDescription = null) },
                    label = { Text(AppTab.LIBRARY.label) }
                )
                NavigationBarItem(
                    selected = currentTab == AppTab.BROWSER,
                    onClick = { currentTabIndex = 2 },
                    icon = { Icon(Icons.Filled.Language, contentDescription = null) },
                    label = { Text(AppTab.BROWSER.label) }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (browserEverOpened) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (currentTab == AppTab.BROWSER) {
                                Modifier
                            } else {
                                Modifier.graphicsLayer { alpha = 0f }
                            }
                        )
                        .zIndex(if (currentTab == AppTab.BROWSER) 1f else 0f)
                ) {
                    BrowserScreen(
                        onDownloadQueued = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        externalUrl = incomingBrowserUrl,
                        onExternalUrlConsumed = onIncomingBrowserUrlConsumed
                    )
                }
            }
            if (currentTab == AppTab.DOWNLOADS) {
                Box(modifier = Modifier.fillMaxSize().zIndex(2f)) {
                    DownloadsScreen(
                        downloads = downloads,
                        onPause = { item -> scope.launch { DownloadScheduler.pause(context, item.id) } },
                        onResume = { item -> scope.launch { DownloadScheduler.resume(context, item.id) } },
                        onDelete = { item ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    item.localPath?.let { path -> runCatching { File(path).delete() } }
                                }
                                dao.deleteById(item.id)
                                snackbarHostState.showSnackbar("تم حذف ${item.fileName}")
                            }
                        },
                        onPlay = { item -> playingVideo = item },
                        onEditMetadata = { item -> editingItem = item }
                    )
                }
            }
            if (currentTab == AppTab.LIBRARY) {
                Box(modifier = Modifier.fillMaxSize().zIndex(2f)) {
                    LibraryScreen(
                        downloads = downloads,
                        onPlayVideo = { item -> playingVideo = item },
                        onEditMetadata = { item -> editingItem = item }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddUrlDialog(
            initialUrl = addDialogInitialUrl,
            onDismiss = { showAddDialog = false },
            onAdd = { url, isSub ->
                showAddDialog = false
                scope.launch {
                    try {
                        DownloadScheduler.enqueue(
                            context,
                            EnqueueRequest(url = url, isSubtitleHint = isSub)
                        )
                        snackbarHostState.showSnackbar("تمت إضافة الرابط إلى قائمة التنزيل")
                    } catch (e: Throwable) {
                        snackbarHostState.showSnackbar("حدث خطأ: ${e.localizedMessage ?: "تعذر بدء التنزيل"}")
                    }
                }
            }
        )
    }

    val currentEdit = editingItem
    if (currentEdit != null) {
        EditMetadataDialog(
            item = currentEdit,
            availableSubtitles = availableSubtitles,
            onDismiss = { editingItem = null },
            onSave = { kind, title, season, episode, linkedSub ->
                editingItem = null
                scope.launch {
                    dao.updateMetadata(currentEdit.id, kind.name, title, season, episode)
                    if (currentEdit.category == MediaCategory.VIDEO.name) {
                        dao.linkSubtitle(currentEdit.id, linkedSub?.localPath, linkedSub?.id)
                    }
                    snackbarHostState.showSnackbar("تم تحديث التصنيف والترجمة")
                }
            }
        )
    }
}
