/*
 * Copyright (C) 2020 The Pixel Experience Project
 *               2022 The Evolution X Project
 *               2026 YAAP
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

package com.android.internal.util;

import android.annotation.Nullable;
import android.content.ContentResolver;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;

/**
 * Spoofs Pixel XL (marlin) properties and legacy Nexus/Pixel features for Google Photos
 * when {@link Settings.Secure#GPHOTOS_SPOOF} is enabled.
 */
public final class GooglePhotosSpoof {

    private static final String TAG = "GooglePhotosSpoof";
    private static final String PHOTOS_PACKAGE = "com.google.android.apps.photos";

    private static final Map<String, Object> PIXEL_XL_PROPS = Map.of(
            "BRAND", "google",
            "MANUFACTURER", "Google",
            "DEVICE", "marlin",
            "HARDWARE", "marlin",
            "MODEL", "Pixel XL",
            "PRODUCT", "marlin",
            "ID", "QP1A.191005.007.A3",
            "TYPE", "user",
            "TAGS", "release-keys",
            "FINGERPRINT", "google/marlin/marlin:10/QP1A.191005.007.A3/5972272:user/release-keys"
    );

    private static final Set<String> PIXEL_2016_FEATURES = Set.of(
            "com.google.android.apps.photos.PIXEL_2016_EXPERIENCE",
            "com.google.android.apps.photos.NEXUS_PRELOAD",
            "com.google.android.apps.photos.nexus_preload"
    );

    private static final Set<String> BLOCKED_NEWER_PIXEL_FEATURES = Set.of(
            "com.google.android.apps.photos.PIXEL_2017_PRELOAD",
            "com.google.android.apps.photos.PIXEL_2018_PRELOAD",
            "com.google.android.apps.photos.PIXEL_2019_PRELOAD",
            "com.google.android.apps.photos.PIXEL_2020_PRELOAD",
            "com.google.android.apps.photos.PIXEL_2021_PRELOAD",
            "com.google.android.feature.PIXEL_2017_EXPERIENCE",
            "com.google.android.feature.PIXEL_2018_EXPERIENCE",
            "com.google.android.feature.PIXEL_2019_EXPERIENCE",
            "com.google.android.feature.PIXEL_2019_MIDYEAR_EXPERIENCE",
            "com.google.android.feature.PIXEL_2020_EXPERIENCE",
            "com.google.android.feature.PIXEL_2020_MIDYEAR_EXPERIENCE",
            "com.google.android.feature.PIXEL_2021_EXPERIENCE",
            "com.google.android.feature.PIXEL_2021_MIDYEAR_EXPERIENCE",
            "com.google.android.feature.PIXEL_2022_EXPERIENCE",
            "com.google.android.feature.PIXEL_2022_MIDYEAR_EXPERIENCE",
            "com.google.android.feature.PIXEL_2023_EXPERIENCE",
            "com.google.android.feature.PIXEL_2023_MIDYEAR_EXPERIENCE",
            "com.google.android.feature.PIXEL_2024_EXPERIENCE",
            "com.google.android.feature.PIXEL_2024_MIDYEAR_EXPERIENCE",
            "com.google.android.feature.PIXEL_2025_EXPERIENCE",
            "com.google.android.feature.PIXEL_2025_MIDYEAR_EXPERIENCE"
    );

    private GooglePhotosSpoof() {
    }

    /** Returns whether unlimited Google Photos spoofing is enabled for the user. */
    public static boolean isEnabled(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        try {
            ContentResolver resolver = context.getContentResolver();
            if (resolver == null) {
                return false;
            }
            return Settings.Secure.getInt(resolver, Settings.Secure.GPHOTOS_SPOOF, 1) != 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Applies Pixel XL build properties when initializing Google Photos. */
    public static void setProps(@Nullable Context context) {
        if (context == null || !PHOTOS_PACKAGE.equals(context.getPackageName())) {
            return;
        }
        if (!isEnabled(context)) {
            return;
        }
        for (Map.Entry<String, Object> entry : PIXEL_XL_PROPS.entrySet()) {
            setPropValue(entry.getKey(), entry.getValue());
        }
    }

    /**
     * Overrides Pixel/Nexus system feature checks inside Google Photos so Original Quality
     * spoofing can be cleanly toggled regardless of bundled Pixel sysconfig XMLs.
     */
    @Nullable
    public static Boolean maybeOverrideFeature(
            @Nullable Context context, @Nullable String featureName) {
        if (context == null || featureName == null) {
            return null;
        }
        final boolean isPixel2016 = PIXEL_2016_FEATURES.contains(featureName);
        final boolean isNewerPixel = !isPixel2016 && BLOCKED_NEWER_PIXEL_FEATURES.contains(featureName);
        if (!isPixel2016 && !isNewerPixel) {
            return null;
        }
        if (!PHOTOS_PACKAGE.equals(context.getPackageName())) {
            return null;
        }
        final boolean enabled = isEnabled(context);
        if (isPixel2016) {
            return Boolean.valueOf(enabled);
        }
        return enabled ? Boolean.FALSE : null;
    }

    private static void setPropValue(String key, Object value) {
        try {
            Field field = Build.class.getDeclaredField(key);
            field.setAccessible(true);
            field.set(null, value);
            field.setAccessible(false);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            Log.e(TAG, "Failed to set Build." + key, e);
        }
    }
}
