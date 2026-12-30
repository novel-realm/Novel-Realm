package com.novelrealm.mobile.core.designsystem.slider

import androidx.compose.runtime.Immutable

/** What a slider sets: its name, its value and how the value reads. A [paired] one shares its line with another. */
@Immutable
data class NrSliderSpec(
    val label: String,
    val valueLabel: String,
    val value: Float,
    val range: ClosedFloatingPointRange<Float> = 0f..1f,
    val steps: Int = 0,
    val enabled: Boolean = true,
    val paired: Boolean = false,
)
