package com.example.spatial

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ─── Colour palette for the Biology panel ────────────────────────────────────
private val BioDeep   = Color(0xFF030B1A)
private val BioPurple = Color(0xFF1A0D35)
private val BioAccent = Color(0xFF6B4BEB)   // vivid violet
private val BioCyan   = Color(0xFF00D4FF)
private val BioGreen  = Color(0xFF00E5A0)
private val BioText   = Color(0xFFE8F0FE)
private val BioMuted  = Color(0xFF7B8FB2)

@Composable
fun WristMenuPanel(
    activeCourse: Subject?,
    selectedLayer: String?,
    onSelectPart: (BodyPart) -> Unit,
    rotationY: Float,
    onRotate: (Float) -> Unit,
    // Lesson-specific callbacks
    lessonModule: LessonModule? = null,
    currentStep: Int = 0,
    onStepChange: (Int) -> Unit = {},
    onBackToMenu: () -> Unit = {},
    onParamChange: (v: Float, b: Float, q: Int) -> Unit = { _, _, _ -> }
) {
    if (activeCourse == null) return

    // Route to CoursePanel for Physics / Chemistry lesson subjects
    if (lessonModule != null) {
        CoursePanel(
            module = lessonModule,
            currentStep = currentStep,
            onStepChange = onStepChange,
            onBack = onBackToMenu,
            onParamChange = onParamChange
        )
        return
    }

    // ── Biology / Human Anatomy panel ────────────────────────────────────────
    Box(
        modifier = Modifier
            .width(310.dp)
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0A0F1E), Color(0xFF060D1C))),
                RoundedCornerShape(20.dp)
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(BioAccent.copy(alpha = 0.6f), BioCyan.copy(alpha = 0.3f))),
                RoundedCornerShape(20.dp)
            )
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

            // ── Header ───────────────────────────────────────────────────────
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Pulsing dot
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(BioGreen, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🧬 Human Anatomy",
                        color = BioText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp
                    )
                    Text(
                        text = "Select a 3D model to explore",
                        color = BioMuted,
                        fontSize = 10.sp
                    )
                }
            }

            // ── Divider ───────────────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, BioAccent.copy(alpha = 0.5f), Color.Transparent)
                        )
                    )
            )

            // ── Rotation control ─────────────────────────────────────────────
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("↻", color = BioAccent, fontSize = 14.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rotate Model", color = BioMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                    Text(
                        "${rotationY.toInt()}°",
                        color = BioCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                androidx.compose.material3.Slider(
                    value = rotationY,
                    onValueChange = onRotate,
                    valueRange = 0f..360f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = BioAccent,
                        activeTrackColor = BioAccent,
                        inactiveTrackColor = BioAccent.copy(alpha = 0.2f)
                    )
                )
            }

            // ── Model cards ──────────────────────────────────────────────────
            Text(
                text = "AVAILABLE MODELS",
                color = BioMuted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 300.dp)
            ) {
                items(ALL_BODY_PARTS) { part ->
                    AnatomyModelCard(
                        part = part,
                        isSelected = selectedLayer == part.glbLayer,
                        onClick = { onSelectPart(part) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AnatomyModelCard(
    part: BodyPart,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) Color(0xFF1A0A3D) else Color(0xFF0D1428),
        animationSpec = tween(300), label = "bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) BioAccent else BioAccent.copy(alpha = 0.15f),
        animationSpec = tween(300), label = "border"
    )
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.02f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "scale"
    )

    // Category colour stripe
    val stripeColor = when (part.category) {
        "Full Body"    -> BioGreen
        "Circulatory"  -> Color(0xFFFF6B6B)
        "Imaging"      -> BioCyan
        else           -> BioAccent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Category colour stripe
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(40.dp)
                .background(stripeColor, RoundedCornerShape(2.dp))
        )

        // Emoji badge
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(
                    Brush.radialGradient(
                        listOf(stripeColor.copy(alpha = 0.25f), Color.Transparent)
                    ),
                    RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(text = part.emoji, fontSize = 22.sp)
        }

        // Labels
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = part.label,
                color = BioText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = part.description,
                color = BioMuted,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(3.dp))
            // Category badge
            Box(
                modifier = Modifier
                    .background(stripeColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = part.category.uppercase(),
                    color = stripeColor,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
        }

        // Active indicator
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(
                        Brush.radialGradient(listOf(BioAccent, BioAccent.copy(alpha = 0.3f))),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
