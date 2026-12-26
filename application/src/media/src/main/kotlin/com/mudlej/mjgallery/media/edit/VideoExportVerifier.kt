package com.mudlej.mjgallery.media.edit

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.ExportResult
import com.mudlej.mjgallery.domain.media.EditMetadataPolicy
import com.mudlej.mjgallery.domain.media.LocationDetails
import com.mudlej.mjgallery.media.details.parseIso6709
import com.mudlej.mjgallery.media.privacy.Mp4Inspect
import com.mudlej.mjgallery.media.privacy.StripRejected
import com.mudlej.mjgallery.media.privacy.WebmInspect
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.max

@OptIn(UnstableApi::class)
internal object VideoExportVerifier {
    private const val TAG = "VideoEditVerify"
    private const val LOCATION_TOLERANCE = 1.5e-4
    private const val FRAME_PROBE_SIZE = 320
    private val CONFIGURED = setOf(VideoCodecs.AAC, VideoCodecs.OPUS, VideoCodecs.VORBIS)

    fun verify(context: Context, file: File, probed: ProbedVideo, plan: VideoExportPlan, recipe: EditRecipe, result: ExportResult,
        policy: EditMetadataPolicy): VideoPictures {
        val head = FileInputStream(file).use { input -> ByteArray(64).let { it.copyOf(input.read(it).coerceAtLeast(0)) } }
        check(VideoContainers.sniff(head) == plan.format.mimeType, "container")
        val ran = pictures(plan, result)
        val audioProcess = when (plan.audio) {
            VideoAudioMode.REMOVED -> ExportResult.CONVERSION_PROCESS_NA
            VideoAudioMode.KEPT -> ExportResult.CONVERSION_PROCESS_TRANSMUXED
            VideoAudioMode.TRANSCODED -> ExportResult.CONVERSION_PROCESS_TRANSCODED
        }
        check(result.audioConversionProcess == audioProcess, "audio process")
        val platform = PlatformSource.read(context, probed.read)
        tracks(file, probed, plan, platform)
        timeline(file, probed, plan)
        val samples = VideoSampleCheck.check(file, plan, ran)
        if (ran == VideoPictures.REENCODED) logBitrate(samples, plan)
        if (plan.clips.isNotEmpty()) {
            VideoJoinCheck.check(context, file, probed.read, plan, recipe, samples)
        }
        if (plan.format == VideoOutputFormat.WEBM) structure(file)
        frames(file, samples)
        metadata(file, probed, plan, policy, platform)
        if (policy == EditMetadataPolicy.REMOVE) clean(file, plan.format)
        return ran
    }

    private fun pictures(plan: VideoExportPlan, result: ExportResult): VideoPictures {
        val video = result.videoConversionProcess
        val optimisation = result.optimizationResult
        val ran = when {
            optimisation == ExportResult.OPTIMIZATION_SUCCEEDED && video == ExportResult.CONVERSION_PROCESS_TRANSMUXED_AND_TRANSCODED ->
                VideoPictures.JOINED
            optimisation == ExportResult.OPTIMIZATION_NONE && video == ExportResult.CONVERSION_PROCESS_TRANSMUXED -> VideoPictures.COPIED
            optimisation != ExportResult.OPTIMIZATION_SUCCEEDED && video == ExportResult.CONVERSION_PROCESS_TRANSCODED -> VideoPictures.REENCODED
            else -> null
        }
        val abandoned = plan.pictures == VideoPictures.JOINED && ran == VideoPictures.REENCODED
        val planned = ran == plan.pictures && (ran == VideoPictures.JOINED || optimisation == ExportResult.OPTIMIZATION_NONE)
        check(planned || abandoned, "pictures plan")
        if (abandoned) Log.i(TAG, "join abandoned by Media3 ($optimisation), every picture re-encoded")
        return checkNotNull(ran)
    }

    private fun structure(file: File) = try {
        RandomAccessFile(file, "r").use { WebmInspect.checkTrackEntries(it.channel) }
    } catch (_: StripRejected) {
        Log.w(TAG, "track entries")
        throw Refusal(EditFailure.VERIFY_FAILED)
    }

