package com.voi.app.core.theme

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.voi.app.R
import com.voi.app.core.model.SessionBadgeState
import com.voi.app.core.model.UserSummaryDto
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

@DrawableRes
fun courtCoverDrawable(index: Int): Int = when (index) {
    2 -> R.drawable.court_cover_2
    3 -> R.drawable.court_cover_3
    4 -> R.drawable.court_cover_4
    else -> R.drawable.court_cover_1
}

@Composable
fun VoiCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(VoiSpacing.lg),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalVoiColors.current
    val shape = RoundedCornerShape(VoiRadius.card)
    val baseModifier = if (elevated && !colors.isDark) {
        modifier.shadow(
            elevation = 6.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.06f),
            spotColor = Color.Black.copy(alpha = 0.08f)
        )
    } else {
        modifier
    }

    Surface(
        modifier = baseModifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = colors.surface
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun VoiProminentButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    containerColor: Color = LocalVoiColors.current.court,
    contentColor: Color = Color.White,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(VoiRadius.control),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.4f),
            disabledContentColor = contentColor.copy(alpha = 0.7f)
        ),
        contentPadding = PaddingValues(horizontal = VoiSpacing.lg)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = contentColor
            )
            Spacer(Modifier.width(VoiSpacing.sm))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(VoiSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun VoiTintedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalVoiColors.current.court,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(VoiRadius.control),
        colors = ButtonDefaults.buttonColors(
            containerColor = tint.copy(alpha = 0.14f),
            contentColor = tint,
            disabledContainerColor = tint.copy(alpha = 0.06f),
            disabledContentColor = tint.copy(alpha = 0.45f)
        ),
        elevation = null,
        contentPadding = PaddingValues(horizontal = VoiSpacing.lg)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(VoiSpacing.xs))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CapsuleLabel(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    backgroundColor: Color = LocalVoiColors.current.fill,
    contentColor: Color = LocalVoiColors.current.ink
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
fun statusColorFor(state: SessionBadgeState): Color {
    val colors = LocalVoiColors.current
    return when (state) {
        SessionBadgeState.CANCELLED -> colors.destructive
        SessionBadgeState.ENDED -> colors.muted
        SessionBadgeState.FULL, SessionBadgeState.FILLING_UP -> colors.accent
        SessionBadgeState.SOON, SessionBadgeState.OPEN -> colors.court
    }
}

@Composable
fun AvatarView(
    url: String?,
    initials: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiColors.current
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.court.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        if (!url.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = initials,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    InitialsText(initials = initials, size = size, color = colors.court)
                },
                loading = {
                    InitialsText(initials = initials, size = size, color = colors.court)
                }
            )
        } else {
            InitialsText(initials = initials, size = size, color = colors.court)
        }
    }
}

@Composable
private fun InitialsText(initials: String, size: Dp, color: Color) {
    Text(
        text = initials,
        color = color,
        fontWeight = FontWeight.Bold,
        fontSize = (size.value * 0.38f).sp,
        maxLines = 1
    )
}

@Composable
fun AvatarStack(
    players: List<UserSummaryDto>,
    maxShown: Int = 5,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiColors.current
    val shown = players.take(maxShown)
    val overflow = (players.size - maxShown).coerceAtLeast(0)
    val avatarSize = 30.dp
    val overlap = 20.dp

    val totalCount = shown.size + if (overflow > 0) 1 else 0
    if (totalCount == 0) return

    Box(
        modifier = modifier
            .height(avatarSize)
            .width(avatarSize + overlap * (totalCount - 1))
    ) {
        shown.forEachIndexed { index, player ->
            AvatarView(
                url = player.avatarUrl,
                initials = player.initials,
                size = avatarSize,
                modifier = Modifier
                    .offset(x = overlap * index)
                    .border(2.dp, colors.surface, CircleShape)
            )
        }
        if (overflow > 0) {
            Box(
                modifier = Modifier
                    .offset(x = overlap * shown.size)
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(colors.fill)
                    .border(2.dp, colors.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$overflow",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted
                )
            }
        }
    }
}

