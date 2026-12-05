/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.systemui.statusbar.pipeline.battery.ui.composable

import android.content.Context
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastFirst
import androidx.compose.ui.util.fastFirstOrNull
import com.android.systemui.common.ui.compose.load
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.statusbar.phone.domain.interactor.IsAreaDark
import com.android.systemui.statusbar.pipeline.battery.shared.BATTERY_FULL
import com.android.systemui.statusbar.pipeline.battery.shared.ui.BatteryColors
import com.android.systemui.statusbar.pipeline.battery.shared.ui.BatteryFrame
import com.android.systemui.statusbar.pipeline.battery.shared.ui.BatteryGlyph
import com.android.systemui.statusbar.pipeline.battery.shared.ui.PathSpec
import com.android.systemui.statusbar.pipeline.battery.ui.viewmodel.BatteryViewModel
import kotlin.math.ceil
import kotlin.math.roundToInt

// Experimentally-determined value
private const val INTER_GLYPH_PADDING_PX = 0.8f

/** Calculate the right-edge of the clip for the fill-rect, based on a level of [0-BATTERY_FULL] */
private fun Int.scaledLevel(): Float {
    val endSide = BatteryFrame.innerWidth
    return ceil((toFloat() / BATTERY_FULL) * endSide)
}

/**
 * A battery icon that will optionally display the percentage inside. Battery state attributions are
 * layered on top with a cutout path around them for visibility.
 *
 * This icon is designed to be parameterized on the height. The only valid way to use it is by
 * explicitly setting `Modifier.height()`, and using `Modifier.wrapContentWidth()` together.
 *
 * @param showProtection If true, the frame of the battery will draw a protection path using the
 *   attribution color. The protection path is [BatteryFrame.protectionPathWidth] wide.
 */
@Composable
fun UnifiedBattery(
    viewModel: BatteryViewModel,
    isDarkProvider: () -> IsAreaDark,
    modifier: Modifier = Modifier,
    showProtection: Boolean = false,
) {
    var bounds by remember { mutableStateOf(Rect()) }

    val colorProvider = {
        if (isDarkProvider().isDarkTheme(bounds)) {
            viewModel.colorProfile.dark
        } else {
            viewModel.colorProfile.light
        }
    }

    val containerModifier =
        modifier.sysuiResTag(BatteryViewModel.TEST_TAG).onLayoutRectChanged { relativeLayoutBounds ->
            bounds = with(relativeLayoutBounds.boundsInScreen) { Rect(left, top, right, bottom) }
        }
    val description = viewModel.contentDescription.load() ?: ""
    val outsidePercentText = viewModel.outsidePercentText

    if (outsidePercentText != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.5.dp),
            modifier = containerModifier,
        ) {
            BatteryIcon(
                batteryStyle = viewModel.batteryStyle,
                attribution = viewModel.attribution,
                levelProvider = { viewModel.level },
                isFullProvider = { viewModel.isFull },
                glyphsProvider = { viewModel.glyphList },
                colorsProvider = colorProvider,
                modifier = Modifier.fillMaxHeight(),
                contentDescription = description,
                showProtection = showProtection,
            )
            Text(
                text = outsidePercentText,
                color = colorProvider().attribution,
                style =
                    BatteryViewModel.getStatusBarBatteryTextStyle()
                        .copy(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle =
                                LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.Both,
                                ),
                        ),
                maxLines = 1,
                modifier =
                    Modifier.wrapContentHeight(
                            align = Alignment.CenterVertically,
                            unbounded = true,
                        )
                        .semantics { hideFromAccessibility() },
            )
        }
    } else {
        BatteryIcon(
            batteryStyle = viewModel.batteryStyle,
            attribution = viewModel.attribution,
            levelProvider = { viewModel.level },
            isFullProvider = { viewModel.isFull },
            glyphsProvider = { viewModel.glyphList },
            colorsProvider = colorProvider,
            modifier = containerModifier,
            contentDescription = description,
            showProtection = showProtection,
        )
    }
}

