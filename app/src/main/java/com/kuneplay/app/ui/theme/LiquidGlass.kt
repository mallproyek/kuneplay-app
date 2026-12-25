package com.kuneplay.app.ui.theme

import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kuneplay.app.data.preferences.GlassStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.ceil

/**
 * Active user-selected glass material style (Frosted Glass vs Apple Liquid Glass).
 */
val LocalGlassStyle = staticCompositionLocalOf { GlassStyle.LIQUID }

/**
 * Pure LIFO source registry ensuring the most recently attached active screen owns backdrop
 * recording and cleanly falls back to any surviving source upon detach.
 */
internal class BackdropSourceRegistry<T : Any> {
    private val orderedSources = LinkedHashSet<T>()

    val activeSource: T?
        get() = orderedSources.lastOrNull()

    fun register(source: T): Boolean {
        val prev = activeSource
        orderedSources.remove(source)
        orderedSources.add(source)
        return activeSource !== prev
    }

    fun unregister(source: T): Boolean {
        val wasActive = activeSource === source
        orderedSources.remove(source)
        return wasActive
    }

    fun isActive(source: T): Boolean = activeSource === source

    fun size(): Int = orderedSources.size
}

/**
 * Coordinates GPU backdrop capture between underlying screen content and floating Liquid Glass chrome.
 * Supports LIFO source ownership during tab crossfades and monotonic [backdropVersion] tracking so
 * static frames skip redundant GPU layer re-recording.
 */
class LiquidBackdropController(
    val layer: GraphicsLayer
) {
    var backdropCoordinates: LayoutCoordinates? = null
    var hasRecordedFrame: Boolean = false
        internal set
    var backdropVersion: Long = 0L
        internal set
    internal var isRecording: Boolean = false

    private val sourceRegistry = BackdropSourceRegistry<DrawModifierNode>()
    private val observers = LinkedHashSet<DrawModifierNode>()

    internal fun isActiveSource(node: DrawModifierNode): Boolean = sourceRegistry.isActive(node)

    internal fun registerSource(node: DrawModifierNode) {
        val changed = sourceRegistry.register(node)
        if (changed) {
            hasRecordedFrame = false
            backdropCoordinates = null
            backdropVersion++
        }
        node.invalidateDraw()
        notifyBackdropUpdated()
    }

    internal fun updateSourceCoordinates(node: DrawModifierNode, coordinates: LayoutCoordinates) {
        if (sourceRegistry.isActive(node)) {
            backdropCoordinates = coordinates
            backdropVersion++
            notifyBackdropUpdated()
        }
    }

    internal fun unregisterSource(node: DrawModifierNode) {
        val wasActive = sourceRegistry.unregister(node)
        if (wasActive) {
            hasRecordedFrame = false
            backdropCoordinates = null
            backdropVersion++
            sourceRegistry.activeSource?.invalidateDraw()
            notifyBackdropUpdated()
        }
    }

    fun hasActiveObservers(): Boolean = observers.isNotEmpty()

    fun registerObserver(node: DrawModifierNode) {
        val wasEmpty = observers.isEmpty()
        observers.add(node)
        if (wasEmpty || !hasRecordedFrame) {
            sourceRegistry.activeSource?.invalidateDraw()
        }
    }

    fun unregisterObserver(node: DrawModifierNode) {
        observers.remove(node)
        if (observers.isEmpty()) {
            hasRecordedFrame = false
        }
    }

    fun forceRefresh() {
        backdropVersion++
        sourceRegistry.activeSource?.invalidateDraw()
        notifyBackdropUpdated()
    }

    internal fun markFrameCaptured() {
        hasRecordedFrame = true
        backdropVersion++
        notifyBackdropUpdated()
    }

    fun notifyBackdropUpdated() {
        observers.forEach { it.invalidateDraw() }
    }
}

val LocalLiquidBackdropController = staticCompositionLocalOf<LiquidBackdropController?> { null }

@Composable
fun rememberLiquidBackdropController(): LiquidBackdropController {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer) { LiquidBackdropController(graphicsLayer) }
}

/**
 * Returns true when optical AGSL Liquid Glass header/chrome capture is enabled on this device
 * (`GlassStyle.LIQUID`, UI blur enabled, non-low-end hardware, Android 13+ Tiramisu).
 */
@Composable
fun isLiquidGlassCaptureSupported(): Boolean {
    val context = LocalContext.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val glassStyle = LocalGlassStyle.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    return uiBlurEnabled &&
        glassStyle == GlassStyle.LIQUID &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !isLowEnd
}

/**
 * Resolves an active non-nested [LiquidBackdropController] for screens with sticky headers
 * (returning `null` when AGSL Liquid Glass capture is inactive).
 */
@Composable
fun rememberActiveScreenLiquidBackdropController(
    sharedOverride: LiquidBackdropController? = null
): LiquidBackdropController? {
    val isSupported = isLiquidGlassCaptureSupported()
    val localController = rememberLiquidBackdropController()
    return if (isSupported) (sharedOverride ?: localController) else null
}

private data class LiquidBackdropSourceElement(
    val controller: LiquidBackdropController
) : ModifierNodeElement<LiquidBackdropSourceNode>() {
    override fun create(): LiquidBackdropSourceNode = LiquidBackdropSourceNode(controller)

    override fun update(node: LiquidBackdropSourceNode) {
        node.updateController(controller)
    }
}

private class LiquidBackdropSourceNode(
    private var controller: LiquidBackdropController
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    override fun onAttach() {
        controller.registerSource(this)
    }

    override fun onDetach() {
        controller.unregisterSource(this)
    }

    fun updateController(next: LiquidBackdropController) {
        if (controller !== next) {
            controller.unregisterSource(this)
            controller = next
            if (isAttached) controller.registerSource(this)
        }
        invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        controller.updateSourceCoordinates(this, coordinates)
    }

    override fun ContentDrawScope.draw() {
        val selfNode: DrawModifierNode = this@LiquidBackdropSourceNode
        if (!controller.isActiveSource(selfNode) || controller.isRecording || !controller.hasActiveObservers()) {
            if (controller.isActiveSource(selfNode) && !controller.isRecording) {
                controller.hasRecordedFrame = false
            }
            drawContent()
            return
        }
        controller.isRecording = true
        try {
            controller.layer.record {
                this@draw.drawContent()
            }
        } finally {
            controller.isRecording = false
        }
        drawLayer(controller.layer)
        controller.markFrameCaptured()
    }
}

/**
 * Records the content subtree into [controller.layer] whenever [active] is true AND at least one
 * floating Liquid Glass surface is actively attached & visible; bypasses recording completely otherwise.
 */
fun Modifier.liquidBackdropSource(
    controller: LiquidBackdropController?,
    active: Boolean
): Modifier {
    if (!active || controller == null) return this
    return this then LiquidBackdropSourceElement(controller)
}

private const val ROUNDED_RECT_SDF_AGSL = """
    float radiusAt(float2 centeredCoord, float4 radii) {
        if (centeredCoord.x >= 0.0) {
            if (centeredCoord.y <= 0.0) return radii.y;
            else return radii.z;
        } else {
            if (centeredCoord.y <= 0.0) return radii.x;
            else return radii.w;
        }
    }

    float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
        float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
        float outside = length(max(cornerCoord, 0.0)) - radius;
        float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
        return outside + inside;
    }

    float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
        float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
        if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
            float2 clamped = max(cornerCoord, float2(0.0001));
            return sign(coord) * normalize(clamped);
        } else {
            float gradX = step(cornerCoord.y, cornerCoord.x);
            return sign(coord) * float2(gradX, 1.0 - gradX);
        }
    }
"""

/**
 * Apple iOS/iPadOS 26 Optical Liquid Glass v2 refraction shader:
 * - Pure SDF superellipse/capsule rim geometry (zero artificial body wobble or static sine ripples).
 * - Deep quarter-ellipse Fresnel/Snell rim meniscus (`k = 0.92`) bends background lines cleanly along the glass bezel.
 * - Velocity-coupled sliding droplet optical lens (`lensCenter`, `lensVelocity`, `pressEnergy`).
 * - Grazing-angle chromatic dispersion (`R/B` channel split) + backdrop-adaptive contrast + Fresnel rim color bleed.
 */
