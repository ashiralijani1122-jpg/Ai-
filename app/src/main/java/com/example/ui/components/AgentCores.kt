package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.data.AgentActivityState
import com.example.data.AgentId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders one of four completely unique, fantastical voice-reactive animated AI cores.
 * Privacy-first: user's face camera is never shown; only the agent's living core reacts to voice.
 */
@Composable
fun VoiceReactiveAgentCore(
    agentId: AgentId,
    activityState: AgentActivityState,
    voiceEnergy: Float,
    modifier: Modifier = Modifier,
    detailed: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "core_${agentId.name}")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (activityState) {
                    AgentActivityState.SPEAKING -> 1800
                    AgentActivityState.THINKING, AgentActivityState.WORKING -> 2200
                    AgentActivityState.LISTENING -> 2600
                    else -> 5200
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val slowSpin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (activityState == AgentActivityState.THINKING) 5000 else 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val liveEnergy = when (activityState) {
        AgentActivityState.SPEAKING -> (0.55f + 0.45f * sin(phase * 3f).toFloat().coerceAtLeast(0f) + voiceEnergy * 0.4f).coerceIn(0f, 1.25f)
        AgentActivityState.LISTENING -> (0.28f + voiceEnergy * 0.95f).coerceIn(0.15f, 1.2f)
        AgentActivityState.THINKING, AgentActivityState.WORKING -> (0.42f + 0.25f * sin(phase * 4f)).coerceIn(0.2f, 1f)
        AgentActivityState.ERROR -> 0.15f
        AgentActivityState.IDLE -> 0.08f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val radius = min(size.width, size.height) * 0.44f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Ambient deep cosmic halo shared by all cores
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    agentId.primaryColor.copy(alpha = 0.28f + liveEnergy * 0.18f),
                    agentId.secondaryColor.copy(alpha = 0.10f + liveEnergy * 0.08f),
                    Color.Transparent
                ),
                center = center,
                radius = radius * (1.28f + liveEnergy * 0.22f)
            ),
            radius = radius * (1.28f + liveEnergy * 0.22f),
            center = center
        )

        when (agentId) {
            AgentId.COORDINATOR -> drawSolarNeuralCore(center, radius, phase, slowSpin, breathe, liveEnergy, agentId, detailed)
            AgentId.RESEARCH -> drawQuantumAstrolabeCore(center, radius, phase, slowSpin, breathe, liveEnergy, agentId, detailed)
            AgentId.CREATOR -> drawPrismaticAuroraCore(center, radius, phase, slowSpin, breathe, liveEnergy, agentId, detailed)
            AgentId.VIDEO_EDITOR -> drawKineticApertureCore(center, radius, phase, slowSpin, breathe, liveEnergy, agentId, detailed)
        }
    }
}

/**
 * 1. Nova (Coordinator) — Solar-Plasma Neural Sphere
 * Concentric golden-cyan plasma orb with gyroscopic energy arcs, orbiting star nodes & harmonic wave ring.
 */
private fun DrawScope.drawSolarNeuralCore(
    center: Offset,
    r: Float,
    phase: Float,
    spin: Float,
    breathe: Float,
    energy: Float,
    agent: AgentId,
    detailed: Boolean
) {
    // Harmonic outer audio wave ring
    val wavePoints = if (detailed) 72 else 36
    val wavePath = Path()
    for (i in 0..wavePoints) {
        val angle = (i.toFloat() / wavePoints) * 2f * PI.toFloat()
        val ripple = sin(angle * 6f + phase * 3f) * (r * 0.06f + r * 0.14f * energy) +
            cos(angle * 3f - phase * 2f) * (r * 0.04f * energy)
        val dist = r * (0.86f + energy * 0.08f) + ripple
        val x = center.x + cos(angle) * dist
        val y = center.y + sin(angle) * dist
        if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
    }
    wavePath.close()
    drawPath(
        path = wavePath,
        color = agent.primaryColor.copy(alpha = 0.55f + energy * 0.3f),
        style = Stroke(width = if (detailed) 3f else 2f)
    )

    // Tilted gyroscopic orbital arcs
    for (i in 0..2) {
        val angleOffset = spin * (if (i % 2 == 0) 1f else -1.35f) + i * 58f
        rotate(degrees = angleOffset, pivot = center) {
            drawOval(
                color = if (i == 1) agent.secondaryColor.copy(alpha = 0.72f) else agent.primaryColor.copy(alpha = 0.65f),
                topLeft = Offset(center.x - r * (0.78f - i * 0.07f), center.y - r * (0.34f + i * 0.05f)),
                size = Size(r * 2f * (0.78f - i * 0.07f), r * 2f * (0.34f + i * 0.05f)),
                style = Stroke(
                    width = if (detailed) 3.5f else 2f,
                    pathEffect = if (i == 2) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null
                )
            )
            // Orbiting star node
            val nodeX = center.x + cos(phase + i * 2.1f) * r * (0.78f - i * 0.07f)
            val nodeY = center.y + sin(phase + i * 2.1f) * r * (0.34f + i * 0.05f)
            drawCircle(
                color = Color.White,
                radius = if (detailed) 6f + energy * 3f else 3.5f,
                center = Offset(nodeX, nodeY)
            )
        }
    }

    // Glowing solar plasma core
    val coreR = r * 0.38f * breathe * (1f + energy * 0.22f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, agent.secondaryColor, agent.primaryColor, agent.glowColor.copy(alpha = 0.3f)),
            center = Offset(center.x - coreR * 0.18f, center.y - coreR * 0.18f),
            radius = coreR * 1.15f
        ),
        radius = coreR,
        center = center
    )
}

