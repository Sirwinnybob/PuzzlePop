package com.family.puzzlepop.draw

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.family.puzzlepop.R
import com.family.puzzlepop.engine.draw.Ink
import com.family.puzzlepop.engine.draw.StampShape
import com.family.puzzlepop.ui.iconPainter
import com.family.puzzlepop.ui.squish

private val INK = Color(0xFF4A3366)

@get:StringRes
private val DrawTool.label: Int
    get() = when (this) {
        DrawTool.CRAYON -> R.string.draw_crayon
        DrawTool.PAINT -> R.string.draw_paint
        DrawTool.RAINBOW -> R.string.draw_rainbow
        DrawTool.SPARKLE -> R.string.draw_sparkle
        DrawTool.STAMPS -> R.string.draw_stamps
        DrawTool.FILL -> R.string.draw_fill
        DrawTool.ERASER -> R.string.draw_eraser
    }

/** The edge and background of a tool while it is chosen. */
private val DrawTool.hue: Ink
    get() = when (this) {
        DrawTool.CRAYON -> Ink.CORAL
        DrawTool.PAINT -> Ink.SKY
        DrawTool.RAINBOW -> Ink.SUN
        DrawTool.SPARKLE -> Ink.GRAPE
        DrawTool.STAMPS -> Ink.PINK
        DrawTool.FILL -> Ink.TEAL
        DrawTool.ERASER -> Ink.INDIGO
    }

/** A floating surface holding [count] equal cells in [columns] columns; [cell] gets the shorter side of one. */
@Composable
private fun Tray(count: Int, columns: Int, modifier: Modifier, cell: @Composable BoxScope.(index: Int, side: Dp) -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp, modifier = modifier) {
        BoxWithConstraints(Modifier.padding(6.dp)) {
            val rows = (count + columns - 1) / columns
            val side = min(maxWidth / columns, maxHeight / rows)
            Column(Modifier.fillMaxSize()) {
                for (row in 0 until rows) Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (column in 0 until columns) {
                        val i = row * columns + column
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { if (i < count) cell(i, side) }
                    }
                }
            }
        }
    }
}

/** The seven tools. The chosen one shows its three sizes as dots; tapping it again takes the next. */
@Composable
internal fun ToolTray(vm: DrawViewModel, columns: Int, modifier: Modifier = Modifier) {
    val tools = DrawTool.entries
    val dotsBelow = columns > 1
    Tray(tools.size, columns, modifier) { i, side ->
        val tool = tools[i]
        val chosen = tool == vm.tool
        val hue = tool.hue.look
        val shape = RoundedCornerShape(side * 0.2f)
        val name = stringResource(tool.label)
        val size = stringResource(SIZE_LABELS[vm.size(tool)])
        val lift by animateFloatAsState(if (chosen) 1f else 0f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "tool")
        val interaction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .fillMaxSize()
                .padding(1.dp)
                .squish(interaction)
                .clip(shape)
                .then(if (chosen) Modifier.background(Color(hue.light)).border(side * 0.05f, Color(hue.base), shape) else Modifier)
                .selectable(chosen, interaction, indication = null, role = Role.RadioButton) { vm.pickTool(tool) }
                .semantics {
                    contentDescription = name
                    if (tool.hasSizes) stateDescription = size
                },
            contentAlignment = Alignment.Center,
        ) {
            val shift = side * (if (tool.hasSizes) 0.09f else 0f) * lift
            ToolIcon(
                tool, vm.ink, side * 0.68f,
                Modifier.offset(x = if (dotsBelow) 0.dp else -shift, y = if (dotsBelow) -shift else 0.dp)
                    .graphicsLayer { scaleX = 1f + 0.06f * lift; scaleY = scaleX },
            )
            if (chosen && tool.hasSizes) {
                val dots = @Composable {
                    for (s in 0..2) {
                        Box(Modifier.size(side * (0.07f + 0.035f * s)).background(INK.copy(alpha = if (s == vm.size(tool)) 1f else 0.3f), CircleShape))
                    }
                }
                if (dotsBelow) {
                    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = side * 0.09f), Arrangement.spacedBy(side * 0.05f), Alignment.CenterVertically) { dots() }
                } else {
                    Column(Modifier.align(Alignment.CenterEnd).padding(end = side * 0.1f), Arrangement.spacedBy(side * 0.05f), Alignment.CenterHorizontally) { dots() }
                }
            }
        }
    }
}

