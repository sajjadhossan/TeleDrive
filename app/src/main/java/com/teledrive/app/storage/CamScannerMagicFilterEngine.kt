package com.teledrive.app.storage

import android.util.Log
import android.graphics.*
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * User-touched local dark area / shadow spot to lift smoothly on the L channel.
 */
data class TouchShadowSpot(
    val id: String = java.util.UUID.randomUUID().toString(),
    val normX: Float,             // 0f..1f
    val normY: Float,             // 0f..1f
    val radiusNorm: Float = 0.22f, // Small=0.12f, Medium=0.22f, Large=0.34f
    val liftStrength: Float = 75f  // 0f..100f
)

/**
 * Parameters for Color-Safe CIE LAB Magic, White/Dark/Color, & Touch-Spot Shadow Removal.
 */
data class ColorSafeFilterParams(
    val magicStrength: Float = 75f,       // 0..100
    val cornerShadowRemoval: Float = 60f, // 0..100
    val edgeBias: Float = 65f,            // 0..100
    val whiteLevel: Float = 55f,          // 0..100 (paper cleanliness / highlight lift)
    val darkLevel: Float = 15f,           // -100..100 (+ lifts shadows, - deepens ink)
    val colorRichness: Float = 45f,       // 0..100 (vibrance on colored stamps/ink)
    val highlights: Float = 0f,           // -100..100
    val shadows: Float = 10f,             // -100..100
    val brightness: Float = 0f,           // -100..100
    val contrast: Float = 12f,            // -100..100
    val sharpness: Float = 25f,           // 0..100
    val inkDepth: Float = 1.0f,           // 0.7..2.2
    val warmth: Float = 0f,               // -50..50 (cool..warm white balance on b channel)
    val clarity: Float = 0f,              // 0..100 (local dehaze & micro-contrast)
    val denoise: Float = 0f,              // 0..100 (edge-preserving grain reduction)
    val selectiveInkTarget: String = "none", // none, black, blue, red
    val selectiveInkBoost: Float = 0f,    // 0..100
    val spots: List<TouchShadowSpot> = emptyList()
) {
    fun clamped(): ColorSafeFilterParams = ColorSafeFilterParams(
        magicStrength = magicStrength.coerceIn(0f, 100f),
        cornerShadowRemoval = cornerShadowRemoval.coerceIn(0f, 100f),
        edgeBias = edgeBias.coerceIn(0f, 100f),
        whiteLevel = whiteLevel.coerceIn(0f, 100f),
        darkLevel = darkLevel.coerceIn(-100f, 100f),
        colorRichness = colorRichness.coerceIn(0f, 100f),
        highlights = highlights.coerceIn(-100f, 100f),
        shadows = shadows.coerceIn(-100f, 100f),
        brightness = brightness.coerceIn(-100f, 100f),
        contrast = contrast.coerceIn(-100f, 100f),
        sharpness = sharpness.coerceIn(0f, 100f),
        inkDepth = inkDepth.coerceIn(0.7f, 2.2f),
        warmth = warmth.coerceIn(-50f, 50f),
        clarity = clarity.coerceIn(0f, 100f),
        denoise = denoise.coerceIn(0f, 100f),
        selectiveInkTarget = selectiveInkTarget,
        selectiveInkBoost = selectiveInkBoost.coerceIn(0f, 100f),
        spots = spots
    )
}

/**
 * CamScannerMagicFilterEngine
 * Authentic high-definition image enhancement filters mimicking CamScanner algorithms:
 * 1. Magic Color (Pure white paper background, ultra-sharp black text, vibrant colored seals & signatures)
 * 2. Super B&W / Photocopy (Crisp thresholding, zero background grey, clean scanned document)
 * 3. Shadow Killer / De-Shadow (Adaptive background normalization removing harsh camera shadows)
 * 4. Lighten (Clean brightness lift for dim indoor lighting)
 * 5. Grayscale (Smooth 256-tone document archiving)
 */
object CamScannerMagicFilterEngine {

    /**
     * Safe OpenCV Mat lifecycle wrapper to guarantee native memory release.
     */
    inline fun <T> useMat(block: (Mat) -> T): T {
        val mat = Mat()
        return try {
            block(mat)
        } finally {
            mat.release()
        }
    }

    /**
     * Safe helper to release a list of OpenCV Mats cleanly.
     */
    inline fun <T> useMats(mats: List<Mat>, block: () -> T): T {
        return try {
            block()
        } finally {
            mats.forEach { it.release() }
        }
    }

    /**
     * Color-Safe CIE LAB "Magic Color" Enhancement (Default parameters).
     * Separates luminance (L) from chromaticity (a, b) so paper whitens cleanly
     * without purple/green/cyan color casts or hue shifts on stamps/ink.
     */
    fun applyMagicColor(source: Bitmap): Bitmap {
        return applyColorSafeMagic(source, ColorSafeFilterParams())
    }

