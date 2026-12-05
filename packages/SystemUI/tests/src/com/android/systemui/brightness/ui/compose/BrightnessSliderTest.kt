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

package com.android.systemui.brightness.ui.compose

import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.compose.theme.PlatformTheme
import com.android.systemui.SysuiTestCase
import com.android.systemui.brightness.data.repository.fakeBrightnessPolicyRepository
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.brightness.ui.viewmodel.brightnessSliderViewModelFactory
import com.android.systemui.common.shared.model.asIcon
import com.android.systemui.haptics.slider.sliderHapticsViewModelFactory
import com.android.systemui.kosmos.runTest
import com.android.systemui.kosmos.testScope
import com.android.systemui.kosmos.useUnconfinedTestDispatcher
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.res.R
import com.android.systemui.shared.settings.data.repository.systemSettingsRepository
import com.android.systemui.testKosmos
import com.android.systemui.util.policy.PolicyRestriction
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import kotlinx.coroutines.test.runCurrent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class BrightnessSliderTest : SysuiTestCase() {

    @get:Rule val composeRule = createComposeRule()

    private val kosmos = testKosmos().apply { useUnconfinedTestDispatcher() }

    private val englishLocaleConfiguration =
        Configuration(context.resources.configuration).apply { setLocale(Locale.US) }

    private val franceLocaleConfiguration =
        Configuration(context.resources.configuration).apply { setLocale(Locale.FRANCE) }

    private var localeConfiguration by mutableStateOf(englishLocaleConfiguration)

    @Test
    fun stateDescription_hasPercentage() {
        val value = 25
        val range = 0..200
        composeRule.setContent {
            PlatformTheme {
                CompositionLocalProvider(LocalConfiguration provides localeConfiguration) {
                    BrightnessSlider(
                        gammaValue = value,
                        modifier = Modifier.wrapContentHeight().fillMaxWidth(),
                        valueRange = range,
                        iconResProvider = BrightnessSliderViewModel::getIconForPercentage,
                        imageLoader = { resId, context ->
                            context.getDrawable(resId)!!.asIcon(null)
                        },
                        restriction = PolicyRestriction.NoRestriction,
                        onRestrictedClick = {},
                        onDrag = {},
                        onStop = {},
                        isAdjustmentBlocked = false,
                        hapticsViewModelFactory = kosmos.sliderHapticsViewModelFactory,
                    )
                }
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.accessibility_brightness))
            .assert(hasStateDescription("12%"))
    }

    @Test
    fun stateDescription_updatesWithValue() {
        var value by mutableIntStateOf(25)
        val range = 0..200
        composeRule.setContent {
            PlatformTheme {
                CompositionLocalProvider(LocalConfiguration provides localeConfiguration) {
                    BrightnessSlider(
                        gammaValue = value,
                        modifier = Modifier.wrapContentHeight().fillMaxWidth(),
                        valueRange = range,
                        iconResProvider = BrightnessSliderViewModel::getIconForPercentage,
                        imageLoader = { resId, context ->
                            context.getDrawable(resId)!!.asIcon(null)
                        },
                        restriction = PolicyRestriction.NoRestriction,
                        onRestrictedClick = {},
                        onDrag = {},
                        onStop = {},
                        isAdjustmentBlocked = false,
                        hapticsViewModelFactory = kosmos.sliderHapticsViewModelFactory,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        value = 150
        composeRule
            .onNodeWithText(context.getString(R.string.accessibility_brightness))
            .assert(hasStateDescription("75%"))
    }

    @Test
    fun stateDescription_updatesWithConfiguration() {
        val value = 25
        val range = 0..200
        composeRule.setContent {
            PlatformTheme {
                CompositionLocalProvider(LocalConfiguration provides localeConfiguration) {
                    BrightnessSlider(
                        gammaValue = value,
                        modifier = Modifier.wrapContentHeight().fillMaxWidth(),
                        valueRange = range,
                        iconResProvider = BrightnessSliderViewModel::getIconForPercentage,
                        imageLoader = { resId, context ->
                            context.getDrawable(resId)!!.asIcon(null)
                        },
                        restriction = PolicyRestriction.NoRestriction,
                        onRestrictedClick = {},
                        onDrag = {},
                        onStop = {},
                        isAdjustmentBlocked = false,
                        hapticsViewModelFactory = kosmos.sliderHapticsViewModelFactory,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        localeConfiguration = franceLocaleConfiguration
        composeRule
            .onNodeWithText(context.getString(R.string.accessibility_brightness))
            .assert(hasStateDescription("12 %")) // extra NBSP
    }

    @Test
    fun adaptiveBrightness_checkedStateFollowsSettingAndClick() =
        kosmos.runTest {
            setSliderContainer()
            val button =
                composeRule.onNodeWithContentDescription(
                    context.getString(R.string.accessibility_adaptive_brightness)
                )
            button.assertIsOff().performClick()
            testScope.runCurrent()
            composeRule.waitForIdle()

            assertThat(systemSettingsRepository.getInt(Settings.System.SCREEN_BRIGHTNESS_MODE))
                .isEqualTo(Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            button.assertIsOn()

            systemSettingsRepository.setInt(
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
            composeRule.waitForIdle()
            button.assertIsOff()
        }

    @Test
    fun adaptiveBrightness_unsupportedDeviceHasNoButton() =
        kosmos.runTest {
            setSliderContainer(hasAutoBrightness = false)
            composeRule
                .onNodeWithContentDescription(
                    context.getString(R.string.accessibility_adaptive_brightness)
                )
                .assertDoesNotExist()
        }

    @Test
    fun adaptiveBrightness_dialogOptOutHasNoButton() =
        kosmos.runTest {
            setSliderContainer(showAutoBrightness = false)
            composeRule
                .onNodeWithContentDescription(
                    context.getString(R.string.accessibility_adaptive_brightness)
                )
                .assertDoesNotExist()
        }

    @Test
    fun adaptiveBrightness_restrictedUserCannotToggle() =
        kosmos.runTest {
            fakeBrightnessPolicyRepository.setCurrentUserRestricted()
            setSliderContainer()
            composeRule
                .onNodeWithContentDescription(
                    context.getString(R.string.accessibility_adaptive_brightness)
                )
                .assertIsNotEnabled()
        }

    private fun setSliderContainer(
        hasAutoBrightness: Boolean = true,
        showAutoBrightness: Boolean = true,
    ) {
        testableResources.addOverride(
            com.android.internal.R.bool.config_automatic_brightness_available,
            hasAutoBrightness,
        )
        composeRule.setContent {
            PlatformTheme {
                CompositionLocalProvider(LocalContext provides context) {
                    val viewModel =
                        rememberViewModel("BrightnessSliderTest") {
                            kosmos.brightnessSliderViewModelFactory.create(false)
                        }
                    BrightnessSliderContainer(
                        viewModel = viewModel,
                        containerColors = ContainerColors.singleColor(Color.Transparent),
                        showAutoBrightness = showAutoBrightness,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }
}
