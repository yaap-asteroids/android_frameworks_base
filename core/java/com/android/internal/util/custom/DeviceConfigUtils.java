/*
 * Copyright (C) 2023 The Pixel Experience Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.internal.util.custom;

import android.content.res.Resources;
import android.provider.Settings;
import android.util.Log;

import java.util.Arrays;

/** Utilities for applying and protecting overlay-defined DeviceConfig defaults. */
public class DeviceConfigUtils {

    private static final String TAG = DeviceConfigUtils.class.getSimpleName();
    private static final boolean DEBUG = false;

    private static final ThreadLocal<Boolean> sUpdatingDefaults =
            ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static String[] getDeviceConfigsOverride() {
        String[] globalDeviceConfigs = Resources.getSystem().getStringArray(
                com.android.internal.R.array.global_device_configs_override);
        String[] deviceConfigs = Resources.getSystem().getStringArray(
                com.android.internal.R.array.device_configs_override);
        String[] allDeviceConfigs = Arrays.copyOf(
                globalDeviceConfigs, globalDeviceConfigs.length + deviceConfigs.length);
        System.arraycopy(
                deviceConfigs, 0, allDeviceConfigs, globalDeviceConfigs.length, deviceConfigs.length);
        return allDeviceConfigs;
    }

    public static boolean shouldDenyDeviceConfigControl(String namespace, String property) {
        if (Boolean.TRUE.equals(sUpdatingDefaults.get())) {
            return false;
        }
        for (String p : getDeviceConfigsOverride()) {
            String[] kv = p.split("=", 2);
            String[] nsKey = kv[0].split("/", 2);
            if (nsKey.length < 2) continue;
            if (nsKey[0].equals(namespace) && nsKey[1].equals(property)) {
                if (DEBUG) Log.d(TAG, "deny DeviceConfig change: " + namespace + "/" + property);
                return true;
            }
        }
        return false;
    }

    public static void setDefaultProperties(String filterNamespace, String filterProperty) {
        if (DEBUG) Log.d(TAG, "setDefaultProperties");
        sUpdatingDefaults.set(Boolean.TRUE);
        try {
            for (String p : getDeviceConfigsOverride()) {
                String[] kv = p.split("=", 2);
                String[] nsKey = kv[0].split("/", 2);
                if (nsKey.length < 2) continue;

                String namespace = nsKey[0];
                String key = nsKey[1];

                if (filterNamespace != null && filterNamespace.equals(namespace)) {
                    continue;
                }
                if (filterProperty != null && filterProperty.equals(key)) {
                    continue;
                }

                String value = kv.length > 1 ? kv[1] : "";
                Settings.Config.putString(namespace, key, value, false);
            }
        } finally {
            sUpdatingDefaults.set(Boolean.FALSE);
        }
    }
}
