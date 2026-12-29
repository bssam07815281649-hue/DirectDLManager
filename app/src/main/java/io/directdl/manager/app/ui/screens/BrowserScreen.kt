package io.directdl.manager.app.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.directdl.manager.app.download.DownloadScheduler
import io.directdl.manager.app.download.EnqueueRequest
import io.directdl.manager.app.util.FormatUtils
import io.directdl.manager.app.util.MediaCategory
import io.directdl.manager.app.util.UrlValidator
import kotlinx.coroutines.launch

data class DetectedMediaItem(
    val url: String,
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val category: MediaCategory,
    val isSubtitleHint: Boolean = false,
    val pageTitle: String? = null
)

private const val DEFAULT_HOME_URL = "https://www.google.com"

private const val MEDIA_SNIFFER_JS = """
(function() {
  var mediaRegex = /\.(mp4|mkv|webm|mov|m4v|3gp|avi|mp3|m4a|wav|ogg|flac|aac|srt|vtt|ass|ssa|sub)(\?|#|$)/i;
  var subRegex = /\.(srt|vtt|ass|ssa|sub)(\?|#|$)/i;
  var scanDoc = function(doc) {
    if (!doc) return;
    try {
      var report = function(url, isSub, label) {
        if (!url || !/^https?:\/\//i.test(url)) return;
        try {
          DirectDLBridge.onMediaFound(url, !!isSub, label || '');
        } catch(e) {}
      };
      doc.querySelectorAll('video, audio').forEach(function(el) {
        if (el.currentSrc) report(el.currentSrc, false, doc.title || '');
        if (el.src) report(el.src, false, doc.title || '');
        el.querySelectorAll('source').forEach(function(s) {
          if (s.src) report(s.src, false, doc.title || '');
        });
        el.querySelectorAll('track').forEach(function(t) {
          if (t.src) report(t.src, true, t.label || t.srclang || 'subtitle');
        });
      });
      doc.querySelectorAll('a[href]').forEach(function(a) {
        var href = a.href || '';
        if (mediaRegex.test(href)) {
          report(href, subRegex.test(href), (a.textContent || '').trim().slice(0, 60));
        }
      });
      doc.querySelectorAll('iframe').forEach(function(fr) {
        try {
          if (fr.contentDocument) scanDoc(fr.contentDocument);
        } catch(e) {}
      });
    } catch(e) {}
  };
  var scan = function() {
    scanDoc(document);
    try {
      if (window.performance && performance.getEntriesByType) {
        var entries = performance.getEntriesByType('resource') || [];
        for (var i = 0; i < entries.length; i++) {
          var name = entries[i].name || '';
          if (mediaRegex.test(name) || /[?&](file|sub|subtitle|name)=[^&]*\.(mp4|mkv|webm|srt|vtt|ass|ssa|sub)/i.test(name)) {
            var isSub = subRegex.test(name) || /[?&](sub|subtitle)=/i.test(name);
            try { DirectDLBridge.onMediaFound(name, isSub, document.title || ''); } catch(e) {}
          }
        }
      }
    } catch(e) {}
  };
  scan();
  if (!window.__directDLInterval) {
    window.__directDLInterval = setInterval(scan, 1500);
  }
})();
"""

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    onDownloadQueued: (message: String) -> Unit,
    externalUrl: String? = null,
    onExternalUrlConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initialUrl = remember { io.directdl.manager.app.util.BrowserPrefs.getLastUrl(context) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var urlInput by remember { mutableStateOf(initialUrl) }
    var pageTitle by remember { mutableStateOf("") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    val webViewHolder = remember { arrayOfNulls<WebView>(1) }
    val isDisposed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var webViewError by remember { mutableStateOf<String?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var showShortcutsSheet by remember { mutableStateOf(false) }
    var shortcuts by remember { mutableStateOf(io.directdl.manager.app.util.BrowserPrefs.getShortcuts(context)) }
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val detectedItems = remember { mutableStateListOf<DetectedMediaItem>() }

    androidx.compose.runtime.LaunchedEffect(externalUrl) {
        if (!externalUrl.isNullOrBlank()) {
            currentUrl = externalUrl
            urlInput = externalUrl
            io.directdl.manager.app.util.BrowserPrefs.saveLastPage(context, externalUrl)
            webViewHolder[0]?.post {
                if (!isDisposed.get()) {
                    try { webViewHolder[0]?.loadUrl(externalUrl) } catch (_: Throwable) {}
                }
            }
            onExternalUrlConsumed()
        }
    }

    fun addDetectedMedia(rawUrl: String, mimeHint: String? = null, isSubHint: Boolean = false, labelHint: String = "") {
        if (isDisposed.get()) return
        try {
            val cleanUrl = rawUrl.trim()
            if (!UrlValidator.isSupportedUrl(cleanUrl)) return
            if (UrlValidator.isStreamUrl(cleanUrl)) return

            val resolved = FormatUtils.resolveFileNameAndMime(
                url = cleanUrl,
                contentType = mimeHint,
                suggestedName = labelHint.takeIf { it.isNotBlank() && FormatUtils.extractExtension(it).isNotEmpty() },
                isSubtitleHint = isSubHint
            )
            val shouldAccept = isSubHint || FormatUtils.isDirectMediaUrl(cleanUrl, mimeHint)
            if (!shouldAccept) return

            if (detectedItems.none { it.url == cleanUrl }) {
                detectedItems.add(
                    0,
                    DetectedMediaItem(
                        url = cleanUrl,
                        fileName = resolved.fileName,
                        extension = resolved.extension,
                        mimeType = resolved.mimeType,
                        category = if (isSubHint) MediaCategory.SUBTITLE else resolved.category,
                        isSubtitleHint = isSubHint || resolved.category == MediaCategory.SUBTITLE,
                        pageTitle = pageTitle.ifBlank { null }
                    )
                )
            }
        } catch (_: Throwable) {
            // Never let media sniffing crash the browser
        }
    }

    fun safeLoadUrl(target: String) {
        try {
            val wv = webViewHolder[0] ?: return
            if (!isDisposed.get()) {
                wv.post {
                    if (!isDisposed.get()) {
                        try {
                            wv.loadUrl(target)
                        } catch (e: Throwable) {
                            webViewError = "تعذر فتح الرابط: ${e.localizedMessage ?: "خطأ غير معروف"}"
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            webViewError = "تعذر فتح الرابط: ${e.localizedMessage ?: "خطأ غير معروف"}"
        }
    }

    fun navigateTo(raw: String) {
        keyboardController?.hide()
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = try {
            when {
                trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
                trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
                else -> "https://www.google.com/search?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
            }
        } catch (_: Throwable) {
            "https://www.google.com"
        }
        urlInput = target
        webViewError = null
        io.directdl.manager.app.util.BrowserPrefs.saveLastPage(context, target, pageTitle)
        safeLoadUrl(target)
    }

    fun safeCookie(url: String): String? = try {
        CookieManager.getInstance().getCookie(url)
    } catch (_: Throwable) {
        null
    }

    fun enqueueItem(item: DetectedMediaItem) {
        val cookies = safeCookie(item.url) ?: safeCookie(currentUrl)
        val ua = try { webViewHolder[0]?.settings?.userAgentString } catch (_: Throwable) { null }
        scope.launch {
            try {
                DownloadScheduler.enqueue(
                    context,
                    EnqueueRequest(
                        url = item.url,
                        suggestedName = item.fileName,
                        mimeHint = item.mimeType,
                        cookies = cookies,
                        userAgent = ua,
                        referer = currentUrl,
                        pageTitle = item.pageTitle ?: pageTitle.ifBlank { null },
                        isSubtitleHint = item.isSubtitleHint
                    )
                )
                onDownloadQueued("بدأ تنزيل: ${item.fileName}")
            } catch (e: Throwable) {
                onDownloadQueued("تعذر بدء التنزيل: ${e.localizedMessage ?: "خطأ"}")
            }
        }
    }

    fun enqueueAllTogether(items: List<DetectedMediaItem>) {
        if (items.isEmpty()) return
        val ua = try { webViewHolder[0]?.settings?.userAgentString } catch (_: Throwable) { null }
        val reqs = items.map { item ->
            EnqueueRequest(
                url = item.url,
                suggestedName = item.fileName,
                mimeHint = item.mimeType,
                cookies = safeCookie(item.url) ?: safeCookie(currentUrl),
                userAgent = ua,
                referer = currentUrl,
                pageTitle = item.pageTitle ?: pageTitle.ifBlank { null },
                isSubtitleHint = item.isSubtitleHint
            )
        }
        scope.launch {
            try {
                DownloadScheduler.enqueueBatch(context, reqs)
                onDownloadQueued("بدأ تنزيل الحلقة مع الترجمة سوية (${items.size} ملفات)")
            } catch (e: Throwable) {
                onDownloadQueued("تعذر بدء التنزيل: ${e.localizedMessage ?: "خطأ"}")
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            val wv = webViewHolder[0]
            webViewHolder[0] = null
            if (wv != null) {
                try {
                    wv.stopLoading()
                    wv.removeJavascriptInterface("DirectDLBridge")
                    (wv.parent as? android.view.ViewGroup)?.removeView(wv)
                    wv.destroy()
                } catch (_: Throwable) {
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact 44dp merged navigation + URL bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            try {
                                val wv = webViewHolder[0]
                                if (wv != null && wv.canGoBack()) wv.goBack()
                            } catch (_: Throwable) {}
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            try {
                                val wv = webViewHolder[0]
                                if (wv != null && wv.canGoForward()) wv.goForward()
                            } catch (_: Throwable) {}
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "تقدم",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            try { webViewHolder[0]?.reload() } catch (_: Throwable) {}
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "إعادة التحميل",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { navigateTo(DEFAULT_HOME_URL) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Filled.Home,
                            contentDescription = "الرئيسية",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = { showShortcutsSheet = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            androidx.compose.material.icons.Icons.Filled.Bookmark,
                            contentDescription = "الاختصارات",
                            tint = if (shortcuts.any { it.url == currentUrl }) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { navigateTo(urlInput) }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (isLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }

            val err = webViewError
            if (err != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(err, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { navigateTo(DEFAULT_HOME_URL) }) {
                            Text("إعادة المحاولة")
                        }
                    }
                }
            } else {
                AndroidView(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    factory = { ctx ->
                        try {
                            WebView(ctx).apply {
                                layoutParams = android.view.ViewGroup.LayoutParams(
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                                try {
                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, true)
                                } catch (_: Throwable) {
                                }

                                addJavascriptInterface(
                                    object {
                                        @JavascriptInterface
                                        fun onMediaFound(url: String, isSub: Boolean, label: String) {
                                            if (isDisposed.get()) return
                                            try {
                                                post {
                                                    if (!isDisposed.get()) {
                                                        addDetectedMedia(
                                                            rawUrl = url,
                                                            isSubHint = isSub,
                                                            labelHint = label
                                                        )
                                                    }
                                                }
                                            } catch (_: Throwable) {
                                            }
                                        }
                                    },
                                    "DirectDLBridge"
                                )

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        if (isDisposed.get()) return
                                        loadProgress = newProgress
                                        if (newProgress >= 80) {
                                            try {
                                                view?.evaluateJavascript(MEDIA_SNIFFER_JS, null)
                                            } catch (_: Throwable) {
                                            }
                                        }
                                    }

                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        if (!isDisposed.get() && !title.isNullOrBlank()) {
                                            pageTitle = title
                                            io.directdl.manager.app.util.BrowserPrefs.saveLastPage(context, currentUrl, title)
                                        }
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val scheme = request?.url?.scheme?.lowercase() ?: return false
                                        return scheme != "http" && scheme != "https"
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        if (isDisposed.get()) return
                                        isLoading = true
                                        if (!url.isNullOrBlank() && url != currentUrl) {
                                            currentUrl = url
                                            urlInput = url
                                            detectedItems.clear()
                                            io.directdl.manager.app.util.BrowserPrefs.saveLastPage(context, url, pageTitle)
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (isDisposed.get()) return
                                        isLoading = false
                                        if (!url.isNullOrBlank()) {
                                            currentUrl = url
                                            urlInput = url
                                            io.directdl.manager.app.util.BrowserPrefs.saveLastPage(context, url, pageTitle)
                                        }
                                        try {
                                            view?.evaluateJavascript(MEDIA_SNIFFER_JS, null)
                                        } catch (_: Throwable) {
                                        }
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        if (!isDisposed.get()) {
                                            try {
                                                val scheme = request?.url?.scheme?.lowercase()
                                                if (scheme == "http" || scheme == "https") {
                                                    val reqUrl = request.url.toString()
                                                    if (FormatUtils.isDirectMediaUrl(reqUrl)) {
                                                        val accept = request.requestHeaders?.get("Accept")
                                                        val isSub = accept?.contains("text/vtt", true) == true ||
                                                            FormatUtils.extractExtension(reqUrl) in FormatUtils.SUBTITLE_EXTENSIONS
                                                        view?.post {
                                                            if (!isDisposed.get()) {
                                                                addDetectedMedia(rawUrl = reqUrl, isSubHint = isSub)
                                                            }
                                                        }
                                                    }
                                                }
                                            } catch (_: Throwable) {
                                            }
                                        }
                                        return null
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: android.webkit.RenderProcessGoneDetail?
                                    ): Boolean {
                                        webViewError = "توقف محرك المتصفح مؤقتاً. اضغط إعادة المحاولة."
                                        try {
                                            (view?.parent as? android.view.ViewGroup)?.removeView(view)
                                            view?.destroy()
                                        } catch (_: Throwable) {
                                        }
                                        webViewHolder[0] = null
                                        return true
                                    }
                                }

                                setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                                    if (isDisposed.get() || url.isNullOrBlank()) return@setDownloadListener
                                    try {
                                        val resolved = FormatUtils.resolveFileNameAndMime(
                                            url = url,
                                            contentDisposition = contentDisposition,
                                            contentType = mimetype
                                        )
                                        val cookies = safeCookie(url)
                                        scope.launch {
                                            try {
                                                DownloadScheduler.enqueue(
                                                    context,
                                                    EnqueueRequest(
                                                        url = url,
                                                        suggestedName = resolved.fileName,
                                                        mimeHint = resolved.mimeType,
                                                        cookies = cookies,
                                                        userAgent = userAgent,
                                                        referer = currentUrl,
                                                        pageTitle = pageTitle.ifBlank { null },
                                                        isSubtitleHint = resolved.category == MediaCategory.SUBTITLE
                                                    )
                                                )
                                                onDownloadQueued("بدأ تنزيل: ${resolved.fileName}")
                                            } catch (e: Throwable) {
                                                onDownloadQueued("تعذر بدء التنزيل: ${e.localizedMessage ?: "خطأ"}")
                                            }
                                        }
                                    } catch (_: Throwable) {
                                    }
                                }

                                webViewHolder[0] = this
                                post {
                                    if (!isDisposed.get()) {
                                        try {
                                            loadUrl(initialUrl)
                                        } catch (_: Throwable) {
                                        }
                                    }
                                }
                            }
                        } catch (e: Throwable) {
                            webViewError = "تعذر تشغيل المتصفح على هذا الجهاز: ${e.localizedMessage ?: "خطأ"}"
                            android.view.View(ctx)
                        }
                    }
                )
            }
        }

        // Always-visible direct Download button on the Browser screen
        val hasVideoItem = detectedItems.any { it.category == MediaCategory.VIDEO }
        val hasSubItem = detectedItems.any { it.category == MediaCategory.SUBTITLE }
        val fabLabel = when {
            detectedItems.isEmpty() -> "تنزيل الحلقة"
            hasVideoItem && hasSubItem -> "تنزيل الحلقة + الترجمة"
            detectedItems.size == 1 -> {
                if (detectedItems.first().category == MediaCategory.SUBTITLE) "تنزيل الترجمة" else "تنزيل الفيديو"
            }
            else -> "تنزيل (${detectedItems.size})"
        }

        ExtendedFloatingActionButton(
            onClick = {
                // Always trigger a fresh scan of DOM + iframes + performance resources
                try {
                    webViewHolder[0]?.evaluateJavascript(MEDIA_SNIFFER_JS, null)
                } catch (_: Throwable) {}
                when {
                    detectedItems.size == 1 -> enqueueItem(detectedItems.first())
                    hasVideoItem && hasSubItem -> {
                        enqueueAllTogether(detectedItems.toList())
                    }
                    else -> showSheet = true
                }
            },
            icon = { Icon(Icons.Filled.Download, contentDescription = null) },
            text = { Text(fabLabel) },
            containerColor = if (detectedItems.isNotEmpty()) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }

    if (showSheet) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }) {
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
                    Text(
                        "الملفات المكتشفة في الصفحة",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    androidx.compose.material3.TextButton(
                        onClick = {
                            try {
                                webViewHolder[0]?.evaluateJavascript(MEDIA_SNIFFER_JS, null)
                            } catch (_: Throwable) {}
                        }
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("إعادة فحص")
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    if (detectedItems.isEmpty()) {
                        "لم يتم التقاط ملف الفيديو بعد. شغّل الحلقة (اضغط Play) ثم اضغط «إعادة فحص» أو زر «تنزيل الحلقة»."
                    } else {
                        "تُحفظ كل ملف بصيغته الحقيقية وتُربط الترجمة بالفيديو تلقائياً."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))

                val hasVideo = detectedItems.any { it.category == MediaCategory.VIDEO }
                val hasSub = detectedItems.any { it.category == MediaCategory.SUBTITLE }
                if (hasVideo && hasSub) {
                    Button(
                        onClick = {
                            enqueueAllTogether(detectedItems.toList())
                            showSheet = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تنزيل الكل وربط الترجمة بالفيديو")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (detectedItems.isNotEmpty()) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 20.dp)
                    ) {
                        items(detectedItems, key = { it.url }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        enqueueItem(item)
                                        showSheet = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (item.category) {
                                            MediaCategory.SUBTITLE -> Icons.Filled.Subtitles
                                            MediaCategory.AUDIO -> Icons.Filled.AudioFile
                                            else -> Icons.Filled.VideoFile
                                        },
                                        contentDescription = null,
                                        tint = if (item.category == MediaCategory.SUBTITLE) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.fileName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            FormatUtils.badgeLabel(item.category, item.extension),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.category == MediaCategory.SUBTITLE) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                    Icon(
                                        Icons.Filled.Download,
                                        contentDescription = "تنزيل",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showShortcutsSheet) {
        ModalBottomSheet(onDismissRequest = { showShortcutsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    "اختصارات المتصفح",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            shortcuts = io.directdl.manager.app.util.BrowserPrefs.addShortcut(
                                context,
                                pageTitle,
                                currentUrl
                            )
                            onDownloadQueued("تم حفظ الاختصار")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            androidx.compose.material.icons.Icons.Filled.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حفظ الصفحة")
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            val ok = io.directdl.manager.app.util.BrowserPrefs.pinToHomeScreen(
                                context,
                                pageTitle.ifBlank { currentUrl.removePrefix("https://").take(25) },
                                currentUrl
                            )
                            onDownloadQueued(
                                if (ok) "تم طلب إضافة الاختصار للشاشة الرئيسية"
                                else "مشغّل الهاتف لا يدعم تثبيت الاختصار تلقائياً"
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            androidx.compose.material.icons.Icons.Filled.AddToHomeScreen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("للشاشة الرئيسية")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (shortcuts.isEmpty()) {
                    Text(
                        "لا توجد اختصارات محفوظة بعد. اضغط «حفظ الصفحة» للعودة إليها لاحقاً بضغطة واحدة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 20.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 20.dp)
                    ) {
                        items(shortcuts, key = { it.url }) { sc ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showShortcutsSheet = false
                                        navigateTo(sc.url)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        androidx.compose.material.icons.Icons.Filled.Bookmark,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            sc.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            sc.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            shortcuts = io.directdl.manager.app.util.BrowserPrefs.removeShortcut(context, sc.url)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            androidx.compose.material.icons.Icons.Filled.Delete,
                                            contentDescription = "حذف الاختصار",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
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
}

