package com.example.spatial

val MTH01_MODULE = LessonModule(
    id = "mth_1",
    name = "3D Geometry",
    allAssets = listOf(
        "mth01_point_plane.glb",
        "mth01_intersect_planes.glb",
        "mth01_skew_lines.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "Distance: Point to Plane",
            formula = "d = |ax₁ + by₁ + cz₁ + d| / √(a² + b² + c²)",
            caption = "The shortest distance from a point to a plane is measured along the normal vector perpendicular to the plane.",
            visibleAssets = listOf("mth01_point_plane.glb")
        ),
        LessonStep(
            title = "Intersecting Planes",
            formula = "n₁ × n₂ = direction of line",
            caption = "Two non-parallel planes intersect to form a straight line. The cross product of their normals gives the direction of this intersection line.",
            visibleAssets = listOf("mth01_intersect_planes.glb")
        ),
        LessonStep(
            title = "Shortest Distance: Skew Lines",
            formula = "d = |(r₂ - r₁) · (b₁ × b₂)| / |b₁ × b₂|",
            caption = "Skew lines are non-parallel, non-intersecting lines in 3D space. The shortest distance between them is along their common perpendicular.",
            visibleAssets = listOf("mth01_skew_lines.glb")
        )
    )
)

val MATH_MODULES = mapOf(
    "mth_1" to MTH01_MODULE
)
