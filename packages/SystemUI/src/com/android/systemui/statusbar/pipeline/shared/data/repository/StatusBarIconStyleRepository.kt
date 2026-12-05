/*
 * Copyright (C) 2026 The CandyOS Project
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

package com.android.systemui.statusbar.pipeline.shared.data.repository

import android.provider.Settings
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.shared.settings.data.repository.SystemSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * Tracks [Settings.System.STATUS_BAR_LEGACY_ICONS] for the current user. When true, status bar
 * system icons render with their Android 14 style resources even though the build-time
 * `new_status_bar_icons` flag is enabled.
 */
@SysUISingleton
class StatusBarIconStyleRepository
@Inject
constructor(
    @Background scope: CoroutineScope,
    @Background bgDispatcher: CoroutineDispatcher,
    settingsRepository: SystemSettingsRepository,
) {
    val useLegacyIcons: StateFlow<Boolean> =
        settingsRepository
            .boolSetting(name = Settings.System.STATUS_BAR_LEGACY_ICONS, defaultValue = false)
            .flowOn(bgDispatcher)
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, false)
}
