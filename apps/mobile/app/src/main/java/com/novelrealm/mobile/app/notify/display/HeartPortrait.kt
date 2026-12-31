package com.novelrealm.mobile.app.notify.display

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import coil3.size.Precision
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.image.softwareImage
import com.novelrealm.mobile.core.data.inbox.actorsOf
import com.novelrealm.mobile.core.data.inbox.heartKinds
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.designsystem.avatar.INITIAL_SCALE
import com.novelrealm.mobile.core.designsystem.avatar.avatarBackground
import com.novelrealm.mobile.core.designsystem.avatar.avatarInitial
import com.novelrealm.mobile.core.designsystem.social.NrNoticeBadge
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.colorKey
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull

private const val PORTRAIT_WAIT_MS = 2_000L

/** The shade takes a bitmap. Keep the same portrait, initial and corner mark as the bell even without the network. */
internal suspend fun Context.heartPortrait(notice: SocialNoticeResponse): Bitmap? {
    val actor = notice.takeIf { it.noticeKind in heartKinds && !it.actorDeleted }
        ?.let { actorsOf(listOf(it)).firstOrNull() } ?: return null
    val density = resources.displayMetrics.density
    val size = NrNoticeBadge.portrait.value * density
    val edge = size + NrNoticeBadge.offset.value * density
    val picture = resolveImageUrl(actor.avatarUrl)?.let { url ->
        withTimeoutOrNull(PORTRAIT_WAIT_MS) { softwareImage(url, size.roundToInt(), Precision.EXACT) }
    }

    val pixels = ceil(edge).toInt()
    val image = createBitmap(pixels, pixels)
    val canvas = Canvas(image)

    canvas.portrait(actor, picture, size)
    canvas.badge(edge, density)

    return image
}

private fun Canvas.portrait(actor: AvatarIdentity, picture: Bitmap?, size: Float) {
    val radius = size / 2
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    paint.color = avatarBackground(actor.colorKey).toArgb()
    drawCircle(radius, radius, radius, paint)

    if (picture != null) {
        val scale = size / minOf(picture.width, picture.height)
        val crop = Matrix().apply {
            setScale(scale, scale)
            postTranslate((size - picture.width * scale) / 2, (size - picture.height * scale) / 2)
        }

        paint.shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(crop)
        }

        drawCircle(radius, radius, radius, paint)
    } else {
        paint.color = NrSharedTokens.Light.onMedia.toArgb()
        paint.textSize = size * INITIAL_SCALE
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        drawText(avatarInitial(actor.pseudo), radius, radius - (paint.ascent() + paint.descent()) / 2, paint)
    }
}

private fun Canvas.badge(edge: Float, density: Float) {
    val (heart, fill) = NrNoticeBadge.heart
    val radius = NrNoticeBadge.diameter.value * density / 2
    val center = edge - radius
    val glyph = NrNoticeBadge.glyph.value * density
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    drawCircle(center, center, radius + NrNoticeBadge.ring.value * density, paint)
    paint.xfermode = null
    paint.color = fill.toArgb()
    drawCircle(center, center, radius, paint)
    paint.color = NrSharedTokens.Light.onMedia.toArgb()

    withTranslation(center - glyph / 2, center - glyph / 2) {
        withScale(glyph / heart.viewportWidth, glyph / heart.viewportHeight) {
            heart.root.filterIsInstance<VectorPath>().forEach { node ->
                drawPath(PathParser().addPathNodes(node.pathData).toPath().asAndroidPath(), paint)
            }
        }
    }
}
