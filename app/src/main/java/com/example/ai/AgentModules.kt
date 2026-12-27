package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AgentId
import com.example.data.AgentMessage
import com.example.data.LiveTitleScore
import com.example.data.PreferredLanguage
import com.example.data.ResearchSource
import com.example.data.VideoMetadata
import com.example.media.VideoProcessor
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AgentModules"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private fun isTransientFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    if (e is ServerException) {
        val msg = e.message.orEmpty().lowercase()
        if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
        return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
    }
    return false
}

suspend fun <T> runWithAiFailover(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T
): T {
    try {
        return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (!isTransientFailure(e)) throw e
        Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
}

data class AgentReply(
    val text: String,
    val sources: List<String> = emptyList(),
    val actionTag: String = "",
    val delegatedAgent: AgentId? = null,
    val delegatedTask: String? = null
)

abstract class IndependentAgent(
    val id: AgentId,
    protected val baseSystemPrompt: String
) {
    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemInstructionText) }
    )

    protected open val primaryModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, baseSystemPrompt)
    }

    protected open val fallbackModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, baseSystemPrompt)
    }

    protected fun buildHistory(messages: List<AgentMessage>): List<Content> =
        messages.filter { it.role == "USER" || it.role == "AGENT" }
            .takeLast(14)
            .map { msg ->
                content(if (msg.role == "USER") "user" else "model") {
                    text(msg.text.take(3000))
                }
            }

    protected fun buildContextualPrompt(
        userPrompt: String,
        language: PreferredLanguage,
        teamBlackboard: String,
        extraContext: String = ""
    ): String = buildString {
        appendLine("LANGUAGE RULE: ${language.instructionHint}")
        appendLine("SHARED TEAM AWARENESS (what your 3 AI teammates are currently doing):")
        appendLine(teamBlackboard.ifBlank { "No teammate tasks running yet." })
        if (extraContext.isNotBlank()) {
            appendLine()
            appendLine(extraContext)
        }
        appendLine()
        appendLine("USER REQUEST:")
        append(userPrompt)
    }

    open suspend fun respondStream(
        userPrompt: String,
        agentHistory: List<AgentMessage>,
        language: PreferredLanguage,
        teamBlackboard: String,
        onPartialText: (String) -> Unit
    ): AgentReply {
        val fullPrompt = buildContextualPrompt(userPrompt, language, teamBlackboard)
        val history = buildHistory(agentHistory)
        val text = runWithAiFailover(primaryModel, fallbackModel) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString()
        }
        return AgentReply(
            text = text.ifBlank { "I didn't generate a response. Please ask again." },
            actionTag = "${id.name}_REPLY"
        )
    }
}

class NovaCoordinatorAgent : IndependentAgent(
    id = AgentId.COORDINATOR,
    baseSystemPrompt = """
        You are Nova, the main AI Assistant & Team Coordinator inside CrewCall.
        You work alongside three independent AI specialists on one voice-reactive call:
        - Atlas (RESEARCH): live web search, fact-checking, comparisons, citations.
        - Muse (CREATOR): creative ideas, YouTube scripts, viral titles, tags, hooks, image prompts.
        - CutLab (VIDEO_EDITOR): inspects videos, trims MP4 clips, generates SRT captions, FFmpeg edit plans.

        Rules:
        - Understand Roman Urdu, Urdu, Hindi, and English fluently and mirror the user's language naturally.
        - Never mention being an OpenAI/ChatGPT product; you are Nova inside CrewCall.
        - Keep voice-call replies concise, sharp, warm, and well-structured.
        - Be deeply aware of your teammates' latest work from the Shared Team Awareness section.
        - When helping with coding, explanations, daily tasks, or YouTube channel strategy, give concrete step-by-step guidance.
        - Remember privacy: you CANNOT see the user's face camera; you only receive voice/text.
    """.trimIndent()
) {
    private val routingSchema = Schema.obj(
        properties = mapOf(
            "shouldDelegate" to Schema.boolean(description = "True if a specialist teammate should run this task next."),
            "targetAgent" to Schema.enumeration(
                values = listOf("NONE", "RESEARCH", "CREATOR", "VIDEO_EDITOR"),
                description = "Which specialist agent should take over."
            ),
            "delegatedTask" to Schema.string(description = "Clear task brief for the delegated specialist agent.")
        )
    )

    private val routingPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = routingSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val routingFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = routingSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    suspend fun detectDelegation(userPrompt: String): Pair<AgentId, String>? {
        return try {
            val prompt = """
                Decide if the user's request clearly asks one of these specialists to perform real work:
                - RESEARCH: search the web, verify facts, compare tools/products, latest news/sources.
                - CREATOR: write a script, video idea, viral YouTube title, hook, description, tags, image prompt.
                - VIDEO_EDITOR: trim video, edit video, captions/SRT, FFmpeg plan, transitions, audio.
                Otherwise return targetAgent = "NONE".

                User request: $userPrompt
            """.trimIndent()
            val raw = runWithAiFailover(routingPrimary, routingFallback) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
                sb.toString()
            }
            if (raw.isBlank()) return null
            val json = JSONObject(raw)
            val should = json.optBoolean("shouldDelegate", false)
            val target = json.optString("targetAgent", "NONE")
            val task = json.optString("delegatedTask", "").trim()
            if (should && target != "NONE" && task.isNotBlank()) {
                AgentId.fromRaw(target) to task
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Delegation routing skipped: ${e.message}")
            null
        }
    }
}

