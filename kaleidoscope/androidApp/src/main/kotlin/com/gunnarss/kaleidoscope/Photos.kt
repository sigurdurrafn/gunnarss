package com.gunnarss.kaleidoscope

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import androidx.core.graphics.createBitmap
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val MAX_PHOTOS = 4
private const val CELL = 1024

/** Crops up to four photos to squares and puts them in a 2x2 grid, repeating them if there are fewer. */
suspend fun loadPhotoGrid(context: Context, uris: List<Uri>): Bitmap? = withContext(Dispatchers.IO) {
    val photos = uris.take(MAX_PHOTOS).mapNotNull { decode(context, it) }
    if (photos.isEmpty()) return@withContext null

    val grid = createBitmap(CELL * 2, CELL * 2)
    val canvas = Canvas(grid)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    repeat(4) { cell ->
        val photo = photos[cell % photos.size]
        val side = minOf(photo.width, photo.height)
        val left = (photo.width - side) / 2
        val top = (photo.height - side) / 2
        val x = cell % 2 * CELL
        val y = cell / 2 * CELL
        canvas.drawBitmap(photo, Rect(left, top, left + side, top + side), Rect(x, y, x + CELL, y + CELL), paint)
    }
    grid
}

private fun decode(context: Context, uri: Uri): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        // A hardware bitmap can't be drawn on a software canvas.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize((minOf(info.size.width, info.size.height) / CELL).coerceAtLeast(1))
    }
} catch (e: IOException) {
    Log.w("Photos", "Could not read $uri", e)
    null
}
