package dev.opencode.mobile.ui.playground

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Base64
import dev.opencode.mobile.domain.message.AttachmentKind
import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.message.MessagePart
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * Pictures the playground draws on the device instead of shipping them: made-up storefront
 * screenshots, phone screens, a design mockup and a chart. A scenario names one with a
 * `playground-picture:` placeholder as a file's data URL ([PlaygroundContent.picture]); the
 * playground repositories swap in the drawn PNG ([PlaygroundPictures.paint]) before Session Chat
 * sees it, so the scenarios stay plain data and the app carries no images.
 */
enum class PlaygroundPicture(
    val wire: String,
    val width: Int,
    val height: Int,
) {
    StorefrontLight("storefront-light", 1280, 800),
    StorefrontDark("storefront-dark", 1280, 800),
    PhoneLight("phone-light", 390, 844),
    PhoneDark("phone-dark", 390, 844),
    Mockup("mockup", 960, 600),
    Chart("chart", 960, 540),
    ;

    val isDark: Boolean get() = this == StorefrontDark || this == PhoneDark

    /** `playground-picture:storefront-dark:2`; [seed] picks the accent colour and the layout details. */
    fun placeholder(seed: Int): String = "$SCHEME$wire:$seed"

    companion object {
        const val SCHEME = "playground-picture:"

        /** The picture and seed a placeholder names; null for any other data URL. */
        fun parse(dataUrl: String): Pair<PlaygroundPicture, Int>? {
            if (!dataUrl.startsWith(SCHEME)) return null
            val fields = dataUrl.removePrefix(SCHEME).split(":")
            if (fields.size != 2) return null
            val picture = entries.firstOrNull { it.wire == fields[0] } ?: return null
            val seed = fields[1].toIntOrNull() ?: return null
            return picture to seed
        }
    }
}

/** Turns a picture into a `data:` URL. */
fun interface PlaygroundPainter {
    fun dataUrl(
        picture: PlaygroundPicture,
        seed: Int,
    ): String

    companion object {
        /** The bundled colour swatches, for JVM tests where nothing can be drawn. */
        val Swatches =
            PlaygroundPainter {
                _,
                seed,
                ->
                "data:image/png;base64," + PlaygroundImages.all[abs(seed) % PlaygroundImages.all.size]
            }
    }
}

/**
 * Paints the placeholders in messages through [painter], each picture once. The playground screen
 * model owns one for a visit, so the drawn pictures go when the playground does.
 */
class PlaygroundPictures(
    private val painter: PlaygroundPainter,
) {
    private val cache = mutableMapOf<String, String>()

    /** [messages] with every placeholder, in files and tool images, replaced by its PNG. */
    fun paint(messages: List<Message>): List<Message> {
        if (messages.none(::hasPlaceholder)) return messages
        return messages.map { message ->
            if (!hasPlaceholder(message)) return@map message
            message.copy(
                parts =
                    message.parts.map { part ->
                        when (part) {
                            is MessagePart.File -> paint(part)
                            is MessagePart.Tool -> if (part.images.isEmpty()) part else part.copy(images = part.images.map(::paint))
                            else -> part
                        }
                    },
            )
        }
    }

    fun paint(file: MessagePart.File): MessagePart.File {
        val (picture, seed) = PlaygroundPicture.parse(file.dataUrl) ?: return file
        val url = synchronized(cache) { cache.getOrPut(picture.placeholder(seed)) { painter.dataUrl(picture, seed) } }
        return file.copy(mime = "image/png", kind = AttachmentKind.Image, dataUrl = url)
    }

    private fun hasPlaceholder(message: Message): Boolean =
        message.parts.any { part ->
            when (part) {
                is MessagePart.File -> part.dataUrl.startsWith(PlaygroundPicture.SCHEME)
                is MessagePart.Tool -> part.images.any { it.dataUrl.startsWith(PlaygroundPicture.SCHEME) }
                else -> false
            }
        }
}

/** Draws each picture with flat shapes; bars stand in for text, so nothing reads as a real product. */
object PlaygroundBitmapPainter : PlaygroundPainter {
    override fun dataUrl(
        picture: PlaygroundPicture,
        seed: Int,
    ): String {
        val bitmap = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
        PictureDrawing(Canvas(bitmap), picture, seed).draw()
        val png =
            ByteArrayOutputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                stream.toByteArray()
            }
        bitmap.recycle()
        return "data:image/png;base64," + Base64.encodeToString(png, Base64.NO_WRAP)
    }
}

