package com.novelrealm.mobile.core.carddraw.frame

import android.graphics.Canvas
import android.graphics.Path
import com.novelrealm.mobile.core.carddraw.composition.layout.MAT_EDGE
import com.novelrealm.mobile.core.carddraw.matter.FULL_GRAIN
import com.novelrealm.mobile.core.carddraw.matter.grain
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.carddraw.stroke.outline
import com.novelrealm.mobile.core.data.card.recipe.CardRatio

private const val QUARTER = 90f

internal fun Canvas.paper(color: Int) {
    drawRect(0f, 0f, CardPress.WIDTH, CardRatio.STORY.height.toFloat(), fill(color))
    grain(this, FULL_GRAIN)
}

internal fun CardBox.notch(radius: Float) = Path().apply {
    moveTo(left + radius, top)
    lineTo(right - radius, top)
    corner(right, top, radius, 2 * QUARTER)
    lineTo(right, bottom - radius)
    corner(right, bottom, radius, -QUARTER)
    lineTo(left + radius, bottom)
    corner(left, bottom, radius, 0f)
    lineTo(left, top + radius)
    corner(left, top, radius, QUARTER)
    close()
}

private fun Path.corner(x: Float, y: Float, radius: Float, start: Float) {
    arcTo(x - radius, y - radius, x + radius, y + radius, start, -QUARTER, false)
}

internal fun lineFrame(canvas: Canvas, area: CardBox, color: Int, mini: Boolean) {
    val paint = outline(fade(color, 0.85), if (mini) 7f else 3.5f)
    canvas.drawRect(area.left, area.top, area.right, area.bottom, paint)
}

internal fun mountEdge(canvas: Canvas, height: Float, color: Int) {
    val width = CardPress.WIDTH
    val paper = fill(color)
    val shadow = outline(0x47000000, 3f)
    canvas.drawRect(0f, 0f, width, MAT_EDGE, paper)
    canvas.drawRect(0f, height - MAT_EDGE, width, height, paper)
    canvas.drawRect(0f, 0f, MAT_EDGE, height, paper)
    canvas.drawRect(width - MAT_EDGE, 0f, width, height, paper)
    canvas.drawRect(MAT_EDGE, MAT_EDGE, width - MAT_EDGE, height - MAT_EDGE, shadow)
}
