package com.kuneplay.app.ui.gifts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.theme.AppFontFamily
import java.util.Locale

private val TagShape = RoundedCornerShape(5.dp)

/**
 * Adds crisp dark-mode depth elevation beneath pure white active/focused controls.
 */
fun Modifier.whiteFocusElevation(
    shape: Shape,
    elevation: Dp = 8.dp,
): Modifier = this.shadow(
    elevation = elevation,
    shape = shape,
    ambientColor = Color.Black.copy(alpha = 0.48f),
    spotColor = Color.Black.copy(alpha = 0.56f),
)

/**
 * Provider mark rendered inside donation option boxes (handles known and future providers).
 */
@Composable
fun ProviderBrandIcon(
    brandStyle: String,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
) {
    when (brandStyle.trim().lowercase(Locale.US)) {
        "kofi" -> {
            Canvas(modifier = modifier.size(size)) {
                val w = this.size.width
                val h = this.size.height
                // Cup body
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.14f, h * 0.28f),
                    size = Size(w * 0.56f, h * 0.52f),
                    cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                )
                // Cup handle
                drawArc(
                    color = Color.White,
                    startAngle = -80f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(w * 0.56f, h * 0.34f),
                    size = Size(w * 0.30f, h * 0.32f),
                    style = Stroke(width = w * 0.10f, cap = StrokeCap.Round),
                )
                // Tiny coral heart inside cup
                val heart = Path().apply {
                    moveTo(w * 0.42f, h * 0.67f)
                    cubicTo(w * 0.24f, h * 0.56f, w * 0.26f, h * 0.41f, w * 0.35f, h * 0.41f)
                    cubicTo(w * 0.39f, h * 0.41f, w * 0.41f, h * 0.44f, w * 0.42f, h * 0.47f)
                    cubicTo(w * 0.43f, h * 0.44f, w * 0.45f, h * 0.41f, w * 0.49f, h * 0.41f)
                    cubicTo(w * 0.58f, h * 0.41f, w * 0.60f, h * 0.56f, w * 0.42f, h * 0.67f)
                    close()
                }
                drawPath(heart, color = Color(0xFFF57394))
            }
        }
        "bmac" -> Icon(
            imageVector = Icons.Outlined.Coffee,
            contentDescription = null,
            tint = tint,
            modifier = modifier.size(size),
        )
        "github" -> Icon(
            imageVector = Icons.Outlined.Favorite,
            contentDescription = null,
            tint = Color(0xFFEA4AAA),
            modifier = modifier.size(size),
        )
        "razorpay" -> Icon(
            imageVector = Icons.Outlined.CurrencyRupee,
            contentDescription = null,
            tint = tint,
            modifier = modifier.size(size),
        )
        else -> Icon(
            imageVector = Icons.Outlined.OpenInNew,
            contentDescription = null,
            tint = tint,
            modifier = modifier.size(size),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentMethodTagRow(
    methods: List<String>,
    brandStyle: String,
    modifier: Modifier = Modifier,
) {
    if (methods.isEmpty()) return

    val styleKey = brandStyle.trim().lowercase(Locale.US)
    val chipBg: Color
    val chipInk: Color
    val chipBorder: Color
    when (styleKey) {
        "kofi" -> {
            chipBg = Color.White.copy(alpha = 0.96f)
            chipInk = Color(0xFF141720)
            chipBorder = Color.Transparent
        }
        "bmac" -> {
            chipBg = Color(0xFF11141C).copy(alpha = 0.90f)
            chipInk = Color(0xFFEEF0F5)
            chipBorder = Color.Transparent
        }
        else -> {
            chipBg = Color.White.copy(alpha = 0.08f)
            chipInk = Color.White.copy(alpha = 0.92f)
            chipBorder = Color.White.copy(alpha = 0.11f)
        }
    }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        methods.forEach { rawKey ->
            PaymentMethodTagChip(
                methodKey = rawKey,
                bgColor = chipBg,
                inkColor = chipInk,
                borderColor = chipBorder,
            )
        }
    }
}

