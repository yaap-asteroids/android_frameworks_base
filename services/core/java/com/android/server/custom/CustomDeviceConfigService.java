/*
 * Copyright (C) 2023 The PixelExperience Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.custom;

import android.content.Context;

import com.android.internal.util.custom.DeviceConfigUtils;
import com.android.server.SystemService;

public class CustomDeviceConfigService extends SystemService {

    public CustomDeviceConfigService(Context context) {
        super(context);
    }

    @Override
    public void onStart() {
    }

    @Override
    public void onBootPhase(int phase) {
        if (phase == PHASE_BOOT_COMPLETED) {
            DeviceConfigUtils.setDefaultProperties(null, null);
        }
    }
}