private val SIZE_LABELS = intArrayOf(R.string.draw_size_small, R.string.draw_size_medium, R.string.draw_size_big)

/** The twelve colours, or the twelve stamps while that tool is out. */
@Composable
internal fun ColourTray(vm: DrawViewModel, columns: Int, modifier: Modifier = Modifier) {
    val stamps = vm.tool == DrawTool.STAMPS
    Tray(if (stamps) StampShape.entries.size else Ink.entries.size, columns, modifier) { i, side ->
        val chosen = if (stamps) StampShape.entries[i] == vm.stamp else Ink.entries[i] == vm.ink && vm.tool.hasInk
        val name = stringResource(if (stamps) StampShape.entries[i].label else Ink.entries[i].look.label)
        val grown by animateFloatAsState(if (chosen) 1.12f else 1f, spring(dampingRatio = 0.35f, stiffness = 500f), label = "colour")
        val interaction = remember { MutableInteractionSource() }
        val corner = RoundedCornerShape(side * 0.24f)
        Box(
            Modifier
                .fillMaxSize()
                .padding(1.dp)
                .squish(interaction)
                .clip(corner)
                .then(if (stamps && chosen) Modifier.background(Color.White).border(side * 0.05f, Color(Ink.GRAPE.look.base), corner) else Modifier)
                .selectable(chosen, interaction, indication = null, role = Role.RadioButton) {
                    if (stamps) vm.pickStamp(StampShape.entries[i]) else vm.pickInk(Ink.entries[i])
                }
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            if (stamps) {
                Icon(iconPainter(StampShape.entries[i].drawable), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(side * 0.76f))
            } else {
                val look = Ink.entries[i].look
                Box(
                    Modifier
                        .size(side * 0.76f)
                        .graphicsLayer { scaleX = grown; scaleY = grown }
                        .background(Color(look.base), CircleShape)
                        .border(side * 0.055f, if (chosen) INK else Color(look.dark), CircleShape),
                ) {
                    // A little shine, so the colours look good enough to eat.
                    Box(Modifier.offset(side * 0.17f, side * 0.15f).size(side * 0.16f).background(Color.White.copy(alpha = 0.45f), CircleShape))
                }
            }
        }
    }
}

/** Undo, new paper and the big green tick, [across] or one under the other. */
@Composable
internal fun ActionButtons(vm: DrawViewModel, across: Boolean, width: Dp, height: Dp, tick: Dp) {
    val undo = @Composable {
        BoardButton(R.drawable.ic_turn, stringResource(R.string.draw_undo), vm::undo, Modifier.size(width, height).graphicsLayer { alpha = if (vm.canUndo) 1f else 0.5f }, mirrored = true)
    }
    val fresh = @Composable { BoardButton(R.drawable.ic_new_paper, stringResource(R.string.draw_new_paper), vm::newPaper, Modifier.size(width, height)) }
    val done = @Composable {
        BoardButton(
            R.drawable.ic_done, stringResource(R.string.draw_done), vm::finish, Modifier.size(if (across) tick else width, if (across) height else tick),
            color = Color(Ink.LEAF.look.light), edge = Color(0xFF3FB651),
        )
    }
    if (across) Row(horizontalArrangement = Arrangement.spacedBy(width * 0.12f)) { undo(); fresh(); done() }
    else Column(verticalArrangement = Arrangement.spacedBy(width * 0.12f)) { undo(); fresh(); done() }
}

/** A floating icon button like the play screen's, for small hands: no words on it. */
@Composable
internal fun BoardButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    mirrored: Boolean = false,
    color: Color = MaterialTheme.colorScheme.secondaryContainer,
    edge: Color? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(28.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = color,
        shadowElevation = 3.dp,
        interactionSource = interaction,
        modifier = Modifier.squish(interaction).then(modifier).then(if (edge != null) Modifier.border(5.dp, edge, shape) else Modifier).semantics { contentDescription = label },
    ) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            Icon(
                iconPainter(icon), contentDescription = null, tint = Color.Unspecified,
                modifier = Modifier.size(min(maxWidth, maxHeight) * 0.68f).graphicsLayer { if (mirrored) scaleX = -1f },
            )
        }
    }
}
