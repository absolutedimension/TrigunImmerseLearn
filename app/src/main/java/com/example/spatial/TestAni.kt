package com.example.spatial
import com.meta.spatial.core.*
import com.meta.spatial.toolkit.*

fun testAni(e: Entity) {
    e.setComponent(Animated(System.currentTimeMillis()))
}
