package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.IndicatorMode
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberIndicator
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.DangerContainer
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HazardContainer
import com.example.ui.theme.HazardOrange
import com.example.ui.theme.HeadlightBeam
import com.example.ui.theme.HeadlightContainer
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SwitchThumbOff
import com.example.ui.theme.SwitchTrackOff
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealGlow
import com.example.ui.theme.TealPrimary
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PowerControlCard(
    isPowerOn: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val borderColor by animateColorAsState(
        targetValue = if (isPowerOn) TealPrimary else HairlineBorder,
        animationSpec = tween(220),
        label = "power_border"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isPowerOn) TealContainer else SlateSurface,
        animationSpec = tween(220),
        label = "power_bg"
    )
    val iconColor by animateColorAsState(
        targetValue = if (isPowerOn) TealPrimary else TextSecondary,
        animationSpec = tween(220),
        label = "power_icon"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle(!isPowerOn)
            }
            .testTag("power_switch_card"),
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        border = BorderStroke(if (isPowerOn) 1.6.dp else 1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = stringResource(R.string.cd_power_icon),
                    tint = iconColor,
                    modifier = Modifier.size(30.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.label_power),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(
                            if (isPowerOn) R.string.power_state_on else R.string.power_state_off
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isPowerOn) TealGlow else TextSecondary
                    )
                }
            }

            CockpitToggleSwitch(
                checked = isPowerOn,
                onCheckedChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle(it)
                }
            )
        }
    }
}

@Composable
fun KillSwitchControlCard(
    isKillSwitchActive: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val borderColor by animateColorAsState(
        targetValue = if (isKillSwitchActive) DangerCoral else HairlineBorder,
        animationSpec = tween(220),
        label = "kill_border"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isKillSwitchActive) DangerContainer else SlateSurface,
        animationSpec = tween(220),
        label = "kill_bg"
    )
    val iconColor by animateColorAsState(
        targetValue = if (isKillSwitchActive) DangerCoral else SuccessGreen,
        animationSpec = tween(220),
        label = "kill_icon"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            }
            .testTag("kill_switch_card"),
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        border = BorderStroke(if (isKillSwitchActive) 1.6.dp else 1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = if (isKillSwitchActive) Icons.Rounded.Block else Icons.Rounded.CheckCircle,
                    contentDescription = stringResource(R.string.cd_kill_switch),
                    tint = iconColor,
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.label_kill_switch),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(
                            if (isKillSwitchActive) R.string.kill_switch_killed else R.string.kill_switch_run
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isKillSwitchActive) DangerCoral else TextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isKillSwitchActive) DangerCoral.copy(alpha = 0.2f) else SlateSurfaceElevated,
                border = BorderStroke(1.2.dp, if (isKillSwitchActive) DangerCoral else HairlineBorder)
            ) {
                Text(
                    text = stringResource(
                        if (isKillSwitchActive) R.string.kill_switch_btn_kill else R.string.kill_switch_btn_run
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isKillSwitchActive) DangerCoral else SuccessGreen,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun CockpitToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) TealPrimary else SwitchTrackOff,
        animationSpec = tween(200),
        label = "switch_track"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color(0xFF0A1416) else SwitchThumbOff,
        animationSpec = tween(200),
        label = "switch_thumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 28.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "switch_offset"
    )

    Box(
        modifier = Modifier
            .width(62.dp)
            .height(38.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
            .testTag("power_toggle_switch"),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(30.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

@Composable
fun IndicatorControlRow(
    isPowerOn: Boolean,
    indicatorMode: IndicatorMode,
    onSelectIndicator: (IndicatorMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "indicator_blink")
    val blinkPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blink_phase"
    )
    val blinkOn = blinkPhase >= 0.35f

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IndicatorButtonCard(
            label = stringResource(R.string.label_left),
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.cd_left_indicator),
            enabled = true,
            isSelected = indicatorMode == IndicatorMode.LEFT,
            isBlinkingLit = (indicatorMode == IndicatorMode.LEFT || indicatorMode == IndicatorMode.HAZARD) && blinkOn,
            activeColor = AmberIndicator,
            activeContainer = AmberContainer,
            onClick = { onSelectIndicator(IndicatorMode.LEFT) },
            modifier = Modifier
                .weight(1f)
                .testTag("indicator_left_button")
        )
        IndicatorButtonCard(
            label = stringResource(R.string.label_hazard),
            icon = Icons.Rounded.WarningAmber,
            contentDescription = stringResource(R.string.cd_hazard_indicator),
            enabled = true,
            isSelected = indicatorMode == IndicatorMode.HAZARD,
            isBlinkingLit = indicatorMode == IndicatorMode.HAZARD && blinkOn,
            activeColor = HazardOrange,
            activeContainer = HazardContainer,
            onClick = { onSelectIndicator(IndicatorMode.HAZARD) },
            modifier = Modifier
                .weight(1f)
                .testTag("indicator_hazard_button")
        )
        IndicatorButtonCard(
            label = stringResource(R.string.label_right),
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = stringResource(R.string.cd_right_indicator),
            enabled = true,
            isSelected = indicatorMode == IndicatorMode.RIGHT,
            isBlinkingLit = (indicatorMode == IndicatorMode.RIGHT || indicatorMode == IndicatorMode.HAZARD) && blinkOn,
            activeColor = AmberIndicator,
            activeContainer = AmberContainer,
            onClick = { onSelectIndicator(IndicatorMode.RIGHT) },
            modifier = Modifier
                .weight(1f)
                .testTag("indicator_right_button")
        )
    }
}

