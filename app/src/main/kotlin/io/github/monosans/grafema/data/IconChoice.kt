package io.github.monosans.grafema.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.core.graphics.get
import androidx.core.graphics.scale
import androidx.core.util.component1
import androidx.core.util.component2
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * The icon the user has chosen for a single app. With nothing set it is the app's own, whatever
 * the others have.
 *
 * @property pack Package of the icon pack that has the [drawable].
 * @property picture An image of the user's, in Base64. As a part of the settings it goes along with
 * them to another device.
 */
@Serializable
data class IconChoice(
    val pack: String? = null,
    val drawable: String? = null,
    val picture: String? = null
)

/** Null for something that is no image. One from a file edited by hand may be of any size. */
fun bitmapOf(picture: String): Bitmap? = try {
    val bytes = Base64.getDecoder().decode(picture)
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    options.inSampleSize = maxOf(options.outWidth, options.outHeight) / PICTURE_SIZE
    options.inJustDecodeBounds = false
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
} catch (_: IllegalArgumentException) {
    null
}

/**
 * The image at [uri] as an [IconChoice.picture], or null. It gets the size of an icon and loses what
 * the icon wouldn't show anyway.
 */
suspend fun Context.readPicture(uri: Uri): String? = withContext(Dispatchers.IO) {
    try {
        val image =
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) {
                    decoder,
                    info,
                    _
                ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val size =
                    info.size.run {
                        val scale = PICTURE_SIZE / minOf(width, height).toFloat()
                        val most = LONGEST_SIDE / maxOf(width, height).toFloat()
                        shrunkBy(minOf(scale, most))
                    }
                decoder.setTargetSize(size.width, size.height)
            }
        val picture =
            if (image.hasOutline) {
                val size = Size(image.width, image.height)
                val (width, height) =
                    size.shrunkBy(PICTURE_SIZE / maxOf(image.width, image.height).toFloat())
                image.scale(width, height)
            } else {
                image.croppedTo(minOf(image.width, image.height, PICTURE_SIZE))
            }
        val bytes = ByteArrayOutputStream()
        picture.compress(pictureFormat, PICTURE_QUALITY, bytes)
        Base64.getEncoder().encodeToString(bytes.toByteArray())
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        // From the app the image is in, whatever goes wrong there.
        null
    }
}

/** The same proportions in another size, unless that is larger. */
private fun Size.shrunkBy(scale: Float): Size {
    val least = scale.coerceAtMost(1f)
    return Size(
        (width * least).roundToInt().coerceAtLeast(1),
        (height * least).roundToInt().coerceAtLeast(1)
    )
}

/** Whether it has an outline of its own, so that nothing needs to be cut off. */
val Bitmap.hasOutline: Boolean
    get() = hasAlpha() && listOf(0, width - 1).any { x ->
        listOf(0, height - 1).any { y -> get(x, y) ushr ALPHA_SHIFT < OPAQUE }
    }

/** The middle of it in this [size]. */
fun Bitmap.croppedTo(size: Int): Bitmap {
    val side = minOf(width, height)
    val square = Bitmap.createBitmap(this, (width - side) / 2, (height - side) / 2, side, side)
    return square.scale(size, size)
}

@Suppress("DEPRECATION")
private val pictureFormat =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Bitmap.CompressFormat.WEBP_LOSSY
    } else {
        Bitmap.CompressFormat.WEBP
    }

/** In pixels. As large as the largest icons on a dense screen. */
private const val PICTURE_SIZE = 256
private const val PICTURE_QUALITY = 90

/** Of an image while it is read, in pixels. */
private const val LONGEST_SIDE = 4096

/** Of an [IconChoice.picture]. None that [readPicture] makes is as long. */
const val LONGEST_PICTURE = 256 * 1024

private const val ALPHA_SHIFT = 24
private const val OPAQUE = 0xFF