private const val LIQUID_REFRACTION_AGSL = """
    uniform shader content;
    uniform float2 size;
    uniform float2 offset;
    uniform float4 cornerRadii;
    uniform float refractionHeight;
    uniform float refractionAmount;
    uniform float depthEffect;
    uniform float chromaticAberration;
    uniform float2 lensCenter;
    uniform float lensVelocity;
    uniform float pressEnergy;
    uniform float isHeader;
    uniform float adaptiveDarken;
    uniform float adaptiveLift;
    uniform float innerRimBleed;
    uniform float2 rippleCenter;
    uniform float rippleProgress;

    $ROUNDED_RECT_SDF_AGSL

    float2 gradSdSmooth(float2 coord, float2 halfSize, float radius) {
        float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
        if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
            float2 clamped = max(cornerCoord, float2(0.0001));
            return sign(coord) * normalize(clamped);
        }
        float blendBand = max(radius * 0.45, 6.0);
        float gradX = smoothstep(-blendBand, blendBand, cornerCoord.x - cornerCoord.y);
        float2 s = float2(coord.x >= 0.0 ? 1.0 : -1.0, coord.y >= 0.0 ? 1.0 : -1.0);
        return normalize(max(float2(0.0001), float2(gradX, 1.0 - gradX))) * s;
    }

    half4 main(float2 coord) {
        float2 safeSize = max(size, float2(2.0));
        float2 halfSize = safeSize * 0.5;
        float2 localPos = coord + offset;
        float2 centeredCoord = localPos - halfSize;
        float rawRadius = radiusAt(centeredCoord, cornerRadii);
        float radius = clamp(rawRadius, 0.0, min(halfSize.x, halfSize.y));

        float sd = sdRoundedRect(centeredCoord, halfSize, radius);
        if (sd > 0.0) {
            return content.eval(coord);
        }

        float depth = -sd;
        float minHalf = min(halfSize.x, halfSize.y);
        float rHeight = min(max(refractionHeight, minHalf * 0.94), minHalf);
        float rHeaderHeight = max(refractionHeight, 1.0);
        float pillBevelT = clamp(1.0 - (depth / max(rHeight, 1.0)), 0.0, 1.0);

        float2 normPos = centeredCoord / max(halfSize, float2(1.0));
        float2 pillGrad = gradSdSmooth(centeredCoord, halfSize, radius);

        // Clean quarter-ellipse Fresnel/Snell meniscus curve (k = 0.92 -> crisp optical rim acceleration)
        float k = 0.92;
        float kDenom = 1.0 - sqrt(1.0 - k * k);
        float snellCurve = (1.0 - sqrt(max(0.0, 1.0 - (k * k) * (pillBevelT * pillBevelT)))) / kDenom;
        float pillMaxPull = min(refractionAmount * 0.72, rHeight * 0.58);
        float2 pillBevelOffset = -pillGrad * (snellCurve * pillMaxPull);

        // Smooth center convex lens magnification (zero wobble)
        float bodyMask = 1.0 - smoothstep(0.68, 0.98, pillBevelT);
        float2 pillDomeOffset = -centeredCoord * float2(
            depthEffect * 0.095,
            depthEffect * 0.125
        ) * bodyMask;

        // Velocity-coupled active droplet optical bulge tracking lensCenter
        float2 lensCenterPx = lensCenter * safeSize;
        float2 deltaLens = localPos - lensCenterPx;
        float stretchX = 1.0 + clamp(abs(lensVelocity), 0.0, 1.0) * 0.48;
        float lensRadius = max(minHalf * 1.65, 24.0);
        float2 scaledDelta = float2(deltaLens.x / stretchX, deltaLens.y);
        float lensDistSq = dot(scaledDelta, scaledDelta) / (lensRadius * lensRadius);
        float lensFalloff = exp(-lensDistSq * 1.85);
        float dropletStrength = (0.22 + 0.10 * clamp(pressEnergy, 0.0, 1.0)) * lensFalloff * smoothstep(0.96, 0.20, pillBevelT);
        float2 dropletOffset = -deltaLens * dropletStrength;

        // Subtle expanding tap refractive shockwave (skipped completely when idle)
        float2 rippleOffset = float2(0.0);
        float rippleCrest = 0.0;
        if (rippleProgress > 0.001 && rippleProgress < 0.999 && isHeader < 0.5) {
            float2 rCenterPx = rippleCenter * safeSize;
            float2 rDelta = localPos - rCenterPx;
            float rDist = length(rDelta);
            float maxR = max(safeSize.x, safeSize.y) * 0.72;
            float waveR = rippleProgress * maxR;
            float bandW = max(minHalf * 0.42, 14.0);
            float bandDelta = (rDist - waveR) / bandW;
            float ring = exp(-bandDelta * bandDelta);
            float fade = (1.0 - rippleProgress) * (1.0 - rippleProgress);
            float2 rDir = rDist > 0.5 ? (rDelta / rDist) : float2(0.0);
            float pull = min(refractionAmount * 0.22, 5.5) * ring * fade;
            rippleOffset = -rDir * pull * smoothstep(0.98, 0.22, pillBevelT);
            rippleCrest = ring * fade * 0.055;
        }

        float2 pillTotalOffset = pillBevelOffset + pillDomeOffset + dropletOffset + rippleOffset;

        // Top-header mode: clean bottom-meniscus optical curl without horizontal wave wobble
        float distFromBottom = max(0.0, safeSize.y - localPos.y);
        float headerBottomT = clamp(1.0 - (distFromBottom / rHeaderHeight), 0.0, 1.0);
        float hK = 0.90;
        float headerSnell = (1.0 - sqrt(max(0.0, 1.0 - (hK * hK) * (headerBottomT * headerBottomT)))) / (1.0 - sqrt(1.0 - hK * hK));
        float headerMaxPull = min(refractionAmount * 0.62, rHeaderHeight * 0.52);
        float2 headerDir = normalize(float2(normPos.x * 0.22 * headerBottomT, 1.0));
        float2 headerTotalOffset = -headerDir * (headerSnell * headerMaxPull);

        float2 totalOffset = mix(pillTotalOffset, headerTotalOffset, isHeader);
        float activeBevel = mix(pillBevelT, headerBottomT, isHeader);
        float2 refractedCoord = coord + totalOffset;

        half4 sampleColor;
        if (chromaticAberration <= 0.001) {
            sampleColor = content.eval(refractedCoord);
        } else {
            float chromaMask = smoothstep(0.38, 0.98, activeBevel);
            float dynamicChroma = chromaticAberration * (1.0 + 0.35 * clamp(abs(lensVelocity), 0.0, 1.0) + 0.25 * clamp(pressEnergy, 0.0, 1.0));
            float2 disp = totalOffset * (dynamicChroma * chromaMask);
            half4 baseColor = content.eval(refractedCoord);
            half r = content.eval(refractedCoord + disp).r;
            half b = content.eval(refractedCoord - disp).b;
            sampleColor = half4(r, baseColor.g, b, baseColor.a);
        }

        // Backdrop-adaptive luminance balance + Fresnel inner rim color bleed
        float luma = dot(float3(sampleColor.rgb), float3(0.2126, 0.7152, 0.0722));
        float brightAtten = smoothstep(0.52, 0.92, luma) * adaptiveDarken;
        float darkLift = (1.0 - smoothstep(0.02, 0.18, luma)) * adaptiveLift;
        float fresnel = pow(activeBevel, 3.0);
        half3 rimGlow = sampleColor.rgb * half(innerRimBleed * fresnel);

        float tirDist = (activeBevel - 0.925) / 0.070;
        float tirBand = exp(-tirDist * tirDist);
        half lumaScale = half(clamp(1.0 - brightAtten - 0.11 * tirBand, 0.0, 2.0));
        half liftScalar = half(darkLift + rippleCrest);
        half3 balanced = sampleColor.rgb * lumaScale + half3(liftScalar) + rimGlow;
        return half4(clamp(balanced, half3(0.0), half3(1.0)), sampleColor.a);
    }
"""