/**
 * 2. Atlas (Research) — Quantum Hologram Astrolabe
 * Intersecting emerald-indigo meridians, radar sweep beam, and pulsing lattice nodes.
 */
private fun DrawScope.drawQuantumAstrolabeCore(
    center: Offset,
    r: Float,
    phase: Float,
    spin: Float,
    breathe: Float,
    energy: Float,
    agent: AgentId,
    detailed: Boolean
) {
    // Outer dashed compass ring
    rotate(degrees = -spin * 0.6f, pivot = center) {
        drawCircle(
            color = agent.primaryColor.copy(alpha = 0.5f),
            radius = r * 0.90f,
            center = center,
            style = Stroke(
                width = if (detailed) 3f else 1.8f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f))
            )
        )
    }

    // Radar sweep sector
    rotate(degrees = spin * 2.2f, pivot = center) {
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(Color.Transparent, agent.primaryColor.copy(alpha = 0.48f + energy * 0.25f), Color.Transparent),
                center = center
            ),
            startAngle = 0f,
            sweepAngle = 110f,
            useCenter = true,
            topLeft = Offset(center.x - r * 0.84f, center.y - r * 0.84f),
            size = Size(r * 1.68f, r * 1.68f)
        )
    }

    // Meridian hologram wireframe
    val globeR = r * 0.62f * (0.95f + energy * 0.12f)
    drawCircle(
        color = agent.secondaryColor.copy(alpha = 0.7f),
        radius = globeR,
        center = center,
        style = Stroke(width = if (detailed) 2.6f else 1.6f)
    )
    val meridianCount = if (detailed) 4 else 2
    for (i in 0 until meridianCount) {
        val ratio = absCos(phase * 0.7f + i * (PI.toFloat() / meridianCount))
        drawOval(
            color = agent.primaryColor.copy(alpha = 0.45f + ratio * 0.35f),
            topLeft = Offset(center.x - globeR * ratio, center.y - globeR),
            size = Size((globeR * 2f * ratio).coerceAtLeast(2f), globeR * 2f),
            style = Stroke(width = if (detailed) 2f else 1.2f)
        )
    }

    // Rotating quantum diamond core
    rotate(degrees = spin, pivot = center) {
        val d = r * 0.26f * breathe * (1f + energy * 0.25f)
        val diamond = Path().apply {
            moveTo(center.x, center.y - d)
            lineTo(center.x + d, center.y)
            lineTo(center.x, center.y + d)
            lineTo(center.x - d, center.y)
            close()
        }
        drawPath(
            path = diamond,
            brush = Brush.linearGradient(listOf(Color.White, agent.primaryColor, agent.secondaryColor))
        )
    }

    // Data node blips
    if (detailed) {
        for (i in 0 until 6) {
            val a = phase * 0.9f + i * 1.05f
            val dist = r * (0.48f + (i % 2) * 0.26f)
            val px = center.x + cos(a) * dist
            val py = center.y + sin(a) * dist
            drawCircle(agent.primaryColor, radius = 4f + energy * 3f, center = Offset(px, py))
        }
    }
}

/**
 * 3. Muse (Creator) — Prismatic Aurora Fluid Nebula
 * Morphing violet-rose-gold lotus harmonics with floating creative spark particles.
 */
