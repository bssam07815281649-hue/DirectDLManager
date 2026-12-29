package io.directdl.manager.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.directdl.manager.app.MainActivity
import io.directdl.manager.app.R
import org.json.JSONArray
import org.json.JSONObject

data class BrowserShortcut(
    val title: String,
    val url: String
)

object BrowserPrefs {
    private const val PREFS_NAME = "directdl_browser_prefs"
    private const val KEY_LAST_URL = "last_url"
    private const val KEY_LAST_TITLE = "last_title"
    private const val KEY_SHORTCUTS = "shortcuts_json"
    const val EXTRA_OPEN_IN_BROWSER = "extra_open_in_browser"
    const val DEFAULT_HOME_URL = "https://www.google.com"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveLastPage(context: Context, url: String, title: String? = null) {
        if (url.isBlank() || (!url.startsWith("http://") && !url.startsWith("https://"))) return
        prefs(context).edit().apply {
            putString(KEY_LAST_URL, url)
            if (!title.isNullOrBlank()) putString(KEY_LAST_TITLE, title)
            apply()
        }
    }

    fun getLastUrl(context: Context): String {
        val saved = prefs(context).getString(KEY_LAST_URL, null)
        return if (!saved.isNullOrBlank() && (saved.startsWith("http://") || saved.startsWith("https://"))) {
            saved
        } else {
            DEFAULT_HOME_URL
        }
    }

    fun getShortcuts(context: Context): List<BrowserShortcut> {
        val raw = prefs(context).getString(KEY_SHORTCUTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<BrowserShortcut>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val url = obj.optString("url")
                if (url.isNotBlank()) {
                    list.add(BrowserShortcut(obj.optString("title", url), url))
                }
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun addShortcut(context: Context, title: String, url: String): List<BrowserShortcut> {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return getShortcuts(context)
        val cleanTitle = title.trim().ifBlank { cleanUrl.removePrefix("https://").removePrefix("http://").take(40) }
        val current = getShortcuts(context).filterNot { it.url == cleanUrl }.toMutableList()
        current.add(0, BrowserShortcut(cleanTitle, cleanUrl))
        saveShortcuts(context, current)
        return current
    }

    fun removeShortcut(context: Context, url: String): List<BrowserShortcut> {
        val updated = getShortcuts(context).filterNot { it.url == url }
        saveShortcuts(context, updated)
        return updated
    }

    private fun saveShortcuts(context: Context, items: List<BrowserShortcut>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("title", item.title)
                    put("url", item.url)
                }
            )
        }
        prefs(context).edit().putString(KEY_SHORTCUTS, arr.toString()).apply()
    }

    fun pinToHomeScreen(context: Context, title: String, url: String): Boolean {
        return try {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(url)
                putExtra(EXTRA_OPEN_IN_BROWSER, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val safeLabel = title.trim().ifBlank { "اختصار المتصفح" }.take(30)
            val shortcut = ShortcutInfoCompat.Builder(context, "browser_sc_${url.hashCode()}")
                .setShortLabel(safeLabel)
                .setLongLabel(safeLabel)
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_launcher))
                .setIntent(launchIntent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        } catch (_: Throwable) {
            false
        }
    }
}
