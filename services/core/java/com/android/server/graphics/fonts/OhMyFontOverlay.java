/*
 * Copyright (C) 2026 CandyOS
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

package com.android.server.graphics.fonts;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.graphics.fonts.FontStyle;
import android.os.LocaleList;
import android.text.FontConfig;
import android.util.AtomicFile;
import android.util.Slog;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Applies Oh My Font (SF Pro, SF Pro Rounded, New York, SF Mono, Courier Prime)
 * dynamically on top of the stock system {@link FontConfig} without modifying any
 * preinstalled system font files or XML definitions.
 *
 * <p>Every axis value is clamped to the verified {@code fvar} bounds of the bundled
 * TTC collections, and the original stock family is always preserved as a fallback
 * behind the OMF family so no glyph or script can ever break.
 */
final class OhMyFontOverlay {
    private static final String TAG = "OhMyFontOverlay";

    static final File REGULAR_TTC = new File("/product/fonts/OMF-Regular.ttc");
    static final File ITALIC_TTC = new File("/product/fonts/OMF-Italic.ttc");
    static final File CONFIG_FILE = new File("/data/fonts/config/omf_config.json");

    // Verified TTC indices in OMF-Regular.ttc
    private static final int IDX_SF_PRO = 0;
    private static final int IDX_NEW_YORK = 2;
    private static final int IDX_SF_MONO = 3;
    private static final int IDX_COURIER_REG = 4;
    private static final int IDX_COURIER_BOLD = 5;

    // Verified TTC indices in OMF-Italic.ttc
    private static final int IDX_SF_PRO_ITALIC = 0;
    private static final int IDX_SF_ROUNDED = 1;
    private static final int IDX_NEW_YORK_ITALIC = 2;
    private static final int IDX_SF_MONO_ITALIC = 3;
    private static final int IDX_COURIER_ITALIC = 4;
    private static final int IDX_COURIER_BOLD_ITALIC = 5;

    private static final int[] STANDARD_WEIGHTS = {100, 200, 300, 400, 500, 600, 700, 800, 900};
    /** Minimum wght gap kept between body (Regular) and heavy (Medium) text. */
    static final int MIN_BODY_HEAVY_GAP = 100;
    /** Minimum wght increase between consecutive weight slots so bolder never renders lighter. */
    private static final int MIN_SLOT_STEP = 20;
    private static final int[] DEFAULT_SF_WEIGHTS = {31, 111, 274, 400, 510, 590, 700, 860, 1000};
    private static final int[] DYNAMIC_OPSZ_DELTAS = {-1, -1, 0, 0, 0, 1, 1, 2, 2};

    private static final int[] SERIF_WEIGHT_SLOTS = {400, 500, 600, 700, 800, 900};
    private static final int[] SERIF_BASE_WEIGHTS = {400, 496, 568, 674, 810, 934};
    private static final int[] SERIF_OPSZ_DELTAS = {0, 0, 8, 16, 24, 32};

    private static final int[] MONO_WEIGHT_SLOTS = {400, 500, 600, 700, 800};
    private static final int[] MONO_BASE_WEIGHTS = {400, 484, 571, 683, 900};
    private static final int[] MONO_YAXS_DELTAS = {0, -3, 1, 12, -29};

    private static final Set<String> ALLOWED_OTL_TAGS = new HashSet<>(Arrays.asList(
            "cv03", "cv05", "cv06", "cv08", "cv12",
            "ss01", "ss02", "ss06", "ss07", "tnum"));

    private OhMyFontOverlay() {}

    static final class Config {
        boolean enabled = false;
        String preset = "default";

        // Global optical size
        int opsz = 20;              // 17..28
        boolean dynamicOpsz = false;