private fun DrawScope.drawPrismaticAuroraCore(
    center: Offset,
    r: Float,
    phase: Float,
    spin: Float,
    breathe: Float,
    energy: Float,
    agent: AgentId,
    detailed: Boolean
) {
    // 3 overlapping fluid harmonic petals
    val layerColors = listOf(
        agent.primaryColor.copy(alpha = 0.55f),
        agent.secondaryColor.copy(alpha = 0.48f),
        Color(0xFFFFE066).copy(alpha = 0.42f)
    )
    for (layer in 0..2) {
        val petals = 5 + layer
        val path = Path()
        val steps = if (detailed) 84 else 40
        val layerRadius = r * (0.72f - layer * 0.12f) * breathe
        for (s in 0..steps) {
            val a = (s.toFloat() / steps) * 2f * PI.toFloat()
            val wobble = sin(a * petals + phase * (1.6f + layer * 0.6f) * (if (layer % 2 == 0) 1f else -1f))
            val dist = layerRadius * (0.82f + 0.18f * wobble + energy * 0.16f * wobble)
            val x = center.x + cos(a) * dist
            val y = center.y + sin(a) * dist
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        rotate(degrees = spin * (if (layer == 1) -0.9f else 0.7f) + layer * 35f, pivot = center) {
            drawPath(path = path, color = layerColors[layer])
            drawPath(path = path, color = Color.White.copy(alpha = 0.25f), style = Stroke(width = if (detailed) 2f else 1.2f))
        }
    }

    // Floating spark particles
    val sparkCount = if (detailed) 14 else 6
    for (i in 0 until sparkCount) {
        val a = (i.toFloat() / sparkCount) * 2f * PI.toFloat() + phase * 0.4f
        val pulse = (sin(phase * 2.5f + i) + 1f) * 0.5f
        val dist = r * (0.68f + pulse * 0.30f + energy * 0.12f)
        drawCircle(
            color = if (i % 2 == 0) agent.secondaryColor else Color(0xFFFFE680),
            radius = if (detailed) 2.5f + pulse * 3.5f else 2f,
            center = Offset(center.x + cos(a) * dist, center.y + sin(a) * dist)
        )
    }

    // Radiant prism gem heart
    val coreR = r * 0.25f * (1f + energy * 0.25f)
    drawCircle(
        brush = Brush.radialGradient(listOf(Color.White, agent.secondaryColor, agent.primaryColor)),
        radius = coreR,
        center = center
    )
}

/**
 * 4. CutLab (Video Editor) — Kinetic Cinema Aperture & Equalizer
 * Segmented shutter iris blades + radial frequency equalizer ring synced to voice energy.
 */
private fun DrawScope.drawKineticApertureCore(
    center: Offset,
    r: Float,
    phase: Float,
    spin: Float,
    breathe: Float,
    energy: Float,
    agent: AgentId,
    detailed: Boolean
) {
    // Radial audio equalizer bars
    val barCount = if (detailed) 36 else 20
    val innerBase = r * 0.60f
    for (i in 0 until barCount) {
        val angle = (i.toFloat() / barCount) * 2f * PI.toFloat() + (spin * PI.toFloat() / 360f)
        val wave = (sin(angle * 5f + phase * 4f) + 1f) * 0.5f
        val barLen = r * (0.08f + wave * 0.20f * (0.35f + energy * 1.15f))
        val sx = center.x + cos(angle) * innerBase
        val sy = center.y + sin(angle) * innerBase
        val ex = center.x + cos(angle) * (innerBase + barLen)
        val ey = center.y + sin(angle) * (innerBase + barLen)
        drawLine(
            color = if (i % 3 == 0) agent.secondaryColor else agent.primaryColor,
            start = Offset(sx, sy),
            end = Offset(ex, ey),
            strokeWidth = if (detailed) 5.5f else 3.2f,
            cap = StrokeCap.Round
        )
    }

    // Rotating cinema lens iris ring
    rotate(degrees = -spin * 1.2f, pivot = center) {
        val blades = 6
        val bladeR = r * 0.48f * (0.94f + energy * 0.14f)
        for (i in 0 until blades) {
            val startA = i * (360f / blades)
            drawArc(
                color = if (i % 2 == 0) agent.primaryColor.copy(alpha = 0.85f) else agent.secondaryColor.copy(alpha = 0.8f),
                startAngle = startA,
                sweepAngle = 42f,
                useCenter = false,
                topLeft = Offset(center.x - bladeR, center.y - bladeR),
                size = Size(bladeR * 2f, bladeR * 2f),
                style = Stroke(width = if (detailed) 8f else 4.5f, cap = StrokeCap.Butt)
            )
        }
    }

    // Inner glowing focal lens
    val lensR = r * 0.28f * breathe * (1f + energy * 0.20f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, agent.primaryColor, agent.secondaryColor.copy(alpha = 0.85f))
        ),
        radius = lensR,
        center = center
    )

    // Minimal play/aperture focal dot
    drawCircle(
        color = Color(0xFF060913),
        radius = lensR * (0.34f - (energy * 0.1f).coerceAtMost(0.18f)),
        center = center
    )
}

private fun absCos(rad: Float): Float = kotlin.math.abs(cos(rad))
