package com.mudlej.mjgallery.feature.viewer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.mudlej.mjgallery.domain.media.AlbumId
import com.mudlej.mjgallery.domain.media.MediaCollection
import com.mudlej.mjgallery.domain.media.MediaCollectionMembership
import com.mudlej.mjgallery.domain.media.MediaKey
import com.mudlej.mjgallery.domain.media.MediaKind
import com.mudlej.mjgallery.domain.media.MediaTile
import com.mudlej.mjgallery.domain.media.MediaViewingRequest
import com.mudlej.mjgallery.domain.media.TimelineDirection
import com.mudlej.mjgallery.domain.media.TimelinePosition
import com.mudlej.mjgallery.library.HiddenAlbumContent
import com.mudlej.mjgallery.library.HiddenContent
import com.mudlej.mjgallery.library.HiddenMedia
import com.mudlej.mjgallery.library.TimelineReaderFailure
import com.mudlej.mjgallery.library.ViewerReader
import com.mudlej.mjgallery.library.ViewerWindow
import com.mudlej.mjgallery.media.PreviewLoader
import com.mudlej.mjgallery.media.ViewerFrame
import com.mudlej.mjgallery.media.ViewerMediaFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewerArrivingTest {
    private val taken = tile(3, "IMG_3.jpg", 900)
    private val older = tile(2, "IMG_2.jpg", 100)
    private val library = MutableStateFlow<Either<TimelineReaderFailure, ViewerWindow>>(missing(1))

    @BeforeEach fun mainDispatcher() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterEach fun resetDispatcher() { Dispatchers.resetMain() }

    @Test fun `a photo opened from another app shows before the library lists it`() {
        val model = opened(fromAnotherApp = true)
        assertEquals(listOf(ViewerPage(taken), ViewerPage(older)), model.state.value.pages)
        assertEquals(2, model.state.value.count)

        library.value = TimelineReaderFailure.STALE_GENERATION.left()
        assertFalse(model.state.value.failed)
        assertEquals(ViewerPageAvailability.AVAILABLE, model.state.value.pages.first().availability)

        library.value = listed(2)
        assertEquals(listOf(ViewerPage(taken), ViewerPage(older)), model.state.value.pages)
        assertEquals(2, model.state.value.count)
        model.close()
    }

    @Test fun `it shows while the library is not ready`() {
        library.value = TimelineReaderFailure.NOT_READY.left()
        val model = opened(fromAnotherApp = true)
        assertFalse(model.state.value.failed)
        assertEquals(listOf(ViewerPage(taken)), model.state.value.pages)
        model.close()
    }

    @Test fun `once listed it becomes unavailable when it is deleted`() {
        val model = opened(fromAnotherApp = true)
        library.value = listed(2)
        library.value = missing(3)
        assertEquals(ViewerPageAvailability.UNAVAILABLE, model.state.value.pages.first().availability)
        model.close()
    }

    @Test fun `a photo opened inside the app is still unavailable when the library does not list it`() {
        val model = opened(fromAnotherApp = false)
        assertEquals(ViewerPageAvailability.UNAVAILABLE, model.state.value.pages.first().availability)
        model.close()
    }

    private fun opened(fromAnotherApp: Boolean): ViewerViewModel {
        val model = model()
        val request = MediaViewingRequest(MediaCollection(MediaCollectionMembership.Timeline, TimelineDirection.NEWEST_FIRST), taken)
        model.open(request, fromAnotherApp)
        return model
    }

    private fun missing(revision: Long) = ViewerWindow(emptyList(), null, listOf(older), 0, 1, revision).right()

    private fun listed(revision: Long) = ViewerWindow(emptyList(), taken, listOf(older), 0, 2, revision).right()

    private fun model() = ViewerViewModel(SavedStateHandle(), Reader(), NoHidden, { error("No video") }, { error("No animation") },
        Previews, { null }, null)

    private fun tile(id: Long, name: String, size: Long) = MediaTile(MediaKey.create("external_primary", MediaKind.IMAGE, id).getOrNull()!!,
        name, "image/jpeg", 20, 30, 0, 1_700_000_000_000, 1_700_000_000_000, 1, size)

    private inner class Reader : ViewerReader {
        override fun observe(collection: MediaCollection, anchor: TimelinePosition) = library
    }

    private object NoHidden : HiddenMedia {
        override suspend fun hide(keys: Collection<MediaKey>) = 0
        override suspend fun unhide(keys: Collection<MediaKey>) = 0
        override suspend fun hideAlbum(album: AlbumId) = 0
        override suspend fun unhideAlbum(album: AlbumId) = 0
        override suspend fun prune() = 0
        override fun observe(): Flow<Either<TimelineReaderFailure, HiddenContent>> = emptyFlow()
        override fun observeAlbum(album: AlbumId): Flow<Either<TimelineReaderFailure, HiddenAlbumContent>> = flowOf()
    }

    private object Previews : PreviewLoader {
        override fun cached(source: MediaTile, width: Int, height: Int): ViewerFrame? = null
        override suspend fun prepare(source: MediaTile, width: Int, height: Int): Either<ViewerMediaFailure, ViewerFrame> =
            awaitCancellation()
        override fun offerOpening(frame: ViewerFrame): String = error("Not browser admission")
        override fun takeOpening(id: String?, source: MediaTile): ViewerFrame? = null
        override fun discardOpening(id: String?) = Unit
        @Composable override fun Fit(frame: ViewerFrame, modifier: Modifier) = Unit
    }
}
