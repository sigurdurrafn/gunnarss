package com.gunnarss.kaleidoscope

class Rgb(val r: Float, val g: Float, val b: Float) {
    constructor(hex: Int) : this(
        (hex shr 16 and 0xff) / 255f,
        (hex shr 8 and 0xff) / 255f,
        (hex and 0xff) / 255f,
    )
}

/** Tiles in the sprite atlas, as drawn by the atlas shader in [Shaders]. */
private object Tiles {
    val flakes = (0..7).toList()
    val gems = (8..11).toList()
    const val FLOWER = 12
    const val STAR = 13
    const val BUBBLE = 14
    const val LEAF = 15
}

/**
 * What is inside the chamber.
 *
 * @property tiles drawn from at random, so repeats make a tile more likely
 * @property trails how much of the previous frame survives, from 0 to 1
 * @property hueDrift how fast the colors of the trails rotate
 */
enum class Theme(
    val label: String,
    val tiles: List<Int>,
    val colors: List<Rgb>,
    val center: Rgb,
    val edge: Rgb,
    val sizes: ClosedFloatingPointRange<Float>,
    val opacity: Float,
    val trails: Float,
    val hueDrift: Float,
) {
    SNOW(
        label = "Snow",
        tiles = Tiles.flakes + Tiles.flakes + Tiles.BUBBLE + Tiles.STAR,
        colors = listOf(Rgb(0xffffff), Rgb(0xd4f1ff), Rgb(0x8fd3ff), Rgb(0xb9b5ff), Rgb(0xffc9de)),
        center = Rgb(0x2f6f9f),
        edge = Rgb(0x0a1238),
        sizes = 0.07f..0.24f,
        opacity = 0.95f,
        trails = 0.4f,
        hueDrift = 0.1f,
    ),
    GLASS(
        label = "Stained glass",
        tiles = Tiles.gems + Tiles.gems + Tiles.gems + Tiles.BUBBLE + Tiles.LEAF,
        colors = listOf(Rgb(0xe0143c), Rgb(0xff9d0a), Rgb(0x0b9e6b), Rgb(0x1545d8), Rgb(0x7a1fc2), Rgb(0xffd91a)),
        center = Rgb(0xfff4d6),
        edge = Rgb(0xf2a65a),
        sizes = 0.14f..0.32f,
        opacity = 0.82f,
        trails = 0f,
        hueDrift = 0f,
    ),
    GARDEN(
        label = "Garden",
        tiles = listOf(Tiles.FLOWER, Tiles.FLOWER, Tiles.FLOWER, Tiles.LEAF, Tiles.LEAF, Tiles.BUBBLE),
        colors = listOf(Rgb(0xff5f8f), Rgb(0xffb3c7), Rgb(0xffd166), Rgb(0x3fb68b), Rgb(0xf4f1de), Rgb(0xc04cfd)),
        center = Rgb(0x1f5c4d),
        edge = Rgb(0x2a0f33),
        sizes = 0.12f..0.28f,
        opacity = 0.95f,
        trails = 0.35f,
        hueDrift = 0.05f,
    ),
    NEON(
        label = "Neon",
        tiles = Tiles.flakes + Tiles.gems + Tiles.STAR + Tiles.STAR + Tiles.BUBBLE + Tiles.BUBBLE,
        colors = listOf(Rgb(0xff1fa8), Rgb(0x16f2ff), Rgb(0xb6ff1a), Rgb(0x7b2cff), Rgb(0xff7a00)),
        center = Rgb(0x1b0638),
        edge = Rgb(0x020208),
        sizes = 0.06f..0.22f,
        opacity = 0.8f,
        trails = 1f,
        hueDrift = 1f,
    ),
    PHOTOS(
        label = "Photos",
        tiles = Tiles.gems + Tiles.BUBBLE + Tiles.BUBBLE + Tiles.STAR,
        colors = listOf(Rgb(0xffffff), Rgb(0xffe8c7), Rgb(0xcdeaff)),
        center = Rgb(0x202028),
        edge = Rgb(0x08080c),
        sizes = 0.12f..0.32f,
        opacity = 0.95f,
        trails = 0.3f,
        hueDrift = 0.2f,
    );

    /** The next theme, skipping [PHOTOS] while there are no photos to show. */
    fun next(hasPhotos: Boolean): Theme {
        val following = entries[(ordinal + 1) % entries.size]
        return if (following == PHOTOS && !hasPhotos) following.next(hasPhotos = true) else following
    }
}
