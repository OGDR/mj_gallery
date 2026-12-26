package com.mudlej.mjgallery.media.edit

import android.content.Context
import android.media.MediaExtractor
import android.net.Uri
import android.util.Log
import java.io.File
import kotlin.math.abs

internal object VideoJoinCheck {
    private const val TAG = "VideoEditVerify"
    private const val TIME_TOLERANCE_US = 2_000L
    private const val MARGIN = 3.0

    fun check(context: Context, file: File, source: Uri, plan: VideoExportPlan, recipe: EditRecipe, samples: List<WrittenSample>) {
        val clips = plan.clips
        val written = samples.map { it.timeUs }.sorted()
        val expected = clips.sumOf { it.pictures }
        check(written.size == expected) { "pictures ${written.size}, the kept stretches show $expected" }
        val probes = ArrayList<Probe>()
        var at = 0
        clips.forEachIndexed { index, clip ->
            val first = written[at]
            val last = written[at + clip.pictures - 1]
            val wanted = clip.outputOffsetUs + plan.outputUs(clip.firstUs - clip.startUs)
            if (index > 0 || first > plan.firstVideoUs + plan.durationToleranceUs) {
                check(abs(first - wanted) <= TIME_TOLERANCE_US) { "stretch $index starts at $first, expected $wanted" }
            }
            val wantedLast = clip.outputOffsetUs + plan.outputUs(clip.lastUs - clip.startUs)
            check(abs(last - wantedLast) <= TIME_TOLERANCE_US) {
                "stretch $index ends at $last, expected $wantedLast"
            }
            val before = clip.beforeUs?.let { clip.firstIndex - 1 to it }
            val after = clip.afterUs?.let { clip.afterIndex to it }
            probes += Probe(first, clip.firstIndex to clip.firstUs, before)
            probes += Probe(last, clip.firstIndex + (clip.pictures - 1) * plan.frameStep to clip.lastUs, after)
            at += clip.pictures
        }
        compare(context, file, source, recipe, probes, samples, plan.sourcePictures, plan.sourceFirstUs)
    }

    private class Probe(val writtenUs: Long, val source: Pair<Int, Long>, val other: Pair<Int, Long>?)

    private fun compare(context: Context, file: File, source: Uri, recipe: EditRecipe, probes: List<Probe>,
        samples: List<WrittenSample>, sourcePictures: Int, sourceFirstUs: Long) {
        val platform = platformTimes(context, source)
        fun sourceUs(picture: Pair<Int, Long>): Long {
            if (platform.size == sourcePictures || platform.isEmpty()) return platform.getOrNull(picture.first) ?: picture.second
            val moved = picture.second + (platform.first() - sourceFirstUs)
            return platform.minBy { kotlin.math.abs(it - moved) }
        }
        val sourceGrids = VideoLumaProbe { it.setDataSource(context, source, null) }
            .grids(probes.flatMap { listOfNotNull(it.source, it.other) }.map(::sourceUs), recipe.crop, recipe.orientation, recipe.tone)
        val writtenGrids = VideoLumaProbe { it.setDataSource(file.path) }.grids(probes.map { it.writtenUs }, null, EditOrientation())
        for (probe in probes) {
            val written = writtenGrids[probe.writtenUs]
            val own = sourceGrids[sourceUs(probe.source)]
            if (written == null || own == null) {
                Log.i(TAG, "no picture to compare at ${probe.writtenUs}")
                if (written == null) VideoSampleCheck.decode(file, samples, probe.writtenUs, probe.writtenUs)
                continue
            }
            val ownDistance = distance(written, own)
            val other = probe.other?.let { sourceGrids[sourceUs(it)] }?.let { distance(written, it) } ?: Double.MAX_VALUE
            check(ownDistance <= other + MARGIN) {
                "picture at ${probe.writtenUs} looks like the source's ${probe.other} ($other) more than ${probe.source} ($ownDistance)"
            }
        }
    }

    private fun platformTimes(context: Context, source: Uri): LongArray {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, source, null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).mime().startsWith("video/") }
                ?: return LongArray(0)
            extractor.selectTrack(track)
            val times = ArrayList<Long>()
            while (extractor.sampleTrackIndex >= 0) {
                times += extractor.sampleTime
                extractor.advance()
            }
            return times.toLongArray().apply { sort() }
        } finally {
            extractor.release()
        }
    }

    private fun distance(a: DoubleArray, b: DoubleArray): Double =
        if (a.size != b.size || a.isEmpty()) Double.MAX_VALUE else a.indices.sumOf { abs(a[it] - b[it]) } / a.size

    private inline fun check(value: Boolean, reason: () -> String) {
        if (!value) {
            Log.w(TAG, reason())
            throw Refusal(EditFailure.VERIFY_FAILED)
        }
    }
}
