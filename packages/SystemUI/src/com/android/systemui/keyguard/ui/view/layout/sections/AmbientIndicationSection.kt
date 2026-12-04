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

package com.android.systemui.keyguard.ui.view.layout.sections

import android.content.Context
import android.view.ViewGroup
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import com.android.systemui.ambientmusic.AmbientIndicationContainer
import com.android.systemui.keyguard.shared.model.KeyguardSection
import com.android.systemui.res.R
import com.android.systemui.shade.ShadeDisplayAware
import javax.inject.Inject

/** Keyguard blueprint section that hosts [AmbientIndicationContainer] above the indication area. */
class AmbientIndicationSection
@Inject
constructor(@ShadeDisplayAware private val context: Context) : KeyguardSection() {

    private val viewId = R.id.ambient_indication_container

    override fun addViews(constraintLayout: ConstraintLayout) {
        if (constraintLayout.findViewById<AmbientIndicationContainer>(viewId) == null) {
            constraintLayout.addView(AmbientIndicationContainer(context))
        }
    }

    override fun bindData(constraintLayout: ConstraintLayout) = Unit

    override fun applyConstraints(constraintSet: ConstraintSet) {
        constraintSet.apply {
            constrainWidth(viewId, ViewGroup.LayoutParams.WRAP_CONTENT)
            constrainHeight(viewId, ViewGroup.LayoutParams.WRAP_CONTENT)
            connect(viewId, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(viewId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            connect(
                viewId,
                ConstraintSet.BOTTOM,
                R.id.keyguard_indication_area,
                ConstraintSet.TOP,
                context.resources.getDimensionPixelSize(R.dimen.ambient_indication_margin_bottom),
            )
        }
    }

    override fun removeViews(constraintLayout: ConstraintLayout) {
        constraintLayout.removeView(constraintLayout.findViewById(viewId))
    }
}
