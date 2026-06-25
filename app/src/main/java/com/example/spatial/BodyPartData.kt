package com.example.spatial

data class BodyPart(
    val label: String,
    val glbLayer: String?,     // null = not yet available
    val category: String,
    val emoji: String = "",
    val description: String = ""
)

val BODY_CATEGORIES = listOf("Full Body", "Circulatory", "Imaging")

val ALL_BODY_PARTS = listOf(
    // ── Full Body ─────────────────────────────────────────────────────────────
    BodyPart(
        label = "Human Anatomy",
        glbLayer = "cc5/human_atanomy.glb",
        category = "Full Body",
        emoji = "🧍",
        description = "Complete human body with all major organ systems visible"
    ),

    // ── Circulatory ───────────────────────────────────────────────────────────
    BodyPart(
        label = "Red Blood Cell",
        glbLayer = "cc5/red_blood_cell.glb",
        category = "Circulatory",
        emoji = "🩸",
        description = "Biconcave erythrocyte — oxygen carrier of the bloodstream"
    ),

    // ── Imaging ───────────────────────────────────────────────────────────────
    BodyPart(
        label = "X-Ray View",
        glbLayer = "cc5/x_ray_human.glb",
        category = "Imaging",
        emoji = "🔬",
        description = "Skeletal X-ray visualization of the full human body"
    ),
)