@Composable
private fun PaymentMethodTagChip(
    methodKey: String,
    bgColor: Color,
    inkColor: Color,
    borderColor: Color,
) {
    val clean = methodKey.trim().lowercase(Locale.US)
    val label = when (clean) {
        "paypal" -> "PayPal"
        "visa" -> "Visa"
        "mastercard", "mc" -> "Mastercard"
        "amex" -> "Amex"
        "discover" -> "Discover"
        "link" -> "Link"
        "upi" -> "UPI"
        "rupay" -> "RuPay"
        else -> clean.replace('_', ' ').replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
        }
    }

    Row(
        modifier = Modifier
            .height(20.dp)
            .clip(TagShape)
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(0.6.dp, borderColor, TagShape)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PaymentMethodMiniMark(methodKey = clean, inkColor = inkColor)
        Text(
            text = label,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                lineHeight = 10.sp,
                color = inkColor,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun PaymentMethodMiniMark(
    methodKey: String,
    inkColor: Color,
) {
    when (methodKey) {
        "paypal" -> {
            Canvas(modifier = Modifier.size(width = 8.dp, height = 10.dp)) {
                val w = size.width
                val h = size.height
                val p1 = Path().apply {
                    moveTo(w * 0.16f, h * 0.92f)
                    lineTo(w * 0.34f, h * 0.14f)
                    lineTo(w * 0.68f, h * 0.14f)
                    cubicTo(w * 0.90f, h * 0.14f, w * 0.96f, h * 0.30f, w * 0.88f, h * 0.48f)
                    cubicTo(w * 0.80f, h * 0.64f, w * 0.62f, h * 0.66f, w * 0.42f, h * 0.66f)
                    lineTo(w * 0.34f, h * 0.92f)
                    close()
                }
                drawPath(p1, color = Color(0xFF0070BA))
            }
        }
        "mastercard", "mc" -> {
            Canvas(modifier = Modifier.size(width = 13.dp, height = 8.dp)) {
                val r = size.height * 0.46f
                val cy = size.height * 0.5f
                drawCircle(color = Color(0xFFEB001B), radius = r, center = Offset(size.width * 0.34f, cy))
                drawCircle(color = Color(0xFFF79E1B).copy(alpha = 0.92f), radius = r, center = Offset(size.width * 0.66f, cy))
            }
        }
        "amex" -> {
            Canvas(modifier = Modifier.size(width = 9.dp, height = 8.dp)) {
                drawRoundRect(
                    color = Color(0xFF006FCF),
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                )
                drawLine(
                    color = Color.White,
                    start = Offset(size.width * 0.22f, size.height * 0.5f),
                    end = Offset(size.width * 0.78f, size.height * 0.5f),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        "discover" -> {
            Canvas(modifier = Modifier.size(8.dp)) {
                drawCircle(color = Color(0xFFFF6000), radius = size.minDimension * 0.46f)
            }
        }
        "link" -> {
            Canvas(modifier = Modifier.size(9.dp)) {
                val w = size.width
                val h = size.height
                drawRoundRect(
                    color = Color(0xFF00D66F),
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(2.4.dp.toPx(), 2.4.dp.toPx()),
                )
                val stroke = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawLine(Color(0xFF08140E), Offset(w * 0.34f, h * 0.24f), Offset(w * 0.34f, h * 0.76f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                val chev = Path().apply {
                    moveTo(w * 0.66f, h * 0.27f)
                    lineTo(w * 0.38f, h * 0.50f)
                    lineTo(w * 0.68f, h * 0.75f)
                }
                drawPath(chev, color = Color(0xFF08140E), style = stroke)
            }
        }
        "upi" -> {
            Canvas(modifier = Modifier.size(width = 10.dp, height = 8.dp)) {
                val w = size.width
                val h = size.height
                val p1 = Path().apply {
                    moveTo(0f, h * 0.1f)
                    lineTo(w * 0.58f, h * 0.5f)
                    lineTo(0f, h * 0.9f)
                    close()
                }
                val p2 = Path().apply {
                    moveTo(w * 0.40f, h * 0.1f)
                    lineTo(w, h * 0.5f)
                    lineTo(w * 0.40f, h * 0.9f)
                    close()
                }
                drawPath(p1, color = Color(0xFF34C759))
                drawPath(p2, color = Color(0xFFE5A93C).copy(alpha = 0.92f))
            }
        }
        "rupay" -> {
            Canvas(modifier = Modifier.size(width = 6.dp, height = 8.dp)) {
                val path = Path().apply {
                    moveTo(0f, size.height * 0.1f)
                    lineTo(size.width, size.height * 0.5f)
                    lineTo(0f, size.height * 0.9f)
                    close()
                }
                drawPath(path, color = inkColor)
            }
        }
        else -> Unit
    }
}