        // Families & Google Sans
        boolean sansEnabled = true;
        boolean rounded = false;
        boolean serifEnabled = true;
        boolean monoEnabled = true;
        boolean serifMonoEnabled = true;
        String googleSansMode = "replace"; // "keep", "mix", "replace"
        boolean overrideRoboto = true;
        boolean overrideRobotoFlex = true;
        boolean overrideSourceSansPro = true;

        // SF Pro Upright
        int bodyWeight = 400;       // 200..700 (default Regular)
        int heavyWeight = 510;      // 400..900 (default Medium)
        int uprightWeightShift = 0; // -200..200
        int uprightWidth = 100;     // 30..150
        int uprightGrade = 400;     // 400..1000
        int roundedSpacing = 20;    // 17..28
        int[] weights = DEFAULT_SF_WEIGHTS.clone();

        // SF Pro Italic
        int italicWeightShift = 0;  // -100..100
        int italicYaxs = 400;       // 400..1000

        // SF Pro Condensed
        int condensedWidth = 80;    // 30..150
        int condensedGrade = 400;   // 400..1000
        int condensedWeightShift = 0; // -150..150

        // New York Serif
        int serifWeightShift = 0;   // -150..150
        int serifOpsz = 20;         // 12..256
        int serifGrade = 0;         // 0..100 -> 0.00..1.00

        // SF Mono
        int monoWeightShift = 0;    // -100..150
        int monoYaxs = 324;         // 295..900

        // OpenType Layout
        String otl = "";

