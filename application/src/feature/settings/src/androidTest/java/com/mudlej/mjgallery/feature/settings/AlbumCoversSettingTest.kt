package com.mudlej.mjgallery.feature.settings

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mudlej.mjgallery.design.MjGalleryTheme
import com.mudlej.mjgallery.domain.navigation.SettingTarget
import com.mudlej.mjgallery.domain.navigation.SettingsPage
import com.mudlej.mjgallery.preferences.AlbumCoverCorners
import com.mudlej.mjgallery.preferences.AlbumCoverShape
import com.mudlej.mjgallery.preferences.AlbumCovers
import com.mudlej.mjgallery.preferences.AppChoice
import com.mudlej.mjgallery.preferences.AppLocale
import com.mudlej.mjgallery.preferences.AppPalette
import com.mudlej.mjgallery.preferences.AppTheme
import com.mudlej.mjgallery.preferences.TimelineGridColumnChoice
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlbumCoversSettingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theDialogPicksAShapeAndCornersAndResetsThemInEnglishAndArabic() {
        var language by mutableStateOf("en")
        var covers by mutableStateOf(AlbumCovers())
        val saved = CopyOnWriteArrayList<AlbumCovers>()
        compose.setContent {
            val context = localizedContext(language)
            CompositionLocalProvider(
                LocalContext provides context,
                LocalConfiguration provides context.resources.configuration,
                LocalLayoutDirection provides if (language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                MjGalleryTheme {
                    SettingsPageScreen(
                        state = SettingsPageState(
                            page = SettingsPage.BROWSING,
                            target = SettingTarget.ALBUM_COVERS,
                            locale = AppLocale.SYSTEM,
                            theme = AppTheme.SYSTEM,
                            palette = AppPalette.DYNAMIC,
                            compactTimelineGridColumns = TimelineGridColumnChoice.AUTOMATIC,
                            expandedTimelineGridColumns = TimelineGridColumnChoice.AUTOMATIC,
                        ).copy(choices = mapOf(AppChoice.ALBUM_COVER_SHAPE to covers.shape,
                            AppChoice.ALBUM_COVER_CORNERS to covers.corners)),
                        callbacks = SettingsPageCallbacks(
                            onBack = {},
                            onSelectLocale = {},
                            onSelectTheme = {},
                            onSelectPalette = {},
                            onSetAlbumCovers = { saved += it; covers = it },
                        ),
                    )
                }
            }
        }
        for (languageTag in listOf("en", "ar")) {
            compose.runOnIdle { language = languageTag }
            val context = localizedContext(languageTag)
            fun open() {
                val row = hasText(context.getString(R.string.settings_album_covers))
                compose.onNode(hasScrollToIndexAction()).performScrollToNode(row)
                compose.onNode(row).performClick()
            }
            fun press(id: Int) = compose.onNode(hasText(context.getString(id)).or(hasText(compose.activity.getString(id)))
                .and(hasClickAction())).performClick()

            open()
            compose.onNodeWithTag("album-cover-SQUARE").assertIsSelected()
            compose.onNodeWithTag("album-cover-TALL").performClick().assertIsSelected()
            compose.onNodeWithTag("album-cover-corners").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
            press(R.string.settings_done)
            compose.onNodeWithTag("album-cover-TALL").assertDoesNotExist()

            open()
            compose.onNodeWithTag("album-cover-TALL").assertIsSelected()
            press(R.string.settings_double_tap_reset)
            compose.onNodeWithTag("album-cover-SQUARE").assertIsSelected()
            press(R.string.settings_done)
        }
        val picked = AlbumCovers(AlbumCoverShape.TALL, AlbumCoverCorners.SMALL)
        assertEquals(listOf(picked, AlbumCovers(), picked, AlbumCovers()), saved.toList())
    }

    private fun localizedContext(languageTag: String): Context {
        val configuration = Configuration(compose.activity.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(languageTag))
        }
        return compose.activity.createConfigurationContext(configuration)
    }
}
