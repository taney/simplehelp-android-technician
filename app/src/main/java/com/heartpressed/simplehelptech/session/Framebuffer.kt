package com.heartpressed.simplehelptech.session

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.heartpressed.simplehelptech.protocol.RemoteDisplay
import com.heartpressed.simplehelptech.protocol.ScreenTile

class Framebuffer {
    var width: Int = 0
        private set
    var height: Int = 0
        private set
    var bitmap: Bitmap? = null
        private set
    var generation: Int = 0
        private set

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun resize(width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        if (this.width == w && this.height == h && bitmap != null) return
        this.width = w
        this.height = h
        bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(0xFF10141C.toInt())
        }
        generation++
    }

    fun draw(tile: ScreenTile, display: RemoteDisplay) {
        val target = bitmap ?: return
        val decoded = BitmapFactory.decodeByteArray(tile.pngData, 0, tile.pngData.size) ?: return
        val scale = display.scaleFactor.coerceAtLeast(0.01)
        val destW = (decoded.width / scale).toFloat()
        val destH = (decoded.height / scale).toFloat()
        val left = (tile.x - display.logicalBounds.x).toFloat()
        val top = (tile.y - display.logicalBounds.y).toFloat()
        val canvas = Canvas(target)
        val src = Rect(0, 0, decoded.width, decoded.height)
        val dst = RectF(left, top, left + destW, top + destH)
        canvas.save()
        canvas.clipRect(0, 0, width, height)
        canvas.drawBitmap(decoded, src, dst, paint)
        canvas.restore()
        decoded.recycle()
        generation++
    }

    fun copyBitmap(): Bitmap? {
        val source = bitmap ?: return null
        return source.copy(Bitmap.Config.ARGB_8888, false)
    }
}