        @NonNull
        JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("enabled", enabled);
                obj.put("preset", preset);
                obj.put("opsz", opsz);
                obj.put("dynamicOpsz", dynamicOpsz);
                obj.put("sansEnabled", sansEnabled);
                obj.put("rounded", rounded);
                obj.put("serifEnabled", serifEnabled);
                obj.put("monoEnabled", monoEnabled);
                obj.put("serifMonoEnabled", serifMonoEnabled);
                obj.put("googleSansMode", googleSansMode);
                obj.put("overrideRoboto", overrideRoboto);
                obj.put("overrideRobotoFlex", overrideRobotoFlex);
                obj.put("overrideSourceSansPro", overrideSourceSansPro);
                obj.put("bodyWeight", bodyWeight);
                obj.put("heavyWeight", heavyWeight);
                obj.put("uprightWeightShift", uprightWeightShift);
                obj.put("uprightWidth", uprightWidth);
                obj.put("uprightGrade", uprightGrade);
                obj.put("roundedSpacing", roundedSpacing);
                for (int i = 0; i < STANDARD_WEIGHTS.length; i++) {
                    obj.put("w" + STANDARD_WEIGHTS[i], weights[i]);
                }
                obj.put("italicWeightShift", italicWeightShift);
                obj.put("italicYaxs", italicYaxs);
                obj.put("condensedWidth", condensedWidth);
                obj.put("condensedGrade", condensedGrade);
                obj.put("condensedWeightShift", condensedWeightShift);
                obj.put("serifWeightShift", serifWeightShift);
                obj.put("serifOpsz", serifOpsz);
                obj.put("serifGrade", serifGrade);
                obj.put("monoWeightShift", monoWeightShift);
                obj.put("monoYaxs", monoYaxs);
                obj.put("otl", otl);
            } catch (JSONException e) {
                Slog.w(TAG, "Failed to serialize OMF config", e);
            }
            return obj;
        }

        @NonNull
        static Config fromJson(@Nullable String jsonStr) {
            Config c = new Config();
            if (jsonStr == null || jsonStr.trim().isEmpty()) {
                return c;
            }
            try {
                JSONObject obj = new JSONObject(jsonStr);
                c.enabled = obj.optBoolean("enabled", false);
                c.preset = obj.optString("preset", "default");
                c.opsz = clamp(obj.optInt("opsz", 20), 17, 28);
                c.dynamicOpsz = obj.optBoolean("dynamicOpsz", false);
                c.sansEnabled = obj.optBoolean("sansEnabled", true);
                c.rounded = obj.optBoolean("rounded", false);
                c.serifEnabled = obj.optBoolean("serifEnabled", true);
                c.monoEnabled = obj.optBoolean("monoEnabled", true);
                c.serifMonoEnabled = obj.optBoolean("serifMonoEnabled", true);

                String gs = obj.optString("googleSansMode", "replace");
                if ("keep".equals(gs) || "mix".equals(gs) || "replace".equals(gs)) {
                    c.googleSansMode = gs;
                } else {
                    c.googleSansMode = "replace";
                }
                c.overrideRoboto = obj.optBoolean("overrideRoboto", true);
                c.overrideRobotoFlex = obj.optBoolean("overrideRobotoFlex", true);
                c.overrideSourceSansPro = obj.optBoolean("overrideSourceSansPro", true);

                c.bodyWeight = clamp(obj.optInt("bodyWeight", 400), 200, 700);
                c.heavyWeight = clamp(obj.optInt("heavyWeight", 510), 400, 900);
                c.uprightWeightShift = clamp(obj.optInt("uprightWeightShift", 0), -200, 200);
                c.uprightWidth = clamp(obj.optInt("uprightWidth", 100), 30, 150);
                c.uprightGrade = clamp(obj.optInt("uprightGrade", 400), 400, 1000);
                // Keep headlines/emphasis visibly heavier than body text.
                if (c.heavyWeight < c.bodyWeight + MIN_BODY_HEAVY_GAP) {
                    c.heavyWeight = clamp(c.bodyWeight + MIN_BODY_HEAVY_GAP, 400, 900);
                    c.bodyWeight = Math.min(c.bodyWeight, c.heavyWeight - MIN_BODY_HEAVY_GAP);
                }
                c.roundedSpacing = clamp(obj.optInt("roundedSpacing", 20), 17, 28);
                for (int i = 0; i < STANDARD_WEIGHTS.length; i++) {
                    c.weights[i] = clamp(
                            obj.optInt("w" + STANDARD_WEIGHTS[i], DEFAULT_SF_WEIGHTS[i]),
                            1, 1000);
                }

                c.italicWeightShift = clamp(obj.optInt("italicWeightShift", 0), -100, 100);
                c.italicYaxs = clamp(obj.optInt("italicYaxs", 400), 400, 1000);

                c.condensedWidth = clamp(obj.optInt("condensedWidth", 80), 30, 150);
                c.condensedGrade = clamp(obj.optInt("condensedGrade", 400), 400, 1000);
                c.condensedWeightShift = clamp(obj.optInt("condensedWeightShift", 0), -150, 150);

                c.serifWeightShift = clamp(obj.optInt("serifWeightShift", 0), -150, 150);
                c.serifOpsz = clamp(obj.optInt("serifOpsz", 20), 12, 256);
                c.serifGrade = clamp(obj.optInt("serifGrade", 0), 0, 100);

                c.monoWeightShift = clamp(obj.optInt("monoWeightShift", 0), -100, 150);
                c.monoYaxs = clamp(obj.optInt("monoYaxs", 324), 295, 900);

                c.otl = sanitizeOtl(obj.optString("otl", ""));
            } catch (Exception e) {
                Slog.w(TAG, "Invalid OMF JSON config, using defaults", e);
                return new Config();
            }
            return c;
        }
    }

    static boolean areFontFilesAvailable() {
        return REGULAR_TTC.isFile() && REGULAR_TTC.canRead()
                && ITALIC_TTC.isFile() && ITALIC_TTC.canRead();
    }

    @NonNull
    static Config loadConfig() {
        if (!CONFIG_FILE.isFile()) {
            return new Config();
        }
        try {
            AtomicFile af = new AtomicFile(CONFIG_FILE);
            byte[] bytes = af.readFully();
            return Config.fromJson(new String(bytes, StandardCharsets.UTF_8));
        } catch (Exception e) {
            Slog.w(TAG, "Failed to read OMF config, falling back to disabled", e);
            return new Config();
        }
    }

    @Nullable
    static Config saveConfig(@Nullable String rawJson) {
        Config config = Config.fromJson(rawJson);
        String canonical = config.toJson().toString();
        File parent = CONFIG_FILE.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            Slog.e(TAG, "Failed to create OMF config directory: " + parent);
            return null;
        }
        AtomicFile af = new AtomicFile(CONFIG_FILE);
        FileOutputStream fos = null;
        try {
            fos = af.startWrite();
            fos.write(canonical.getBytes(StandardCharsets.UTF_8));
            af.finishWrite(fos);
            return config;
        } catch (IOException e) {
            Slog.e(TAG, "Failed to persist OMF config", e);
            if (fos != null) {
                af.failWrite(fos);
            }
            return null;
        }
    }

    static void clearConfig() {
        try {
            if (CONFIG_FILE.exists()) {
                //noinspection ResultOfMethodCallIgnored
                CONFIG_FILE.delete();
            }
        } catch (Exception e) {
            Slog.w(TAG, "Failed to delete OMF config", e);
        }
    }

    @NonNull
    static String getActiveOtl(@Nullable Config config) {
        if (config == null || !config.enabled || !config.sansEnabled) {
            return "";
        }
        return config.otl != null ? config.otl : "";
    }

    @NonNull
    static FontConfig apply(@NonNull FontConfig baseConfig, @Nullable Config config) {
        if (config == null || !config.enabled) {
            return baseConfig;
        }
        if (!areFontFilesAvailable()) {
            Slog.w(TAG, "OMF font files missing in /product/fonts/, keeping stock fonts");
            return baseConfig;
        }

        try {
            final FontConfig.FontFamily sfProFamily =
                    config.sansEnabled ? buildSfProFamily(config, false, 0, config.rounded) : null;
            final FontConfig.FontFamily sfProFallback =
                    (config.sansEnabled && config.rounded)
                            ? buildSfProFamily(config, false, 0, false) : null;
            final FontConfig.FontFamily sfHeavyFamily =
                    config.sansEnabled
                            ? buildSfProFamily(config, false, config.heavyWeight, config.rounded)
                            : null;
            final FontConfig.FontFamily sfBodyFamily =
                    config.sansEnabled
                            ? buildSfProFamily(config, false, config.bodyWeight, config.rounded)
                            : null;
            final FontConfig.FontFamily sfCondensedFamily =
                    config.sansEnabled ? buildSfProFamily(config, true, 0, false) : null;
            final FontConfig.FontFamily newYorkFamily =
                    config.serifEnabled ? buildNewYorkFamily(config) : null;
            final FontConfig.FontFamily sfMonoFamily =
                    config.monoEnabled ? buildSfMonoFamily(config) : null;
            final FontConfig.FontFamily courierFamily =
                    config.serifMonoEnabled ? buildCourierPrimeFamily() : null;

            final List<FontConfig.NamedFamilyList> origNamed = baseConfig.getNamedFamilyLists();
            final List<FontConfig.NamedFamilyList> newNamed = new ArrayList<>(origNamed.size());

            for (int i = 0; i < origNamed.size(); i++) {
                FontConfig.NamedFamilyList entry = origNamed.get(i);
                String name = entry.getName();
                FontConfig.FontFamily replacement = selectReplacement(
                        name, config, sfProFamily, sfBodyFamily, sfHeavyFamily,
                        sfCondensedFamily, newYorkFamily, sfMonoFamily, courierFamily);

                if (replacement == null) {
                    newNamed.add(entry);
                } else {
                    // Place OMF family first, followed by SF Pro standard (when Rounded is active)
                    // and then original stock families as fallback so missing glyphs always fall
                    // back to the closest matching typeface.
                    List<FontConfig.FontFamily> combined =
                            new ArrayList<>(entry.getFamilies().size() + 2);
                    combined.add(replacement);
                    if (sfProFallback != null
                            && (replacement == sfProFamily
                            || replacement == sfBodyFamily
                            || replacement == sfHeavyFamily)) {
                        combined.add(sfProFallback);
                    }
                    combined.addAll(entry.getFamilies());
                    newNamed.add(new FontConfig.NamedFamilyList(
                            combined, name, entry.getFallback()));
                }
            }

            return new FontConfig(
                    baseConfig.getFontFamilies(),
                    baseConfig.getAliases(),
                    newNamed,
                    baseConfig.getLocaleFallbackCustomizations(),
                    baseConfig.getLastModifiedTimeMillis(),
                    baseConfig.getConfigVersion());
        } catch (Throwable t) {
            Slog.e(TAG, "Failed to apply OMF overlay; falling back to stock FontConfig", t);
            return baseConfig;
        }
    }

    @Nullable
    private static FontConfig.FontFamily selectReplacement(
            @NonNull String name,
            @NonNull Config config,
            @Nullable FontConfig.FontFamily sfPro,
            @Nullable FontConfig.FontFamily sfBody,
            @Nullable FontConfig.FontFamily sfHeavy,
            @Nullable FontConfig.FontFamily sfCondensed,
            @Nullable FontConfig.FontFamily newYork,
            @Nullable FontConfig.FontFamily sfMono,
            @Nullable FontConfig.FontFamily courier) {
        switch (name) {
            case "sans-serif":
                return sfPro;
            case "sans-serif-condensed":
                return sfCondensed;
            case "roboto":
                return config.overrideRoboto ? sfPro : null;
            case "roboto-flex":
                return config.overrideRobotoFlex ? sfPro : null;
            case "source-sans-pro":
                return config.overrideSourceSansPro ? sfPro : null;
            case "serif":
                return newYork;
            case "monospace":
                return sfMono;
            case "serif-monospace":
                return courier;
            default:
                break;
        }

        if (sfPro != null && !"keep".equals(config.googleSansMode)) {
            if (name.startsWith("variable-body-")) {
                return name.endsWith("-emphasized") ? sfHeavy : sfBody;
            }
            if ("google-sans".equals(name) || "google-sans-text".equals(name)) {
                return sfPro;
            }
            if ("replace".equals(config.googleSansMode)) {
                if (name.startsWith("variable-")) {
                    return sfHeavy;
                }
                if ("google-sans-flex".equals(name) || name.startsWith("google-sans-")) {
                    return sfPro;
                }
            }
        }
        return null;
    }

    private static FontConfig.FontFamily buildSfProFamily(
            Config config, boolean condensed, int fixedRegularWeight, boolean useRounded) {
        List<FontConfig.Font> fonts = new ArrayList<>(STANDARD_WEIGHTS.length * 2);
        int prevWght = 0;
        final int wdth = condensed ? config.condensedWidth : config.uprightWidth;
        final int grad = condensed ? config.condensedGrade : config.uprightGrade;
        final int weightShift = condensed ? config.condensedWeightShift : config.uprightWeightShift;

        for (int i = 0; i < STANDARD_WEIGHTS.length; i++) {
            int slotWeight = STANDARD_WEIGHTS[i];
            int baseWeight = config.weights[i];
            if (fixedRegularWeight > 0 && slotWeight == 400) {
                baseWeight = fixedRegularWeight;
            } else if (fixedRegularWeight == 0 && !condensed) {
                if (slotWeight == 400 && config.bodyWeight != 400) {
                    baseWeight = config.bodyWeight;
                } else if (slotWeight == 500 && config.heavyWeight != 510) {
                    baseWeight = config.heavyWeight;
                }
            }
            int wght = clamp(baseWeight + weightShift, 1, 1000);
            // Weight slots must stay ordered: a custom body/heavy weight may not make a bolder
            // slot (e.g. 500 or 600) render lighter than the one below it.
            if (prevWght > 0) {
                wght = Math.min(Math.max(wght, prevWght + MIN_SLOT_STEP), 1000);
            }
            prevWght = wght;
            int opsz = clamp(
                    config.opsz + (config.dynamicOpsz ? DYNAMIC_OPSZ_DELTAS[i] : 0),
                    17, 28);

            // Upright font entry
            if (useRounded) {
                String axes = String.format(Locale.US,
                        "'wght' %d, 'GRAD' %d, 'SPAC' %d",
                        wght, grad, config.roundedSpacing);
                fonts.add(new FontConfig.Font(
                        ITALIC_TTC, null, "SFUIRounded-Regular",
                        new FontStyle(slotWeight, FontStyle.FONT_SLANT_UPRIGHT),
                        IDX_SF_ROUNDED, axes, null,
                        FontConfig.Font.VAR_TYPE_AXES_NONE));
            } else {
                String axes = String.format(Locale.US,
                        "'wght' %d, 'wdth' %d, 'opsz' %d, 'GRAD' %d",
                        wght, wdth, opsz, grad);
                fonts.add(new FontConfig.Font(
                        REGULAR_TTC, null, ".SFUI-Regular",
                        new FontStyle(slotWeight, FontStyle.FONT_SLANT_UPRIGHT),
                        IDX_SF_PRO, axes, null,
                        FontConfig.Font.VAR_TYPE_AXES_NONE));
            }

            // Italic font entry (SF Pro Italic is used for non-condensed; condensed has no italics)
            if (!condensed) {
                int itWght = clamp(config.weights[i] + config.uprightWeightShift
                        + config.italicWeightShift, 1, 1000);
                int itOpsz = clamp(opsz + 1, 17, 28);
                String itAxes = String.format(Locale.US,
                        "'wght' %d, 'opsz' %d, 'YAXS' %d",
                        itWght, itOpsz, config.italicYaxs);
                fonts.add(new FontConfig.Font(
                        ITALIC_TTC, null, ".SFUI-RegularItalic",
                        new FontStyle(slotWeight, FontStyle.FONT_SLANT_ITALIC),
                        IDX_SF_PRO_ITALIC, itAxes, null,
                        FontConfig.Font.VAR_TYPE_AXES_NONE));
            }
        }
        return new FontConfig.FontFamily(
                fonts, LocaleList.getEmptyLocaleList(), FontConfig.FontFamily.VARIANT_DEFAULT);
    }

    private static FontConfig.FontFamily buildNewYorkFamily(Config config) {
        List<FontConfig.Font> fonts = new ArrayList<>(SERIF_WEIGHT_SLOTS.length * 2);
        float grad = clamp(config.serifGrade, 0, 100) / 100.0f;

        for (int i = 0; i < SERIF_WEIGHT_SLOTS.length; i++) {
            int slotWeight = SERIF_WEIGHT_SLOTS[i];
            int wght = clamp(SERIF_BASE_WEIGHTS[i] + config.serifWeightShift, 400, 1000);
            int opsz = clamp(config.serifOpsz + SERIF_OPSZ_DELTAS[i], 12, 256);
            String axes = String.format(Locale.US,
                    "'wght' %d, 'opsz' %d, 'GRAD' %.2f", wght, opsz, grad);

            fonts.add(new FontConfig.Font(
                    REGULAR_TTC, null, ".NewYork-Regular",
                    new FontStyle(slotWeight, FontStyle.FONT_SLANT_UPRIGHT),
                    IDX_NEW_YORK, axes, null,
                    FontConfig.Font.VAR_TYPE_AXES_NONE));
            fonts.add(new FontConfig.Font(
                    ITALIC_TTC, null, ".NewYork-RegularItalic",
                    new FontStyle(slotWeight, FontStyle.FONT_SLANT_ITALIC),
                    IDX_NEW_YORK_ITALIC, axes, null,
                    FontConfig.Font.VAR_TYPE_AXES_NONE));
        }
        return new FontConfig.FontFamily(
                fonts, LocaleList.getEmptyLocaleList(), FontConfig.FontFamily.VARIANT_DEFAULT);
    }

    private static FontConfig.FontFamily buildSfMonoFamily(Config config) {
        List<FontConfig.Font> fonts = new ArrayList<>(MONO_WEIGHT_SLOTS.length * 2);

        for (int i = 0; i < MONO_WEIGHT_SLOTS.length; i++) {
            int slotWeight = MONO_WEIGHT_SLOTS[i];
            int wght = clamp(MONO_BASE_WEIGHTS[i] + config.monoWeightShift, 295, 900);
            int yaxs = clamp(config.monoYaxs + MONO_YAXS_DELTAS[i], 295, 900);
            String axes = String.format(Locale.US,
                    "'wght' %d, 'YAXS' %d", wght, yaxs);

            fonts.add(new FontConfig.Font(
                    REGULAR_TTC, null, ".SFUIMono-Light",
                    new FontStyle(slotWeight, FontStyle.FONT_SLANT_UPRIGHT),
                    IDX_SF_MONO, axes, null,
                    FontConfig.Font.VAR_TYPE_AXES_NONE));
            fonts.add(new FontConfig.Font(
                    ITALIC_TTC, null, ".SFUIMono-LightItalic",
                    new FontStyle(slotWeight, FontStyle.FONT_SLANT_ITALIC),
                    IDX_SF_MONO_ITALIC, axes, null,
                    FontConfig.Font.VAR_TYPE_AXES_NONE));
        }
        return new FontConfig.FontFamily(
                fonts, LocaleList.getEmptyLocaleList(), FontConfig.FontFamily.VARIANT_DEFAULT);
    }

    private static FontConfig.FontFamily buildCourierPrimeFamily() {
        List<FontConfig.Font> fonts = new ArrayList<>(4);
        fonts.add(new FontConfig.Font(
                REGULAR_TTC, null, "CourierPrime-Regular",
                new FontStyle(400, FontStyle.FONT_SLANT_UPRIGHT),
                IDX_COURIER_REG, "", null, FontConfig.Font.VAR_TYPE_AXES_NONE));
        fonts.add(new FontConfig.Font(
                ITALIC_TTC, null, "CourierPrime-Italic",
                new FontStyle(400, FontStyle.FONT_SLANT_ITALIC),
                IDX_COURIER_ITALIC, "", null, FontConfig.Font.VAR_TYPE_AXES_NONE));
        fonts.add(new FontConfig.Font(
                REGULAR_TTC, null, "CourierPrime-Bold",
                new FontStyle(700, FontStyle.FONT_SLANT_UPRIGHT),
                IDX_COURIER_BOLD, "", null, FontConfig.Font.VAR_TYPE_AXES_NONE));
        fonts.add(new FontConfig.Font(
                ITALIC_TTC, null, "CourierPrime-BoldItalic",
                new FontStyle(700, FontStyle.FONT_SLANT_ITALIC),
                IDX_COURIER_BOLD_ITALIC, "", null, FontConfig.Font.VAR_TYPE_AXES_NONE));
        return new FontConfig.FontFamily(
                fonts, LocaleList.getEmptyLocaleList(), FontConfig.FontFamily.VARIANT_DEFAULT);
    }

    @NonNull
    static String sanitizeOtl(@Nullable String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "";
        }
        String[] parts = raw.split(",");
        StringBuilder sb = new StringBuilder();
        Set<String> seen = new HashSet<>();
        for (String p : parts) {
            String tag = p.trim();
            if (ALLOWED_OTL_TAGS.contains(tag) && seen.add(tag)) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(tag);
            }
        }
        return sb.toString();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
