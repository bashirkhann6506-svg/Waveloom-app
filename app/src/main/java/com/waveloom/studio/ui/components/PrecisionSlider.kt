package com.waveloom.studio.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.waveloom.studio.ui.theme.WaveLoomColors

@Composable
fun PrecisionSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    defaultValue: Float? = null,
    accentColor: Color = WaveLoomColors.CyanAccent,
    onInteractionStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onInteractionEnd: () -> Unit,
    onDiscreteStep: (Float) -> Unit
) {
    val clamped = value.coerceIn(range.start, range.endInclusive)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = WaveLoomColors.TextPrimary
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StepNudgeButton(
                    icon = Icons.Rounded.Remove,
                    contentDescription = "Decrease $label"
                ) {
                    onDiscreteStep((clamped - step).coerceIn(range.start, range.endInclusive))
                }

                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor
                )

                StepNudgeButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Increase $label"
                ) {
                    onDiscreteStep((clamped + step).coerceIn(range.start, range.endInclusive))
                }

                if (defaultValue != null) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "Reset $label",
                        tint = WaveLoomColors.TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable {
                                onDiscreteStep(defaultValue.coerceIn(range.start, range.endInclusive))
                            }
                    )
                }
            }
        }

        Slider(
            value = clamped,
            onValueChange = { v ->
                onInteractionStart()
                onValueChange(v)
            },
            onValueChangeFinished = onInteractionEnd,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = WaveLoomColors.Border
            )
        )
    }
}

@Composable
private fun StepNudgeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = WaveLoomColors.SurfaceElevated,
        border = BorderStroke(1.dp, WaveLoomColors.Border),
        modifier = Modifier
            .size(22.dp)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = WaveLoomColors.TextPrimary,
            modifier = Modifier.padding(3.dp)
        )
    }
}
