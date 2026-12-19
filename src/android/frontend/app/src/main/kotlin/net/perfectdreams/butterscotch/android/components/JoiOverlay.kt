package net.perfectdreams.butterscotch.android.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.perfectdreams.butterscotch.android.VirtualKeyState
import net.perfectdreams.butterscotch.android.layouts.GamepadElement
import net.perfectdreams.butterscotch.android.layouts.GamepadLayout
import net.perfectdreams.butterscotch.android.layouts.GmlKey
import net.perfectdreams.butterscotch.android.layouts.GmlMouseButton
import net.perfectdreams.butterscotch.android.layouts.InputBinding
import net.perfectdreams.butterscotch.android.layouts.KeyTrigger
import java.util.Locale
import java.util.UUID

/*
 * JoiPlay-style on-screen controls: round grey icon buttons at the top right of the screen (keyboard, mouse/touch,
 * edit layout, menu, show/hide controls), the on-screen keyboard, the editor bar and the shapes of the buttons
 * (circle, wide rounded rectangle and arrow shaped D-pad keys). Used by GameActivity in place of the original
 * hamburger menu button, the fast forward button and the editor toolbar.
 */

/** The hamburger (Menu) and fast forward elements are not used in the JoiPlay plugin, so they are never shown. */
fun GamepadLayout.withoutLegacyElements(): GamepadLayout =
    copy(elements = elements.filter { it !is GamepadElement.Menu && it !is GamepadElement.FastForward })

internal object JoiStrings {
    private val fa = Locale.getDefault().language == "fa"
    val rotate: String = if (fa) "\u0686\u0631\u062e\u0634" else "Rotate"
    val exit: String = if (fa) "\u062e\u0631\u0648\u062c \u0628\u0647 \u0644\u0627\u0646\u0686\u0631" else "Exit to launcher"
    val addButton: String = if (fa) "\u062f\u06a9\u0645\u0647" else "Button"
    val addJoystick: String = if (fa) "\u062c\u0648\u06cc\u200c\u0627\u0633\u062a\u06cc\u06a9" else "Joystick"
    val addMouse: String = if (fa) "\u062f\u06a9\u0645\u0647 \u0645\u0648\u0633" else "Mouse button"
    val hint: String = if (fa) "\u0628\u0631\u0627\u06cc \u062c\u0627\u0628\u0647\u200c\u062c\u0627\u06cc\u06cc \u0628\u06a9\u0634\u06cc\u062f\u060c \u0628\u0631\u0627\u06cc \u0627\u0646\u062f\u0627\u0632\u0647\u060c \u0634\u0641\u0627\u0641\u06cc\u062a \u0648 \u06a9\u0644\u06cc\u062f \u0646\u06af\u0647 \u062f\u0627\u0631\u06cc\u062f" else "Drag to move, long-press to change size, opacity and key"
}

// ===[ Button shapes (sizes follow JoiPlay's on-screen buttons) ]===

/** Shape of a key button; the factors scale the element's base size (width, height). */
enum class JoiShape(val widthFactor: Float, val heightFactor: Float) {
    CIRCLE(1f, 1f),
    RECT(2.9f, 1f),
    UP(0.73f, 1f),
    DOWN(0.73f, 1f),
    LEFT(1f, 0.73f),
    RIGHT(1f, 0.73f),
}

/** ENTER and ESCAPE are wide rectangles, the arrow keys are arrow shaped pieces, everything else is a circle. */
fun joiShapeOf(binding: InputBinding): JoiShape = when ((binding as? InputBinding.Keyboard)?.vk) {
    13, 27 -> JoiShape.RECT
    38 -> JoiShape.UP
    40 -> JoiShape.DOWN
    37 -> JoiShape.LEFT
    39 -> JoiShape.RIGHT
    else -> JoiShape.CIRCLE
}

