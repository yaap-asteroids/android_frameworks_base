/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.qs.panels.ui.compose

import android.provider.Settings
import android.platform.test.annotations.EnableFlags
import android.service.quicksettings.Tile.STATE_UNAVAILABLE
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import androidx.compose.ui.unit.dp
import com.android.compose.animation.scene.SceneTransitionLayout
import com.android.compose.animation.scene.TestScenes.SceneA
import com.android.compose.animation.scene.rememberMutableSceneTransitionLayoutState
import com.android.compose.theme.PlatformTheme
import com.android.systemui.Flags
import com.android.systemui.SysuiTestCase
import com.android.systemui.animation.Expandable
import com.android.systemui.compose.modifiers.resIdToTestTag
import com.android.systemui.haptics.msdl.tileHapticsViewModelFactory
import com.android.systemui.plugins.qs.QSTile
import com.android.systemui.qs.FakeQSTile
import com.android.systemui.qs.panels.ui.compose.infinitegrid.CommonTileDefaults
import com.android.systemui.qs.panels.ui.compose.infinitegrid.LocalQsTileAccentStyle
import com.android.systemui.qs.panels.ui.compose.infinitegrid.QS_TILE_ACCENT_DEFAULT
import com.android.systemui.qs.panels.ui.compose.infinitegrid.QS_TILE_ACCENT_FULL
import com.android.systemui.qs.panels.ui.compose.infinitegrid.QS_TILE_ACCENT_GRADIENT
import com.android.systemui.qs.panels.ui.compose.infinitegrid.Tile
import com.android.systemui.qs.panels.ui.viewmodel.BounceableTileViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.pipeline.shared.TileSpec
import com.android.systemui.res.R
import com.android.systemui.shared.settings.data.repository.FakeSystemSettingsRepository
import com.android.systemui.testKosmos
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class TileTest : SysuiTestCase() {
    @get:Rule val composeRule = createComposeRule()
    private val kosmos = testKosmos()
    private val tileHapticsViewModelFactory = kosmos.tileHapticsViewModelFactory
    private val settings = FakeSystemSettingsRepository()

    @Composable
    private fun TestTile(
        tile: TileViewModel,
        iconOnly: Boolean,
        modifier: Modifier = Modifier,
    ) {
        CircularQsTileSettings(settings) {
            PlatformTheme {
                SceneTransitionLayout(rememberMutableSceneTransitionLayoutState(SceneA)) {
                    scene(SceneA) {
                        Tile(
                            tile = tile,
                            iconOnly = iconOnly,
                            squishiness = { 1f },
                            coroutineScope = rememberCoroutineScope(),
                            bounceableInfo =
                                BounceableInfo(
                                    BounceableTileViewModel(),
                                    previousTile = null,
                                    nextTile = null,
                                    bounceEnd = true,
                                ),
                            tileHapticsViewModelFactory = tileHapticsViewModelFactory,
                            detailsViewModel = null,
                            modifier = modifier,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun circularDisabled_sizeSettingDoesNotChangeDefaultDimensions() {
        runBlocking { settings.setInt(Settings.System.QS_TILES_CIRCULAR_SIZE, 80) }
        composeRule.setContent {
            CircularQsTileSettings(settings) {
                Box(Modifier.height(CommonTileDefaults.TileHeight).testTag("tile_height"))
                Box(Modifier.height(CommonTileDefaults.ToggleTargetSize).testTag("toggle_size"))
            }
        }
        val resources = context.resources
        val density = resources.displayMetrics.density
        composeRule.onNodeWithTag("tile_height").assertHeightIsEqualTo(
            (resources.getDimension(R.dimen.common_tile_default_tile_height) / density).dp
        )
        composeRule.onNodeWithTag("toggle_size").assertHeightIsEqualTo(
            (resources.getDimension(R.dimen.common_tile_default_toggle_target_size) / density).dp
        )
    }

    @Test
    fun circularIconTile_clickAndDisablePreserveActions() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { contentDescription = "circularTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable())
        runBlocking {
            settings.setInt(Settings.System.QS_TILES_CIRCULAR, 1)
            settings.setInt(Settings.System.QS_TILES_CIRCULAR_SIZE, 100)
        }
        composeRule.setContent {
            TestTile(viewModel, iconOnly = true, modifier = Modifier.width(100.dp))
        }
        composeRule.onNodeWithContentDescription("circularTile").performClick()
        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)

        runBlocking { settings.setInt(Settings.System.QS_TILES_CIRCULAR, 0) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("circularTile").assertWidthIsEqualTo(100.dp)
            .performClick()
        assertThat(tile.interactions).containsExactly(
            InteractableFakeQSTile.Interaction.CLICK,
            InteractableFakeQSTile.Interaction.CLICK,
        )
    }

    @Test
    fun circularDualTargetTile_clickTogglesAndLongClickOpensDetails() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                contentDescription = "circularDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable())
        runBlocking { settings.setInt(Settings.System.QS_TILES_CIRCULAR, 1) }
        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.onNodeWithContentDescription("circularDualTargetTile").performClick()
        composeRule.onNodeWithContentDescription("circularDualTargetTile")
            .performTouchInput { longClick() }
        assertThat(tile.interactions).containsExactly(
            InteractableFakeQSTile.Interaction.SECONDARY_CLICK,
            InteractableFakeQSTile.Interaction.CLICK,
        ).inOrder()
    }

    @Test
    fun activeTileAccentStyle_tracksSettingAndPreservesDualTargetClicks() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "Internet"
                contentDescription = "InternetToggle"
                state = android.service.quicksettings.Tile.STATE_ACTIVE
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("internet"), Expandable())
        var observedStyle = -1
        composeRule.setContent {
            CircularQsTileSettings(settings) {
                observedStyle = LocalQsTileAccentStyle.current
            }
            TestTile(viewModel, iconOnly = false)
        }
        assertThat(observedStyle).isEqualTo(QS_TILE_ACCENT_DEFAULT)

        runBlocking { settings.setInt(Settings.System.QS_TILE_ACCENT_STYLE, QS_TILE_ACCENT_FULL) }
        composeRule.waitForIdle()
        assertThat(observedStyle).isEqualTo(QS_TILE_ACCENT_FULL)

        runBlocking { settings.setInt(Settings.System.QS_TILE_ACCENT_STYLE, QS_TILE_ACCENT_GRADIENT) }
        composeRule.waitForIdle()
        assertThat(observedStyle).isEqualTo(QS_TILE_ACCENT_GRADIENT)

        composeRule.onNodeWithText("Internet").performClick()
        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun click_largeTile_shouldReceiveClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { label = "largeTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeTile").performClick()

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun click_largeDualTargetTile_shouldReceiveClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "largeDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeDualTargetTile").performClick()

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun click_smallTile_shouldReceiveClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { contentDescription = "smallTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("smallTile").performClick()

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun click_smallDualTargetTile_shouldReceiveSecondaryClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                contentDescription = "smallDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("smallDualTargetTile").performClick()

        assertThat(tile.interactions)
            .containsExactly(InteractableFakeQSTile.Interaction.SECONDARY_CLICK)
    }

    @Test
    fun longClick_largeTile_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { label = "largeTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeTile").performTouchInput { longClick() }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.LONG_CLICK)
    }

    @Test
    fun longClick_largeDualTargetTile_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "largeDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeDualTargetTile").performTouchInput { longClick() }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.LONG_CLICK)
    }

    @Test
    fun longClick_smallTile_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { contentDescription = "smallTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("smallTile").performTouchInput { longClick() }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.LONG_CLICK)
    }

    @Test
    fun longClick_smallDualTargetTile_shouldReceiveClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                contentDescription = "smallDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("smallDualTargetTile").performTouchInput {
            longClick()
        }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun longClick_smallDualTargetTile_doesNotHandleLongClick_shouldReceiveClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                contentDescription = "smallDualTargetTile"
                handlesSecondaryClick = true
                handlesLongClick = false
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("smallDualTargetTile").performTouchInput {
            longClick()
        }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun longClick_largeDualTargetTile_doesNotHandleLongClick_shouldNotReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "largeDualTargetTile"
                handlesSecondaryClick = true
                handlesLongClick = false
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeDualTargetTile").performTouchInput { longClick() }

        // Long clicks default to a normal click when a tile does not handle long clicks
        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun longClick_smallTile_doesNotHandleLongClick_shouldNotReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                contentDescription = "smallTile"
                handlesLongClick = false
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("smallTile").performTouchInput { longClick() }

        // Long clicks default to a normal click when a tile does not handle long clicks
        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun longClick_largeTile_doesNotHandleLongClick_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "largeTile"
                handlesLongClick = false
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeTile").performTouchInput { longClick() }

        // Long clicks default to a normal click when a tile does not handle long clicks
        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    fun longClick_smallDualTargetTile_isUnavailable_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                contentDescription = "smallDualTargetTile"
                handlesSecondaryClick = true
                state = STATE_UNAVAILABLE
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("smallDualTargetTile").performTouchInput {
            longClick()
        }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.LONG_CLICK)
    }

    @Test
    @EnableFlags(Flags.FLAG_QS_INTERCEPT_MOUSE_CLICKS)
    fun mouseSecondaryClick_largeTile_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { label = "largeTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeTile").performMouseInput {
            click(button = MouseButton.Secondary)
        }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.LONG_CLICK)
    }

    @Test
    @EnableFlags(Flags.FLAG_QS_INTERCEPT_MOUSE_CLICKS)
    fun mouseSecondaryClick_smallTile_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { contentDescription = "smallTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = true) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("smallTile").performMouseInput {
            click(button = MouseButton.Secondary)
        }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.LONG_CLICK)
    }

    @Test
    @EnableFlags(Flags.FLAG_QS_INTERCEPT_MOUSE_CLICKS)
    fun mousePrimaryClick_largeTile_shouldReceiveClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { label = "largeTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeTile").performMouseInput {
            click(button = MouseButton.Primary)
        }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    @EnableFlags(Flags.FLAG_QS_INTERCEPT_MOUSE_CLICKS)
    fun mousePrimaryClick_largeTile_dragOutOfBounds_shouldNotReceiveClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(QSTile.State().apply { label = "largeTile" })
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeTile").performMouseInput {
            press(button = MouseButton.Primary)
            moveTo(androidx.compose.ui.geometry.Offset(-10f, -10f))
            release(button = MouseButton.Primary)
        }

        assertThat(tile.interactions).isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_QS_INTERCEPT_MOUSE_CLICKS)
    fun mousePrimaryClick_largeDualTargetTile_clickIcon_shouldReceiveSecondaryClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "largeDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(resIdToTestTag("qs_tile_toggle_target"), useUnmergedTree = true)
            .performMouseInput { click(button = MouseButton.Primary) }

        assertThat(tile.interactions)
            .containsExactly(InteractableFakeQSTile.Interaction.SECONDARY_CLICK)
    }

    @Test
    @EnableFlags(Flags.FLAG_QS_INTERCEPT_MOUSE_CLICKS)
    fun mousePrimaryClick_largeDualTargetTile_clickLabel_shouldReceiveClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "largeDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeDualTargetTile").performMouseInput {
            click(button = MouseButton.Primary)
        }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.CLICK)
    }

    @Test
    @EnableFlags(Flags.FLAG_QS_INTERCEPT_MOUSE_CLICKS)
    fun mouseSecondaryClick_largeDualTargetTile_clickIcon_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "largeDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(resIdToTestTag("qs_tile_toggle_target"), useUnmergedTree = true)
            .performMouseInput { click(button = MouseButton.Secondary) }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.LONG_CLICK)
    }

    @Test
    @EnableFlags(Flags.FLAG_QS_INTERCEPT_MOUSE_CLICKS)
    fun mouseSecondaryClick_largeDualTargetTile_clickLabel_shouldReceiveLongClick() {
        val tile = InteractableFakeQSTile()
        tile.fakeTile.changeState(
            QSTile.State().apply {
                label = "largeDualTargetTile"
                handlesSecondaryClick = true
            }
        )
        val viewModel = TileViewModel(tile.fakeTile, TileSpec.create("test"), Expandable.empty())

        composeRule.setContent { TestTile(viewModel, iconOnly = false) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("largeDualTargetTile").performMouseInput {
            click(button = MouseButton.Secondary)
        }

        assertThat(tile.interactions).containsExactly(InteractableFakeQSTile.Interaction.LONG_CLICK)
    }

    private class InteractableFakeQSTile {
        val interactions = mutableListOf<Interaction>()

        val fakeTile =
            FakeQSTile(
                user = 0,
                available = true,
                onClick = { interactions.add(Interaction.CLICK) },
                onLongClick = { interactions.add(Interaction.LONG_CLICK) },
                onSecondaryClick = { interactions.add(Interaction.SECONDARY_CLICK) },
            )

        enum class Interaction {
            CLICK,
            SECONDARY_CLICK,
            LONG_CLICK,
        }
    }
}
