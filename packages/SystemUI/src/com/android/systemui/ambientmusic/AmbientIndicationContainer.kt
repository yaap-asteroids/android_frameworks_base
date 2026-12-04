/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.systemui.ambientmusic

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.systemui.doze.DozeReceiver
import com.android.systemui.res.R

/** Lightweight lockscreen/AOD host for Pixel Now Playing ambient indication broadcasts. */
class AmbientIndicationContainer(context: Context) : LinearLayout(context), DozeReceiver {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hideIndication() }
    private val iconView: ImageView
    private val textView: TextView

    private var openIntent: PendingIntent? = null
    private var registered = false

    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    ACTION_SHOW -> handleShow(intent)
                    ACTION_HIDE -> hideIndication()
                }
            }
        }

    init {
        id = R.id.ambient_indication_container
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        visibility = GONE
        val padH = dpToPx(12)
        val padV = dpToPx(6)
        setPadding(padH, padV, padH, padV)

        iconView =
            ImageView(context).apply {
                setImageResource(R.drawable.ic_ambient_music_note)
                val size = dpToPx(16)
                layoutParams = LayoutParams(size, size).apply { marginEnd = dpToPx(6) }
            }
        textView =
            TextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        addView(iconView)
        addView(textView)

        setOnClickListener {
            try {
                openIntent?.send()
            } catch (_: PendingIntent.CanceledException) {
                hideIndication()
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!registered) {
            val filter =
                IntentFilter().apply {
                    addAction(ACTION_SHOW)
                    addAction(ACTION_HIDE)
                }
            context.registerReceiver(
                receiver,
                filter,
                PERMISSION_AMBIENT_INDICATION,
                mainHandler,
                Context.RECEIVER_EXPORTED,
            )
            registered = true
        }
    }

    override fun onDetachedFromWindow() {
        mainHandler.removeCallbacks(hideRunnable)
        if (registered) {
            context.unregisterReceiver(receiver)
            registered = false
        }
        super.onDetachedFromWindow()
    }

    override fun dozeTimeTick() {
        // Keep text subtle and centered on AOD ticks; no-op unless visible.
    }

    private fun handleShow(intent: Intent) {
        val text = intent.getCharSequenceExtra(EXTRA_TEXT)
        if (text.isNullOrBlank()) {
            hideIndication()
            return
        }
        textView.text = text
        @Suppress("DEPRECATION")
        openIntent = intent.getParcelableExtra(EXTRA_OPEN_INTENT)
        isClickable = openIntent != null
        visibility = VISIBLE

        mainHandler.removeCallbacks(hideRunnable)
        val ttlMs = intent.getLongExtra(EXTRA_TTL_MILLIS, DEFAULT_TTL_MS).coerceAtLeast(5_000L)
        mainHandler.postDelayed(hideRunnable, ttlMs)
    }

    private fun hideIndication() {
        mainHandler.removeCallbacks(hideRunnable)
        openIntent = null
        textView.text = null
        visibility = GONE
    }

    private fun dpToPx(dp: Int): Int =
        TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp.toFloat(),
                resources.displayMetrics,
            )
            .toInt()

    companion object {
        private const val ACTION_SHOW =
            "com.google.android.ambientindication.action.AMBIENT_INDICATION_SHOW"
        private const val ACTION_HIDE =
            "com.google.android.ambientindication.action.AMBIENT_INDICATION_HIDE"
        private const val PERMISSION_AMBIENT_INDICATION =
            "com.google.android.ambientindication.permission.AMBIENT_INDICATION"
        private const val EXTRA_TEXT = "com.google.android.ambientindication.extra.TEXT"
        private const val EXTRA_OPEN_INTENT =
            "com.google.android.ambientindication.extra.OPEN_INTENT"
        private const val EXTRA_TTL_MILLIS =
            "com.google.android.ambientindication.extra.TTL_MILLIS"
        private const val DEFAULT_TTL_MS = 180_000L
    }
}
