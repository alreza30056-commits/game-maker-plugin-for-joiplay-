package net.perfectdreams.butterscotch.android.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.perfectdreams.butterscotch.android.layouts.GamepadElement
import net.perfectdreams.butterscotch.android.layouts.GamepadLayout
import net.perfectdreams.butterscotch.android.layouts.GmlKey
import net.perfectdreams.butterscotch.android.layouts.GmlMouseButton
import net.perfectdreams.butterscotch.android.layouts.InputBinding
import net.perfectdreams.butterscotch.android.layouts.KeyTrigger
import java.util.Locale
import java.util.UUID

/*
 * JoiPlay-style on-screen controls: round grey icon buttons at the top of the screen (show/hide the
 * controls, menu, edit layout) and the matching editor bar. Used by GameActivity in place of the
 * original hamburger menu button, the fast forward button and the editor toolbar.
 */

/** The hamburger (Menu) and fast forward elements are not used in the JoiPlay plugin, so they are never shown. */
fun GamepadLayout.withoutLegacyElements(): GamepadLayout =
    copy(elements = elements.filter { it !is GamepadElement.Menu && it !is GamepadElement.FastForward })

internal object JoiStrings {
    private val fa = Locale.getDefault().language == "fa"
    val rotate: String = if (fa) "\u0686\u0631\u062e\u0634" else "Rotate"
    val more: String = if (fa) "\u0645\u0646\u0648\u06cc \u067e\u06cc\u0634\u0631\u0641\u062a\u0647 (\u062a\u0646\u0638\u06cc\u0645\u0627\u062a\u060c \u0644\u0627\u06af\u200c\u0647\u0627)" else "Advanced menu (settings, logs)"
    val exit: String = if (fa) "\u062e\u0631\u0648\u062c \u0628\u0647 \u0644\u0627\u0646\u0686\u0631" else "Exit to launcher"
    val addButton: String = if (fa) "\u062f\u06a9\u0645\u0647" else "Button"
    val addJoystick: String = if (fa) "\u062c\u0648\u06cc\u200c\u0627\u0633\u062a\u06cc\u06a9" else "Joystick"
    val addMouse: String = if (fa) "\u062f\u06a9\u0645\u0647 \u0645\u0648\u0633" else "Mouse button"
    val hint: String = if (fa) "\u0628\u0631\u0627\u06cc \u062c\u0627\u0628\u0647\u200c\u062c\u0627\u06cc\u06cc \u0628\u06a9\u0634\u06cc\u062f\u060c \u0628\u0631\u0627\u06cc \u0627\u0646\u062f\u0627\u0632\u0647\u060c \u0634\u0641\u0627\u0641\u06cc\u062a \u0648 \u06a9\u0644\u06cc\u062f \u0646\u06af\u0647 \u062f\u0627\u0631\u06cc\u062f" else "Drag to move, long-press to change size, opacity and key"
}

enum class JoiIcon(internal val data: String) {
    GAMEPAD(JoiIconData.GAMEPAD),
    GAMEPAD_OFF(JoiIconData.GAMEPAD_OFF),
    SPARK(JoiIconData.SPARK),
    EDIT(JoiIconData.EDIT),
    UNDO(JoiIconData.UNDO),
    CHECK(JoiIconData.CHECK),
    CLOSE(JoiIconData.CLOSE),
    PLUS(JoiIconData.PLUS),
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

/** The round buttons in one straight row: edit, menu and show/hide controls (only the last one while the controls are hidden). */
@Composable
fun JoiTopBar(
    controlsVisible: Boolean,
    onToggleControls: () -> Unit,
    onMenu: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (controlsVisible) {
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

/** The menu opened by the star button: rotate the screen, open the advanced menu, or leave the game. */
@Composable
fun JoiMenu(
    onDismiss: () -> Unit,
    onRotate: () -> Unit,
    onMore: () -> Unit,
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
            JoiMenuItem(JoiStrings.more, onMore)
            JoiMenuItem(JoiStrings.exit, onExit)
        }
    }
}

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
                                scale = 0.22,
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
                                scale = 0.22,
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