fun joiClipShapeOf(shape: JoiShape): Shape = when (shape) {
    JoiShape.CIRCLE -> CircleShape
    JoiShape.RECT -> RoundedCornerShape(3.dp)
    JoiShape.UP -> GenericShape { size, _ ->
        moveTo(size.width / 2f, 0f)
        lineTo(size.width, size.height * 0.28f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        lineTo(0f, size.height * 0.28f)
        close()
    }
    JoiShape.DOWN -> GenericShape { size, _ ->
        moveTo(size.width / 2f, size.height)
        lineTo(size.width, size.height * 0.72f)
        lineTo(size.width, 0f)
        lineTo(0f, 0f)
        lineTo(0f, size.height * 0.72f)
        close()
    }
    JoiShape.LEFT -> GenericShape { size, _ ->
        moveTo(0f, size.height / 2f)
        lineTo(size.width * 0.28f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height)
        lineTo(size.width * 0.28f, size.height)
        close()
    }
    JoiShape.RIGHT -> GenericShape { size, _ ->
        moveTo(size.width, size.height / 2f)
        lineTo(size.width * 0.72f, 0f)
        lineTo(0f, 0f)
        lineTo(0f, size.height)
        lineTo(size.width * 0.72f, size.height)
        close()
    }
}

/** Draws the small white triangle in the middle of an arrow shaped key. */
fun DrawScope.drawJoiArrowGlyph(shape: JoiShape) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val a = minOf(size.width, size.height) * 0.30f
    val path = Path()
    when (shape) {
        JoiShape.UP -> { path.moveTo(c.x, c.y - a); path.lineTo(c.x + a, c.y + a); path.lineTo(c.x - a, c.y + a) }
        JoiShape.DOWN -> { path.moveTo(c.x, c.y + a); path.lineTo(c.x + a, c.y - a); path.lineTo(c.x - a, c.y - a) }
        JoiShape.LEFT -> { path.moveTo(c.x - a, c.y); path.lineTo(c.x + a, c.y - a); path.lineTo(c.x + a, c.y + a) }
        else -> { path.moveTo(c.x + a, c.y); path.lineTo(c.x - a, c.y - a); path.lineTo(c.x - a, c.y + a) }
    }
    path.close()
    drawPath(path, Color.White)
}

// ===[ Round icon buttons ]===

enum class JoiIcon(internal val data: String) {
    GAMEPAD(JoiIconData.GAMEPAD),
    GAMEPAD_OFF(JoiIconData.GAMEPAD_OFF),
    SPARK(JoiIconData.SPARK),
    EDIT(JoiIconData.EDIT),
    UNDO(JoiIconData.UNDO),
    CHECK(JoiIconData.CHECK),
    CLOSE(JoiIconData.CLOSE),
    PLUS(JoiIconData.PLUS),
    MOUSE(JoiIconData.MOUSE),
    TOUCH(JoiIconData.TOUCH),
    KEYBOARD(JoiIconData.KEYBOARD),
}

private val iconPolygonCache = HashMap<JoiIcon, List<List<Offset>>>()

private fun polygonsOf(icon: JoiIcon): List<List<Offset>> =
    iconPolygonCache.getOrPut(icon) {
        icon.data.split("|").map { sub ->
            sub.split(" ").map { point ->
                val xy = point.split(",")
                Offset(xy[0].toFloat(), xy[1].toFloat())
            }
        }
    }

/** Draws [icon] (24x24 design grid) centered in the current draw scope. */
fun DrawScope.drawJoiIcon(icon: JoiIcon, color: Color) {
    val unit = size.minDimension * 0.62f / 24f
    val originX = (size.width - 24f * unit) / 2f
    val originY = (size.height - 24f * unit) / 2f
    val path = Path()
    for (polygon in polygonsOf(icon)) {
        polygon.forEachIndexed { index, point ->
            val x = originX + point.x * unit
            val y = originY + point.y * unit
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }
    drawPath(path, color)
}

@Composable
fun JoiIconButton(
    icon: JoiIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    buttonSize: Dp = 40.dp,
) {
    Box(
        modifier = modifier
            .size(buttonSize)
            .clip(CircleShape)
            .background(if (active) Color(0xE0A0A0A0) else Color(0xD0808080))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawJoiIcon(icon, Color.White)
        }
    }
}

/**
 * The round buttons in one straight row at the top right: keyboard, mouse/touch, edit, menu and show/hide
 * controls (only the last one while the controls are hidden).
 */
