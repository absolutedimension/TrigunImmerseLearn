package com.example.spatial

val BIO02_MODULE = LessonModule(
    id = "bio_2",
    name = "DNA Replication",
    allAssets = listOf(
        "bio02_dna_helix.glb",
        "bio02_dna_unzipped.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "Double Helix Structure",
            formula = "A=T, C≡G",
            caption = "DNA is a double helix formed by base pairs attached to a sugar-phosphate backbone.",
            visibleAssets = listOf("bio02_dna_helix.glb")
        ),
        LessonStep(
            title = "Helicase Unzipping",
            formula = "Breaking Hydrogen Bonds",
            caption = "The helicase enzyme unwinds the double helix, separating the two strands to create a replication fork.",
            visibleAssets = listOf("bio02_dna_unzipped.glb")
        )
    )
)

val BIO03_MODULE = LessonModule(
    id = "bio_3",
    name = "Mitosis: Cell Division",
    allAssets = listOf(
        "bio03_prophase.glb",
        "bio03_metaphase.glb",
        "bio03_anaphase.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "Prophase",
            formula = "Chromatin Condenses",
            caption = "Chromatin condenses into visible chromosomes, and the nuclear envelope begins to break down.",
            visibleAssets = listOf("bio03_prophase.glb")
        ),
        LessonStep(
            title = "Metaphase",
            formula = "Equatorial Alignment",
            caption = "Chromosomes align perfectly along the cell equator, attached to spindle fibers from opposite poles.",
            visibleAssets = listOf("bio03_metaphase.glb")
        ),
        LessonStep(
            title = "Anaphase",
            formula = "Sister Chromatids Separate",
            caption = "The spindle fibers pull sister chromatids apart toward opposite poles, elongating the cell.",
            visibleAssets = listOf("bio03_anaphase.glb")
        )
    )
)

val BIO04_MODULE = LessonModule(
    id = "bio_4",
    name = "Human Heart Circulation",
    allAssets = listOf(
        "bio04_heart.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "Chambers & Blood Flow",
            formula = "Double Circulation",
            caption = "Deoxygenated blood enters the right atrium, goes to the lungs, then oxygenated blood returns to the left atrium before being pumped to the body.",
            visibleAssets = listOf("bio04_heart.glb")
        )
    )
)

val BIO05_MODULE = LessonModule(
    id = "bio_5",
    name = "Neuron & Action Potential",
    allAssets = listOf(
        "bio05_neuron.glb"
    ),
    steps = listOf(
        LessonStep(
            title = "Neuron Structure",
            formula = "Soma, Axon, Dendrites",
            caption = "The neuron receives signals through dendrites and transmits electrical impulses down the axon.",
            visibleAssets = listOf("bio05_neuron.glb")
        ),
        LessonStep(
            title = "Action Potential Propagation",
            formula = "Saltatory Conduction",
            caption = "In myelinated axons, the electrical signal jumps quickly between the Nodes of Ranvier, drastically increasing conduction speed.",
            visibleAssets = listOf("bio05_neuron.glb")
        )
    )
)

val BIOLOGY_LESSON_MODULES = mapOf(
    "bio_2" to BIO02_MODULE,
    "bio_3" to BIO03_MODULE,
    "bio_4" to BIO04_MODULE,
    "bio_5" to BIO05_MODULE
)