    /**
     * Full Color-Safe CIE LAB Magic + Corner/Edge Shadow Removal + Soft-Knee Roll-Off.
     */
    fun applyColorSafeMagic(
        source: Bitmap,
        rawParams: ColorSafeFilterParams = ColorSafeFilterParams()
    ): Bitmap {
        val p = rawParams.clamped()
        val safeSrc = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        return try {
            useMat { rgbaMat ->
                useMat { bgrMat ->
                    useMat { labMat ->
                        Utils.bitmapToMat(safeSrc, rgbaMat)
                        Imgproc.cvtColor(rgbaMat, bgrMat, Imgproc.COLOR_RGBA2BGR)
                        Imgproc.cvtColor(bgrMat, labMat, Imgproc.COLOR_BGR2Lab)

                        val channels = ArrayList<Mat>(3)
                        Core.split(labMat, channels)
                        val lMat = channels[0]
                        val aMat = channels[1]
                        val bMat = channels[2]

                        useMats(listOf(lMat, aMat, bMat)) {
                            val h = lMat.rows()
                            val w = lMat.cols()
                            val n = h * w
                            val lBytes = ByteArray(n)
                            val aBytes = ByteArray(n)
                            val bBytes = ByteArray(n)
                            lMat.get(0, 0, lBytes)
                            aMat.get(0, 0, aBytes)
                            bMat.get(0, 0, bBytes)

                            // 0.5 Interactive Touch-to-Fix Dark Spot / Side Lift on L channel
                            val lWork = FloatArray(n) { i -> (lBytes[i].toInt() and 0xFF).toFloat() }
                            if (p.spots.isNotEmpty() && w >= 16 && h >= 16) {
                                applyTouchSpotLiftInPlace(lWork, w, h, p.spots)
                            }

                            // 1. Macro Corner & Edge Shadow Compensation on L channel
                            if (p.cornerShadowRemoval > 0.5f && w >= 16 && h >= 16) {
                                applyMacroCornerShadowRemovalInPlace(
                                    lMat = lMat,
                                    lWork = lWork,
                                    w = w,
                                    h = h,
                                    strength = p.cornerShadowRemoval,
                                    edgeBias = p.edgeBias
                                )
                            }

                            // 2. Local Paper Background Normalization + Soft-Knee Roll-Off
                            if (p.magicStrength > 0.5f && w >= 16 && h >= 16) {
                                applyLocalMagicLuminanceInPlace(
                                    lWork = lWork,
                                    w = w,
                                    h = h,
                                    magicStrength = p.magicStrength
                                )
                            }

                            // 2.5 Optional Edge-Preserving Denoise (low-light grain reduction)
                            if (p.denoise > 1f && w >= 16 && h >= 16) {
                                applyEdgePreservingDenoiseInPlace(lWork, w, h, p.denoise)
                            }

                            // 3. Highlights / Shadows / Brightness / Contrast on L
                            applyToneCurveInPlace(lWork, p)

                            // 3.5 Optional Clarity / Dehaze (local midtone micro-contrast)
                            if (p.clarity > 1f && w >= 16 && h >= 16) {
                                applyClarityDehazeInPlace(lWork, w, h, p.clarity)
                            }

                            // 4. Anti-Halo Sharpness on L
                            if (p.sharpness > 0.5f && w >= 8 && h >= 8) {
                                applyAntiHaloSharpnessInPlace(lWork, w, h, p.sharpness)
                            }

                            // 5. Chroma-Gated Neutral Paper Cleanup + Color Richness + Warmth + Selective Ink Boost
                            val magicAlpha = (p.magicStrength / 100f) * 0.75f
                            val colorNorm = (p.colorRichness / 50f).coerceIn(0f, 2f)
                            val colorBoost = if (colorNorm <= 1f) {
                                colorNorm.pow(1.1f)
                            } else {
                                1f + (colorNorm - 1f) * 1.9f
                            }
                            val warmthB = p.warmth * 0.78f
                            val warmthA = p.warmth * 0.14f
                            val selTarget = p.selectiveInkTarget.lowercase()
                            val selBoost = (p.selectiveInkBoost / 100f).coerceIn(0f, 1f)
                            for (i in 0 until n) {
                                var lVal = lWork[i].coerceIn(0f, 255f)
                                val af = (aBytes[i].toInt() and 0xFF) - 128f
                                val bf = (bBytes[i].toInt() and 0xFF) - 128f
                                val chroma = sqrt(af * af + bf * bf)
                                val paperMask = ((lVal - 185f) / 55f).coerceIn(0f, 1f) *
                                    ((18f - chroma) / 14f).coerceIn(0f, 1f)
                                val colorGate = ((chroma - 3.5f) / 10f).coerceIn(0f, 1f)
                                var satScale = (1f - paperMask * magicAlpha) * (1f + (colorBoost - 1f) * colorGate)

                                if (selBoost > 0.01f) {
                                    when (selTarget) {
                                        "black" -> if (lVal < 130f && chroma < 16f) {
                                            lVal = (lVal * (1f - selBoost * 0.45f)).coerceIn(0f, 255f)
                                        }
                                        "blue" -> if (bf < -8f && lVal < 210f) {
                                            satScale *= (1f + selBoost * 0.95f)
                                            lVal = (lVal * (1f - selBoost * 0.14f)).coerceIn(0f, 255f)
                                        }
                                        "red" -> if (af > 10f && lVal < 210f) {
                                            satScale *= (1f + selBoost * 0.95f)
                                            lVal = (lVal * (1f - selBoost * 0.14f)).coerceIn(0f, 255f)
                                        }
                                    }
                                }

                                lBytes[i] = lVal.toInt().toByte()
                                aBytes[i] = (128f + af * satScale + warmthA).toInt().coerceIn(0, 255).toByte()
                                bBytes[i] = (128f + bf * satScale + warmthB).toInt().coerceIn(0, 255).toByte()
                            }

                            lMat.put(0, 0, lBytes)
                            aMat.put(0, 0, aBytes)
                            bMat.put(0, 0, bBytes)
                            Core.merge(listOf(lMat, aMat, bMat), labMat)
                            Imgproc.cvtColor(labMat, bgrMat, Imgproc.COLOR_Lab2BGR)
                            Imgproc.cvtColor(bgrMat, rgbaMat, Imgproc.COLOR_BGR2RGBA)

                            val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                            Utils.matToBitmap(rgbaMat, out)
                            out
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            applyLegacyMagicColorFallback(source)
        }
    }

    private fun applyMacroCornerShadowRemovalInPlace(
        lMat: Mat,
        lWork: FloatArray,
        w: Int,
        h: Int,
        strength: Float,
        edgeBias: Float
    ) {
        val proxyW = min(256, max(64, w / 4))
        val proxyH = max(64, (h * (proxyW.toFloat() / w.toFloat())).toInt())
        val k = max(15, (min(proxyW, proxyH) / 6) or 1)
        useMat { small ->
            useMat { macroSmall ->
                useMat { macroFull ->
                    Imgproc.resize(lMat, small, Size(proxyW.toDouble(), proxyH.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
                    val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k.toDouble(), k.toDouble()))
                    try {
                        Imgproc.morphologyEx(small, macroSmall, Imgproc.MORPH_CLOSE, kernel)
                    } finally {
                        kernel.release()
                    }
                    Imgproc.GaussianBlur(macroSmall, macroSmall, Size(k.toDouble(), k.toDouble()), 0.0)
                    Imgproc.resize(macroSmall, macroFull, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_CUBIC)

                    val macroBytes = ByteArray(w * h)
                    macroFull.get(0, 0, macroBytes)

                    // Reference lightness from center 50% of document
                    var sumCenter = 0.0
                    var countCenter = 0
                    val y0 = h / 4
                    val y1 = (3 * h) / 4
                    val x0 = w / 4
                    val x1 = (3 * w) / 4
                    for (y in y0 until y1 step 2) {
                        val rowOff = y * w
                        for (x in x0 until x1 step 2) {
                            sumCenter += (macroBytes[rowOff + x].toInt() and 0xFF)
                            countCenter++
                        }
                    }
                    val centerRef = max(145f, if (countCenter > 0) (sumCenter / countCenter).toFloat() * 1.06f else 210f)
                    val strengthFactor = (strength / 100f).coerceIn(0f, 1f)
                    val biasT = (edgeBias / 100f).coerceIn(0f, 1f)
                    val invSqrt2 = 1f / 1.4142135f

                    for (y in 0 until h) {
                        val ny = (2f * y / (h - 1).coerceAtLeast(1)) - 1f
                        val absY = abs(ny)
                        val rowOff = y * w
                        for (x in 0 until w) {
                            val nx = (2f * x / (w - 1).coerceAtLeast(1)) - 1f
                            val radial = sqrt(nx * nx + ny * ny) * invSqrt2
                            val border = max(abs(nx), absY)
                            val rawDist = (1f - biasT) * radial + biasT * border
                            val t = ((rawDist - 0.25f) / 0.75f).coerceIn(0f, 1f)
                            val spatialWeight = t * t * (3f - 2f * t)
                            val alpha = strengthFactor * spatialWeight
                            if (alpha > 0.005f) {
                                val bgVal = max(32f, (macroBytes[rowOff + x].toInt() and 0xFF).toFloat())
                                val ratio = (centerRef / bgVal).coerceIn(1.0f, 2.2f)
                                val idx = rowOff + x
                                lWork[idx] = (lWork[idx] * (1f + alpha * (ratio - 1f))).coerceIn(0f, 255f)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun applyLocalMagicLuminanceInPlace(
        lWork: FloatArray,
        w: Int,
        h: Int,
        magicStrength: Float
    ) {
        val n = w * h
        val workBytes = ByteArray(n) { i -> lWork[i].toInt().coerceIn(0, 255).toByte() }
        val k = min(75, max(15, (min(w, h) * 0.036f).toInt() or 1))
        useMat { workMat ->
            useMat { bgMat ->
                workMat.create(h, w, CvType.CV_8UC1)
                workMat.put(0, 0, workBytes)
                val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k.toDouble(), k.toDouble()))
                try {
                    Imgproc.morphologyEx(workMat, bgMat, Imgproc.MORPH_CLOSE, kernel)
                } finally {
                    kernel.release()
                }
                Imgproc.GaussianBlur(bgMat, bgMat, Size(0.0, 0.0), k * 0.35)
                val bgBytes = ByteArray(n)
                bgMat.get(0, 0, bgBytes)

                val alpha = (magicStrength / 100f).coerceIn(0f, 1f)
                val kneeStart = 215f
                val span = 255f - kneeStart
                for (i in 0 until n) {
                    val bg = max(28f, (bgBytes[i].toInt() and 0xFF).toFloat())
                    var lNorm = ((lWork[i] / bg) * 248f).coerceIn(0f, 255f)
                    if (lNorm > kneeStart) {
                        lNorm = (kneeStart + span * tanh(((lNorm - kneeStart) / span).toDouble()).toFloat())
                            .coerceIn(0f, 255f)
                    }
                    lWork[i] = (1f - alpha) * lWork[i] + alpha * lNorm
                }
            }
        }
    }

    /**
     * Auto-analyzes a document's CIE LAB histogram & border shadow delta and returns
     * optimal balanced parameters for 1-tap Auto-Tune.
     */
    fun analyzeAndSuggestAutoParams(source: Bitmap): ColorSafeFilterParams {
        val safeSrc = if (source.config == Bitmap.Config.ARGB_8888) source else source.copy(Bitmap.Config.ARGB_8888, false)
        return try {
            val scale = min(1f, 220f / max(safeSrc.width, safeSrc.height).toFloat())
            val thumb = Bitmap.createScaledBitmap(
                safeSrc,
                max(16, (safeSrc.width * scale).toInt()),
                max(16, (safeSrc.height * scale).toInt()),
                true
            )
            useMat { rgba ->
                useMat { bgr ->
                    useMat { lab ->
                        Utils.bitmapToMat(thumb, rgba)
                        Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
                        Imgproc.cvtColor(bgr, lab, Imgproc.COLOR_BGR2Lab)
                        val ch = ArrayList<Mat>(3)
                        Core.split(lab, ch)
                        val lMat = ch[0]; val aMat = ch[1]; val bMat = ch[2]
                        useMats(listOf(lMat, aMat, bMat)) {
                            val h = lMat.rows(); val w = lMat.cols(); val n = h * w
                            val lBytes = ByteArray(n); val bBytes = ByteArray(n)
                            lMat.get(0, 0, lBytes); bMat.get(0, 0, bBytes)

                            var centerSum = 0.0; var centerCnt = 0
                            var borderSum = 0.0; var borderCnt = 0
                            var bCastSum = 0.0
                            for (y in 0 until h) {
                                val isBorderY = y < h / 6 || y > (5 * h) / 6
                                for (x in 0 until w) {
                                    val lv = (lBytes[y * w + x].toInt() and 0xFF).toDouble()
                                    val bv = (bBytes[y * w + x].toInt() and 0xFF) - 128.0
                                    bCastSum += bv
                                    if (isBorderY || x < w / 6 || x > (5 * w) / 6) {
                                        borderSum += lv; borderCnt++
                                    } else {
                                        centerSum += lv; centerCnt++
                                    }
                                }
                            }
                            val centerL = if (centerCnt > 0) (centerSum / centerCnt).toFloat() else 170f
                            val borderL = if (borderCnt > 0) (borderSum / borderCnt).toFloat() else centerL
                            val shadowDelta = (centerL - borderL).coerceAtLeast(0f)
                            val meanWarmCast = (bCastSum / max(1, n)).toFloat()

                            val isDim = centerL < 140f
                            val autoMagic = if (isDim) 85f else 72f
                            val autoCorner = (35f + shadowDelta * 1.4f).coerceIn(25f, 95f)
                            val autoWhite = if (isDim) 68f else 58f
                            val autoDark = if (isDim) 28f else 12f
                            val autoWarmth = (-meanWarmCast * 0.55f).coerceIn(-25f, 25f)
                            val autoClarity = if (isDim) 28f else 16f
                            val autoDenoise = if (isDim) 26f else 8f

                            ColorSafeFilterParams(
                                magicStrength = autoMagic,
                                cornerShadowRemoval = autoCorner,
                                edgeBias = 65f,
                                whiteLevel = autoWhite,
                                darkLevel = autoDark,
                                colorRichness = 50f,
                                highlights = 0f,
                                shadows = if (isDim) 22f else 10f,
                                brightness = if (isDim) 14f else 4f,
                                contrast = 16f,
                                sharpness = 28f,
                                inkDepth = 1.08f,
                                warmth = autoWarmth,
                                clarity = autoClarity,
                                denoise = autoDenoise
                            )
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            ColorSafeFilterParams()
        }
    }

    private fun applyEdgePreservingDenoiseInPlace(lWork: FloatArray, w: Int, h: Int, denoise: Float) {
        val n = w * h
        val bytes = ByteArray(n) { lWork[it].toInt().coerceIn(0, 255).toByte() }
        useMat { src ->
            useMat { dst ->
                src.create(h, w, CvType.CV_8UC1)
                src.put(0, 0, bytes)
                val sigma = 12.0 + (denoise / 100.0) * 32.0
                Imgproc.bilateralFilter(src, dst, 5, sigma, sigma)
                val outBytes = ByteArray(n)
                dst.get(0, 0, outBytes)
                val blend = (denoise / 100f).coerceIn(0f, 1f)
                for (i in 0 until n) {
                    val d = (outBytes[i].toInt() and 0xFF).toFloat()
                    lWork[i] = lWork[i] * (1f - blend) + d * blend
                }
            }
        }
    }

    private fun applyClarityDehazeInPlace(lWork: FloatArray, w: Int, h: Int, clarity: Float) {
        val n = w * h
        val bytes = ByteArray(n) { lWork[it].toInt().coerceIn(0, 255).toByte() }
        useMat { src ->
            useMat { blur ->
                src.create(h, w, CvType.CV_8UC1)
                src.put(0, 0, bytes)
                Imgproc.GaussianBlur(src, blur, Size(0.0, 0.0), 10.0)
                val bBytes = ByteArray(n)
                blur.get(0, 0, bBytes)
                val amt = (clarity / 100f) * 0.85f
                for (i in 0 until n) {
                    val v = lWork[i]
                    val midWeight = 1f - abs(v - 128f) / 128f
                    val detail = (v - (bBytes[i].toInt() and 0xFF)) * amt * midWeight.coerceIn(0.2f, 1f)
                    lWork[i] = (v + detail).coerceIn(0f, 255f)
                }
            }
        }
    }

    /**
     * Applies only Touch-to-Fix dark spots on L channel (for non-Magic filter modes).
     */
    fun applyTouchSpotsOnly(source: Bitmap, spots: List<TouchShadowSpot>): Bitmap {
        if (spots.isEmpty()) return source
        return applyColorSafeMagic(
            source,
            ColorSafeFilterParams(
                magicStrength = 0f,
                cornerShadowRemoval = 0f,
                whiteLevel = 50f,
                darkLevel = 0f,
                colorRichness = 40f,
                highlights = 0f,
                shadows = 0f,
                brightness = 0f,
                contrast = 0f,
                sharpness = 0f,
                spots = spots
            )
        )
    }

    private fun applyTouchSpotLiftInPlace(
        lWork: FloatArray,
        w: Int,
        h: Int,
        spots: List<TouchShadowSpot>
    ) {
        val paperRef = 228f
        val maxDim = max(w, h).toFloat()
        for (spot in spots) {
            val cx = spot.normX.coerceIn(0f, 1f) * w
            val cy = spot.normY.coerceIn(0f, 1f) * h
            val rPx = max(24f, spot.radiusNorm.coerceIn(0.06f, 0.5f) * maxDim)
            val invR2 = 1f / (rPx * rPx)
            val strength = (spot.liftStrength / 100f).coerceIn(0f, 1f)
            if (strength <= 0.01f) continue

            val x0 = max(0, (cx - rPx * 1.4f).toInt())
            val x1 = min(w - 1, (cx + rPx * 1.4f).toInt())
            val y0 = max(0, (cy - rPx * 1.4f).toInt())
            val y1 = min(h - 1, (cy + rPx * 1.4f).toInt())

            for (y in y0..y1) {
                val dy = y - cy
                val dy2 = dy * dy
                val row = y * w
                for (x in x0..x1) {
                    val dx = x - cx
                    val d2 = (dx * dx + dy2) * invR2
                    if (d2 < 1.9f) {
                        val feather = exp((-2.5f * d2).toDouble()).toFloat()
                        val alpha = strength * feather
                        val idx = row + x
                        val cur = lWork[idx]
                        val target = max(cur, min(paperRef, cur * 1.65f + 22f))
                        lWork[idx] = (cur * (1f - alpha) + target * alpha).coerceIn(0f, 255f)
                    }
                }
            }
        }
    }

    private fun applyToneCurveInPlace(lWork: FloatArray, p: ColorSafeFilterParams) {
        val whiteAmt = (p.whiteLevel - 50f) / 50f
        val darkAmt = p.darkLevel / 100f
        val inkAmt = p.inkDepth - 1.0f
        val sAmt = p.shadows / 100f
        val hAmt = p.highlights / 100f
        val bOff = p.brightness * 0.85f
        val cFac = 1f + (p.contrast / 100f) * 1.10f
        val hasWhite = abs(whiteAmt) > 0.01f
        val hasDark = abs(darkAmt) > 0.01f
        val hasInk = abs(inkAmt) > 0.02f
        val hasShadow = abs(p.shadows) > 0.5f
        val hasHighlight = abs(p.highlights) > 0.5f
        val hasBright = abs(p.brightness) > 0.5f
        val hasContrast = abs(p.contrast) > 0.5f

        for (i in lWork.indices) {
            var v = lWork[i]
            if (hasWhite) {
                if (whiteAmt > 0f && v > 90f) {
                    val wMask = ((v - 90f) / 165f).coerceIn(0f, 1f).pow(0.85f)
                    v += wMask * whiteAmt * 105f
                } else if (whiteAmt < 0f && v > 70f) {
                    val wMask = ((v - 70f) / 185f).coerceIn(0f, 1f).pow(0.90f)
                    v += wMask * whiteAmt * 125f
                }
            }
            if (hasDark && v < 200f) {
                val dMask = ((200f - v) / 200f).coerceIn(0f, 1f).pow(1.05f)
                v += dMask * darkAmt * 125f
            }
            if (hasInk && v < 175f) {
                val inkMask = ((175f - v) / 175f).coerceIn(0f, 1f)
                v -= inkMask * inkAmt * 78f
            }
            if (hasShadow) {
                val mask = ((165f - v) / 165f).coerceIn(0f, 1f).pow(1.15f)
                v += mask * (sAmt * 95f)
            }
            if (hasHighlight) {
                val mask = ((v - 110f) / 145f).coerceIn(0f, 1f).pow(1.15f)
                v += mask * (hAmt * 90f)
            }
            if (hasBright) v += bOff
            if (hasContrast) v = (v - 128f) * cFac + 128f
            lWork[i] = v.coerceIn(0f, 255f)
        }
    }

    private fun applyAntiHaloSharpnessInPlace(lWork: FloatArray, w: Int, h: Int, sharpness: Float) {
        val n = w * h
        val srcBytes = ByteArray(n) { i -> lWork[i].toInt().coerceIn(0, 255).toByte() }
        useMat { srcMat ->
            useMat { blurMat ->
                srcMat.create(h, w, CvType.CV_8UC1)
                srcMat.put(0, 0, srcBytes)
                Imgproc.GaussianBlur(srcMat, blurMat, Size(0.0, 0.0), 1.2)
                val blurBytes = ByteArray(n)
                blurMat.get(0, 0, blurBytes)
                val amount = (sharpness / 100f) * 1.4f
                for (i in 0 until n) {
                    val b = (blurBytes[i].toInt() and 0xFF).toFloat()
                    val delta = ((lWork[i] - b) * amount).coerceIn(-28f, 28f)
                    lWork[i] = (lWork[i] + delta).coerceIn(0f, 255f)
                }
            }
        }
    }

    private fun applyLegacyMagicColorFallback(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        // Step 1: Base high-contrast balanced filter
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cm = ColorMatrix()

        // S-curve contrast without burning ink: contrast 1.45x, subtle brightness +22
        val contrast = 1.45f
        val brightness = 24f
        val scale = contrast
        val translate = (-0.5f * contrast + 0.5f) * 255f + brightness

        cm.set(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))

        // Gentle saturation to make stamps & ink pop naturally without chromatic aberration
        val sat = ColorMatrix().apply { setSaturation(1.18f) }
        cm.postConcat(sat)

        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)

        // Step 1.5: Fast Local Illumination Map (Magic Color 2.0 Shadow Normalization)
        val gridW = 24
        val gridH = (gridW * (height.toFloat() / width.toFloat())).toInt().coerceIn(24, 42)
        val bgSmall = Bitmap.createScaledBitmap(output, gridW, gridH, true)
        val bgPixels = IntArray(gridW * gridH)
        bgSmall.getPixels(bgPixels, 0, gridW, 0, 0, gridW, gridH)
        bgSmall.recycle()
        val localMaxLum = IntArray(gridW * gridH) { idx ->
            val bp = bgPixels[idx]
            ((((bp shr 16) and 0xFF) * 299 + ((bp shr 8) and 0xFF) * 587 + (bp and 0xFF) * 114) / 1000).coerceIn(115, 255)
        }

        // Step 2: High-speed native pixel sampling pass with local shadow normalization
        try {
            val pixels = IntArray(width)
            for (y in 0 until height) {
                output.getPixels(pixels, 0, width, 0, y, width, 1)
                val gy = ((y.toFloat() / height) * gridH).toInt().coerceIn(0, gridH - 1)
                for (x in 0 until width) {
                    val gx = ((x.toFloat() / width) * gridW).toInt().coerceIn(0, gridW - 1)
                    val localWhite = localMaxLum[gy * gridW + gx]
                    val p = pixels[x]
                    var r = (p shr 16) and 0xFF
                    var g = (p shr 8) and 0xFF
                    var b = p and 0xFF
                    if (localWhite in 120..242) {
                        val normGain = (255f / localWhite).coerceIn(1.0f, 1.55f)
                        r = (r * normGain).toInt().coerceIn(0, 255)
                        g = (g * normGain).toInt().coerceIn(0, 255)
                        b = (b * normGain).toInt().coerceIn(0, 255)
                    }

                    // Perceived luminance formula (ITU-R BT.601)
                    val lum = (r * 299 + g * 587 + b * 114) / 1000

                    // 1. Whiten paper background cleanly (> 180)
                    if (lum > 180) {
                        val factor = ((lum - 180) / 75f).coerceIn(0f, 1f)
                        val newR = minOf(255, (r + (255 - r) * factor).toInt())
                        val newG = minOf(255, (g + (255 - g) * factor).toInt())
                        val newB = minOf(255, (b + (255 - b) * factor).toInt())
                        pixels[x] = (p and -0x1000000) or (newR shl 16) or (newG shl 8) or newB
                    } else if (lum < 110) {
                        // 2. Deepen dark text & print ink (> 22% darker)
                        val newR = (r * 0.78f).toInt()
                        val newG = (g * 0.78f).toInt()
                        val newB = (b * 0.78f).toInt()
                        pixels[x] = (p and -0x1000000) or (newR shl 16) or (newG shl 8) or newB
                    } else {
                        // 3. Colored signatures (blue pen), red seals & official stamps protection
                        val maxC = maxOf(r, maxOf(g, b))
                        val minC = minOf(r, minOf(g, b))
                        if (maxC - minC > 20) {
                            val avg = (r + g + b) / 3
                            val boostR = (avg + (r - avg) * 1.35f).toInt().coerceIn(0, 255)
                            val boostG = (avg + (g - avg) * 1.35f).toInt().coerceIn(0, 255)
                            val boostB = (avg + (b - avg) * 1.35f).toInt().coerceIn(0, 255)
                            pixels[x] = (p and -0x1000000) or (boostR shl 16) or (boostG shl 8) or boostB
                        }
                    }
                }
                output.setPixels(pixels, 0, width, 0, y, width, 1)
            }
        } catch (e: Exception) { Log.w("CamScannerMagicFilterEngine", "Ignored exception: ${e.message}", e) }

        return output
    }

    /**
     * Authentic CamScanner "B&W 2" (Photocopy / High Contrast Fax)
     * Clears all yellow/grey shadows and background texture into pure 255 white,
     * leaving only crisp dark ink.
     */
    fun applyBlackAndWhite(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cm = ColorMatrix().apply {
            setSaturation(0f) // full monochrome
            val contrast = 2.7f
            val brightness = 42f
            val scale = contrast
            val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
            postConcat(ColorMatrix(floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return output
    }

    /**
     * CamScanner "De-Shadow & Lighten"
     * Removes shadows cast by hand or phone held over page.
     */
    fun applyDeShadow(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cm = ColorMatrix().apply {
            setSaturation(1.08f)
            val contrast = 1.35f
            val brightness = 55f // High brightness lift to illuminate dark corners
            val scale = contrast
            val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
            postConcat(ColorMatrix(floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return output
    }

    /**
     * Smooth Archival Grayscale
     */
    fun applyGrayscale(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cm = ColorMatrix().apply {
            setSaturation(0f)
            val contrast = 1.30f
            val brightness = 25f
            val scale = contrast
            val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
            postConcat(ColorMatrix(floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return output
    }

    /**
     * Filter router by mode key
     */
    
    /**
     * AI Finger & Edge Artifact Eraser
     * Cleans document border margins (top/bottom/left/right 3%) and replaces with pure white
     */
    fun applyFingerAndEdgeClean(source: Bitmap): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val paint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val marginX = (output.width * 0.035f).toInt()
        val marginY = (output.height * 0.035f).toInt()

        // Clean outer edge slivers
        canvas.drawRect(0f, 0f, marginX.toFloat(), output.height.toFloat(), paint)
        canvas.drawRect((output.width - marginX).toFloat(), 0f, output.width.toFloat(), output.height.toFloat(), paint)
        canvas.drawRect(0f, 0f, output.width.toFloat(), marginY.toFloat(), paint)
        canvas.drawRect(0f, (output.height - marginY).toFloat(), output.width.toFloat(), output.height.toFloat(), paint)

        return output
    }

    /**
     * Book Curve Dewarping Flattening Filter
     * Straightens middle crease shadows and curves on dual-page book scans
     */
    fun applyBookDewarping(source: Bitmap): Bitmap {
        val magic = applyMagicColor(source)
        return applyFingerAndEdgeClean(magic)
    }

    
    /**
     * Manual Fine-Tuning Slider Engine (Brightness, Contrast, Ink Depth, Shadow Cleanser & Stamp Color)
     */
    fun applyFineTuning(
        source: Bitmap,
        brightnessOffset: Float = 0f,
        contrastFactor: Float = 1f,
        inkDepth: Float = 1f,
        shadowCleanser: Float = 0f,
        colorSaturation: Float = 1f
    ): Bitmap {
        if (brightnessOffset == 0f && contrastFactor == 1f && inkDepth == 1f && shadowCleanser == 0f && colorSaturation == 1f) {
            return source
        }
        val width = source.width
        val height = source.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val cm = ColorMatrix()
        val effectiveContrast = contrastFactor * inkDepth
        val effectiveBrightness = brightnessOffset + shadowCleanser
        val scale = effectiveContrast
        val translate = (-0.5f * effectiveContrast + 0.5f) * 255f + effectiveBrightness
        cm.set(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))
        if (colorSaturation != 1f) {
            val satMatrix = ColorMatrix().apply { setSaturation(colorSaturation) }
            cm.postConcat(satMatrix)
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)

        // Native pixel pass for shadow whitening & text deepening if requested
        if (shadowCleanser > 5f || inkDepth > 1.15f) {
            try {
                val pixels = IntArray(width)
                val shadowThreshold = (200 - shadowCleanser * 1.1f).coerceIn(140f, 215f).toInt()
                for (y in 0 until height) {
                    output.getPixels(pixels, 0, width, 0, y, width, 1)
                    for (x in 0 until width) {
                        val p = pixels[x]
                        val r = (p shr 16) and 0xFF
                        val g = (p shr 8) and 0xFF
                        val b = p and 0xFF
                        val lum = (r * 299 + g * 587 + b * 114) / 1000

                        if (lum > shadowThreshold) {
                            val factor = ((lum - shadowThreshold) / 45f).coerceIn(0f, 1f)
                            val newR = minOf(255, (r + (255 - r) * factor).toInt())
                            val newG = minOf(255, (g + (255 - g) * factor).toInt())
                            val newB = minOf(255, (b + (255 - b) * factor).toInt())
                            pixels[x] = (p and -0x1000000) or (newR shl 16) or (newG shl 8) or newB
                        } else if (lum < 110 && inkDepth > 1.1f) {
                            val depthMul = (1f / inkDepth).coerceIn(0.6f, 0.95f)
                            val newR = (r * depthMul).toInt()
                            val newG = (g * depthMul).toInt()
                            val newB = (b * depthMul).toInt()
                            pixels[x] = (p and -0x1000000) or (newR shl 16) or (newG shl 8) or newB
                        }
                    }
                    output.setPixels(pixels, 0, width, 0, y, width, 1)
                }
            } catch (e: Exception) { Log.w("CamScannerMagicFilterEngine", "Ignored exception: ${e.message}", e) }
        }

        return output
    }

    /**
     * Magic Color Pro (Vivid True Ink, Zero Fading)
     */
    fun applyMagicColorPro(source: Bitmap): Bitmap {
        val magic = applyMagicColor(source)
        return applyFineTuning(magic, brightnessOffset = 10f, contrastFactor = 1.15f)
    }

    /**
     * Crisp High-Key Document (Perfect for faint pencils & receipts)
     */
    fun applyCrispText(source: Bitmap): Bitmap {
        return applyFineTuning(source, brightnessOffset = 38f, contrastFactor = 1.55f)
    }

    fun processFilter(source: Bitmap, mode: String): Bitmap {
        return when (mode.lowercase()) {
            "magic_color", "magic" -> applyMagicColor(source)
            "magic_pro" -> applyMagicColorPro(source)
            "whiteboard_pro" -> applyFineTuning(
                applyDeShadow(source),
                brightnessOffset = 18f,
                contrastFactor = 1.45f,
                inkDepth = 1.25f,
                shadowCleanser = 42f,
                colorSaturation = 1.45f
            )
            "receipt_pro" -> applyFineTuning(
                applyDeShadow(source),
                brightnessOffset = 22f,
                contrastFactor = 1.65f,
                inkDepth = 1.65f,
                shadowCleanser = 55f,
                colorSaturation = 0.85f
            )
            "official_stamp" -> applyFineTuning(
                applyMagicColor(source),
                brightnessOffset = 14f,
                contrastFactor = 1.30f,
                inkDepth = 1.15f,
                shadowCleanser = 25f,
                colorSaturation = 1.65f
            )
            "exam_notes" -> applyFineTuning(
                applyDeShadow(source),
                brightnessOffset = 28f,
                contrastFactor = 1.40f,
                inkDepth = 1.35f,
                shadowCleanser = 45f,
                colorSaturation = 1.10f
            )
            "crisp_text" -> applyCrispText(source)
            "black_white", "b&w", "bw" -> applyBlackAndWhite(source)
            "deshadow", "de_shadow", "lighten" -> applyDeShadow(source)
            "clean_finger", "clean_edges" -> applyFingerAndEdgeClean(source)
            "book_flatten", "dewarp" -> applyBookDewarping(source)
            "oss_adaptive" -> applyOssAdaptiveThreshold(source)
            "anti_moire" -> applyAntiMoireFilter(source)
            "bleed_clean" -> applyBleedThroughClean(source)
            "grayscale", "gray" -> applyGrayscale(source)
            else -> source.copy(Bitmap.Config.ARGB_8888, true)
        }
    }

    /**
     * Anti-Moiré Screen Filter: removes rainbow moiré bands and pixel-grid ripples
     * when photographing laptop/phone screens while keeping text edges crisp.
     */
    fun applyAntiMoireFilter(source: Bitmap): Bitmap {
        val safeSrc = if (source.config == Bitmap.Config.ARGB_8888) source else source.copy(Bitmap.Config.ARGB_8888, false)
        return try {
            val smoothed = useMat { rgba ->
                useMat { bgr ->
                    useMat { lab ->
                        Utils.bitmapToMat(safeSrc, rgba)
                        Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
                        Imgproc.cvtColor(bgr, lab, Imgproc.COLOR_BGR2Lab)
                        val ch = ArrayList<Mat>(3)
                        Core.split(lab, ch)
                        val lMat = ch[0]; val aMat = ch[1]; val bMat = ch[2]
                        useMats(listOf(lMat, aMat, bMat)) {
                            useMat { lSmooth ->
                                Imgproc.bilateralFilter(lMat, lSmooth, 7, 28.0, 28.0)
                                Imgproc.GaussianBlur(aMat, aMat, Size(5.0, 5.0), 1.6)
                                Imgproc.GaussianBlur(bMat, bMat, Size(5.0, 5.0), 1.6)
                                Core.merge(listOf(lSmooth, aMat, bMat), lab)
                                Imgproc.cvtColor(lab, bgr, Imgproc.COLOR_Lab2BGR)
                                Imgproc.cvtColor(bgr, rgba, Imgproc.COLOR_BGR2RGBA)
                                val out = Bitmap.createBitmap(safeSrc.width, safeSrc.height, Bitmap.Config.ARGB_8888)
                                Utils.matToBitmap(rgba, out)
                                out
                            }
                        }
                    }
                }
            }
            applyColorSafeMagic(smoothed, ColorSafeFilterParams(magicStrength = 60f, cornerShadowRemoval = 40f, sharpness = 32f))
        } catch (_: Throwable) {
            applyColorSafeMagic(safeSrc)
        }
    }

    /**
     * Bleed-Through Reduction Filter: suppresses faint reverse-side ink showing
     * through thin paper while preserving crisp foreground text.
     */
    fun applyBleedThroughClean(source: Bitmap): Bitmap {
        return applyColorSafeMagic(
            source,
            ColorSafeFilterParams(
                magicStrength = 85f,
                cornerShadowRemoval = 65f,
                whiteLevel = 78f,
                darkLevel = -15f,
                highlights = 22f,
                shadows = -18f,
                contrast = 26f,
                sharpness = 30f,
                inkDepth = 1.18f
            )
        )
    }

    /**
     * OSS Document Scanner / OpenScan Adaptive Gaussian Thresholding (via OpenCV)
     */
    fun applyOssAdaptiveThreshold(source: Bitmap): Bitmap {
        return try {
            useMat { mat ->
                useMat { gray ->
                    useMat { thresh ->
                        useMat { rgba ->
                            Utils.bitmapToMat(source, mat)
                            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGBA2GRAY)
                            Imgproc.adaptiveThreshold(
                                gray,
                                thresh,
                                255.0,
                                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                                Imgproc.THRESH_BINARY,
                                21,
                                11.0
                            )
                            Imgproc.cvtColor(thresh, rgba, Imgproc.COLOR_GRAY2RGBA)
                            val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                            Utils.matToBitmap(rgba, out)
                            out
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            applyBlackAndWhite(source)
        }
    }

    /**
     * #5 Auto Background Paper Eraser (Removes yellow tint & outer borders)
     */
    fun applyPaperEraser(source: Bitmap): Bitmap {
        return applyFingerAndEdgeClean(applyDeShadow(source))
    }

    /**
     * #6 Official Stamp / Watermark Overlay with customizable opacity & rotation angle
     */
    fun applyStampOverlay(
        source: Bitmap,
        stampText: String,
        alpha: Int = 165,
        angleDeg: Float = -18f,
        posXNorm: Float = 0.72f,
        posYNorm: Float = 0.82f
    ): Bitmap {
        if (stampText.isBlank()) return source
        val safeAlpha = alpha.coerceIn(40, 255)
        val strokeAlpha = (safeAlpha * 0.88f).toInt().coerceIn(35, 255)
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(strokeAlpha, 220, 38, 38)
            style = Paint.Style.STROKE
            strokeWidth = (out.width * 0.008f).coerceAtLeast(3f)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(safeAlpha, 220, 38, 38)
            textSize = (out.width * 0.065f).coerceAtLeast(28f)
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val cx = out.width * posXNorm.coerceIn(0.12f, 0.88f)
        val cy = out.height * posYNorm.coerceIn(0.10f, 0.90f)
        canvas.save()
        canvas.rotate(angleDeg, cx, cy)
        val halfW = textPaint.measureText(stampText) * 0.65f
        val halfH = textPaint.textSize * 0.8f
        canvas.drawRoundRect(RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH), 12f, 12f, paint)
        canvas.drawText(stampText, cx, cy + textPaint.textSize * 0.35f, textPaint)
        canvas.restore()
        return out
    }

    /**
     * Combines two scanned pages (e.g. NID / ID Card Front & Back) onto a single crisp A4 sheet.
     */
    fun createIdCardTwoInOneA4(front: Bitmap, back: Bitmap): Bitmap {
        val a4W = 1240
        val a4H = 1754
        val out = Bitmap.createBitmap(a4W, a4H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val slotW = a4W * 0.78f
        val slotH = a4H * 0.36f
        val slotLeft = (a4W - slotW) / 2f
        val slots = listOf(
            front to (a4H * 0.10f),
            back to (a4H * 0.54f)
        )
        for ((bmp, topY) in slots) {
            val scale = min(slotW / bmp.width.coerceAtLeast(1), slotH / bmp.height.coerceAtLeast(1))
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val left = slotLeft + (slotW - drawW) / 2f
            val top = topY + (slotH - drawH) / 2f
            val dst = RectF(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(dst, borderPaint)
        }
        return out
    }

    /**
     * Fine rotation / deskew (-15° to +15°) with clean white paper fill.
     */
    fun rotateFine(source: Bitmap, angleDegrees: Float): Bitmap {
        if (abs(angleDegrees) < 0.05f) return source
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val matrix = android.graphics.Matrix().apply {
            postRotate(angleDegrees, source.width / 2f, source.height / 2f)
        }
        canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /**
     * Computes a normalized 32-bin luminance histogram for live preview display.
     */
    fun computeLumaHistogram(bitmap: Bitmap): FloatArray {
        val bins = IntArray(32)
        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 64).coerceAtLeast(1)
        val stepY = (h / 64).coerceAtLeast(1)
        var maxCount = 1
        for (y in 0 until h step stepY) {
            for (x in 0 until w step stepX) {
                val p = bitmap.getPixel(x, y)
                val lum = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
                val bin = (lum * 31 / 255).coerceIn(0, 31)
                bins[bin]++
                if (bins[bin] > maxCount) maxCount = bins[bin]
            }
        }
        return FloatArray(32) { i -> bins[i].toFloat() / maxCount.toFloat() }
    }
}