@Composable
fun JoiTopBar(
    controlsVisible: Boolean,
    mouseMode: Boolean,
    keyboardOpen: Boolean,
    onToggleControls: () -> Unit,
    onMenu: () -> Unit,
    onEdit: () -> Unit,
    onToggleMouse: () -> Unit,
    onToggleKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (controlsVisible) {
            JoiIconButton(JoiIcon.KEYBOARD, onToggleKeyboard, active = keyboardOpen)
            JoiIconButton(if (mouseMode) JoiIcon.MOUSE else JoiIcon.TOUCH, onToggleMouse, active = mouseMode)
            JoiIconButton(JoiIcon.EDIT, onEdit)
            JoiIconButton(JoiIcon.SPARK, onMenu)
        }
        JoiIconButton(if (controlsVisible) JoiIcon.GAMEPAD_OFF else JoiIcon.GAMEPAD, onToggleControls)
    }
}

@Composable
private fun JoiMenuItem(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(288.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xF06E6E6E))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium))
    }
}

/** The menu opened by the star button: rotate the screen, or leave the game. */
@Composable
fun JoiMenu(
    onDismiss: () -> Unit,
    onRotate: () -> Unit,
    onExit: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onDismiss() })
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            JoiMenuItem(JoiStrings.rotate, onRotate)
            JoiMenuItem(JoiStrings.exit, onExit)
        }
    }
}

// ===[ On-screen keyboard ]===

private class JoiKeySpec(val label: String, val vk: Int, val weight: Float, val sticky: Boolean)

private fun jk(label: String, vk: Int, weight: Float = 1f, sticky: Boolean = false) = JoiKeySpec(label, vk, weight, sticky)

private val joiKeyboardRows: List<List<JoiKeySpec>> = listOf(
    listOf(jk("`", 192), jk("1", 49), jk("2", 50), jk("3", 51), jk("4", 52), jk("5", 53), jk("6", 54), jk("7", 55),
        jk("8", 56), jk("9", 57), jk("0", 48), jk("-", 189), jk("=", 187), jk("<", 8, 2.2f)),
    listOf(jk("Tab", 9, 2.1f), jk("Q", 81), jk("W", 87), jk("E", 69), jk("R", 82), jk("T", 84), jk("Y", 89),
        jk("U", 85), jk("I", 73), jk("O", 79), jk("P", 80), jk("[", 219), jk("]", 221), jk("\\", 220)),
    listOf(jk("Caps", 20, 2.0f, true), jk("A", 65), jk("S", 83), jk("D", 68), jk("F", 70), jk("G", 71), jk("H", 72),
        jk("J", 74), jk("K", 75), jk("L", 76), jk(";", 186), jk("'", 222), jk("Enter", 13, 2.2f)),
    listOf(jk("Shift", 16, 2.6f, true), jk("Z", 90), jk("X", 88), jk("C", 67), jk("V", 86), jk("B", 66), jk("N", 78),
        jk("M", 77), jk(",", 188), jk(".", 190), jk("/", 191), jk("Shift", 16, 2.6f, true)),
    listOf(jk("Ctrl", 17, 1.9f, true), jk("Esc", 27, 1.4f), jk("Alt", 18, 1.5f, true), jk("Space", 32, 4.6f),
        jk("\u2190", 37), jk("\u2191", 38), jk("\u2193", 40), jk("\u2192", 39)),
)

