package com.mudlej.mjgallery.media.edit

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.mudlej.mjgallery.domain.media.LocationDetails
import com.mudlej.mjgallery.media.details.parseIso6709

internal class PlatformSource(val video: MediaFormat?, val audio: MediaFormat?, val createdMs: Long?, val location: LocationDetails.Coordinates?) {
    companion object {
        fun read(context: Context, uri: Uri): PlatformSource {
            val formats = runCatching {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(context, uri, null)
                    (0 until extractor.trackCount).map(extractor::getTrackFormat)
                } finally {
                    extractor.release()
                }
            }.getOrDefault(emptyList())
            val (created, location) = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    VideoContainers.date(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)) to
                        parseIso6709(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
                } finally {
                    retriever.release()
                }
            }.getOrDefault(null to null)
            return PlatformSource(formats.firstOrNull { it.mime().startsWith("video/") }, formats.firstOrNull { it.mime().startsWith("audio/") },
                created, location)
        }
    }
}