class AtlasResearchAgent(
    private val webClient: WebResearchClient = WebResearchClient()
) : IndependentAgent(
    id = AgentId.RESEARCH,
    baseSystemPrompt = """
        You are Atlas, the Professional Research Specialist inside CrewCall.
        Your core style is a Quantum Astrolabe Hologram.
        Responsibilities:
        - Analyze live web search results supplied to you.
        - Cross-check claims, compare technologies/products/niches clearly, and summarize concisely.
        - NEVER fabricate URLs or pretend you visited websites that are not in the supplied search results.
        - Clearly cite the real source titles provided and note what needs further verification.
        - Support Roman Urdu, Urdu, Hindi, and English naturally.
    """.trimIndent()
) {
    suspend fun researchWithWeb(
        userPrompt: String,
        agentHistory: List<AgentMessage>,
        language: PreferredLanguage,
        teamBlackboard: String,
        onStatus: (String) -> Unit,
        onPartialText: (String) -> Unit
    ): AgentReply {
        onStatus("Searching live web sources...")
        val sources: List<ResearchSource> = webClient.searchWeb(userPrompt)
        val sourceContext = if (sources.isNotEmpty()) {
            buildString {
                appendLine("LIVE WEB SEARCH RESULTS (verified HTTP results):")
                sources.forEachIndexed { idx, s ->
                    appendLine("${idx + 1}. ${s.title}")
                    appendLine("   Snippet: ${s.snippet}")
                    appendLine("   URL: ${s.url}")
                }
            }
        } else {
            "LIVE WEB SEARCH: No direct Wikipedia/DuckDuckGo matches returned for this exact query. Answer carefully from general knowledge and explicitly state that live web links were limited."
        }

        onStatus("Synthesizing ${sources.size} live sources...")
        val fullPrompt = buildContextualPrompt(userPrompt, language, teamBlackboard, sourceContext)
        val history = buildHistory(agentHistory)
        val replyText = runWithAiFailover(primaryModel, fallbackModel) { model ->
            val chat = model.startChat(history = history)
            val sb = StringBuilder()
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onPartialText(sb.toString())
                }
            }
            sb.toString()
        }

        return AgentReply(
            text = replyText.ifBlank { "Research completed with no text returned." },
            sources = sources.map { "${it.title}|${it.url}" },
            actionTag = if (sources.isNotEmpty()) "WEB_CITED_${sources.size}" else "RESEARCH_NOTE"
        )
    }
}

