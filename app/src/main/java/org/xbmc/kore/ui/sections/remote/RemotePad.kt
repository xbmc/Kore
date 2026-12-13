package org.xbmc.kore.ui.sections.remote

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.preference.PreferenceManager
import com.google.android.material.color.MaterialColors
import org.xbmc.kore.R
import org.xbmc.kore.Settings
import com.google.android.material.R as MaterialR

object RemotePad {
    interface Listener {
        fun leftButtonClicked()
        fun rightButtonClicked()
        fun upButtonClicked()
        fun downButtonClicked()
        fun selectButtonClicked()
        fun backButtonClicked()
        fun infoButtonClicked()
        fun infoButtonLongClicked(): Boolean
        fun contextButtonClicked()
        fun osdButtonClicked()
        fun seek(forward: Boolean): Boolean
    }

    @JvmStatic
    fun bind(view: ComposeView, listener: Listener) {
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        // Resolve the Activity's palette, including Kore's explicit theme and Pixel dynamic colors.
        fun color(attr: Int) = Color(MaterialColors.getColor(view, attr))
        val surface = MaterialColors.getColor(view, MaterialR.attr.colorSurface)
        val base = if (MaterialColors.isColorLight(surface)) lightColorScheme() else darkColorScheme()
        val colors = base.copy(
            primary = color(MaterialR.attr.colorPrimary),
            onPrimary = color(MaterialR.attr.colorOnPrimary),
            surface = Color(surface),
            surfaceContainer = color(MaterialR.attr.colorSurfaceContainer),
            surfaceContainerHigh = color(MaterialR.attr.colorSurfaceContainerHigh),
            onSurface = color(MaterialR.attr.colorOnSurface),
            onSurfaceVariant = color(MaterialR.attr.colorOnSurfaceVariant),
            outline = color(MaterialR.attr.colorOutline)
        )
        view.setContent {
            MaterialTheme(colorScheme = colors) {
                RemoteControls(listener)
            }
        }
    }
}

@Composable
private fun RemoteControls(listener: RemotePad.Listener) {
    val view = LocalView.current
    val prefs = remember(view) { PreferenceManager.getDefaultSharedPreferences(view.context) }
    fun feedback(tick: Boolean = false) {
        if (!prefs.getBoolean(Settings.KEY_PREF_VIBRATE_REMOTE_BUTTONS, Settings.DEFAULT_PREF_VIBRATE_REMOTE_BUTTONS)) return
        val effect = when {
            !tick -> HapticFeedbackConstants.VIRTUAL_KEY
            Build.VERSION.SDK_INT >= 34 -> HapticFeedbackConstants.SEGMENT_TICK
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(effect)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Touchpad(Modifier.fillMaxWidth().weight(1f)) { action ->
            when (action) {
                RemoteAction.LEFT -> listener.leftButtonClicked()
                RemoteAction.RIGHT -> listener.rightButtonClicked()
                RemoteAction.UP -> listener.upButtonClicked()
                RemoteAction.DOWN -> listener.downButtonClicked()
                RemoteAction.SELECT -> listener.selectButtonClicked()
                RemoteAction.CONTEXT -> listener.contextButtonClicked()
                RemoteAction.SEEK_BACK, RemoteAction.SEEK_FORWARD ->
                    if (!listener.seek(action == RemoteAction.SEEK_FORWARD)) return@Touchpad
            }
            feedback(tick = action != RemoteAction.SELECT && action != RemoteAction.CONTEXT)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RemoteKey(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), primary = true) {
                feedback()
                listener.backButtonClicked()
            }
            RemoteKey(Icons.Rounded.Menu, stringResource(R.string.osd)) {
                feedback()
                listener.osdButtonClicked()
            }
            RemoteKey(Icons.Rounded.Info, stringResource(R.string.info),
                onHold = { feedback(); listener.infoButtonLongClicked() }) {
                feedback()
                listener.infoButtonClicked()
            }
        }
    }
}