@Composable
private fun BatteryIcon(
    batteryStyle: Int,
    attribution: BatteryGlyph?,
    levelProvider: () -> Int?,
    isFullProvider: () -> Boolean,
    glyphsProvider: () -> List<BatteryGlyph>,
    colorsProvider: () -> BatteryColors,
    modifier: Modifier = Modifier,
    contentDescription: String = "",
    showProtection: Boolean = false,
) {
    when (batteryStyle) {
        BatteryViewModel.STYLE_LEGACY ->
            LegacyBattery(
                attribution = attribution,
                levelProvider = levelProvider,
                colorsProvider = colorsProvider,
                modifier = modifier,
                contentDescription = contentDescription,
            )
        BatteryViewModel.STYLE_CIRCLE ->
            ThickCircleBattery(
                attribution = attribution,
                levelProvider = levelProvider,
                isFullProvider = isFullProvider,
                colorsProvider = colorsProvider,
                modifier = modifier,
                contentDescription = contentDescription,
            )
        else ->
            BatteryLayout(
                attribution = attribution,
                levelProvider = levelProvider,
                isFullProvider = isFullProvider,
                glyphsProvider = glyphsProvider,
                colorsProvider = colorsProvider,
                modifier = modifier,
                contentDescription = contentDescription,
                showProtection = showProtection,
            )
    }
}

/** Framework battery meter paths, defined on a [LEGACY_BATTERY_WIDTH]x[LEGACY_BATTERY_HEIGHT] grid. */
private class LegacyBatteryPaths(context: Context) {
    private fun parse(context: Context, res: Int): Path =
        PathParser().parsePathString(context.getString(res).trim()).toPath()

    val perimeter = parse(context, com.android.internal.R.string.config_batterymeterPerimeterPath)
    val fillMask = parse(context, com.android.internal.R.string.config_batterymeterFillMask)
    val bolt = parse(context, com.android.internal.R.string.config_batterymeterBoltPath)
    val plus = parse(context, com.android.internal.R.string.config_batterymeterPowersavePath)
}

private const val LEGACY_BATTERY_WIDTH = 12f
private const val LEGACY_BATTERY_HEIGHT = 20f
/** Fraction of the slot height used by the battery body, matching the A14 13dp-in-16sp sizing. */
private const val LEGACY_BATTERY_SCALE = 0.82f
/** Level at and above which the fill reaches the top of the fill mask. */
private const val LEGACY_BATTERY_FULL_LEVEL = 95
/** Level at and above which attribution glyphs are cut out of the fill instead of drawn. */
private const val LEGACY_BATTERY_INVERT_LEVEL = 67

private fun BatteryColors.isError() =
    this is BatteryColors.DarkTheme.Error || this is BatteryColors.LightTheme.Error

/**
 * Android 14 style portrait battery, ported from SettingsLib's ThemedBatteryDrawable (single-tone
 * mode): a solid perimeter with the charge level filling the hollow body from the bottom. Charging
 * and power save glyphs are drawn solid while the level is low and cut out of the fill once it
 * covers them. The percentage is always drawn next to the icon by [UnifiedBattery].
 */