/**
 * 3-tier court cover image: remote URL (post image or canonical venue photo)
 * with graceful fallback to deterministic bundled `court_cover_1..4`.
 */
@Composable
fun SessionCoverImage(
    url: String?,
    fallbackIndex: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val fallbackRes = courtCoverDrawable(fallbackIndex)
    val context = LocalContext.current

    if (!url.isNullOrBlank()) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
            loading = {
                Image(
                    painter = painterResource(fallbackRes),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            },
            error = {
                Image(
                    painter = painterResource(fallbackRes),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        )
    } else {
        Image(
            painter = painterResource(fallbackRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

@Composable
fun QrCodeCard(
    content: String,
    size: Dp = 220.dp,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(content) { generateQrBitmap(content, 512) }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(VoiRadius.prominent),
        color = Color.White,
        border = BorderStroke(0.5.dp, Color(0x22000000))
    ) {
        Box(
            modifier = Modifier.padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "QR Code",
                    modifier = Modifier.size(size)
                )
            }
        }
    }
}

fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
    if (content.isBlank()) return null
    return runCatching {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }.getOrNull()
}

@Composable
fun GoogleLogoMark(modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = size.minDimension * 0.2f, cap = StrokeCap.Butt)
        val inset = size.minDimension * 0.12f
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        val topLeft = Offset(inset, inset)
        // Red top-left
        drawArc(Color(0xFFEA4335), 215f, 105f, false, topLeft, arcSize, style = stroke)
        // Yellow bottom-left
        drawArc(Color(0xFFFBBC05), 140f, 75f, false, topLeft, arcSize, style = stroke)
        // Green bottom
        drawArc(Color(0xFF34A853), 45f, 95f, false, topLeft, arcSize, style = stroke)
        // Blue right
        drawArc(Color(0xFF4285F4), -10f, 55f, false, topLeft, arcSize, style = stroke)
        // Horizontal bar
        val midY = size.height / 2f
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.52f, midY),
            end = Offset(size.width - inset * 0.6f, midY),
            strokeWidth = size.minDimension * 0.19f
        )
    }
}

@Composable
fun VoiSectionHeader(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = LocalVoiColors.current.ink
        )
        trailing?.invoke()
    }
}

@Composable
fun VoiEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = VoiSpacing.xl, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(44.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(VoiSpacing.xs))
            VoiTintedButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun VoiErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = "Retry",
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VoiRadius.control))
            .background(colors.destructive.copy(alpha = 0.12f))
            .padding(VoiSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VoiSpacing.sm)
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = colors.destructive,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.destructive,
            modifier = Modifier.weight(1f)
        )
        if (onRetry != null) {
            Text(
                text = retryLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.destructive,
                modifier = Modifier.clickable(onClick = onRetry)
            )
        }
    }
}

data class MapPinItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val lat: Double,
    val lng: Double,
    val isCommunity: Boolean
)

/**
 * Interactive or embedded OSMDroid map displaying strictly verified venue pins.
 * Zero paid map API keys required.
 */
@Composable
fun VerifiedVenueMap(
    pins: List<MapPinItem>,
    interactive: Boolean,
    onPinSelected: ((MapPinItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(interactive)
            isClickable = interactive
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        }
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose { mapView.onPause() }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.clip(RoundedCornerShape(VoiRadius.control)),
        update = { view ->
            view.overlays.clear()
            if (pins.isNotEmpty()) {
                val centerLat = pins.map { it.lat }.average()
                val centerLng = pins.map { it.lng }.average()
                view.controller.setZoom(if (pins.size == 1) 15.5 else 12.5)
                view.controller.setCenter(GeoPoint(centerLat, centerLng))
                for (pin in pins) {
                    val marker = Marker(view).apply {
                        position = GeoPoint(pin.lat, pin.lng)
                        title = pin.title
                        snippet = pin.subtitle
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        setOnMarkerClickListener { _, _ ->
                            onPinSelected?.invoke(pin)
                            true
                        }
                    }
                    view.overlays.add(marker)
                }
            }
            view.invalidate()
        }
    )
}