    private fun clean(file: File, format: VideoOutputFormat) {
        try {
            RandomAccessFile(file, "r").use { access ->
                if (format == VideoOutputFormat.WEBM) WebmInspect.inspect(access.channel)
                else Mp4Inspect.creationTimes(access.channel).let { check(it.isNotEmpty() && it.all { time -> time == 0L }, "creation times") }
            }
        } catch (_: StripRejected) {
            Log.w(TAG, "structure")
            throw Refusal(EditFailure.VERIFY_FAILED)
        }
    }

    private fun tracks(file: File, probed: ProbedVideo, plan: VideoExportPlan, platform: PlatformSource) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val formats = (0 until extractor.trackCount).map(extractor::getTrackFormat)
            val videos = formats.filter { it.mime().startsWith("video/") }
            val audios = formats.filter { it.mime().startsWith("audio/") }
            val expectedAudio = if (plan.audio == VideoAudioMode.REMOVED) 0 else 1
            check(videos.size == 1 && audios.size == expectedAudio && formats.size == 1 + expectedAudio, "tracks")
            val video = videos.single()
            check(video.mime() == plan.videoMimeType || !plan.transcodeVideo && video.mime() == platform.video?.mime(), "video mime")
            val width = checkNotNull(video.int(MediaFormat.KEY_WIDTH))
            val height = checkNotNull(video.int(MediaFormat.KEY_HEIGHT))
            val rotation = Math.floorMod(video.int(MediaFormat.KEY_ROTATION) ?: 0, 360)
            val display = if (rotation % 180 == 0) width to height else height to width
            check(display == plan.width to plan.height, "video size")
            val transfer = video.int(MediaFormat.KEY_COLOR_TRANSFER)
            val hdr = transfer == C.COLOR_TRANSFER_ST2084 || transfer == C.COLOR_TRANSFER_HLG
            if (plan.transcodeVideo) check(hdr == (probed.facts.hdr && plan.hdr == VideoHdrMode.KEEP), "video transfer")
            audios.singleOrNull()?.let { audio ->
                check(audio.mime() == plan.audioMimeType, "audio mime")
                platform.audio?.takeIf { plan.audio == VideoAudioMode.KEPT }?.let { source ->
                    check(audio.int(MediaFormat.KEY_SAMPLE_RATE) == source.int(MediaFormat.KEY_SAMPLE_RATE), "sample rate")
                    check(audio.int(MediaFormat.KEY_CHANNEL_COUNT) == source.int(MediaFormat.KEY_CHANNEL_COUNT), "channels")
                }
                check((audio.int(MediaFormat.KEY_SAMPLE_RATE) ?: 0) > 0 && (audio.int(MediaFormat.KEY_CHANNEL_COUNT) ?: 0) > 0, "audio parameters")
                if (audio.mime() in CONFIGURED) check(audio.containsKey("csd-0"), "codec data")
            }
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun logBitrate(samples: List<WrittenSample>, plan: VideoExportPlan) {
        val lengthUs = samples.maxOf { it.timeUs } - samples.minOf { it.timeUs } + plan.outputFrameUs
        val measured = samples.sumOf { it.bytes } * 8 * 1_000_000.0 / lengthUs
        Log.i(TAG, "bitrate measured ${measured.toLong()} bps over $lengthUs us, planned ${plan.videoBitrate}")
    }

    fun timeline(file: File, probed: ProbedVideo, plan: VideoExportPlan) {
        val spans = VideoTimeline.read(file)
        val video = spans["video"] ?: return check(false, "video samples")
        val frameUs = plan.outputFrameUs
        val tolerance = plan.durationToleranceUs
        val unshifted = video.firstUs > plan.firstVideoUs + max(tolerance, 3 * frameUs)
        check(video.firstUs >= 0 && (!unshifted || plan.timing != null && abs(video.firstUs - plan.timing.firstPictureUs) <= tolerance), "first picture")
        pictures(video, plan)
        val audio = spans["audio"]
        if (plan.audio != VideoAudioMode.REMOVED) {
            check(audio != null, "audio samples")
            audio ?: return
            sound(audio, if (unshifted) 0 else video.firstUs, probed, plan)
        }
        val stated = MediaMetadataRetriever().let { retriever ->
            try {
                retriever.setDataSource(file.path)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.times(1000)
            } finally {
                runCatching { retriever.release() }
            }
        }
        val shortest = maxOf(video.lastUs, audio?.lastUs ?: 0)
        val longest = maxOf(video.lastUs + max(video.lastStepUs, video.stepUs), audio?.endUs ?: 0, plan.firstVideoUs + plan.rangeUs)
        check(stated != null && stated >= shortest - tolerance && stated <= longest + tolerance + frameUs, "duration")
    }