@Composable
fun LegacyBattery(
    attribution: BatteryGlyph?,
    levelProvider: () -> Int?,
    colorsProvider: () -> BatteryColors,
    modifier: Modifier = Modifier,
    contentDescription: String = "",
) {
    val context = LocalContext.current
    val paths = remember(context) { LegacyBatteryPaths(context) }

    Canvas(
        modifier = modifier.aspectRatio(LEGACY_BATTERY_WIDTH / LEGACY_BATTERY_HEIGHT),
        contentDescription = contentDescription,
    ) {
        val colors = colorsProvider()
        val level = (levelProvider() ?: 0).coerceIn(0, BATTERY_FULL)
        val fillMask = paths.fillMask.getBounds()
        val fillTop =
            if (level >= LEGACY_BATTERY_FULL_LEVEL) {
                fillMask.top
            } else {
                fillMask.top + fillMask.height * (1f - level / BATTERY_FULL.toFloat())
            }
        val levelPath =
            Path().apply {
                addRect(ComposeRect(fillMask.left, fillTop, fillMask.right, fillMask.bottom))
            }
        var unified = Path.combine(PathOperation.Union, paths.perimeter, levelPath)

        val glyph =
            when (attribution) {
                BatteryGlyph.Bolt -> paths.bolt
                BatteryGlyph.Plus -> paths.plus
                else -> null
            }
        val invertGlyph = level >= LEGACY_BATTERY_INVERT_LEVEL
        if (glyph != null) {
            unified = Path.combine(PathOperation.Difference, unified, glyph)
        }

        val frameColor = colors.attribution
        val levelColor = if (colors.isError()) colors.fill else frameColor

        val drawHeight = size.height * LEGACY_BATTERY_SCALE
        val unit = drawHeight / LEGACY_BATTERY_HEIGHT
        val drawWidth = LEGACY_BATTERY_WIDTH * unit
        translate(left = (size.width - drawWidth) / 2f, top = (size.height - drawHeight) / 2f) {
            scale(scale = unit, pivot = Offset.Zero) {
                drawPath(unified, color = frameColor)
                if (levelColor != frameColor) {
                    clipRect(
                        left = fillMask.left,
                        top = fillTop,
                        right = fillMask.right,
                        bottom = fillMask.bottom,
                    ) {
                        drawPath(unified, color = levelColor)
                    }
                }
                if (glyph != null && !invertGlyph) {
                    drawPath(glyph, color = frameColor)
                }
            }
        }
    }
}