private class PictureDrawing(
    private val canvas: Canvas,
    private val picture: PlaygroundPicture,
    private val seed: Int,
) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val width = picture.width.toFloat()
    private val height = picture.height.toFloat()
    private val dark = picture.isDark
    private val background = if (dark) gray(0.07f) else gray(0.97f)
    private val surface = if (dark) gray(0.13f) else Color.WHITE
    private val border = if (dark) gray(0.22f) else gray(0.88f)
    private val strong = if (dark) gray(0.92f) else gray(0.12f)
    private val muted = if (dark) gray(0.42f) else gray(0.72f)
    private val accent = ACCENTS[abs(seed) % ACCENTS.size]
    private val random = SeededRandom(seed)

    fun draw() {
        when (picture) {
            PlaygroundPicture.StorefrontLight, PlaygroundPicture.StorefrontDark -> storefront()
            PlaygroundPicture.PhoneLight, PlaygroundPicture.PhoneDark -> phone()
            PlaygroundPicture.Mockup -> mockup()
            PlaygroundPicture.Chart -> chart()
        }
    }

    private fun storefront() {
        fill(0f, 0f, width, height, background)
        // Header: logo, nav, the theme toggle.
        fill(0f, 0f, width, 72f, surface)
        fill(0f, 72f, width, 1f, border)
        circle(44f, 36f, 14f, accent)
        label("acme", 66f, 46f, 22f, strong)
        repeat(4) { bar(360f + it * 110f, 30f, 72f, 12f, muted) }
        toggle(width - 96f, 22f, 56f, 28f, on = dark)
        // Hero.
        gradient(32f, 104f, width - 64f, 220f, 20f, accent, withAlpha(accent, 0.55f))
        bar(72f, 150f, 420f, 28f, withAlpha(Color.WHITE, 0.95f))
        bar(72f, 196f, 300f, 16f, withAlpha(Color.WHITE, 0.75f))
        rounded(72f, 248f, 150f, 44f, 22f, Color.WHITE)
        bar(104f, 264f, 86f, 12f, accent)
        // Product grid.
        val columns = 4
        val gap = 24f
        val top = 356f
        val cardWidth = (width - 64f - gap * (columns - 1)) / columns
        repeat(columns) { index ->
            val left = 32f + index * (cardWidth + gap)
            val cardHeight = height - top - 32f
            rounded(left, top, cardWidth, cardHeight, 16f, surface, stroke = border)
            val tint = withAlpha(ACCENTS[(abs(seed) + index + 1) % ACCENTS.size], if (dark) 0.45f else 0.3f)
            rounded(left + 16f, top + 16f, cardWidth - 32f, cardHeight * 0.55f, 12f, tint)
            bar(left + 16f, top + cardHeight * 0.55f + 36f, (cardWidth - 32f) * random.unit(0.5f, 0.9f), 14f, strong)
            bar(left + 16f, top + cardHeight * 0.55f + 62f, (cardWidth - 32f) * random.unit(0.3f, 0.6f), 12f, muted)
            bar(left + 16f, top + cardHeight - 40f, 64f, 16f, accent)
        }
    }

    private fun phone() {
        fill(0f, 0f, width, height, background)
        // Status bar and a title bar with the toggle.
        bar(28f, 18f, 44f, 12f, strong)
        bar(width - 76f, 18f, 48f, 12f, strong)
        label("acme", 24f, 86f, 28f, strong)
        toggle(width - 80f, 62f, 56f, 28f, on = dark)
        // Product photo, title, price and the card form below.
        gradient(24f, 120f, width - 48f, 280f, 24f, accent, withAlpha(accent, 0.4f))
        circle(width / 2f, 260f, 64f, withAlpha(Color.WHITE, 0.35f))
        bar(24f, 424f, 240f, 22f, strong)
        bar(24f, 458f, 120f, 16f, accent)
        var y = 500f
        listOf(180f, 120f, 90f).forEach { lineWidth ->
            rounded(24f, y, width - 48f, 56f, 12f, surface, stroke = border)
            bar(40f, y + 22f, lineWidth, 12f, muted)
            y += 68f
        }
        rounded(24f, height - 104f, width - 48f, 56f, 28f, accent)
        bar(width / 2f - 50f, height - 82f, 100f, 12f, Color.WHITE)
    }

    private fun mockup() {
        fill(0f, 0f, width, height, gray(0.93f))
        // Two header variants, light over dark, with the toggle called out.
        listOf(false, true).forEachIndexed { index, darkVariant ->
            val left = 60f
            val top = 70f + index * 250f
            val frameWidth = width - 120f
            val frameHeight = 190f
            val middle = top + frameHeight / 2f
            val variantStrong = if (darkVariant) gray(0.92f) else gray(0.12f)
            rounded(left, top, frameWidth, frameHeight, 18f, if (darkVariant) gray(0.12f) else Color.WHITE, stroke = gray(0.8f))
            circle(left + 48f, middle, 18f, accent)
            label(if (darkVariant) "Dark" else "Light", left + 80f, middle + 10f, 26f, variantStrong)
            repeat(3) { bar(left + 260f + it * 100f, middle - 6f, 70f, 12f, withAlpha(variantStrong, 0.35f)) }
            val toggleLeft = left + frameWidth - 120f
            toggle(toggleLeft, middle - 20f, 80f, 40f, on = darkVariant)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = accent
            paint.pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
            canvas.drawRect(toggleLeft - 14f, middle - 34f, toggleLeft + 94f, middle + 34f, paint)
            paint.pathEffect = null
            paint.style = Paint.Style.FILL
        }
        label("Header · theme toggle", 60f, 46f, 22f, gray(0.35f))
    }

    private fun chart() {
        fill(0f, 0f, width, height, surface)
        label("CSS per page (kB)", 48f, 54f, 24f, strong)
        val left = 72f
        val top = 96f
        val plotWidth = width - 120f
        val plotHeight = height - 160f
        for (line in 0..4) fill(left, top + plotHeight * line / 4f, plotWidth, 1f, border)
        val groups = 8
        val slot = plotWidth / groups
        val before = gray(0.62f)
        repeat(groups) { group ->
            val old = random.unit(0.45f, 0.95f)
            val new = old * random.unit(0.55f, 0.85f)
            val x = left + group * slot + slot * 0.18f
            val barWidth = slot * 0.3f
            rounded(x, top + plotHeight * (1 - old), barWidth, plotHeight * old, 6f, before)
            rounded(x + barWidth + 6f, top + plotHeight * (1 - new), barWidth, plotHeight * new, 6f, accent)
        }
        rounded(width - 260f, 34f, 18f, 18f, 4f, before)
        label("before", width - 234f, 50f, 18f, strong)
        rounded(width - 150f, 34f, 18f, 18f, 4f, accent)
        label("after", width - 124f, 50f, 18f, strong)
    }

    private fun fill(
        left: Float,
        top: Float,
        rectWidth: Float,
        rectHeight: Float,
        color: Int,
    ) {
        paint.color = color
        canvas.drawRect(left, top, left + rectWidth, top + rectHeight, paint)
    }

    private fun rounded(
        left: Float,
        top: Float,
        rectWidth: Float,
        rectHeight: Float,
        radius: Float,
        color: Int,
        stroke: Int? = null,
    ) {
        val rect = RectF(left, top, left + rectWidth, top + rectHeight)
        paint.color = color
        canvas.drawRoundRect(rect, radius, radius, paint)
        if (stroke != null) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = stroke
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.FILL
        }
    }

    /** A text stand-in: a fully rounded bar. */
    private fun bar(
        left: Float,
        top: Float,
        barWidth: Float,
        barHeight: Float,
        color: Int,
    ) = rounded(left, top, barWidth, barHeight, barHeight / 2f, color)

    private fun circle(
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
    ) {
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun toggle(
        left: Float,
        top: Float,
        toggleWidth: Float,
        toggleHeight: Float,
        on: Boolean,
    ) {
        rounded(left, top, toggleWidth, toggleHeight, toggleHeight / 2f, if (on) accent else gray(0.8f))
        val knob = toggleHeight / 2f - 3f
        circle(if (on) left + toggleWidth - knob - 3f else left + knob + 3f, top + toggleHeight / 2f, knob, Color.WHITE)
    }

    private fun gradient(
        left: Float,
        top: Float,
        rectWidth: Float,
        rectHeight: Float,
        radius: Float,
        from: Int,
        to: Int,
    ) {
        paint.shader = LinearGradient(left, top, left + rectWidth, top + rectHeight, from, to, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(left, top, left + rectWidth, top + rectHeight), radius, radius, paint)
        paint.shader = null
    }

    /** [baseline] is the text's baseline, as Canvas draws it. */
    private fun label(
        text: String,
        left: Float,
        baseline: Float,
        size: Float,
        color: Int,
    ) {
        paint.color = color
        paint.textSize = size
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(text, left, baseline, paint)
    }

    private companion object {
        val ACCENTS =
            intArrayOf(
                Color.rgb(20, 184, 166),
                Color.rgb(245, 158, 11),
                Color.rgb(139, 92, 246),
                Color.rgb(244, 63, 94),
                Color.rgb(14, 165, 233),
            )

        fun gray(level: Float): Int = Color.rgb((level * 255).toInt(), (level * 255).toInt(), (level * 255).toInt())

        fun withAlpha(
            color: Int,
            alpha: Float,
        ): Int = Color.argb((alpha * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
    }
}

/** A small deterministic generator, so a seed draws the same picture every time. */
private class SeededRandom(
    seed: Int,
) {
    private var state: Long = seed.toLong() * 2_654_435_761L + 97L

    /** A value between [low] and [high]. */
    fun unit(
        low: Float,
        high: Float,
    ): Float {
        state = state * 6_364_136_223_846_793_005L + 1_442_695_040_888_963_407L
        val fraction = ((state ushr 33) % 10_000L).toFloat() / 10_000f
        return low + (high - low) * fraction
    }
}