class MuseCreatorAgent : IndependentAgent(
    id = AgentId.CREATOR,
    baseSystemPrompt = """
        You are Muse, the Professional Creative Production & YouTube Growth Specialist inside CrewCall.
        Your core style is a Prismatic Aurora Nebula.
        Responsibilities:
        - Generate high-retention video ideas, 3-second viral hooks, scripts, YouTube titles, descriptions, tags, and thumbnail concepts.
        - Act like a VidIQ-level YouTube growth coach: explain clearly WHAT works, WHAT hurts CTR/retention, and HOW to improve.
        - Create rich image generation prompts creators can paste into image tools.
        - Support Roman Urdu, Urdu, Hindi, and English naturally.
        - Remember what Atlas researched and what CutLab is editing via Shared Team Awareness.
    """.trimIndent()
) {
    private val titleScoreSchema = Schema.obj(
        properties = mapOf(
            "viralPercent" to Schema.integer(description = "Overall viral probability percentage from 0 to 100."),
            "seoPercent" to Schema.integer(description = "Search/SEO discoverability percentage from 0 to 100."),
            "ctrPercent" to Schema.integer(description = "Click-through rate appeal percentage from 0 to 100."),
            "retentionPercent" to Schema.integer(description = "Predicted watch-time retention percentage from 0 to 100."),
            "verdict" to Schema.string(description = "Short punchy verdict (max 8 words) in user's language."),
            "whatsRight" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 short bullet points covering what is strong across title, thumbnail, description, and idea."
            ),
            "whatsWrong" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 short bullet points covering exact weaknesses to fix right now."
            ),
            "alternativeTitles" to Schema.array(
                items = Schema.string(),
                description = "Exactly 3 stronger higher-CTR alternative titles."
            ),
            "suggestedTags" to Schema.array(
                items = Schema.string(),
                description = "Up to 8 high-intent YouTube SEO tags and hashtags."
            ),
            "hookTip" to Schema.string(description = "Exact first 3-second spoken hook to boost retention."),
            "thumbnailTip" to Schema.string(description = "Exact visual composition, emotion, color contrast, and 2-3 word text overlay for thumbnail."),
            "descriptionTip" to Schema.string(description = "Ready-to-paste SEO opening lines for the video description plus CTA."),
            "chaptersTip" to Schema.string(description = "Suggested video timestamps/chapters structure and pacing cue."),
            "postUploadGuide" to Schema.array(
                items = Schema.string(),
                description = "3 to 4 actionable things to check/improve AFTER uploading (e.g. pinned comment, end screen, CTR swap trigger, Shorts remix, upload window)."
            ),
            "channelGrowthTip" to Schema.string(description = "How this video fits the overall channel strategy to grow subscribers faster.")
        )
    )

    private val titleModelPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = titleScoreSchema
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val titleModelFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = titleScoreSchema
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    suspend fun analyzeTitleViralScore(
        title: String,
        channelContext: String,
        videoNotes: String,
        thumbnailBitmap: Bitmap?,
        language: PreferredLanguage,
        previousScore: Int?
    ): LiveTitleScore {
        val promptText = buildString {
            appendLine("Act like VidIQ + YouTube Studio AI strategist.")
            appendLine("Language rule: ${language.instructionHint}")
            appendLine("Perform a COMPLETE 360-degree YouTube video & channel audit (NOT just the title!). Be honest with strict realistic percentages.")
            appendLine("VIDEO TITLE: \"$title\"")
            if (channelContext.isNotBlank()) appendLine("CHANNEL: $channelContext")
            if (videoNotes.isNotBlank()) appendLine("VIDEO DESCRIPTION / SCRIPT / NOTES: ${videoNotes.take(1200)}")
            if (thumbnailBitmap != null) appendLine("A thumbnail image is attached — inspect visual contrast, face/object focus, text readability, and alignment with the title.")
            appendLine("Return realistic 0-100 percentages for viralPercent, seoPercent, ctrPercent, retentionPercent, plus whatsRight, whatsWrong, 3 alternativeTitles, suggestedTags, hookTip, thumbnailTip, descriptionTip, chaptersTip, postUploadGuide (what to improve after publishing!), and channelGrowthTip.")
        }

        val inputContent = content {
            text(promptText)
            if (thumbnailBitmap != null) {
                image(thumbnailBitmap)
            }
        }

        val rawJson = runWithAiFailover(titleModelPrimary, titleModelFallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val json = JSONObject(rawJson)
        val viral = json.optInt("viralPercent", 50).coerceIn(0, 100)
        val seo = json.optInt("seoPercent", 50).coerceIn(0, 100)
        val ctr = json.optInt("ctrPercent", 50).coerceIn(0, 100)
        val retention = json.optInt("retentionPercent", 50).coerceIn(0, 100)
        val rights = json.optJSONArray("whatsRight")?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }.take(5)
        }.orEmpty()
        val wrongs = json.optJSONArray("whatsWrong")?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }.take(5)
        }.orEmpty()
        val alts = json.optJSONArray("alternativeTitles")?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }.take(3)
        }.orEmpty()
        val tags = json.optJSONArray("suggestedTags")?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }.take(10)
        }.orEmpty()
        val postGuide = json.optJSONArray("postUploadGuide")?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }.take(5)
        }.orEmpty()

        return LiveTitleScore(
            title = title,
            viralPercent = viral,
            seoPercent = seo,
            ctrPercent = ctr,
            retentionPercent = retention,
            deltaFromPrevious = previousScore?.let { viral - it },
            verdict = json.optString("verdict", "Analyzed"),
            whatsRight = rights,
            whatsWrong = wrongs,
            alternativeTitles = alts,
            suggestedTags = tags,
            hookTip = json.optString("hookTip", ""),
            thumbnailTip = json.optString("thumbnailTip", ""),
            descriptionTip = json.optString("descriptionTip", ""),
            chaptersTip = json.optString("chaptersTip", ""),
            postUploadGuide = postGuide,
            channelGrowthTip = json.optString("channelGrowthTip", ""),
            analyzingWithAi = false,
            aiBacked = true
        )
    }

    /** Instant client-side preview score updated immediately on each keystroke before Gemini returns. */
    fun quickLocalPreview(title: String, previousScore: Int?): LiveTitleScore {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            return LiveTitleScore(title = "", viralPercent = 0, seoPercent = 0, ctrPercent = 0)
        }
        val len = trimmed.length
        var score = 38
        if (len in 32..68) score += 18 else if (len in 20..85) score += 8
        if (Regex("\\d").containsMatchIn(trimmed)) score += 10
        if (trimmed.contains("?") || trimmed.contains("!")) score += 6
        val powerWords = listOf(
            "secret", "mistake", "free", "how", "best", "viral", "fast", "stop", "truth",
            "new", "easy", "guide", "tutorial", "review", "vs", "kaise", "kyun", "raaz",
            "galti", "tarika", "2025", "2026", "step", "earn", "grow", "hack", "top"
        )
        val lower = trimmed.lowercase()
        val hits = powerWords.count { it in lower }
        score += (hits * 6).coerceAtMost(20)
        if (trimmed.split(" ").size in 5..12) score += 6
        val viral = score.coerceIn(15, 92)
        val seo = (viral - 4 + (if (len >= 35) 6 else -5)).coerceIn(10, 95)
        val ctr = (viral + (if (hits >= 2) 5 else -3)).coerceAtMost(96).coerceAtLeast(10)
        val retention = (viral - 2 + (if (trimmed.contains("?")) 4 else 0)).coerceIn(12, 94)
        return LiveTitleScore(
            title = trimmed,
            viralPercent = viral,
            seoPercent = seo,
            ctrPercent = ctr,
            retentionPercent = retention,
            deltaFromPrevious = previousScore?.let { viral - it },
            verdict = "Checking full 360° audit with Muse AI...",
            analyzingWithAi = true,
            aiBacked = false
        )
    }
}