@Composable
private fun RowScope.RemoteKey(
    icon: ImageVector,
    label: String,
    primary: Boolean = false,
    onHold: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (primary) colors.onPrimary else colors.onSurface
    val largeText = LocalDensity.current.fontScale > 1.25f
    Row(
        modifier = Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp))
            .background(if (primary) colors.primary else colors.surfaceContainerHigh)
            .combinedClickable(
                role = Role.Button, onClick = onClick, onLongClick = onHold, hapticFeedbackEnabled = false,
                onLongClickLabel = if (onHold != null) stringResource(R.string.codec_info) else null
            ).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!largeText) Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(21.dp))
        Text(label, color = foreground, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Touchpad(modifier: Modifier, dispatch: (RemoteAction) -> Unit) {
    val send by rememberUpdatedState(dispatch)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val enabled = lifecycle == Lifecycle.State.RESUMED && LocalWindowInfo.current.isWindowFocused
    val name = stringResource(R.string.remote_touchpad)
    val select = stringResource(R.string.select)
    val context = stringResource(R.string.remote_context)
    val actions = listOf(
        CustomAccessibilityAction(stringResource(R.string.left)) { send(RemoteAction.LEFT); true },
        CustomAccessibilityAction(stringResource(R.string.right)) { send(RemoteAction.RIGHT); true },
        CustomAccessibilityAction(stringResource(R.string.up)) { send(RemoteAction.UP); true },
        CustomAccessibilityAction(stringResource(R.string.down)) { send(RemoteAction.DOWN); true }
    )
    var touch by remember { mutableStateOf<Offset?>(null) }
    val idle by remember { derivedStateOf { touch == null } }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(36.dp)
    val padColor = colors.surfaceContainer
    BoxWithConstraints(modifier.clip(shape)
        .background(Brush.verticalGradient(listOf(lerp(padColor, colors.primary, .07f), padColor)))
        .border(1.dp, colors.outline.copy(alpha = .28f), shape)
        .clearAndSetSemantics {
            contentDescription = name
            role = Role.Button
            onClick(select) { send(RemoteAction.SELECT); true }
            onLongClick(context) { send(RemoteAction.CONTEXT); true }
            customActions = actions
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectRemoteGestures(onPosition = { touch = it }, send = { send(it) })
        }, contentAlignment = Alignment.Center
    ) {
        PadSurface { touch }
        if (idle) {
            val textHeight = maxHeight / LocalDensity.current.fontScale
            Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (textHeight > 168.dp) {
                    SwipeMark(colors.primary)
                    Spacer(Modifier.height(14.dp))
                }
                if (textHeight > 40.dp) {
                    Text(stringResource(R.string.remote_swipe), style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface, textAlign = TextAlign.Center)
                }
                if (textHeight > 98.dp) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.remote_hint), style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private suspend fun PointerInputScope.detectRemoteGestures(
    onPosition: (Offset?) -> Unit,
    send: (RemoteAction) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onPosition(down.position)
        val start = SystemClock.uptimeMillis()
        val gesture = RemoteGesture(
            size.width / density, size.height / density,
            down.position.x / density, down.position.y / density,
            viewConfiguration.longPressTimeoutMillis, viewConfiguration.touchSlop / density
        )
        try {
            while (!gesture.done) {
                val deadline = gesture.deadline
                val event = if (deadline == null) awaitPointerEvent() else
                    withTimeoutOrNull((deadline - (SystemClock.uptimeMillis() - start)).coerceAtLeast(1)) {
                        awaitPointerEvent()
                    }
                if (event == null) {
                    gesture.timeout(SystemClock.uptimeMillis() - start)?.let(send)
                    continue
                }
                if (event.changes.any { it.isConsumed }) break
                val active = event.changes.filter { it.pressed }
                event.changes.forEach { it.consume() }
                if (active.isEmpty()) {
                    // Some devices coalesce the last movement into the up event.
                    val up = event.changes.singleOrNull()
                    if (up != null) {
                        gesture.move(up.position.x / density, up.position.y / density,
                            up.uptimeMillis - down.uptimeMillis)?.let(send)
                    }
                    gesture.release()?.let(send)
                    break
                }
                val center = active.fold(Offset.Zero) { p, change ->
                    p + change.position
                } / active.size.toFloat()
                onPosition(center)
                gesture.move(center.x / density, center.y / density,
                    active.first().uptimeMillis - down.uptimeMillis, active.size)?.let(send)
            }
        } finally {
            onPosition(null)
        }
    }
}

@Composable
private fun SwipeMark(tint: Color) {
    Canvas(Modifier.size(64.dp, 36.dp)) {
        // A curved swipe trail with a solid fingertip and a fading origin.
        val start = Offset(10.dp.toPx(), 26.dp.toPx())
        val end = Offset(54.dp.toPx(), 10.dp.toPx())
        val trail = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(center.x, start.y, center.x, end.y, end.x, end.y)
        }
        drawPath(trail, Brush.horizontalGradient(listOf(tint.copy(alpha = .15f), tint)),
            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(tint.copy(alpha = .4f), 4.dp.toPx(), start)
        drawCircle(tint.copy(alpha = .18f), 11.dp.toPx(), end)
        drawCircle(tint, 6.dp.toPx(), end)
    }
}

@Composable
private fun PadSurface(touch: () -> Offset?) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxSize()) {
        val point = touch()
        val spacing = 18.dp.toPx()
        val columns = ((size.width / 2 - spacing) / spacing).toInt()
        val rows = ((size.height / 2 - spacing) / spacing).toInt()
        val fadeRadius = 144.dp.toPx()
        for (x in -columns..columns) for (y in -rows..rows) {
            val offset = Offset(x * spacing, y * spacing)
            val fade = if (point != null) 1f else ((offset.getDistance() / fadeRadius - .55f) * 2).coerceIn(0f, 1f)
            if (fade > 0) drawCircle(colors.onSurfaceVariant.copy(alpha = .21f * fade),
                1.dp.toPx(), center + offset)
        }
        if (point != null) {
            drawCircle(Brush.radialGradient(
                listOf(colors.primary.copy(alpha = .32f), Color.Transparent), point, 90.dp.toPx()
            ), 90.dp.toPx(), point)
            drawCircle(colors.primary, 26.dp.toPx(), point, style = Stroke(2.dp.toPx()))
            drawCircle(colors.primary, 5.dp.toPx(), point)
        }
    }
}
