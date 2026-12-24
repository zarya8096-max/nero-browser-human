package com.nero.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class BrowserStore(context: Context) {
    private val prefs = context.getSharedPreferences("nero_browser_store", Context.MODE_PRIVATE)

    fun loadSettings(): BrowserSettings {
        val raw = prefs.getString("settings", null) ?: return BrowserSettings()
        return try {
            val o = JSONObject(raw)
            BrowserSettings(
                darkTheme = o.optBoolean("darkTheme", true),
                persianUi = o.optBoolean("persianUi", false),
                shieldEnabled = o.optBoolean("shieldEnabled", true),
                forceDarkPages = o.optBoolean("forceDarkPages", false),
                gameHudEnabled = o.optBoolean("gameHudEnabled", true),
                landscapeInGame = o.optBoolean("landscapeInGame", true),
                textZoom = o.optInt("textZoom", 100).coerceIn(75, 150),
                searchEngine = o.optString("searchEngine", "https://duckduckgo.com/?q=")
            )
        } catch (_: Exception) {
            BrowserSettings()
        }
    }

    fun saveSettings(s: BrowserSettings) {
        val o = JSONObject()
            .put("darkTheme", s.darkTheme)
            .put("persianUi", s.persianUi)
            .put("shieldEnabled", s.shieldEnabled)
            .put("forceDarkPages", s.forceDarkPages)
            .put("gameHudEnabled", s.gameHudEnabled)
            .put("landscapeInGame", s.landscapeInGame)
            .put("textZoom", s.textZoom)
            .put("searchEngine", s.searchEngine)
        prefs.edit().putString("settings", o.toString()).apply()
    }

    fun loadBookmarks(): List<BookmarkItem> {
        val raw = prefs.getString("bookmarks", null)
        if (raw.isNullOrBlank()) {
            return listOf(
                BookmarkItem("GitHub", "https://github.com", "work"),
                BookmarkItem("Slow Roads", "https://slowroads.io", "gaming"),
                BookmarkItem("Lichess", "https://lichess.org", "gaming"),
                BookmarkItem("Wikipedia", "https://fa.wikipedia.org", "default")
            )
        }
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                BookmarkItem(
                    title = o.optString("title"),
                    url = o.optString("url"),
                    workspaceId = o.optString("workspaceId", "default"),
                    createdAt = o.optLong("createdAt", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveBookmarks(items: List<BookmarkItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("title", it.title)
                    .put("url", it.url)
                    .put("workspaceId", it.workspaceId)
                    .put("createdAt", it.createdAt)
            )
        }
        prefs.edit().putString("bookmarks", arr.toString()).apply()
    }

    fun loadHistory(): List<HistoryItem> {
        val raw = prefs.getString("history", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                HistoryItem(
                    title = o.optString("title"),
                    url = o.optString("url"),
                    visitedAt = o.optLong("visitedAt", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveHistory(items: List<HistoryItem>) {
        val arr = JSONArray()
        items.take(250).forEach {
            arr.put(
                JSONObject()
                    .put("title", it.title)
                    .put("url", it.url)
                    .put("visitedAt", it.visitedAt)
            )
        }
        prefs.edit().putString("history", arr.toString()).apply()
    }
}
