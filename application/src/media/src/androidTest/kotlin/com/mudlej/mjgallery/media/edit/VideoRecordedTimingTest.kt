package com.mudlej.mjgallery.media.edit

import android.media.MediaCodecInfo
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mudlej.mjgallery.domain.media.EditMetadataPolicy
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoRecordedTimingTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fixtures = VideoFixtures(context)
    private val core = VideoEditCore(context)

    @After fun cleanUp() {
        fixtures.cleanUp()
        fixtures.staging.deleteRecursively()
    }

    private fun recipes(facts: VideoFacts): Map<String, EditRecipe> {
        val full = EditCrop(0, 0, facts.width, facts.height)
        val end = facts.durationMs
        fun video(edit: VideoEdit, crop: EditCrop = full, turns: Int = 0, tone: ToneColor = ToneColor()) =
            EditRecipe(crop, EditOrientation(turns), tone, video = edit)
        val whole = VideoEdit(0, end)
        return mapOf(
            "end" to video(VideoEdit(0, end - 400)),
            "opening" to video(VideoEdit(0, 1000)),
            "start" to video(VideoEdit(740, end)),
            "earlyStart" to video(VideoEdit(70, end)),
            "turn" to video(whole, turns = 1),
            "crop" to video(whole, crop = EditCrop(0, 0, facts.width / 2, facts.height)),
            "tone" to video(whole, tone = ToneColor(exposure = 20)),
            "mute" to video(whole.copy(muted = true)),
            "volume" to video(whole.copy(volume = 150)),
            "fast" to video(whole.copy(speed = VideoSpeed(200))),
            "slow" to video(whole.copy(speed = VideoSpeed(50))),
            "parts" to video(VideoEdit(listOf(VideoRange(0, 1000), VideoRange(1800, end)))),
        )
    }

    private fun outOfStep(source: File, written: File, edit: VideoEdit): Long {
        val part = edit.kept.last()
        val pictures = VideoSampleCheck.walk(source).map { it.timeUs }.filter { it >= part.startMs * 1000 && it < part.endMs * 1000 }
        val sourceLast = pictures.max()
        val from = if (part.startMs == 0L) 0 else pictures.min()
        val range = from + EDGE_US until part.endMs * 1000 - EDGE_US
        val writtenLast = VideoSampleCheck.walk(written).maxOf { it.timeUs }
        val heard = VideoReadBack.onsets(written)
        return VideoReadBack.onsets(source).filter { it in range }.maxOfOrNull { pulse ->
            val wanted = writtenLast - edit.speed.outputUs(sourceLast) + edit.speed.outputUs(pulse)
            if (wanted < EDGE_US) 0 else heard.minOfOrNull { abs(it - wanted) } ?: Long.MAX_VALUE
        } ?: 0
    }

    private fun saves(source: File) = runBlocking {
        val uri = fixtures.uri(source)
        val facts = core.probe(uri, null).value().facts
        Log.i(TAG, "SOURCE|${source.name}|${spans(source)}|duration ${facts.durationMs} fps ${facts.frameRate} " +
            "video ${facts.videoStartUs}+${facts.videoDurationUs} audio ${facts.audioDurationUs}")
        val heardFromUs = checkNotNull(VideoTimeline.read(source)["audio"]).firstUs
        val problems = ArrayList<String>()
        for ((name, recipe) in recipes(facts)) {
            val edit = checkNotNull(recipe.video)
            core.export(uri, null, recipe).fold({ error ->
                Log.w(TAG, "ROW|${source.name}|$name|REFUSED ${error.failure}")
                problems += "$name refused ${error.failure}"
            }, { staged ->
                val step = if (VideoFixtures.audio(staged.file) == null) 0 else outOfStep(source, staged.file, edit)
                Log.i(TAG, "ROW|${source.name}|$name|${staged.pictures}|${spans(staged.file)}|sound out of step by $step")
                val silent = edit.muted || edit.kept.none { it.endMs * 1000 > heardFromUs }
                if (silent != (VideoFixtures.audio(staged.file) == null)) problems += "$name sound track, expected silent $silent"
                if (step > SYNC_US) problems += "$name sound out of step by $step"
                core.discard(staged.file)
            })
        }
        assertEquals("${source.name} $problems", emptyList<String>(), problems)
    }

    private fun spans(file: File) = VideoTimeline.read(file).map { (kind, span) -> "$kind ${span.firstUs}..${span.endUs}" }

    private fun clip(name: String, soundAtUs: Long = 0, soundUs: Long = 3_000_000, pictureUs: ((Int) -> Long)? = null) =
        fixtures.clip("$name.mp4", 320, 180, frames = 90, pulseEvery = 10, soundAtUs = soundAtUs, soundUs = soundUs, pictureUs = pictureUs)

    private fun steady(index: Int) = index * 1_000_000L / 30

    @Test fun soundStartsALittleLate() = saves(clip("sound-148", soundAtUs = 148_000, soundUs = 2_850_000))

    @Test fun soundStartsVeryLate() = saves(clip("sound-1300", soundAtUs = 1_300_000, soundUs = 1_700_000))

    @Test fun picturesStartALittleLate() = saves(clip("pictures-148") { steady(it) + 148_000 })

    @Test fun picturesStartVeryLate() = saves(clip("pictures-600") { steady(it) + 600_000 })

    @Test fun soundEndsEarly() = saves(clip("sound-short", soundUs = 2_000_000))

    @Test fun soundEndsLate() = saves(clip("sound-long", soundUs = 3_700_000))

    @Test fun picturesComeUnevenly() = saves(clip("uneven") { steady(it) + if (it % 3 == 1) 14_000 else 0 })

    @Test fun picturesPauseInTheMiddle() = saves(clip("pause") { steady(it) + if (it >= 40) 900_000 else 0 })

    @Test fun picturesPauseAtTheStart() = saves(clip("pause-start") { steady(it) + if (it >= 1) 700_000 else 0 })

    @Test fun picturesPauseBeforeTheLast() = saves(clip("pause-end") { steady(it) + if (it >= 89) 800_000 else 0 })

    @Test fun highEfficiencySound() = saves(fixtures.clip("he-aac.mp4", 320, 180, frames = 90, pulseEvery = 10,
        soundProfile = MediaCodecInfo.CodecProfileLevel.AACObjectHE))

    @Test fun aResultThatDoesNotMatchTheSourceIsRefused() = runBlocking {
        val source = clip("control")
        val probed = core.probe(fixtures.uri(source), null).value()
        val times = checkNotNull(VideoSourceProbe.sampleTimes(context, fixtures.uri(source)))
        val recipe = EditRecipe(EditCrop(0, 0, 320, 180), EditOrientation(1), video = VideoEdit(0, probed.facts.durationMs))
        val plan = VideoExportPlanner.plan(probed.facts, recipe, pictures = times.pictures, sounds = times.sounds).value()
        fun refused(file: File) = try {
            VideoExportVerifier.timeline(file, probed, plan)
            false
        } catch (refusal: Refusal) {
            assertEquals(EditFailure.VERIFY_FAILED, refusal.error.failure)
            true
        }
        assertEquals(false, refused(source))
        assertEquals("late sound", true, refused(clip("late", soundAtUs = 148_000, soundUs = 2_850_000)))
        assertEquals("sound cut short", true, refused(clip("cut", soundUs = 2_000_000)))
        assertEquals("sound too long", true, refused(clip("long", soundUs = 3_700_000)))
        assertEquals("no sound", true, refused(fixtures.clip("none.mp4", 320, 180, frames = 90, audio = false)))
        assertEquals("pictures cut short", true, refused(fixtures.clip("few.mp4", 320, 180, frames = 60, soundUs = 3_000_000)))
        assertEquals("only the first picture", true, refused(fixtures.clip("one.mp4", 320, 180, frames = 1, soundUs = 3_000_000)))
        assertEquals("pictures too slow", true, refused(clip("slow") { it * 40_000L }))
    }

    @Test fun aCutThatKeepsOnePictureSaves() = runBlocking {
        for (source in listOf(clip("one-early") { steady(it) + if (it >= 1) 700_000 else 0 }, clip("one-late") { steady(it) + 480_000 })) {
            val uri = fixtures.uri(source)
            val facts = core.probe(uri, null).value().facts
            val recipe = EditRecipe(EditCrop(0, 0, facts.width, facts.height), EditOrientation(1), video = VideoEdit(0, 500))
            repeat(6) {
                val staged = core.export(uri, null, recipe).value()
                assertEquals(source.name, 1, VideoSampleCheck.walk(staged.file).size)
                core.discard(staged.file)
            }
        }
    }

    @Test fun aResultWithoutTheKnownDateIsRefused() = runBlocking {
        val source = fixtures.clip("dated.mp4", 320, 180, frames = 30, createdUtcSeconds = 1_600_000_000)
        val uri = fixtures.uri(source)
        val probed = core.probe(uri, null).value()
        assertEquals(1_600_000_000L, probed.metadata.createdMs?.div(1000))
        val recipe = EditRecipe(EditCrop(0, 0, 320, 180), EditOrientation(1), video = VideoEdit(0, probed.facts.durationMs))
        val plan = VideoExportPlanner.plan(probed.facts, recipe).value()
        val undated = core.export(uri, null, recipe, policy = EditMetadataPolicy.REMOVE).value().file
        fun refused(file: File) = try {
            VideoExportVerifier.metadata(file, probed, plan, EditMetadataPolicy.KEEP, PlatformSource(null, null, null, null))
            false
        } catch (refusal: Refusal) {
            assertEquals(EditFailure.VERIFY_FAILED, refusal.error.failure)
            true
        }
        assertEquals(false, refused(source))
        assertEquals(true, refused(undated))
    }

    @Test fun aKeptPartWithAPictureThatDoesNotDecodeIsRefused() = runBlocking {
        val source = clip("parts")
        val uri = fixtures.uri(source)
        val facts = core.probe(uri, null).value().facts
        val times = checkNotNull(VideoSourceProbe.sampleTimes(context, uri))
        val recipe = EditRecipe(EditCrop(0, 0, 320, 180), EditOrientation(),
            video = VideoEdit(listOf(VideoRange(0, 1000), VideoRange(1800, facts.durationMs))))
        val plan = VideoExportPlanner.plan(facts, recipe, pictures = times.pictures, sounds = times.sounds).value()
        val file = core.export(uri, null, recipe).value().file
        fun refused() = try {
            VideoJoinCheck.check(context, file, uri, plan, recipe, VideoSampleCheck.walk(file))
            false
        } catch (refusal: Refusal) {
            assertEquals(EditFailure.VERIFY_FAILED, refusal.error.failure)
            true
        }
        assertEquals(false, refused())
        val last = VideoSampleTables.platform(file).second.maxBy { it.timeUs }.bytes
        val coded = last.copyOfRange(4, last.size)
        val whole = file.readBytes()
        val at = (0..whole.size - coded.size).first { start -> coded.indices.all { whole[start + it] == coded[it] } }
        whole.fill(0, at, at + coded.size)
        file.writeBytes(whole)
        assertEquals(true, refused())
    }

    private companion object {
        const val TAG = "VideoRecordedTiming"
        const val SYNC_US = 40_000L
        const val EDGE_US = 80_000L
    }
}
