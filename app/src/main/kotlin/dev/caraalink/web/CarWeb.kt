package dev.caraalink.web

/** The web pages offered on the car screen, and the line from the phone app to the running car session. */
object CarWeb {
    enum class Site(val label: String, val url: String) {
        YOUTUBE("YouTube", "https://m.youtube.com/"),
        RADIO("Radio Garden", "https://radio.garden/"),
        INSTAGRAM("Instagram", "https://www.instagram.com/"),
        TIKTOK("TikTok", "https://www.tiktok.com/"),
        FACEBOOK("Facebook", "https://m.facebook.com/"),
        X("X", "https://x.com/"),
        GOOGLE("Google", "https://www.google.com/"),
    }

    /** Set by the car session while a car is connected; main thread only. */
    interface Car {
        fun openPage(url: String)
        fun typeText(text: String)
        fun openAndroidAuto()
    }

    /** Where the YouTube button goes: the YouTube page that was open last. */
    @Volatile var lastUrl: String = Site.YOUTUBE.url

    /** Other sites are left out, or the YouTube button would open the radio that was on yesterday. */
    fun isYouTube(url: String?): Boolean {
        val uri = url?.let(android.net.Uri::parse) ?: return false
        val host = uri.host ?: return false
        return uri.scheme == "https" && (host == "youtube.com" || host.endsWith(".youtube.com"))
    }

    @Volatile var car: Car? = null

    fun mayUseMicrophone(scheme: String?, host: String?): Boolean =
        scheme == "https" && host != null && listOf("youtube.com", "google.com").any { host == it || host.endsWith(".$it") }

    /** A web address opens as it is; anything else becomes a YouTube search. */
    fun addressFor(input: String): String {
        val text = input.trim()
        return when {
            text.startsWith("https://", ignoreCase = true) -> text
            text.startsWith("http://", ignoreCase = true) -> "https://" + text.substring(7)
            ' ' !in text && Regex("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}(/.*)?").matches(text) -> "https://$text"
            else -> searchFor(text)
        }
    }

    fun searchFor(words: String) = "https://m.youtube.com/results?search_query=" + java.net.URLEncoder.encode(words.trim(), "UTF-8")
}