@Composable
private fun RowScope.JoiKeyCell(spec: JoiKeySpec, keys: VirtualKeyState) {
    var pressed by remember { mutableStateOf(false) }
    var toggled by remember { mutableStateOf(false) }
    val binding = remember(spec.vk) { InputBinding.Keyboard(spec.vk) }

    if (spec.sticky) {
        // Modifier keys stay down until tapped again; never leave one stuck when the keyboard closes
        DisposableEffect(binding) {
            onDispose {
                if (toggled) keys.release(binding)
            }
        }
    }

    Box(
        modifier = Modifier
            .weight(spec.weight)
            .height(34.dp)
            .padding(1.5.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (pressed || toggled) Color(0xF0A0A0A0) else Color(0xE06E6E6E))
            .pointerInput(binding, spec.sticky) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (spec.sticky) {
                        toggled = !toggled
                        if (toggled) keys.acquire(binding) else keys.release(binding)
                        waitForUpOrCancellation()
                    } else {
                        pressed = true
                        keys.acquire(binding)
                        try {
                            waitForUpOrCancellation()
                        } finally {
                            pressed = false
                            keys.release(binding)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = spec.label,
            color = Color.White,
            maxLines = 1,
            style = TextStyle(fontSize = if (spec.label.length > 3) 11.sp else 14.sp, fontWeight = FontWeight.Medium)
        )
    }
}

/** A full QWERTY keyboard (like JoiPlay's) that sends GameMaker key codes. */
@Composable
fun JoiKeyboard(keys: VirtualKeyState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0x66000000), RoundedCornerShape(6.dp))
            .padding(3.dp)
    ) {
        for (row in joiKeyboardRows) {
            Row(Modifier.fillMaxWidth()) {
                for (spec in row) {
                    JoiKeyCell(spec, keys)
                }
            }
        }
    }
}

// ===[ Layout editor bar ]===

/**
 * Editor bar: add a custom button/joystick, undo all changes, save, or leave without saving. Moving,
 * resizing, changing the opacity and the key of an element is done by dragging / long-pressing it,
 * which the existing editor already handles.
 */
@Composable
fun JoiEditorBar(
    state: GamepadEditorState,
    canSave: Boolean,
    onSave: () -> Unit,
    onSaveAsDefault: () -> Unit,
    onExitEditMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(8.dp),
        horizontalAlignment = Alignment.End
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                var addExpanded by remember { mutableStateOf(false) }
                JoiIconButton(JoiIcon.PLUS, onClick = { addExpanded = true })
                DropdownMenu(
                    expanded = addExpanded,
                    onDismissRequest = { addExpanded = false }
                ) {
                    DropdownMenuItem(text = { Text(JoiStrings.addButton) }, onClick = {
                        addExpanded = false
                        state.add(
                            GamepadElement.Key(
                                positionX = 0.5,
                                positionY = 0.5,
                                scale = 0.114,
                                opacity = 1.0,
                                label = null,
                                trigger = KeyTrigger.Press,
                                binding = InputBinding.Keyboard(GmlKey.Z.code),
                                id = UUID.randomUUID()
                            )
                        )
                    })
                    DropdownMenuItem(text = { Text(JoiStrings.addJoystick) }, onClick = {
                        addExpanded = false
                        state.add(
                            GamepadElement.Joystick(
                                positionX = 0.5,
                                positionY = 0.5,
                                scale = 0.42,
                                opacity = 1.0,
                                up = InputBinding.Keyboard(GmlKey.UP.code),
                                down = InputBinding.Keyboard(GmlKey.DOWN.code),
                                left = InputBinding.Keyboard(GmlKey.LEFT.code),
                                right = InputBinding.Keyboard(GmlKey.RIGHT.code),
                                id = UUID.randomUUID()
                            )
                        )
                    })
                    DropdownMenuItem(text = { Text(JoiStrings.addMouse) }, onClick = {
                        addExpanded = false
                        state.add(
                            GamepadElement.MouseButton(
                                positionX = 0.5,
                                positionY = 0.5,
                                scale = 0.114,
                                opacity = 1.0,
                                id = UUID.randomUUID(),
                                button = GmlMouseButton.RIGHT_BUTTON,
                                toggle = true
                            )
                        )
                    })
                }
            }
            JoiIconButton(JoiIcon.UNDO, onClick = { state.reset() })
            JoiIconButton(JoiIcon.CHECK, onClick = {
                if (canSave) onSave() else onSaveAsDefault()
                onExitEditMode()
            })
            JoiIconButton(JoiIcon.CLOSE, onClick = {
                state.reset()
                onExitEditMode()
            })
        }
        Text(
            text = JoiStrings.hint,
            color = Color.White,
            style = TextStyle(fontSize = 12.sp),
            modifier = Modifier.padding(top = 6.dp, end = 4.dp)
        )
    }
}