/**
 * 360-degree dual-caustic & corner-concentrated SDF perimeter highlight shader:
 * - Reacts to tilt-driven [lightDir] and interactive [touchPos] / [pressEnergy] proximity surge.
 * - Concentrates optical specular glints along curved SDF corners via [cornerBoost] and delicate
 *   grazing-angle borosilicate prismatic dispersion via [prismStrength].
 */
private const val SINGLE_DIRECTION_HIGHLIGHT_AGSL = """
    uniform float2 size;
    uniform float4 cornerRadii;
    layout(color) uniform half4 color;
    uniform float2 lightDir;
    uniform float falloff;
    uniform float counterScale;
    uniform float counterFalloff;
    uniform float ambientRim;
    uniform float2 touchPos;
    uniform float pressEnergy;
    uniform float cornerBoost;
    uniform float alphaScale;
    uniform float prismStrength;

    $ROUNDED_RECT_SDF_AGSL

    half4 main(float2 coord) {
        float2 safeSize = max(size, float2(2.0));
        float2 halfSize = safeSize * 0.5;
        float2 centeredCoord = coord - halfSize;
        float radius = radiusAt(centeredCoord, cornerRadii);
        float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
        float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);

        float primary = pow(max(0.0, dot(grad, lightDir)), falloff);
        float counter = pow(max(0.0, dot(grad, -lightDir)), max(counterFalloff, 0.5)) * counterScale;

        float2 cornerCoord = abs(centeredCoord) - (halfSize - float2(gradRadius));
        float inCorner = smoothstep(-gradRadius * 0.35, gradRadius * 0.25, min(cornerCoord.x, cornerCoord.y));
        float cornerMultiplier = 1.0 + cornerBoost * inCorner;

        float2 touchPx = touchPos * safeSize;
        float touchRadius = max(min(halfSize.x, halfSize.y) * 1.9, 28.0);
        float touchDist = length(coord - touchPx) / touchRadius;
        float touchSurge = exp(-touchDist * touchDist * 2.2) * clamp(pressEnergy, 0.0, 1.0) * 0.55;

        float rimWeight = max(ambientRim, max(primary, counter) * cornerMultiplier) + touchSurge;
        float intensity = clamp(rimWeight * alphaScale, 0.0, 1.0);
        half3 finalRgb = color.rgb;
        if (prismStrength > 0.001) {
            float2 tangent = float2(-lightDir.y, lightDir.x);
            float spectralPhase = clamp(dot(grad, tangent), -1.0, 1.0);
            half prismMask = half(clamp(inCorner * max(primary, counter) * prismStrength, 0.0, 0.35));
            half3 coolIce = half3(0.84, 0.94, 1.00);
            half3 warmPearl = half3(1.00, 0.91, 0.87);
            half3 tintColor = mix(coolIce, warmPearl, half(spectralPhase * 0.5 + 0.5));
            finalRgb = mix(color.rgb, color.rgb * tintColor, prismMask);
        }
        half hIntensity = half(intensity);
        return half4(finalRgb * hIntensity, hIntensity);
    }
"""

