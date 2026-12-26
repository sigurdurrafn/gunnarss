package com.gunnarss.kaleidoscope

/** The ways the screen is folded onto the chamber. The order matches `fold()` in [Shaders]. */
enum class Mirrors(val label: String) {
    STAR("Star"),
    TRIANGLES("Triangles"),
    HYPERBOLIC("Hyperbolic"),
    SPIRAL("Spiral"),
    FRACTAL("Fractal"),
    QUASICRYSTAL("Quasicrystal");

    fun next(): Mirrors = entries[(ordinal + 1) % entries.size]
}