@Composable
private fun IndicatorButtonCard(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    isSelected: Boolean,
    isBlinkingLit: Boolean,
    activeColor: Color,
    activeContainer: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> HairlineBorder.copy(alpha = 0.7f)
            isBlinkingLit -> activeColor
            isSelected -> activeColor.copy(alpha = 0.45f)
            else -> HairlineBorder
        },
        animationSpec = tween(140),
        label = "ind_border"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isBlinkingLit -> activeContainer
            else -> SlateSurface
        },
        animationSpec = tween(140),
        label = "ind_bg"
    )
    val tintColor by animateColorAsState(
        targetValue = when {
            !enabled -> TextDisabled
            isBlinkingLit -> activeColor
            isSelected -> activeColor.copy(alpha = 0.6f)
            else -> TextPrimary
        },
        animationSpec = tween(140),
        label = "ind_tint"
    )

    Surface(
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        border = BorderStroke(if (isBlinkingLit) 1.8.dp else 1.5.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tintColor,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) {
                    if (isBlinkingLit) activeColor else TextPrimary
                } else {
                    TextDisabled
                }
            )
        }
    }
}

@Composable
fun HeadlightControlCard(
    isPowerOn: Boolean,
    isHeadlightOn: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val active = isHeadlightOn

    val borderColor by animateColorAsState(
        targetValue = when {
            active -> HeadlightBeam
            else -> HairlineBorder
        },
        animationSpec = tween(200),
        label = "hl_border"
    )
    val bgColor by animateColorAsState(
        targetValue = if (active) HeadlightContainer else SlateSurface,
        animationSpec = tween(200),
        label = "hl_bg"
    )
    val tintColor by animateColorAsState(
        targetValue = when {
            active -> HeadlightBeam
            else -> TextPrimary
        },
        animationSpec = tween(200),
        label = "hl_tint"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
            .testTag("headlight_switch_card"),
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        border = BorderStroke(if (active) 1.6.dp else 1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                HeadlightBeamGlyph(
                    color = tintColor,
                    isOn = active,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = stringResource(R.string.label_headlight),
                    style = MaterialTheme.typography.titleMedium,
                    color = tintColor
                )
            }

            Text(
                text = stringResource(if (active) R.string.state_on else R.string.state_off),
                style = MaterialTheme.typography.titleSmall,
                color = when {
                    active -> HeadlightBeam
                    else -> TextSecondary
                }
            )
        }
    }
}

