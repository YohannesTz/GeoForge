package com.github.yohannestz.geoforge.map

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

/**
 * Colour filters applied to raster tiles. They give the free OSM tiles a calm "clean" look,
 * and a dark-mode variant (invert + 180° hue rotation keeps water blue and parks green).
 */
object TileFilters {

    private val HUE_180 = ColorMatrix(
        floatArrayOf(
            -0.574f, 1.430f, 0.144f, 0f, 0f,
            0.426f, 0.430f, 0.144f, 0f, 0f,
            0.426f, 1.430f, -0.856f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    )

    val cleanLight: ColorMatrixColorFilter = ColorMatrixColorFilter(
        ColorMatrix().apply {
            setSaturation(0.45f)
            postConcat(scale(1.03f, offset = 6f))
        }
    )

    val cleanDark: ColorMatrixColorFilter = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            )
        ).apply {
            postConcat(HUE_180)
            postConcat(ColorMatrix().apply { setSaturation(0.35f) })
            postConcat(scale(0.82f, offset = 4f))
        }
    )

    private fun scale(factor: Float, offset: Float) = ColorMatrix(
        floatArrayOf(
            factor, 0f, 0f, 0f, offset,
            0f, factor, 0f, 0f, offset,
            0f, 0f, factor, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        )
    )
}