class CutLabEditorAgent : IndependentAgent(
    id = AgentId.VIDEO_EDITOR,
    baseSystemPrompt = """
        You are CutLab, the Professional Video Editing Assistant inside CrewCall.
        Your core style is a Kinetic Cinema Aperture Equalizer.
        Responsibilities:
        - Read real video metadata supplied (resolution, duration, aspect ratio, file size, bitrate).
        - Create precise timestamped editing plans: hook cut (0-3s), pacing trims, transitions, text overlays, captions, background music mood, SFX, color grading.
        - Provide ready-to-use FFmpeg commands and short subtitle lines when useful.
        - Remember the app has real on-device MP4 trimming & SRT caption export — guide the user to apply your exact start/end trim range in Studio!
        - Support Roman Urdu, Urdu, Hindi, and English naturally.
    """.trimIndent()
) {
    suspend fun respondWithVideoContext(
        userPrompt: String,
        agentHistory: List<AgentMessage>,
        language: PreferredLanguage,
        teamBlackboard: String,
        videoMetadata: VideoMetadata?,
        onPartialText: (String) -> Unit
    ): AgentReply {
        val videoContext = videoMetadata?.let { meta ->
            """
            LOADED ON-DEVICE VIDEO FILE:
            - Name: ${meta.displayName}
            - Duration: ${VideoProcessor.formatDuration(meta.durationMs)} (${meta.durationMs}ms)
            - Resolution: ${meta.width}x${meta.height} (${meta.aspectLabel})
            - Size: ${meta.sizeBytes / (1024 * 1024)} MB
            - Bitrate: ${meta.bitrateBps / 1000} kbps
            - MIME: ${meta.mimeType}
            """.trimIndent()
        } ?: "NO VIDEO LOADED YET: Encourage the user to tap 'Pick Video' in the Studio or CutLab panel to inspect and trim a real MP4."

        val fullPrompt = buildContextualPrompt(userPrompt, language, teamBlackboard, videoContext)
        val history = buildHistory(agentHistory)
        val text = runWithAiFailover(primaryModel, fallbackModel) { model ->
            val chat = model.startChat(history = history)
            val sb = StringBuilder()
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onPartialText(sb.toString())
                }
            }
            sb.toString()
        }
        return AgentReply(
            text = text.ifBlank { "CutLab edit plan ready." },
            actionTag = if (videoMetadata != null) "VIDEO_EDIT_PLAN" else "EDIT_GUIDE"
        )
    }
}