@Composable
private fun HeadlightBeamGlyph(
    color: Color,
    isOn: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.095f
        val housingLeft = size.width * 0.08f
        val housingTop = size.height * 0.22f
        val housingW = size.width * 0.42f
        val housingH = size.height * 0.56f

        if (isOn) {
            drawRoundRect(
                color = color.copy(alpha = 0.25f),
                topLeft = Offset(housingLeft, housingTop),
                size = Size(housingW, housingH),
                cornerRadius = CornerRadius(housingW, housingW)
            )
        }
        drawArc(
            color = color,
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(housingLeft, housingTop),
            size = Size(housingW * 1.15f, housingH),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        val rayStartX = size.width * 0.54f
        val rayEndX = size.width * 0.92f
        val rayYs = listOf(0.28f, 0.50f, 0.72f)
        rayYs.forEach { yFrac ->
            drawLine(
                color = color,
                start = Offset(rayStartX, size.height * yFrac),
                end = Offset(rayEndX, size.height * yFrac),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun ParkingLightControlCard(
    isParkingLightOn: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val active = isParkingLightOn

    val borderColor by animateColorAsState(
        targetValue = when {
            active -> AmberIndicator
            else -> HairlineBorder
        },
        animationSpec = tween(200),
        label = "park_border"
    )
    val bgColor by animateColorAsState(
        targetValue = if (active) AmberContainer else SlateSurface,
        animationSpec = tween(200),
        label = "park_bg"
    )
    val tintColor by animateColorAsState(
        targetValue = when {
            active -> AmberIndicator
            else -> TextPrimary
        },
        animationSpec = tween(200),
        label = "park_tint"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
            .testTag("parking_light_switch_card"),
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        border = BorderStroke(if (active) 1.6.dp else 1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ParkingLightGlyph(
                    color = tintColor,
                    isOn = active,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = stringResource(R.string.label_parking_light),
                    style = MaterialTheme.typography.titleMedium,
                    color = tintColor
                )
            }

            Text(
                text = stringResource(if (active) R.string.state_on else R.string.state_off),
                style = MaterialTheme.typography.titleSmall,
                color = when {
                    active -> AmberIndicator
                    else -> TextSecondary
                }
            )
        }
    }
}

@Composable
private fun ParkingLightGlyph(
    color: Color,
    isOn: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.095f
        val center = Offset(size.width * 0.45f, size.height * 0.5f)
        val bulbR = size.minDimension * 0.22f

        if (isOn) {
            drawCircle(
                color = color.copy(alpha = 0.28f),
                radius = bulbR * 1.5f,
                center = center
            )
        }
        drawCircle(
            color = color,
            radius = bulbR,
            center = center,
            style = Stroke(width = strokeWidth)
        )

        val angles = listOf(-60f, -30f, 0f, 30f, 60f)
        angles.forEach { deg ->
            val rad = Math.toRadians(deg.toDouble())
            val startDist = bulbR * 1.35f
            val endDist = bulbR * 1.95f
            val startX = center.x + (Math.cos(rad) * startDist).toFloat()
            val startY = center.y + (Math.sin(rad) * startDist).toFloat()
            val endX = center.x + (Math.cos(rad) * endDist).toFloat()
            val endY = center.y + (Math.sin(rad) * endDist).toFloat()
            drawLine(
                color = color,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = strokeWidth * 0.9f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun HornHoldButton(
    isPowerOn: Boolean,
    isHornPressed: Boolean,
    onHornPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val hornDesc = stringResource(R.string.cd_horn_button)

    val scale by animateFloatAsState(
        targetValue = if (isHornPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "horn_scale"
    )
    val ringColor by animateColorAsState(
        targetValue = when {
            isHornPressed -> TealPrimary
            else -> TealPrimary.copy(alpha = 0.65f)
        },
        animationSpec = tween(140),
        label = "horn_ring"
    )
    val iconColor by animateColorAsState(
        targetValue = when {
            isHornPressed -> TealGlow
            else -> TextPrimary
        },
        animationSpec = tween(140),
        label = "horn_icon"
    )

    val pulseTransition = rememberInfiniteTransition(label = "horn_pulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "horn_wave"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(188.dp),
            contentAlignment = Alignment.Center
        ) {
            // Animated acoustic wave rings when horn is held down
            if (isHornPressed) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseR = size.minDimension * 0.39f
                    val maxExtra = size.minDimension * 0.11f
                    drawCircle(
                        color = TealPrimary.copy(alpha = (1f - pulseProgress) * 0.45f),
                        radius = baseR + maxExtra * pulseProgress,
                        style = Stroke(width = 3.dp.toPx())
                    )
                    val second = (pulseProgress + 0.5f) % 1f
                    drawCircle(
                        color = TealPrimary.copy(alpha = (1f - second) * 0.32f),
                        radius = baseR + maxExtra * second,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(148.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(
                        brush = if (isHornPressed) {
                            Brush.radialGradient(
                                listOf(TealPrimary.copy(alpha = 0.28f), TealContainer)
                            )
                        } else {
                            Brush.radialGradient(
                                listOf(SlateSurfaceElevated, SlateSurface)
                            )
                        }
                    )
                    .border(
                        width = if (isHornPressed) 3.dp else 2.2.dp,
                        color = ringColor,
                        shape = CircleShape
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = hornDesc
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onHornPressedChange(true)
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    onHornPressedChange(false)
                                }
                            }
                        )
                    }
                    .testTag("horn_hold_button"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.label_horn),
                        style = MaterialTheme.typography.titleMedium.copy(
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (isHornPressed) TealGlow else TextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(
                when {
                    isHornPressed -> R.string.horn_hint_active
                    else -> R.string.horn_hint_ready
                }
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = when {
                isHornPressed -> TealPrimary
                else -> TextPrimary.copy(alpha = 0.85f)
            }
        )
    }
}