@Composable
fun ThickCircleBattery(
    attribution: BatteryGlyph?,
    levelProvider: () -> Int?,
    isFullProvider: () -> Boolean,
    colorsProvider: () -> BatteryColors,
    modifier: Modifier = Modifier,
    contentDescription: String = "",
) {
    Canvas(modifier = modifier.aspectRatio(1f), contentDescription = contentDescription) {
        // Match the optical cap-height of adjacent status bar glyphs (13/15 of slot height).
        val diameter = size.minDimension * 0.88f
        val strokeWidth = diameter * 0.22f
        val arcSize = diameter - strokeWidth
        if (arcSize <= 0f) return@Canvas

        val topLeft = Offset((size.width - arcSize) / 2f, (size.height - arcSize) / 2f)
        val level = (levelProvider() ?: 0).coerceIn(0, BATTERY_FULL)
        val isFull = isFullProvider()
        val colors = colorsProvider()

        if (isFull) {
            drawArc(
                color = colors.fill,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(arcSize, arcSize),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        } else {
            drawArc(
                color = colors.backgroundOnly,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(arcSize, arcSize),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            if (level > 0) {
                drawArc(
                    color = colors.fill,
                    startAngle = -90f,
                    sweepAngle = (level / BATTERY_FULL.toFloat()) * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(arcSize, arcSize),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }

        attribution?.let { attr ->
            val innerBox = (diameter - strokeWidth * 2f) * 0.72f
            if (innerBox > 0f) {
                val glyphScale = attr.scaleTo(innerBox, innerBox)
                val glyphWidth = attr.width * glyphScale
                val glyphHeight = attr.height * glyphScale
                translate(left = (size.width - glyphWidth) / 2f, top = (size.height - glyphHeight) / 2f) {
                    scale(scale = glyphScale, pivot = Offset.Zero) {
                        drawPath(attr.path, color = colors.attribution)
                    }
                }
            }
        }
    }
}

@Composable
fun BatteryLayout(
    attribution: BatteryGlyph?,
    levelProvider: () -> Int?,
    isFullProvider: () -> Boolean,
    glyphsProvider: () -> List<BatteryGlyph>,
    colorsProvider: () -> BatteryColors,
    modifier: Modifier = Modifier,
    contentDescription: String = "",
    showProtection: Boolean = false,
) {
    Layout(
        content = {
            BatteryBody(
                pathSpec = BatteryFrame.bodyPathSpec,
                levelProvider = levelProvider,
                glyphsProvider = glyphsProvider,
                isFullProvider = isFullProvider,
                colorsProvider = colorsProvider,
                modifier = Modifier.layoutId(BatteryMeasurePolicy.LayoutId.Frame),
                contentDescription = contentDescription,
                showProtection = showProtection,
            )
            if (attribution != null) {
                BatteryAttribution(
                    attr = attribution,
                    colorsProvider = colorsProvider,
                    modifier =
                        Modifier.layoutId(
                            BatteryMeasurePolicy.LayoutId.Attribution(wrapped = attribution)
                        ),
                )
            } else {
                BatteryCap(
                    colorsProvider = colorsProvider,
                    isFullProvider = isFullProvider,
                    glyphsProvider = glyphsProvider,
                    modifier = Modifier.layoutId(BatteryMeasurePolicy.LayoutId.Cap),
                )
            }
        },
        measurePolicy = BatteryMeasurePolicy(),
        // [Offscreen] Enables the BlendMode.Clear usage for the battery attribution
        modifier = modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    )
}

class BatteryMeasurePolicy : MeasurePolicy {
    sealed class LayoutId {
        data object Frame : LayoutId()

        data object Cap : LayoutId()

        // We don't have to depend on the whole [BatteryGlyph] here, we just need to know the
        // size so we can scale and measure appropriately
        data class Attribution(val wrapped: BatteryGlyph) : LayoutId()
    }

    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val batteryFrame = measurables.fastFirst { it.layoutId == LayoutId.Frame }

        // We will scale the entire battery icon based on the given height
        val scale =
            constraints.maxHeight /
                (BatteryFrame.innerHeight + (2 * BatteryFrame.protectionPathWidth))
        val protectionPathScaled = (scale * BatteryFrame.protectionPathWidth).roundToInt()

        val batterySize = BatteryFrame.bodyPathSpec.scaledSize(scale)
        val batteryFramePlaceable =
            batteryFrame.measure(
                constraints =
                    constraints.copy(
                        minWidth = batterySize.width.roundToInt(),
                        maxWidth = batterySize.width.roundToInt(),
                        minHeight = batterySize.height.roundToInt(),
                        maxHeight = batterySize.height.roundToInt(),
                    )
            )

        val cap = measurables.fastFirstOrNull { it.layoutId == LayoutId.Cap }
        val capPlaceable = run {
            cap?.let {
                val size = BatteryFrame.capPathSpec.scaledSize(scale)
                val w = size.width.roundToInt()
                val h = size.height.roundToInt()
                it.measure(
                    constraints =
                        constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h)
                )
            }
        }

        val attr = measurables.fastFirstOrNull { it.layoutId is LayoutId.Attribution }
        val attrPlaceable = run {
            attr?.let {
                val ps = (it.layoutId as LayoutId.Attribution).wrapped
                val size = ps.scaledSize(scale)
                val w = size.width.roundToInt()
                val h = size.height.roundToInt()
                it.measure(
                    constraints =
                        constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h)
                )
            }
        }

        var totalWidth: Int = batteryFramePlaceable.width
        if (attrPlaceable != null) {
            totalWidth += (attrPlaceable.width * 0.8).roundToInt()
        } else if (capPlaceable != null) {
            // 1dp of padding * scale for the cap
            totalWidth += capPlaceable.width + scale.roundToInt()
        }
        // End attributions can utilize [BatteryFrame.protectionPathWidth] for padding, so that can
        // be subtracted from the total width
        totalWidth -= protectionPathScaled

        val totalHeight = batterySize.height.roundToInt()
        return layout(totalWidth, totalHeight) {
            if (layoutDirection == LayoutDirection.Rtl) {
                val (offsetX, placeable) =
                    when {
                        // Attr overlaps the battery frame by 20% of its own width
                        attrPlaceable != null ->
                            (attrPlaceable.width * (1 - attrOverlap)).roundToInt() to attrPlaceable

                        // Cap has exactly 1dp (scaled) of space after it
                        capPlaceable != null ->
                            capPlaceable.width + scale.roundToInt() to capPlaceable

                        else -> 0 to null
                    }

                // Place the battery frame first so the layers are in the right order
                batteryFramePlaceable.place(offsetX - protectionPathScaled, 0)

                // Then place the cap or attribution. In RTL, it always is left-aligned
                placeable?.apply {
                    placeCenteredVertically(
                        placeable = this,
                        containerHeight = batteryFramePlaceable.height,
                        xOffset = 0,
                    )
                }
            } else {
                batteryFramePlaceable.place(0, 0)

                val (xOffset, placeable) =
                    when {
                        attrPlaceable != null ->
                            (batteryFramePlaceable.width - (attrOverlap * attrPlaceable.width))
                                .roundToInt() to attrPlaceable
                        capPlaceable != null ->
                            (batteryFramePlaceable.width + scale).roundToInt() to capPlaceable
                        else -> 0 to null
                    }

                placeable?.apply {
                    placeCenteredVertically(
                        placeable = this,
                        containerHeight = batteryFramePlaceable.height,
                        xOffset = xOffset - protectionPathScaled,
                    )
                }
            }
        }
    }

    private fun Placeable.PlacementScope.placeCenteredVertically(
        placeable: Placeable,
        containerHeight: Int,
        xOffset: Int,
    ) {
        placeable.place(x = xOffset, y = placeable.centerYOffset(containerHeight))
    }

    private fun Placeable.centerYOffset(outerHeight: Int) =
        ((outerHeight - height) / 2f).roundToInt()

    companion object {
        // Overlap the attribution by 20%
        private const val attrOverlap = 0.2f
    }
}

/**
 * Draws just the round-rect piece of the battery frame. If [glyphsProvider] is non-empty, then this
 * composable also renders the glyphs centered in the frame.
 *
 * Always shows the fill amount, clipped to the given [levelProvider]
 */
@Composable
fun BatteryBody(
    pathSpec: PathSpec,
    levelProvider: () -> Int?,
    glyphsProvider: () -> List<BatteryGlyph>,
    isFullProvider: () -> Boolean,
    colorsProvider: () -> BatteryColors,
    modifier: Modifier = Modifier,
    contentDescription: String = "",
    showProtection: Boolean = false,
) {
    Canvas(modifier = modifier, contentDescription = contentDescription) {
        val rtl = layoutDirection == LayoutDirection.Rtl

        val level = levelProvider()
        val colors = colorsProvider()
        val glyphs = glyphsProvider()
        val isFull = isFullProvider()
        val frameColor =
            getBatteryFrameColor(isFull = isFull, hasGlyphs = glyphs.isNotEmpty(), colors = colors)

        val totalGlyphWidth =
            if (glyphs.isEmpty()) {
                0f
            } else {
                // Pads in between each glyph, skipping the first
                glyphs.drop(1).fold(glyphs.first().width) { acc: Float, next: BatteryGlyph ->
                    acc + INTER_GLYPH_PADDING_PX + next.width
                }
            }

        val s = pathSpec.scaleTo(size.width, size.height)
        scale(scale = s, pivot = Offset.Zero) {
            if (isFull) {
                // 1. If we need protection, draw that first as a stroke
                if (showProtection && colors.needsProtection()) {
                    drawPath(
                        path = pathSpec.path,
                        color = colors.attribution,
                        style = Stroke(width = BatteryFrame.protectionPathWidth * 2),
                    )
                }
                // 2. Then draw the fill. When full, the frameColor is already the fill color.
                drawPath(pathSpec.path, frameColor)
            } else {
                // 1. If we need the protection path, draw that first as a stroke
                if (showProtection && colors.needsProtection()) {
                    drawPath(
                        path = pathSpec.path,
                        color = colors.attribution,
                        style = Stroke(width = BatteryFrame.protectionPathWidth * 2),
                    )
                    drawPath(pathSpec.path, frameColor, blendMode = BlendMode.Clear)
                }
                // 2. Draw body background
                drawPath(pathSpec.path, frameColor)

                // 3. clip the fill to the level if we have it
                if (level != null && level > 0) {
                    clipRect(
                        left =
                            if (!rtl) {
                                BatteryFrame.protectionPathWidth
                            } else {
                                BatteryFrame.protectionPathWidth + BatteryFrame.innerWidth -
                                    level.scaledLevel()
                            },
                        top = BatteryFrame.protectionPathWidth,
                        right =
                            if (!rtl) {
                                BatteryFrame.protectionPathWidth + level.scaledLevel()
                            } else {
                                BatteryFrame.protectionPathWidth + BatteryFrame.innerWidth
                            },
                        bottom = BatteryFrame.protectionPathWidth + BatteryFrame.innerHeight,
                    ) {
                        // 4. Draw the rounded rect fill fully, it'll be clipped above
                        drawRoundRect(
                            color = colors.fill,
                            topLeft =
                                Offset(
                                    BatteryFrame.protectionPathWidth,
                                    BatteryFrame.protectionPathWidth,
                                ),
                            size =
                                Size(
                                    width = BatteryFrame.innerWidth,
                                    height = BatteryFrame.innerHeight,
                                ),
                            CornerRadius(x = BatteryFrame.cornerRadius),
                        )
                    }
                }
            }

            // Next: draw the glyphs
            var horizontalOffset =
                (BatteryFrame.innerWidth - totalGlyphWidth) / 2f + BatteryFrame.protectionPathWidth
            for (glyph in glyphs) {
                // Move the glyph to the right spot
                val verticalOffset =
                    (BatteryFrame.innerHeight - glyph.height) / 2 + BatteryFrame.protectionPathWidth
                translate(left = horizontalOffset, top = verticalOffset) {
                    glyph.draw(this, colors)
                }
                horizontalOffset += glyph.width + INTER_GLYPH_PADDING_PX
            }
        }
    }
}

@Composable
fun BatteryCap(
    colorsProvider: () -> BatteryColors,
    isFullProvider: () -> Boolean,
    glyphsProvider: () -> List<BatteryGlyph>,
    modifier: Modifier = Modifier,
) {
    val pathSpec = BatteryFrame.capPathSpec
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Canvas(modifier = modifier.scale(scaleX = if (rtl) -1f else 1f, scaleY = 1f)) {
        val colors = colorsProvider()
        val isFull = isFullProvider()
        val hasGlyphs = glyphsProvider().isNotEmpty()
        val color = getBatteryFrameColor(isFull = isFull, hasGlyphs = hasGlyphs, colors = colors)

        val s = pathSpec.scaleTo(size.width, size.height)
        scale(s, pivot = Offset.Zero) { drawPath(pathSpec.path, color = color) }
    }
}

@Composable
fun BatteryAttribution(
    attr: BatteryGlyph,
    colorsProvider: () -> BatteryColors,
    modifier: Modifier = Modifier,
) {
    val stroke = remember { Stroke(width = 2f) }
    // Do not RTL the attribution, because they are text-like. '?' shouldn't be flipped, for example
    Canvas(modifier = modifier) {
        val s = attr.scaleTo(size.width, size.height)
        val colors = colorsProvider()
        scale(s, pivot = Offset.Zero) {
            drawPath(
                path = attr.path,
                color = Color.Black,
                style = stroke,
                blendMode = BlendMode.Clear,
            )
            drawPath(attr.path, color = colors.attribution)
        }
    }
}

/** Determines the correct color for the battery frame (body and cap) based on its state. */
private fun getBatteryFrameColor(
    isFull: Boolean,
    hasGlyphs: Boolean,
    colors: BatteryColors,
): Color {
    return when {
        isFull -> colors.fill
        hasGlyphs -> colors.backgroundWithGlyph
        else -> colors.backgroundOnly
    }
}

private fun BatteryColors.needsProtection(): Boolean {
    return when (this) {
        // Only the default color doesn't need protection, all other colors need it.
        is BatteryColors.DarkTheme.Default,
        BatteryColors.LightTheme.Default -> false
        else -> true
    }
}
