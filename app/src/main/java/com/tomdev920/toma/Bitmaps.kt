package com.tomdev920.toma

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * The two assets that used to be decoded again for every bubble and every chat open.
 * Decoded once, kept for the life of the process, and never recycled while views may still
 * draw them - the heap on a low-end phone is 256MB and re-decoding on the main thread is
 * what made opening the chat stutter.
 */
object Bitmaps {
    private var faceBmp: Bitmap? = null
    private var easelBmp: Bitmap? = null
    private var faceTried = false
    private var easelTried = false

    fun face(ctx: Context): Bitmap? {
        if (!faceTried) {
            faceTried = true
            faceBmp = load(ctx, "face.png")
        }
        return faceBmp
    }

    fun easel(ctx: Context): Bitmap? {
        if (!easelTried) {
            easelTried = true
            easelBmp = load(ctx, "easel.png")
        }
        return easelBmp
    }

    private fun load(ctx: Context, name: String): Bitmap? = try {
        ctx.assets.open(name).use { BitmapFactory.decodeStream(it) }
    } catch (t: Throwable) {
        null
    }
}
