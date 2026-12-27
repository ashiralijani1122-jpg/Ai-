package com.example.ai

import com.example.data.ResearchSource
import com.example.data.YouTubeChannelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class WebResearchClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun searchWeb(query: String): List<ResearchSource> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().take(200)
        if (cleaned.isEmpty()) return@withContext emptyList()
        val results = mutableListOf<ResearchSource>()

        // 1. Live Wikipedia Search API (free, no key required, real citations)
        try {
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val url = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&srlimit=4&utf8=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "CrewCallAndroid/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val arr = JSONObject(body)
                        .optJSONObject("query")
                        ?.optJSONArray("search")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.getJSONObject(i)
                            val title = item.optString("title")
                            val rawSnippet = item.optString("snippet")
                                .replace(Regex("<[^>]+>"), "")
                                .replace("&quot;", "\"")
                                .replace("&#039;", "'")
                                .replace("&amp;", "&")
                            val pageUrl = "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                            if (title.isNotBlank()) {
                                results.add(ResearchSource(title, rawSnippet, pageUrl))
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Continue to DuckDuckGo fallback
        }

        // 2. DuckDuckGo Instant Answer API (free, no key required)
        try {
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "CrewCallAndroid/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val abstractText = json.optString("AbstractText")
                    val abstractUrl = json.optString("AbstractURL")
                    val heading = json.optString("Heading").ifBlank { cleaned }
                    if (abstractText.isNotBlank() && abstractUrl.startsWith("http")) {
                        results.add(0, ResearchSource(heading, abstractText, abstractUrl))
                    }
                    val related = json.optJSONArray("RelatedTopics")
                    if (related != null) {
                        var added = 0
                        for (i in 0 until related.length()) {
                            if (added >= 3 || results.size >= 6) break
                            val obj = related.optJSONObject(i) ?: continue
                            val text = obj.optString("Text")
                            val firstUrl = obj.optString("FirstURL")
                            if (text.isNotBlank() && firstUrl.startsWith("http")) {
                                results.add(
                                    ResearchSource(
                                        title = text.substringBefore(" - ").take(70),
                                        snippet = text.take(240),
                                        url = firstUrl
                                    )
                                )
                                added++
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Return whatever real results were collected
        }

        results.distinctBy { it.url }.take(5)
    }

    suspend fun fetchYouTubeChannelInfo(handleOrUrl: String): Result<YouTubeChannelInfo> =
        withContext(Dispatchers.IO) {
            val raw = handleOrUrl.trim()
            if (raw.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a YouTube @handle, channel ID, or video URL."))
            }
            try {
                // If user pastes a YouTube video URL, use official YouTube oEmbed (free, no key!)
                if (raw.contains("youtube.com/watch") || raw.contains("youtu.be/")) {
                    val encoded = URLEncoder.encode(raw, "UTF-8")
                    val req = Request.Builder()
                        .url("https://www.youtube.com/oembed?url=$encoded&format=json")
                        .header("User-Agent", "CrewCallAndroid/1.0")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val json = JSONObject(resp.body?.string().orEmpty())
                            val author = json.optString("author_name").ifBlank { "YouTube Channel" }
                            val videoTitle = json.optString("title")
                            val authorUrl = json.optString("author_url").ifBlank { raw }
                            return@withContext Result.success(
                                YouTubeChannelInfo(
                                    handle = author,
                                    title = author,
                                    summary = "Connected via public YouTube oEmbed",
                                    recentVideos = listOfNotNull(videoTitle.takeIf { it.isNotBlank() }),
                                    channelUrl = authorUrl
                                )
                            )
                        }
                    }
                }

                // If user enters UC... channel ID, fetch official YouTube RSS feed (no API key needed!)
                val channelId = Regex("(UC[a-zA-Z0-9_-]{20,})").find(raw)?.groupValues?.get(1)
                if (channelId != null) {
                    val rssUrl = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
                    val req = Request.Builder().url(rssUrl).build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val xml = resp.body?.string().orEmpty()
                            val titles = Regex("<entry>[\\s\\S]*?<title>(.*?)</title>")
                                .findAll(xml)
                                .map { unescapeXml(it.groupValues[1]) }
                                .take(5)
                                .toList()
                            val channelTitle = Regex("<title>(.*?)</title>")
                                .find(xml)?.groupValues?.get(1)?.let(::unescapeXml)
                                ?: "Channel $channelId"
                            return@withContext Result.success(
                                YouTubeChannelInfo(
                                    handle = channelId,
                                    title = channelTitle,
                                    summary = "${titles.size} recent videos synced via public RSS",
                                    recentVideos = titles,
                                    channelUrl = "https://www.youtube.com/channel/$channelId"
                                )
                            )
                        }
                    }
                }

                // Handle-based public link connection
                val cleanHandle = if (raw.startsWith("http")) {
                    raw.substringAfter("youtube.com/").substringBefore("?").trim('/')
                } else {
                    if (raw.startsWith("@")) raw else "@$raw"
                }
                val channelUrl = if (raw.startsWith("http")) raw else "https://www.youtube.com/$cleanHandle"
                Result.success(
                    YouTubeChannelInfo(
                        handle = cleanHandle.take(100),
                        title = cleanHandle.removePrefix("@").ifBlank { "My Channel" }.take(100),
                        summary = "Connected public handle. Paste a channel ID (UC...) or video URL to pull live titles automatically.",
                        recentVideos = emptyList(),
                        channelUrl = channelUrl
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun unescapeXml(text: String): String = text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
}
