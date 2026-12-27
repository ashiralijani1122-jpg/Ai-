package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

class VideoProcessor(private val context: Context) {

    suspend fun inspectVideo(uri: Uri): Result<VideoMetadata> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: "video/mp4"

            val width = if (rotation == 90 || rotation == 270) rawH else rawW
            val height = if (rotation == 90 || rotation == 270) rawW else rawH

            val (displayName, sizeBytes) = queryFileDetails(uri)
            val aspect = when {
                width == 0 || height == 0 -> "Unknown"
                height > width -> "9:16 Shorts/Reels"
                abs(width - height) < 80 -> "1:1 Square"
                else -> "16:9 YouTube"
            }

            Result.success(
                VideoMetadata(
                    uri = uri,
                    displayName = displayName,
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    bitrateBps = bitrate,
                    mimeType = mime,
                    sizeBytes = sizeBytes,
                    aspectLabel = aspect
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun extractFrameThumbnail(uri: Uri, positionMs: Long = 1000L): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }

    /**
     * Real on-device MP4 lossless trimmer using Android MediaExtractor + MediaMuxer.
     * Produces a real playable trimmed .mp4 file saved in app cache exports/ directory.
     */
    suspend fun trimVideoToMp4(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, "crewcall_trim_${System.currentTimeMillis()}.mp4")
            extractor.setDataSource(context, sourceUri, null)

            val trackCount = extractor.trackCount
            if (trackCount <= 0) {
                return@withContext Result.failure(IllegalStateException("No playable tracks found in video."))
            }

            val indexMap = HashMap<Int, Int>(trackCount)
            var maxBufferSize = 1024 * 1024
            var hasVideoOrAudio = false

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, sourceUri)
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rotation in listOf(0, 90, 180, 270)) {
                    muxer.setOrientationHint(rotation)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstIndex = muxer.addTrack(format)
                    indexMap[i] = dstIndex
                    hasVideoOrAudio = true
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val trackMax = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (trackMax > maxBufferSize) maxBufferSize = trackMax
                    }
                }
            }

            if (!hasVideoOrAudio) {
                outFile.delete()
                return@withContext Result.failure(IllegalStateException("Unsupported track format. Use MP4/H.264."))
            }

            val startUs = (startMs.coerceAtLeast(0L)) * 1000L
            val endUs = (endMs.coerceAtLeast(startMs + 500L)) * 1000L
            val totalRangeUs = (endUs - startUs).coerceAtLeast(1L)

            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            muxer.start()

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            var writtenSamples = 0
            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break
                if (sampleTimeUs >= startUs) {
                    val trackIndex = extractor.sampleTrackIndex
                    val dstTrack = indexMap[trackIndex]
                    if (dstTrack != null) {
                        bufferInfo.presentationTimeUs = (sampleTimeUs - startUs).coerceAtLeast(0L)
                        bufferInfo.flags = extractor.sampleFlags
                        muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                        writtenSamples++
                        if (writtenSamples % 20 == 0) {
                            onProgress(((sampleTimeUs - startUs).toFloat() / totalRangeUs).coerceIn(0f, 1f))
                        }
                    }
                }
                extractor.advance()
            }

            if (writtenSamples == 0) {
                return@withContext Result.failure(IllegalStateException("No frames found inside the selected trim range."))
            }

            onProgress(1f)
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun exportSrtFile(captionsText: String, durationMs: Long): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportDir, "crewcall_captions_${System.currentTimeMillis()}.srt")
                val lines = captionsText
                    .split(Regex("(?<=[.!?\\n])"))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .ifEmpty { listOf("CrewCall AI generated caption") }

                val totalMs = durationMs.coerceAtLeast(lines.size * 2500L)
                val sliceMs = totalMs / lines.size
                val sb = StringBuilder()
                lines.forEachIndexed { idx, line ->
                    val start = idx * sliceMs
                    val end = ((idx + 1) * sliceMs).coerceAtMost(totalMs)
                    sb.append(idx + 1).append('\n')
                    sb.append(formatSrtTime(start)).append(" --> ").append(formatSrtTime(end)).append('\n')
                    sb.append(line.take(120)).append("\n\n")
                }
                outFile.writeText(sb.toString())
                Result.success(outFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportJsonFile(fileName: String, content: String): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportDir, fileName)
                outFile.writeText(content)
                Result.success(outFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun buildShareIntent(file: File, mimeType: String, title: String, preferYouTube: Boolean = false): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (preferYouTube) {
                setPackage("com.google.android.youtube")
            }
        }
        return if (preferYouTube && intent.resolveActivity(context.packageManager) != null) {
            intent
        } else {
            intent.setPackage(null)
            Intent.createChooser(intent, "Share or Upload Video")
        }
    }

    private fun queryFileDetails(uri: Uri): Pair<String, Long> {
        var name = "selected_video.mp4"
        var size = 0L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        return name to size
    }

    private fun formatSrtTime(ms: Long): String {
        val h = ms / 3_600_000
        val m = (ms % 3_600_000) / 60_000
        val s = (ms % 60_000) / 1_000
        val millis = ms % 1_000
        return "%02d:%02d:%02d,%03d".format(h, m, s, millis)
    }

    companion object {
        fun formatDuration(ms: Long): String {
            val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
            val m = totalSeconds / 60
            val s = totalSeconds % 60
            return "%02d:%02d".format(m, s)
        }

        fun buildFfmpegCommand(inputName: String, startMs: Long, endMs: Long, burnSrt: Boolean): String {
            val startSec = "%.1f".format(startMs / 1000.0)
            val durationSec = "%.1f".format(((endMs - startMs).coerceAtLeast(500L)) / 1000.0)
            return if (burnSrt) {
                "ffmpeg -ss $startSec -i \"$inputName\" -t $durationSec -vf subtitles=captions.srt -c:a copy output_yt.mp4"
            } else {
                "ffmpeg -ss $startSec -i \"$inputName\" -t $durationSec -c copy output_yt.mp4"
            }
        }
    }
}