private fun resolveCornerRadiiPx(
    shape: Shape,
    size: Size,
    density: Density,
    layoutDirection: LayoutDirection,
    fallbackCornerPx: Float
): FloatArray {
    val maxCorner = minOf(size.width, size.height) * 0.5f
    if (shape is CornerBasedShape) {
        val tlRaw = shape.topStart.toPx(size, density).coerceIn(0f, maxCorner)
        val trRaw = shape.topEnd.toPx(size, density).coerceIn(0f, maxCorner)
        val brRaw = shape.bottomEnd.toPx(size, density).coerceIn(0f, maxCorner)
        val blRaw = shape.bottomStart.toPx(size, density).coerceIn(0f, maxCorner)
        return if (layoutDirection == LayoutDirection.Rtl) {
            floatArrayOf(trRaw, tlRaw, blRaw, brRaw)
        } else {
            floatArrayOf(tlRaw, trRaw, brRaw, blRaw)
        }
    }
    val r = fallbackCornerPx.coerceIn(0f, maxCorner)
    return floatArrayOf(r, r, r, r)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object LiquidGlassApi33 {
    private var cachedVibrancyEffect: RenderEffect? = null

    private fun getVibrancyEffect(): RenderEffect {
        return cachedVibrancyEffect ?: run {
            val sat = EuthopiarLiquidGlassTokens.VibrancySaturation
            val contrast = EuthopiarLiquidGlassTokens.VibrancyContrast
            val brightness = EuthopiarLiquidGlassTokens.VibrancyBrightness
            val invSat = 1f - sat
            val r = 0.213f * invSat
            val g = 0.715f * invSat
            val b = 0.072f * invSat
            val t = (0.5f - contrast * 0.5f) * 255f + brightness
            val cr = contrast * r
            val cg = contrast * g
            val cb = contrast * b
            val cs = contrast * sat
            val matrix = ColorMatrix(
                floatArrayOf(
                    cr + cs, cg, cb, 0f, t,
                    cr, cg + cs, cb, 0f, t,
                    cr, cg, cb + cs, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix)).also {
                cachedVibrancyEffect = it
            }
        }
    }

    fun buildLiquidBackdropRenderEffect(
        refractionShader: RuntimeShader,
        widthPx: Float,
        heightPx: Float,
        paddingPx: Float,
        cornerRadiiTlTrBrBl: FloatArray,
        refractionHeightPx: Float,
        refractionAmountPx: Float,
        preBlurPx: Float,
        depthEffect: Float,
        chromaticAberration: Float,
        lensCenter: Offset,
        lensVelocity: Float,
        pressEnergy: Float,
        isHeaderBar: Boolean,
        rippleCenter: Offset = Offset(0.5f, 0.5f),
        rippleProgress: Float = 0f
    ): RenderEffect {
        refractionShader.setFloatUniform("size", widthPx, heightPx)
        refractionShader.setFloatUniform("offset", -paddingPx, -paddingPx)
        refractionShader.setFloatUniform(
            "cornerRadii",
            cornerRadiiTlTrBrBl[0],
            cornerRadiiTlTrBrBl[1],
            cornerRadiiTlTrBrBl[2],
            cornerRadiiTlTrBrBl[3]
        )
        refractionShader.setFloatUniform("refractionHeight", refractionHeightPx)
        refractionShader.setFloatUniform("refractionAmount", refractionAmountPx)
        refractionShader.setFloatUniform("depthEffect", depthEffect)
        refractionShader.setFloatUniform("chromaticAberration", chromaticAberration)
        refractionShader.setFloatUniform("lensCenter", lensCenter.x, lensCenter.y)
        refractionShader.setFloatUniform("lensVelocity", lensVelocity)
        refractionShader.setFloatUniform("pressEnergy", pressEnergy)
        refractionShader.setFloatUniform("isHeader", if (isHeaderBar) 1f else 0f)
        refractionShader.setFloatUniform("adaptiveDarken", EuthopiarLiquidGlassTokens.AdaptiveBrightDarken)
        refractionShader.setFloatUniform("adaptiveLift", EuthopiarLiquidGlassTokens.AdaptiveDarkLift)
        refractionShader.setFloatUniform("innerRimBleed", EuthopiarLiquidGlassTokens.InnerRimColorBleed)
        refractionShader.setFloatUniform("rippleCenter", rippleCenter.x, rippleCenter.y)
        refractionShader.setFloatUniform("rippleProgress", rippleProgress)

        val vibrancy = getVibrancyEffect()
        val softenedBackdrop = if (preBlurPx >= 0.5f) {
            val blurEffect = RenderEffect.createBlurEffect(preBlurPx, preBlurPx, Shader.TileMode.CLAMP)
            RenderEffect.createChainEffect(blurEffect, vibrancy)
        } else {
            vibrancy
        }
        val lensEffect = RenderEffect.createRuntimeShaderEffect(refractionShader, "content")
        return RenderEffect.createChainEffect(lensEffect, softenedBackdrop)
    }

    fun createBackdropModifier(
        controller: LiquidBackdropController,
        shape: Shape,
        cornerRadiusPx: Float,
        paddingPx: Float,
        refractionHeightPx: Float,
        refractionAmountPx: Float,
        preBlurPx: Float,
        chromaticAberration: Float,
        depthEffect: Float,
        lensCenter: Offset,
        lensVelocity: Float,
        pressEnergy: Float,
        lightState: LiquidLightState,
        surfaceTint: Color,
        highlightAlpha: Float,
        strokeWidthPx: Float,
        strokeBlurPx: Float,
        backgroundFill: Color,
        isHeaderBar: Boolean,
        rippleCenter: Offset,
        rippleProgress: Float,
        prismStrength: Float
    ): Modifier = PaddedLiquidBackdropElement(
        controller = controller,
        shape = shape,
        cornerRadiusPx = cornerRadiusPx,
        paddingPx = paddingPx,
        refractionHeightPx = refractionHeightPx,
        refractionAmountPx = refractionAmountPx,
        preBlurPx = preBlurPx,
        chromaticAberration = chromaticAberration,
        depthEffect = depthEffect,
        lensCenter = lensCenter,
        lensVelocity = lensVelocity,
        pressEnergy = pressEnergy,
        lightState = lightState,
        surfaceTint = surfaceTint,
        highlightAlpha = highlightAlpha,
        strokeWidthPx = strokeWidthPx,
        strokeBlurPx = strokeBlurPx,
        backgroundFill = backgroundFill,
        isHeaderBar = isHeaderBar,
        rippleCenter = rippleCenter,
        rippleProgress = rippleProgress,
        prismStrength = prismStrength
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private data class PaddedLiquidBackdropElement(
    val controller: LiquidBackdropController,
    val shape: Shape,
    val cornerRadiusPx: Float,
    val paddingPx: Float,
    val refractionHeightPx: Float,
    val refractionAmountPx: Float,
    val preBlurPx: Float,
    val chromaticAberration: Float,
    val depthEffect: Float,
    val lensCenter: Offset,
    val lensVelocity: Float,
    val pressEnergy: Float,
    val lightState: LiquidLightState,
    val surfaceTint: Color,
    val highlightAlpha: Float,
    val strokeWidthPx: Float,
    val strokeBlurPx: Float,
    val backgroundFill: Color,
    val isHeaderBar: Boolean = false,
    val headerRimColor: Color = EuthopiarHeaderLiquidTokens.RimColor,
    val rippleCenter: Offset = Offset(0.5f, 0.5f),
    val rippleProgress: Float = 0f,
    val prismStrength: Float = EuthopiarLiquidGlassTokens.PrismaticCausticChrome
) : ModifierNodeElement<PaddedLiquidBackdropNode>() {
    override fun create(): PaddedLiquidBackdropNode = PaddedLiquidBackdropNode(
        controller = controller,
        shape = shape,
        cornerRadiusPx = cornerRadiusPx,
        paddingPx = paddingPx,
        refractionHeightPx = refractionHeightPx,
        refractionAmountPx = refractionAmountPx,
        preBlurPx = preBlurPx,
        chromaticAberration = chromaticAberration,
        depthEffect = depthEffect,
        lensCenter = lensCenter,
        lensVelocity = lensVelocity,
        pressEnergy = pressEnergy,
        lightState = lightState,
        surfaceTint = surfaceTint,
        highlightAlpha = highlightAlpha,
        strokeWidthPx = strokeWidthPx,
        strokeBlurPx = strokeBlurPx,
        backgroundFill = backgroundFill,
        isHeaderBar = isHeaderBar,
        headerRimColor = headerRimColor,
        rippleCenter = rippleCenter,
        rippleProgress = rippleProgress,
        prismStrength = prismStrength
    )

    override fun update(node: PaddedLiquidBackdropNode) {
        node.updateParams(
            nextController = controller,
            nextShape = shape,
            nextCornerRadiusPx = cornerRadiusPx,
            nextPaddingPx = paddingPx,
            nextRefractionHeightPx = refractionHeightPx,
            nextRefractionAmountPx = refractionAmountPx,
            nextPreBlurPx = preBlurPx,
            nextChromaticAberration = chromaticAberration,
            nextDepthEffect = depthEffect,
            nextLensCenter = lensCenter,
            nextLensVelocity = lensVelocity,
            nextPressEnergy = pressEnergy,
            nextLightState = lightState,
            nextSurfaceTint = surfaceTint,
            nextHighlightAlpha = highlightAlpha,
            nextStrokeWidthPx = strokeWidthPx,
            nextStrokeBlurPx = strokeBlurPx,
            nextBackgroundFill = backgroundFill,
            nextIsHeaderBar = isHeaderBar,
            nextHeaderRimColor = headerRimColor,
            nextRippleCenter = rippleCenter,
            nextRippleProgress = rippleProgress,
            nextPrismStrength = prismStrength
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class PaddedLiquidBackdropNode(
    private var controller: LiquidBackdropController,
    private var shape: Shape,
    private var cornerRadiusPx: Float,
    private var paddingPx: Float,
    private var refractionHeightPx: Float,
    private var refractionAmountPx: Float,
    private var preBlurPx: Float,
    private var chromaticAberration: Float,
    private var depthEffect: Float,
    private var lensCenter: Offset,
    private var lensVelocity: Float,
    private var pressEnergy: Float,
    private var lightState: LiquidLightState,
    private var surfaceTint: Color,
    private var highlightAlpha: Float,
    private var strokeWidthPx: Float,
    private var strokeBlurPx: Float,
    private var backgroundFill: Color,
    private var isHeaderBar: Boolean,
    private var headerRimColor: Color,
    private var rippleCenter: Offset,
    private var rippleProgress: Float,
    private var prismStrength: Float
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    private var selfCoords: LayoutCoordinates? = null
    private var backdropLayer: GraphicsLayer? = null

    private val refractionShader: RuntimeShader? = runCatching {
        RuntimeShader(LIQUID_REFRACTION_AGSL)
    }.getOrNull()
    private val highlightShader: RuntimeShader? = runCatching {
        RuntimeShader(SINGLE_DIRECTION_HIGHLIGHT_AGSL)
    }.getOrNull()
    private var shaderExecutionFailed = false
    private val highlightPaint = Paint().apply {
        style = PaintingStyle.Stroke
        color = Color.White
        blendMode = BlendMode.Plus
    }
    private val clipPath = Path()

    // Cached Outline + ClipPath so draw pass allocates zero paths when geometry is static
    private var cachedOutline: Outline? = null
    private var cachedOutlineW = -1f
    private var cachedOutlineH = -1f
    private var cachedOutlineShape: Shape? = null
    private var cachedOutlineDir: LayoutDirection? = null

    // Cached backdrop record keys so animation of lens/ripple/tilt skips redundant Layer re-record
    private var lastRecordedVersion = Long.MIN_VALUE
    private var lastRecordedRelX = Float.NaN
    private var lastRecordedRelY = Float.NaN
    private var lastRecordedPaddedW = -1
    private var lastRecordedPaddedH = -1
    private var lastRecordedBgFill = Color.Unspecified
    private var lastRecordedHasFrame = false

    // Cached RenderEffect & BlurMaskFilter keys so steady-state scrolling allocates zero GPU pipeline objects
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedPad = -1f
    private var cachedCornerTL = -1f
    private var cachedCornerTR = -1f
    private var cachedCornerBR = -1f
    private var cachedCornerBL = -1f
    private var cachedRefractionHeight = -1f
    private var cachedRefractionAmount = -1f
    private var cachedPreBlurPx = -1f
    private var cachedDispersion = -1f
    private var cachedDepthEffect = -1f
    private var cachedLensX = -1f
    private var cachedLensY = -1f
    private var cachedLensVelocity = -1f
    private var cachedPressEnergy = -1f
    private var cachedIsHeader = -1f
    private var cachedRippleX = -1f
    private var cachedRippleY = -1f
    private var cachedRippleProgress = -1f
    private var cachedStrokeBlurPx = -1f

    // Cached highlight uniform keys
    private var cachedHlWidth = -1f
    private var cachedHlHeight = -1f
    private var cachedHlCornerTL = -1f
    private var cachedHlCornerTR = -1f
    private var cachedHlCornerBR = -1f
    private var cachedHlCornerBL = -1f
    private var cachedHlLightX = -1f
    private var cachedHlLightY = -1f
    private var cachedHlLensX = -1f
    private var cachedHlLensY = -1f
    private var cachedHlPress = -1f
    private var cachedHlIsHeader = -1f
    private var cachedHlPrism = -1f
    private var cachedHlHeaderColor = Color.Unspecified

    private val innerBevelPaint = Paint().apply {
        style = PaintingStyle.Stroke
        color = Color.White
        blendMode = BlendMode.Plus
    }
    private var cachedInnerStrokeBlurPx = -1f
    private var cachedSheenW = -1f
    private var cachedSheenH = -1f
    private var cachedSheenIsHeader = false
    private var cachedSheenTint = Color.Unspecified
    private var cachedHeaderTintBrush: Brush? = null
    private var cachedHeaderBottomBrush: Brush? = null
    private var cachedBodySheenBrush: Brush? = null

    private fun resetRenderCaches() {
        cachedWidth = -1f
        cachedInnerStrokeBlurPx = -1f
        cachedStrokeBlurPx = -1f
        cachedHlWidth = -1f
        cachedSheenW = -1f
        cachedOutline = null
        lastRecordedVersion = Long.MIN_VALUE
    }

    override fun onAttach() {
        backdropLayer = requireGraphicsContext().createGraphicsLayer()
        resetRenderCaches()
        updateHighlightPaintMask()
        controller.registerObserver(this)
    }

    override fun onDetach() {
        controller.unregisterObserver(this)
        backdropLayer?.let { layer ->
            requireGraphicsContext().releaseGraphicsLayer(layer)
            backdropLayer = null
        }
        resetRenderCaches()
    }

    private fun updateHighlightPaintMask() {
        val hlShader = highlightShader
        highlightPaint.strokeWidth = strokeWidthPx * 2f
        if (cachedStrokeBlurPx != strokeBlurPx) {
            cachedStrokeBlurPx = strokeBlurPx
            highlightPaint.asFrameworkPaint().apply {
                shader = hlShader
                maskFilter = if (strokeBlurPx >= 0.4f) {
                    BlurMaskFilter(strokeBlurPx, BlurMaskFilter.Blur.NORMAL)
                } else {
                    null
                }
            }
        }
        val innerBevelBlur = (strokeBlurPx * 2.2f).coerceAtLeast(0.8f)
        innerBevelPaint.strokeWidth = strokeWidthPx * 2.8f
        if (cachedInnerStrokeBlurPx != innerBevelBlur) {
            cachedInnerStrokeBlurPx = innerBevelBlur
            innerBevelPaint.asFrameworkPaint().apply {
                shader = hlShader
                maskFilter = BlurMaskFilter(innerBevelBlur, BlurMaskFilter.Blur.NORMAL)
            }
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        selfCoords = coordinates
        invalidateDraw()
    }

    fun updateParams(
        nextController: LiquidBackdropController,
        nextShape: Shape,
        nextCornerRadiusPx: Float,
        nextPaddingPx: Float,
        nextRefractionHeightPx: Float,
        nextRefractionAmountPx: Float,
        nextPreBlurPx: Float,
        nextChromaticAberration: Float,
        nextDepthEffect: Float,
        nextLensCenter: Offset,
        nextLensVelocity: Float,
        nextPressEnergy: Float,
        nextLightState: LiquidLightState,
        nextSurfaceTint: Color,
        nextHighlightAlpha: Float,
        nextStrokeWidthPx: Float,
        nextStrokeBlurPx: Float,
        nextBackgroundFill: Color,
        nextIsHeaderBar: Boolean,
        nextHeaderRimColor: Color,
        nextRippleCenter: Offset,
        nextRippleProgress: Float,
        nextPrismStrength: Float
    ) {
        if (controller !== nextController) {
            controller.unregisterObserver(this)
            controller = nextController
            lastRecordedVersion = Long.MIN_VALUE
            if (isAttached) controller.registerObserver(this)
        }
        shape = nextShape
        cornerRadiusPx = nextCornerRadiusPx
        paddingPx = nextPaddingPx
        refractionHeightPx = nextRefractionHeightPx
        refractionAmountPx = nextRefractionAmountPx
        preBlurPx = nextPreBlurPx
        chromaticAberration = nextChromaticAberration
        depthEffect = nextDepthEffect
        lensCenter = nextLensCenter
        lensVelocity = nextLensVelocity
        pressEnergy = nextPressEnergy
        lightState = nextLightState
        surfaceTint = nextSurfaceTint
        highlightAlpha = nextHighlightAlpha
        strokeWidthPx = nextStrokeWidthPx
        strokeBlurPx = nextStrokeBlurPx
        backgroundFill = nextBackgroundFill
        isHeaderBar = nextIsHeaderBar
        headerRimColor = nextHeaderRimColor
        rippleCenter = nextRippleCenter
        rippleProgress = nextRippleProgress
        prismStrength = nextPrismStrength
        updateHighlightPaintMask()
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val w = size.width
        val h = size.height
        val layer = backdropLayer
        val refShader = refractionShader
        val hlShader = highlightShader
        if (w < 2f || h < 2f || layer == null || controller.isRecording) {
            drawContent()
            return
        }

        val outline: Outline = if (
            cachedOutline != null &&
            cachedOutlineW == w &&
            cachedOutlineH == h &&
            cachedOutlineShape == shape &&
            cachedOutlineDir == layoutDirection
        ) {
            cachedOutline!!
        } else {
            shape.createOutline(size, layoutDirection, this).also { created ->
                cachedOutline = created
                cachedOutlineW = w
                cachedOutlineH = h
                cachedOutlineShape = shape
                cachedOutlineDir = layoutDirection
                clipPath.reset()
                clipPath.addOutline(created)
            }
        }

        if (refShader == null || shaderExecutionFailed) {
            clipPath(clipPath) {
                drawRect(color = backgroundFill)
                drawRect(color = surfaceTint)
                drawOutline(
                    outline = outline,
                    color = (if (isHeaderBar) headerRimColor else Color.White).copy(alpha = (highlightAlpha * 0.35f).coerceIn(0.08f, 0.32f)),
                    style = Stroke(width = strokeWidthPx.coerceAtLeast(1f))
                )
            }
            drawContent()
            return
        }

        val pad = ceil(paddingPx).toInt().coerceIn(1, 256)
        val padF = pad.toFloat()

        val nextHeaderFlag = if (isHeaderBar) 1f else 0f
        val cornerRadii = resolveCornerRadiiPx(shape, size, this, layoutDirection, cornerRadiusPx)
        if (cachedWidth != w ||
            cachedHeight != h ||
            cachedPad != padF ||
            cachedCornerTL != cornerRadii[0] ||
            cachedCornerTR != cornerRadii[1] ||
            cachedCornerBR != cornerRadii[2] ||
            cachedCornerBL != cornerRadii[3] ||
            cachedRefractionHeight != refractionHeightPx ||
            cachedRefractionAmount != refractionAmountPx ||
            cachedPreBlurPx != preBlurPx ||
            cachedDispersion != chromaticAberration ||
            cachedDepthEffect != depthEffect ||
            kotlin.math.abs(cachedLensX - lensCenter.x) > 0.002f ||
            kotlin.math.abs(cachedLensY - lensCenter.y) > 0.002f ||
            kotlin.math.abs(cachedLensVelocity - lensVelocity) > 0.01f ||
            kotlin.math.abs(cachedPressEnergy - pressEnergy) > 0.005f ||
            cachedIsHeader != nextHeaderFlag ||
            kotlin.math.abs(cachedRippleX - rippleCenter.x) > 0.002f ||
            kotlin.math.abs(cachedRippleY - rippleCenter.y) > 0.002f ||
            kotlin.math.abs(cachedRippleProgress - rippleProgress) > 0.004f
        ) {
            cachedWidth = w
            cachedHeight = h
            cachedPad = padF
            cachedCornerTL = cornerRadii[0]
            cachedCornerTR = cornerRadii[1]
            cachedCornerBR = cornerRadii[2]
            cachedCornerBL = cornerRadii[3]
            cachedRefractionHeight = refractionHeightPx
            cachedRefractionAmount = refractionAmountPx
            cachedPreBlurPx = preBlurPx
            cachedDispersion = chromaticAberration
            cachedDepthEffect = depthEffect
            cachedLensX = lensCenter.x
            cachedLensY = lensCenter.y
            cachedLensVelocity = lensVelocity
            cachedPressEnergy = pressEnergy
            cachedIsHeader = nextHeaderFlag
            cachedRippleX = rippleCenter.x
            cachedRippleY = rippleCenter.y
            cachedRippleProgress = rippleProgress

            val effectRes = runCatching {
                LiquidGlassApi33.buildLiquidBackdropRenderEffect(
                    refractionShader = refShader,
                    widthPx = w,
                    heightPx = h,
                    paddingPx = padF,
                    cornerRadiiTlTrBrBl = cornerRadii,
                    refractionHeightPx = refractionHeightPx,
                    refractionAmountPx = refractionAmountPx,
                    preBlurPx = preBlurPx,
                    depthEffect = depthEffect,
                    chromaticAberration = chromaticAberration,
                    lensCenter = lensCenter,
                    lensVelocity = lensVelocity,
                    pressEnergy = pressEnergy,
                    isHeaderBar = isHeaderBar,
                    rippleCenter = rippleCenter,
                    rippleProgress = rippleProgress
                ).asComposeRenderEffect()
            }
            if (effectRes.isFailure) {
                shaderExecutionFailed = true
                clipPath(clipPath) {
                    drawRect(color = backgroundFill)
                    drawRect(color = surfaceTint)
                }
                drawContent()
                return
            }
            layer.renderEffect = effectRes.getOrNull()
        }

        val paddedSize = IntSize(
            width = (ceil(w).toInt() + pad * 2).coerceIn(2, 4096),
            height = (ceil(h).toInt() + pad * 2).coerceIn(2, 4096)
        )

        val bgCoords = controller.backdropCoordinates
        val coords = selfCoords
        var rel = Offset.Zero
        var canSampleSource = false
        if (controller.hasRecordedFrame && bgCoords != null && coords != null && bgCoords.isAttached && coords.isAttached) {
            var cursor: LayoutCoordinates? = coords
            var isInsideSource = false
            while (cursor != null) {
                if (cursor === bgCoords || cursor == bgCoords) {
                    isInsideSource = true
                    break
                }
                cursor = cursor.parentLayoutCoordinates
            }
            if (!isInsideSource) {
                val relAttempt = runCatching { bgCoords.localPositionOf(coords, Offset.Zero) }.getOrNull()
                if (relAttempt != null) {
                    rel = relAttempt
                    canSampleSource = true
                }
            }
        }

        val currentVersion = controller.backdropVersion
        val relMoved = canSampleSource && (
            lastRecordedRelX.isNaN() ||
                kotlin.math.abs(lastRecordedRelX - rel.x) > 0.25f ||
                kotlin.math.abs(lastRecordedRelY - rel.y) > 0.25f
            )
        val needsRecord = lastRecordedVersion != currentVersion ||
            lastRecordedHasFrame != canSampleSource ||
            lastRecordedPaddedW != paddedSize.width ||
            lastRecordedPaddedH != paddedSize.height ||
            lastRecordedBgFill != backgroundFill ||
            relMoved

        if (needsRecord) {
            lastRecordedVersion = currentVersion
            lastRecordedHasFrame = canSampleSource
            lastRecordedPaddedW = paddedSize.width
            lastRecordedPaddedH = paddedSize.height
            lastRecordedBgFill = backgroundFill
            lastRecordedRelX = if (canSampleSource) rel.x else Float.NaN
            lastRecordedRelY = if (canSampleSource) rel.y else Float.NaN

            controller.isRecording = true
            try {
                layer.record(size = paddedSize) {
                    drawRect(backgroundFill)
                    if (canSampleSource) {
                        translate(left = padF - rel.x, top = padF - rel.y) {
                            drawLayer(controller.layer)
                        }
                    }
                }
            } finally {
                controller.isRecording = false
            }
        }

        clipPath(clipPath) {
            // 1. Live optically refracted + brightened background
            translate(left = -padF, top = -padF) {
                drawLayer(layer)
            }

            // 2. Translucent crystal tint + bottom optical lip sheen (cached per geometry/tint; zero per-frame Brush allocs)
            if (cachedSheenW != w || cachedSheenH != h || cachedSheenIsHeader != isHeaderBar || cachedSheenTint != surfaceTint) {
                cachedSheenW = w
                cachedSheenH = h
                cachedSheenIsHeader = isHeaderBar
                cachedSheenTint = surfaceTint
                if (isHeaderBar) {
                    cachedHeaderTintBrush = Brush.verticalGradient(
                        0.0f to surfaceTint,
                        0.78f to surfaceTint.copy(alpha = surfaceTint.alpha * 0.84f),
                        1.0f to surfaceTint.copy(alpha = surfaceTint.alpha * 0.34f)
                    )
                    val bottomH = (h * 0.24f).coerceAtLeast(1f)
                    cachedHeaderBottomBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            EuthopiarHeaderLiquidTokens.BottomSheenColor
                        ),
                        startY = (h - bottomH).coerceAtLeast(0f),
                        endY = h
                    )
                    cachedBodySheenBrush = null
                } else {
                    cachedHeaderTintBrush = null
                    cachedHeaderBottomBrush = null
                    cachedBodySheenBrush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = EuthopiarLiquidGlassTokens.SheenTopAlpha),
                            Color.White.copy(alpha = EuthopiarLiquidGlassTokens.SheenMidAlpha),
                            Color.Transparent
                        ),
                        start = Offset(w * 0.10f, 0f),
                        end = Offset(w * 0.65f, h * 0.90f)
                    )
                }
            }
            if (isHeaderBar) {
                cachedHeaderTintBrush?.let { drawRect(brush = it) }
                cachedHeaderBottomBrush?.let { drawRect(brush = it) }
            } else {
                drawRect(color = surfaceTint)
                cachedBodySheenBrush?.let { drawRect(brush = it) }
            }

            // 3. Perimeter specular catchlights (360° dual-caustic + prismatic corners; bottom-only grey for top header)
            if (hlShader != null) {
                val activeLightDir = lightState.direction
                val effectivePrism = if (isHeaderBar) 0f else prismStrength
                val hlDirty = cachedHlWidth != w ||
                    cachedHlHeight != h ||
                    cachedHlCornerTL != cornerRadii[0] ||
                    cachedHlCornerTR != cornerRadii[1] ||
                    cachedHlCornerBR != cornerRadii[2] ||
                    cachedHlCornerBL != cornerRadii[3] ||
                    cachedHlLightX != activeLightDir.x ||
                    cachedHlLightY != activeLightDir.y ||
                    cachedHlLensX != lensCenter.x ||
                    cachedHlLensY != lensCenter.y ||
                    cachedHlPress != pressEnergy ||
                    cachedHlIsHeader != nextHeaderFlag ||
                    cachedHlPrism != effectivePrism ||
                    (isHeaderBar && cachedHlHeaderColor != headerRimColor)

                if (hlDirty) {
                    cachedHlWidth = w
                    cachedHlHeight = h
                    cachedHlCornerTL = cornerRadii[0]
                    cachedHlCornerTR = cornerRadii[1]
                    cachedHlCornerBR = cornerRadii[2]
                    cachedHlCornerBL = cornerRadii[3]
                    cachedHlLightX = activeLightDir.x
                    cachedHlLightY = activeLightDir.y
                    cachedHlLensX = lensCenter.x
                    cachedHlLensY = lensCenter.y
                    cachedHlPress = pressEnergy
                    cachedHlIsHeader = nextHeaderFlag
                    cachedHlPrism = effectivePrism
                    cachedHlHeaderColor = headerRimColor

                    hlShader.setFloatUniform("size", w, h)
                    hlShader.setFloatUniform(
                        "cornerRadii",
                        cornerRadii[0],
                        cornerRadii[1],
                        cornerRadii[2],
                        cornerRadii[3]
                    )
                    if (isHeaderBar) {
                        hlShader.setColorUniform("color", headerRimColor.toArgb())
                        hlShader.setFloatUniform("lightDir", 0.0f, 1.0f)
                        hlShader.setFloatUniform("falloff", EuthopiarHeaderLiquidTokens.BottomRimFalloff)
                        hlShader.setFloatUniform("counterScale", 0.0f)
                        hlShader.setFloatUniform("counterFalloff", 2.0f)
                        hlShader.setFloatUniform("ambientRim", 0.0f)
                        hlShader.setFloatUniform("touchPos", 0.5f, 0.5f)
                        hlShader.setFloatUniform("pressEnergy", 0.0f)
                        hlShader.setFloatUniform("cornerBoost", 0.0f)
                        hlShader.setFloatUniform("prismStrength", 0.0f)
                    } else {
                        hlShader.setColorUniform("color", Color.White.toArgb())
                        hlShader.setFloatUniform("lightDir", activeLightDir.x, activeLightDir.y)
                        hlShader.setFloatUniform("falloff", EuthopiarLiquidGlassTokens.KeyLightFalloff)
                        hlShader.setFloatUniform("counterScale", EuthopiarLiquidGlassTokens.CounterLightScale)
                        hlShader.setFloatUniform("counterFalloff", EuthopiarLiquidGlassTokens.CounterLightFalloff)
                        hlShader.setFloatUniform("ambientRim", EuthopiarLiquidGlassTokens.AmbientPerimeterRim)
                        hlShader.setFloatUniform("touchPos", lensCenter.x, lensCenter.y)
                        hlShader.setFloatUniform("pressEnergy", pressEnergy)
                        hlShader.setFloatUniform("cornerBoost", EuthopiarLiquidGlassTokens.CornerSpecularBoost)
                        hlShader.setFloatUniform("prismStrength", effectivePrism)
                    }
                }

                if (isHeaderBar) {
                    hlShader.setFloatUniform("alphaScale", highlightAlpha * 0.18f)
                    drawIntoCanvas { canvas ->
                        canvas.drawOutline(outline, innerBevelPaint)
                    }
                    hlShader.setFloatUniform("alphaScale", highlightAlpha)
                    drawIntoCanvas { canvas ->
                        canvas.drawOutline(outline, highlightPaint)
                    }
                } else {
                    hlShader.setFloatUniform("alphaScale", highlightAlpha * 0.14f)
                    drawIntoCanvas { canvas ->
                        canvas.drawOutline(outline, innerBevelPaint)
                    }
                    hlShader.setFloatUniform("alphaScale", highlightAlpha)
                    drawIntoCanvas { canvas ->
                        canvas.drawOutline(outline, highlightPaint)
                    }
                }
            } else {
                drawOutline(
                    outline = outline,
                    color = (if (isHeaderBar) headerRimColor else Color.White).copy(alpha = (highlightAlpha * 0.35f).coerceIn(0.08f, 0.32f)),
                    style = Stroke(width = strokeWidthPx.coerceAtLeast(1f))
                )
            }
        }

        drawContent()
    }
}

/**
 * Floating Optical Liquid Glass surface for navigation capsules, rails, and non-nested headers.
 */
@Composable
fun LiquidGlassBackdropLayer(
    shape: Shape,
    cornerRadius: Dp,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    lensCenterNormalized: Offset = Offset(0.5f, 0.5f),
    lensVelocity: Float = 0f,
    pressProgress: Float = 0f,
    preset: LiquidGlassPreset = LiquidGlassPreset.FLOATING_CHROME,
    opticalBlurRadius: Dp = EuthopiarLiquidGlassTokens.specFor(preset).opticalBlurRadius,
    backdropControllerOverride: LiquidBackdropController? = null,
    rippleCenterNormalized: Offset = Offset(0.5f, 0.5f),
    rippleProgress: Float = 0f
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val backdropController = backdropControllerOverride ?: LocalLiquidBackdropController.current
    val lightState = LocalLiquidLightState.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val spec = remember(preset) { EuthopiarLiquidGlassTokens.specFor(preset) }
    val isHeaderBar = preset == LiquidGlassPreset.HEADER_BAR

    val canUseAgslLiquid = uiBlurEnabled &&
        !isLowEnd &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        backdropController != null

    val fallbackColor = GlassDefaults.navbarFallback(isAmoled)

    if (canUseAgslLiquid) {
        val activePress = if (reduceMotion) 0f else pressProgress.coerceIn(0f, 1f)
        val activeVel = if (reduceMotion) 0f else lensVelocity.coerceIn(-1f, 1f)
        val activeRipple = if (reduceMotion) 0f else rippleProgress.coerceIn(0f, 1f)
        val refractionHeightPx = with(density) { spec.refractionHeight.toPx() }
        val refractionAmountPx = with(density) { (spec.refractionAmount + spec.pressRefractionBoost * activePress).toPx() }
        val preBlurPx = with(density) { spec.hardwarePreBlurRadius.toPx() }
        val interiorBlurPx = with(density) { opticalBlurRadius.toPx() }
        val paddingPx = maxOf(interiorBlurPx, refractionHeightPx, refractionAmountPx) + preBlurPx + with(density) { 6.dp.toPx() }
        val cornerPx = with(density) { cornerRadius.toPx() }
        val dispersion = if (reduceMotion) 0f else spec.dispersion
        val prismStrength = when (preset) {
            LiquidGlassPreset.HEADER_BAR -> 0f
            LiquidGlassPreset.COMPACT_PILL -> EuthopiarLiquidGlassTokens.PrismaticCausticPill
            else -> EuthopiarLiquidGlassTokens.PrismaticCausticChrome
        }
        val surfaceTint = if (isHeaderBar) {
            EuthopiarHeaderLiquidTokens.glazeFill(isAmoled)
        } else {
            EuthopiarLiquidGlassTokens.glazeFill(isAmoled)
        }
        val highlightAlpha = if (isHeaderBar) {
            EuthopiarHeaderLiquidTokens.rimAlpha(isAmoled)
        } else {
            EuthopiarLiquidGlassTokens.highlightAlpha(isAmoled, activePress)
        }
        val strokeWidthPx = with(density) { spec.strokeWidth.toPx() }
        val strokeBlurPx = with(density) { spec.strokeBlurRadius.toPx() }
        val backgroundFill = if (isHeaderBar) {
            EuthopiarHeaderLiquidTokens.backdropBaseFill(isAmoled)
        } else {
            EuthopiarLiquidGlassTokens.backdropBaseFill(isAmoled)
        }

        Box(
            modifier = modifier
                .clip(shape)
                .then(
                    LiquidGlassApi33.createBackdropModifier(
                        controller = backdropController!!,
                        shape = shape,
                        cornerRadiusPx = cornerPx,
                        paddingPx = paddingPx,
                        refractionHeightPx = refractionHeightPx,
                        refractionAmountPx = refractionAmountPx,
                        preBlurPx = preBlurPx,
                        chromaticAberration = dispersion,
                        depthEffect = spec.depthEffect,
                        lensCenter = lensCenterNormalized,
                        lensVelocity = activeVel,
                        pressEnergy = activePress,
                        lightState = lightState,
                        surfaceTint = surfaceTint,
                        highlightAlpha = highlightAlpha,
                        strokeWidthPx = strokeWidthPx,
                        strokeBlurPx = strokeBlurPx,
                        backgroundFill = backgroundFill,
                        isHeaderBar = isHeaderBar,
                        rippleCenter = rippleCenterNormalized,
                        rippleProgress = activeRipple,
                        prismStrength = prismStrength
                    )
                )
        )
    } else {
        val canHaze = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null
        Box(
            modifier = modifier
                .clip(shape)
                .then(
                    if (canHaze) {
                        Modifier.hazeEffect(state = hazeState!!) {
                            backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                            blurRadius = if (isHeaderBar) {
                                EuthopiarLiquidGlassTokens.CrystalBlurRadius
                            } else {
                                EuthopiarLiquidGlassTokens.OverlayCrystalBlurRadius
                            }
                            tints = if (isHeaderBar) {
                                listOf(HazeTint(EuthopiarHeaderLiquidTokens.glazeFill(isAmoled)))
                            } else {
                                EuthopiarLiquidGlassTokens.crystalHazeTints(
                                    isAmoled = isAmoled,
                                    variant = LiquidGlassVariant.DARK_CRYSTAL
                                )
                            }
                            noiseFactor = EuthopiarLiquidGlassTokens.CrystalNoiseFactor
                            fallbackTint = HazeTint(fallbackColor)
                        }
                    } else {
                        Modifier.background(fallbackColor, shape)
                    }
                )
                .then(
                    if (isHeaderBar) {
                        Modifier.headerBottomEdgeIllumination(
                            glowColor = EuthopiarHeaderHazeTokens.BottomGlowColor,
                            glowAlpha = EuthopiarHeaderHazeTokens.BottomGlowAlpha,
                            glowHeight = EuthopiarHeaderHazeTokens.BottomGlowHeight,
                            rimBrush = EuthopiarHeaderHazeTokens.bottomRimBrush(isAmoled),
                            rimWidth = EuthopiarHeaderHazeTokens.BottomRimWidth
                        )
                    } else {
                        Modifier.liquidGlassButtonEdgeOverlay(
                            shape = shape,
                            isAmoled = isAmoled,
                            lightState = lightState
                        )
                    }
                )
        )
    }
}

/**
 * Reusable live AGSL Liquid Glass backdrop modifier for floating pills, snackbars, and cards.
 * Draws the refracted backdrop, meniscus highlights, and specular rim directly behind the composable's content.
 */
@Composable
fun Modifier.liquidGlassBackdrop(
    shape: Shape,
    cornerRadius: Dp,
    preset: LiquidGlassPreset = LiquidGlassPreset.COMPACT_PILL,
    lensCenterNormalized: Offset = Offset(0.5f, 0.5f),
    lensVelocity: Float = 0f,
    pressProgress: Float = 0f,
    backdropControllerOverride: LiquidBackdropController? = null,
    rippleCenterNormalized: Offset = Offset(0.5f, 0.5f),
    rippleProgress: Float = 0f
): Modifier {
    val context = LocalContext.current
    val density = LocalDensity.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val backdropController = backdropControllerOverride ?: LocalLiquidBackdropController.current
    val lightState = LocalLiquidLightState.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }

    if (!uiBlurEnabled || isLowEnd || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || backdropController == null) {
        return this
    }

    val spec = remember(preset) { EuthopiarLiquidGlassTokens.specFor(preset) }
    val activePress = if (reduceMotion) 0f else pressProgress.coerceIn(0f, 1f)
    val activeVel = if (reduceMotion) 0f else lensVelocity.coerceIn(-1f, 1f)
    val activeRipple = if (reduceMotion) 0f else rippleProgress.coerceIn(0f, 1f)
    val refractionHeightPx = with(density) { spec.refractionHeight.toPx() }
    val refractionAmountPx = with(density) { (spec.refractionAmount + spec.pressRefractionBoost * activePress).toPx() }
    val preBlurPx = with(density) { spec.hardwarePreBlurRadius.toPx() }
    val interiorBlurPx = with(density) { spec.opticalBlurRadius.toPx() }
    val paddingPx = maxOf(interiorBlurPx, refractionHeightPx, refractionAmountPx) + preBlurPx + with(density) { 6.dp.toPx() }
    val cornerPx = with(density) { cornerRadius.toPx() }
    val dispersion = if (reduceMotion) 0f else spec.dispersion
    val prismStrength = when (preset) {
        LiquidGlassPreset.HEADER_BAR -> 0f
        LiquidGlassPreset.COMPACT_PILL -> EuthopiarLiquidGlassTokens.PrismaticCausticPill
        else -> EuthopiarLiquidGlassTokens.PrismaticCausticChrome
    }

    return this
        .clip(shape)
        .then(
            LiquidGlassApi33.createBackdropModifier(
                controller = backdropController,
                shape = shape,
                cornerRadiusPx = cornerPx,
                paddingPx = paddingPx,
                refractionHeightPx = refractionHeightPx,
                refractionAmountPx = refractionAmountPx,
                preBlurPx = preBlurPx,
                chromaticAberration = dispersion,
                depthEffect = spec.depthEffect,
                lensCenter = lensCenterNormalized,
                lensVelocity = activeVel,
                pressEnergy = activePress,
                lightState = lightState,
                surfaceTint = EuthopiarLiquidGlassTokens.glazeFill(isAmoled),
                highlightAlpha = EuthopiarLiquidGlassTokens.highlightAlpha(isAmoled, activePress),
                strokeWidthPx = with(density) { spec.strokeWidth.toPx() },
                strokeBlurPx = with(density) { spec.strokeBlurRadius.toPx() },
                backgroundFill = EuthopiarLiquidGlassTokens.backdropBaseFill(isAmoled),
                isHeaderBar = preset == LiquidGlassPreset.HEADER_BAR,
                rippleCenter = rippleCenterNormalized,
                rippleProgress = activeRipple,
                prismStrength = prismStrength
            )
        )
}

/**
 * Safe non-nested Apple Liquid Glass / Frosted Glass surface modifier for buttons and pills inside screens
 * (such as Hero Play/Details/Watchlist & Header circular actions). Uses Haze backdrop without nested
 * `GraphicsLayer.record` calls, paired with crisp Liquid Glass or Apple Frosted edge lighting and
 * white-tinted button feedback.
 */
@Composable
fun Modifier.adaptiveGlassSurface(
    shape: Shape,
    cornerRadius: Dp,
    hazeState: HazeState?,
    appleHazeMaterial: EuthopiarGlassTokens.AppleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
    pressProgress: Float = 0f,
    isAmoled: Boolean = LocalAmoledMode.current,
    variant: LiquidGlassVariant = LiquidGlassVariant.DARK_CRYSTAL,
    touchPointNormalized: Offset = Offset(0.5f, 0.5f),
    pressState: LiquidPressState? = null,
    customFillColor: Color? = null
): Modifier {
    val glassStyle = LocalGlassStyle.current
    val context = LocalContext.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null
    val activePress = pressProgress.coerceIn(0f, 1f)

    val fallbackColor = when (variant) {
        LiquidGlassVariant.PROMINENT_LIGHT -> Color.White.copy(alpha = 0.88f + 0.10f * activePress)
        LiquidGlassVariant.DARK_CRYSTAL -> GlassDefaults.navbarFallback(isAmoled)
    }

    if (glassStyle == GlassStyle.LIQUID) {
        return this
            .clip(shape)
            .then(
                if (canBlur) {
                    Modifier.hazeEffect(state = hazeState!!) {
                        backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                        blurRadius = EuthopiarLiquidGlassTokens.CrystalBlurRadius
                        tints = EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = variant,
                            pressProgress = activePress
                        )
                        noiseFactor = EuthopiarLiquidGlassTokens.CrystalNoiseFactor
                        fallbackTint = HazeTint(fallbackColor)
                    }
                } else {
                    Modifier.background(fallbackColor, shape)
                }
            )
            .liquidGlassButtonEdgeOverlay(
                shape = shape,
                isAmoled = isAmoled,
                variant = variant,
                pressProgress = activePress,
                touchNormalized = touchPointNormalized,
                lightState = LocalLiquidLightState.current,
                pressState = pressState
            )
    }

    return this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = EuthopiarGlassTokens.AppleFrostBlurRadius
                    tints = when (variant) {
                        LiquidGlassVariant.PROMINENT_LIGHT -> listOf(
                            HazeTint(Color.White.copy(alpha = 0.88f + 0.10f * activePress))
                        )
                        LiquidGlassVariant.DARK_CRYSTAL -> EuthopiarGlassTokens.appleDarkTints(
                            material = appleHazeMaterial,
                            isAmoled = isAmoled,
                            customFill = customFillColor
                        )
                    }
                    noiseFactor = EuthopiarGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(fallbackColor)
                }
            } else {
                Modifier.background(fallbackColor, shape)
            }
        )
        .appleFrostedEdgeIllumination(
            shape = shape,
            isAmoled = isAmoled,
            borderWidth = 0.85.dp,
            showBodySheen = false,
            showInnerTopGlow = canBlur,
            pressProgress = activePress,
            touchNormalized = touchPointNormalized
        )
}
