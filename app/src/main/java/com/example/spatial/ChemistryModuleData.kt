package com.example.spatial

/**
 * Module 4: Stereochemistry — Chirality & R/S config (chm_1)
 */
val STEREO_MODULE = LessonModule(
    id = "chm_1",
    name = "Stereochemistry & Chirality",
    allAssets = listOf(
        "chm01_molecule_l.glb",
        "chm01_molecule_r.glb",
        "chm01_mirror.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "The Chiral Molecule",
            formula = "A carbon with 4 different groups",
            caption = "This tetrahedral carbon atom has four different colored substituents. It lacks a plane of symmetry.",
            visibleAssets = listOf("chm01_molecule_l.glb")
        ),
        LessonStep(
            title = "The Mirror Image",
            formula = "Non-superimposable",
            caption = "When reflected across a mirror plane, we get the opposite enantiomer.",
            visibleAssets = listOf("chm01_molecule_l.glb", "chm01_mirror.glb", "chm01_molecule_r.glb")
        ),
        LessonStep(
            title = "Interactive Lab Mode",
            formula = "L-form vs R-form",
            caption = "Grab and attempt to perfectly overlay the left molecule onto the right one. Notice how two groups will always mismatch!",
            visibleAssets = listOf("chm01_molecule_l.glb", "chm01_molecule_r.glb")
        )
    )
)

/**
 * Module 5: Molecular Geometry — VSEPR (chm_2)
 */
val VSEPR_MODULE = LessonModule(
    id = "chm_2",
    name = "VSEPR Geometry",
    allAssets = listOf(
        "chm02_vsepr_tet.glb",
        "chm02_vsepr_ben.glb",
        "chm02_vsepr_pyr.glb",
        "chm02_vsepr_tri.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "Tetrahedral Geometry",
            formula = "AX₄ (e.g., Methane CH₄)",
            caption = "Four bonding pairs repel each other equally, creating bond angles of ~109.5°.",
            visibleAssets = listOf("chm02_vsepr_tet.glb")
        ),
        LessonStep(
            title = "Trigonal Pyramidal",
            formula = "AX₃E₁ (e.g., Ammonia NH₃)",
            caption = "One lone pair pushes the three bonding pairs down, creating a pyramid shape (~107°).",
            visibleAssets = listOf("chm02_vsepr_pyr.glb")
        ),
        LessonStep(
            title = "Bent Geometry",
            formula = "AX₂E₂ (e.g., Water H₂O)",
            caption = "Two lone pairs exert strong repulsion, compressing the bond angle to ~104.5°.",
            visibleAssets = listOf("chm02_vsepr_ben.glb")
        ),
        LessonStep(
            title = "Trigonal Planar",
            formula = "AX₃ (e.g., Boron trifluoride BF₃)",
            caption = "Three bonding pairs and no lone pairs create a flat triangle with 120° angles.",
            visibleAssets = listOf("chm02_vsepr_tri.glb")
        )
    )
)

/**
 * Module 6: Orbital Shapes (chm_3)
 */
val ORBITAL_MODULE = LessonModule(
    id = "chm_3",
    name = "Atomic Orbital Shapes",
    allAssets = listOf(
        "chm03_orb_s.glb",
        "chm03_orb_p.glb",
        "chm03_orb_d.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "s-Orbital (Spherical)",
            formula = "l = 0",
            caption = "The s-orbital is a spherical probability cloud centered on the nucleus.",
            visibleAssets = listOf("chm03_orb_s.glb")
        ),
        LessonStep(
            title = "p-Orbital (Dumbbell)",
            formula = "l = 1",
            caption = "The p-orbital consists of two lobes separated by a planar node where electron probability is zero.",
            visibleAssets = listOf("chm03_orb_p.glb")
        ),
        LessonStep(
            title = "d-Orbital (Cloverleaf)",
            formula = "l = 2",
            caption = "Most d-orbitals have four lobes and two nodal planes. They become essential for transition metals.",
            visibleAssets = listOf("chm03_orb_d.glb")
        )
    )
)

/**
 * Module 7: SN2 Reaction (chm_4)
 */
val SN2_MODULE = LessonModule(
    id = "chm_4",
    name = "SN2 Backside Attack",
    allAssets = listOf(
        "chm04_sn2_target.glb",
        "chm04_sn2_nuc.glb",
        "chm04_sn2_ts.glb",
        "chm04_sn2_product.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "The Reactants",
            formula = "Nucleophile + Substrate",
            caption = "The red oxygen nucleophile approaches the substrate. Note the bulky chlorine leaving group.",
            visibleAssets = listOf("chm04_sn2_target.glb", "chm04_sn2_nuc.glb")
        ),
        LessonStep(
            title = "The Transition State",
            formula = "Trigonal Bipyramidal Geometry",
            caption = "The nucleophile bonds as the leaving group detaches. The carbon briefly becomes planar.",
            visibleAssets = listOf("chm04_sn2_ts.glb")
        ),
        LessonStep(
            title = "The Product (Walden Inversion)",
            formula = "Inverted Stereocenter",
            caption = "The reaction causes the molecule to 'flip inside out' like an umbrella in a windstorm.",
            visibleAssets = listOf("chm04_sn2_product.glb")
        )
    )
)

/** Map subject IDs to their chemistry modules */
val CHEMISTRY_MODULES = mapOf(
    "chm_1" to STEREO_MODULE,
    "chm_2" to VSEPR_MODULE,
    "chm_3" to ORBITAL_MODULE,
    "chm_4" to SN2_MODULE
)
