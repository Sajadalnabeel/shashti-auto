package dev.caraalink.web

import android.content.Context
import android.net.Uri
import androidx.preference.PreferenceManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * Videos opened on the car screen, newest first, and the YouTube page that was open last. Kept on the phone only.
 * Google doesn't allow signing in inside an app's own browser, so YouTube itself can't remember them.
 */
object WebHistory {
    data class Video(val id: String, val title: String) {
        val url get() = "https://m.youtube.com/watch?v=$id"
    }

    private const val VIDEOS = "web_history"
    private const val LAST = "web_last_url"
    private const val MAX = 40

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    /** The YouTube video a page shows, or null. */
    fun videoId(url: String?): String? {
        val uri = url?.let(Uri::parse) ?: return null
        val host = uri.host ?: return null
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return null
        val path = uri.pathSegments
        val id = if (path.firstOrNull() == "watch") uri.getQueryParameter("v") else if (path.firstOrNull() == "shorts") path.getOrNull(1) else null
        return id?.takeIf { Regex("[A-Za-z0-9_-]{6,20}").matches(it) }
    }

    fun videos(context: Context): List<Video> = runCatching {
        val all = JSONArray(prefs(context).getString(VIDEOS, "[]"))
        (0 until all.length()).map { all.getJSONObject(it) }.map { Video(it.getString("id"), it.getString("title")) }
    }.getOrDefault(emptyList())

    /** Watching something again moves it to the top. */
    fun add(context: Context, video: Video) {
        val all = JSONArray()
        (listOf(video) + videos(context).filter { it.id != video.id }).take(MAX)
            .forEach { all.put(JSONObject().put("id", it.id).put("title", it.title)) }
        prefs(context).edit().putString(VIDEOS, all.toString()).apply()
    }

    fun clear(context: Context) = prefs(context).edit().remove(VIDEOS).remove(LAST).apply()

    fun lastUrl(context: Context): String = prefs(context).getString(LAST, null)?.takeIf(CarWeb::isYouTube) ?: CarWeb.Site.YOUTUBE.url

    fun setLastUrl(context: Context, url: String) {
        if (CarWeb.isYouTube(url)) prefs(context).edit().putString(LAST, url).apply()
    }
}