    private fun pictures(video: TrackSpan, plan: VideoExportPlan) {
        val tolerance = plan.durationToleranceUs
        val timing = plan.timing
        if (timing == null) {
            val endUs = plan.firstVideoUs + plan.expectedVideoDurationUs
            return check(abs(video.endUs - endUs) <= tolerance + plan.outputFrameUs, "pictures end")
        }
        if (video.samples == 1 && timing.firstPictureUs == timing.lastPictureUs) return
        val rebased = plan.audio == VideoAudioMode.REMOVED &&
            abs(video.lastUs - video.firstUs - (timing.lastPictureUs - timing.firstPictureUs)) <= tolerance
        check(rebased || abs(video.lastUs - timing.lastPictureUs) <= tolerance, "pictures end")
    }

    private fun sound(audio: TrackSpan, originUs: Long, probed: ProbedVideo, plan: VideoExportPlan) {
        val tolerance = plan.durationToleranceUs
        val packet = max(audio.stepUs, 1_000)
        val facts = probed.facts
        val fromUs = plan.timing?.let { it.soundFromUs ?: 0 }
            ?: facts.audioStartUs?.let { plan.outputUs((it - plan.clipStartUs).coerceAtLeast(0)) } ?: plan.rangeUs
        val earliest = if (plan.audio == VideoAudioMode.KEPT && plan.timing != null) max(fromUs - tolerance, 0) else 0
        check(audio.firstUs >= originUs + earliest - 2 * packet && audio.firstUs <= originUs + fromUs + max(tolerance, packet),
            "first sound")
        check(audio.endUs <= plan.firstVideoUs + plan.rangeUs + tolerance + packet, "audio end")
        val available = when {
            plan.clips.isNotEmpty() -> plan.rangeUs
            plan.timing?.soundToUs != null -> plan.timing.soundToUs
            facts.audioDurationUs > 0 -> plan.outputUs(facts.audioDurationUs - plan.clipStartUs)
            else -> plan.rangeUs
        }
        check(audio.endUs >= minOf(plan.rangeUs, available) - tolerance - 3 * packet, "audio end")
    }

    private fun frames(file: File, samples: List<WrittenSample>) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            val times = samples.map { it.timeUs }.sorted()
            listOf(times.first(), times[times.size / 2], times.last()).distinct().forEach { time ->
                val frame = runCatching {
                    retriever.getScaledFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST, FRAME_PROBE_SIZE, FRAME_PROBE_SIZE)
                }.getOrNull()
                if (frame == null) VideoSampleCheck.decode(file, samples, time, time)
                frame?.recycle()
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun metadata(file: File, probed: ProbedVideo, plan: VideoExportPlan, policy: EditMetadataPolicy, platform: PlatformSource) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            val created = VideoContainers.date(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE))
            val location = parseIso6709(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
            if (policy == EditMetadataPolicy.REMOVE || plan.format == VideoOutputFormat.WEBM) {
                check(created == null && retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION) == null, "metadata left")
                return
            }
            val dates = (listOf(probed.metadata.createdMs) + listOfNotNull(platform.createdMs)).map { it?.div(1000) }
            check(created?.div(1000) in dates, "created")
            val expected = listOfNotNull(probed.metadata.location, platform.location)
            if (probed.metadata.location == null) {
                if (probed.facts.locationReadable) check(location == null || expected.any { near(it, location) }, "location")
            } else {
                check(location != null && expected.any { near(it, location) }, "location")
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun near(a: LocationDetails.Coordinates, b: LocationDetails.Coordinates) =
        abs(a.latitude - b.latitude) <= LOCATION_TOLERANCE && abs(a.longitude - b.longitude) <= LOCATION_TOLERANCE

    private inline fun check(value: Boolean, label: String) {
        if (!value) {
            Log.w(TAG, label)
            throw Refusal(EditFailure.VERIFY_FAILED)
        }
    }
}
