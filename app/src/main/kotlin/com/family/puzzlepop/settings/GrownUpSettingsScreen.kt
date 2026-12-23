package com.family.puzzlepop.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.family.puzzlepop.BuildConfig
import com.family.puzzlepop.PuzzlePopApp
import com.family.puzzlepop.R
import com.family.puzzlepop.kid.KidShape
import com.family.puzzlepop.kid.PinSetupScreen
import com.family.puzzlepop.kid.PinningGuideSheet
import kotlinx.coroutines.launch
import com.family.puzzlepop.ui.iconPainter
import androidx.compose.runtime.CompositionLocalProvider
import com.family.puzzlepop.ui.IconStyle
import com.family.puzzlepop.ui.LocalIconStyle
import com.family.puzzlepop.ui.Mascot
import com.family.puzzlepop.ui.MascotIdle

/**
 * The grown-up settings (reached from the library behind the gate). Every change is saved at once,
 * so there is no Save button; the screen reads straight from the stored settings.
 */
@Composable
fun GrownUpSettingsScreen(
    onDone: () -> Unit, onSpeedTest: () -> Unit = {}, onAbout: () -> Unit = {},
    /** The fast clock switch, for trying out the time limits. */
    testRow: Boolean = BuildConfig.DEBUG,
) {
    val container = (LocalContext.current.applicationContext as PuzzlePopApp).container
    val repo = container.settings
    val scope = rememberCoroutineScope()
    val s by repo.kidSettings.collectAsState(initial = KidSettings())
    val fast by repo.fastClock.collectAsState(initial = false)
    val bigParty by repo.bigCelebration.collectAsState(initial = true)
    val soundsOn by repo.soundsOn.collectAsState(initial = true)
    val vibrationOn by repo.vibrationOn.collectAsState(initial = true)
    val drawingOn by repo.drawingOn.collectAsState(initial = true)
    var changingPin by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    // Hidden: 7 taps on the title reveal the speed test (a hint from the 4th tap on).
    var titleTaps by rememberSaveable { mutableStateOf(0) }
    val toastContext = LocalContext.current
    var toast by remember { mutableStateOf<android.widget.Toast?>(null) }

    fun update(t: (KidSettings) -> KidSettings) {
        scope.launch { repo.updateKidSettings(t) }
    }

    if (changingPin) {
        BackHandler { changingPin = false }
        PinSetupScreen(onDone = { changingPin = false }, changeMode = true, onCancel = { changingPin = false })
        return
    }
    BackHandler(onBack = onDone)

    val timeCard: @Composable () -> Unit = {
        SectionCard(R.string.settings_section_time, R.drawable.ic_timer) {
            LimitRow(R.string.settings_sitting, s.sittingLimitMin, 5..120, 5, 20) { v -> update { it.copy(sittingLimitMin = v) } }
            LimitRow(R.string.settings_daily, s.dailyLimitMin, 10..240, 10, 60) { v -> update { it.copy(dailyLimitMin = v) } }
            StepperRow(R.string.settings_break, s.breakMin, 5..120, 5, { stringResource(R.string.settings_minutes, it) }) { v -> update { it.copy(breakMin = v) } }
            StepperRow(
                R.string.settings_finish_short, s.finishAllowance, 0..20, 1,
                { if (it == 0) stringResource(R.string.settings_finish_off) else stringResource(R.string.settings_pieces_n, it) },
            ) { v -> update { it.copy(finishAllowance = v) } }
            StepperRow(
                R.string.settings_nap_title, s.napAfterMin, 1..30, 1, { stringResource(R.string.settings_minutes, it) },
                note = stringResource(R.string.settings_nap_note),
            ) { v -> update { it.copy(napAfterMin = v) } }
            StepperRow(R.string.settings_real_sleep, s.realSleepAfterMin, 5..120, 5, { stringResource(R.string.settings_minutes, it) }) { v -> update { it.copy(realSleepAfterMin = v) } }
        }
    }
    val kidCard: @Composable () -> Unit = {
        SectionCard(R.string.settings_section_kid, R.drawable.ic_pieces) {
            StepperRow(R.string.settings_min_pieces, s.minPieces, 10..100, 2, { stringResource(R.string.settings_pieces_n, it) }) { v ->
                update { it.copy(minPieces = v, maxPieces = maxOf(it.maxPieces, v)) }
            }
            StepperRow(R.string.settings_max_pieces, s.maxPieces, 10..100, 2, { stringResource(R.string.settings_pieces_n, it) }) { v ->
                update { it.copy(maxPieces = v, minPieces = minOf(it.minPieces, v)) }
            }
            KidShapeRow(s.kidShape) { v -> update { it.copy(kidShape = v) } }
            CelebrationRow(bigParty) { v -> scope.launch { repo.setBigCelebration(v) } }
            HelperRow(
                s.helperOn, s.helperAfterSec,
                onToggle = { v -> update { it.copy(helperOn = v) } },
                onDelay = { v -> update { it.copy(helperAfterSec = v) } },
            )
            SwitchRow(R.string.settings_drawing, drawingOn, note = stringResource(R.string.settings_drawing_note)) { v ->
                scope.launch { repo.setDrawingOn(v) }
            }
            SwitchRow(R.string.settings_always_kid_short, s.alwaysOpenInKidMode) { v -> update { it.copy(alwaysOpenInKidMode = v) } }
        }
    }
    val securityCard: @Composable () -> Unit = {
        SectionCard(R.string.settings_section_security, R.drawable.ic_grownup) {
            LanguageRow()
            IconStyleRow { grownUp -> scope.launch { repo.setGrownUpIcons(grownUp) } }
            SettingRow(stringResource(R.string.settings_pin), note = stringResource(R.string.settings_pin_note)) {
                RowButton(R.string.settings_change_pin) { changingPin = true }
            }
            SettingRow(stringResource(R.string.settings_pinning_title)) {
                RowButton(R.string.settings_pinning_button) { showGuide = true }
            }
        }
    }
    val soundCard: @Composable () -> Unit = {
        SectionCard(R.string.settings_section_sound, R.drawable.ic_style_classic) {
            SwitchRow(R.string.settings_sounds, soundsOn, note = stringResource(R.string.settings_sounds_note)) { v ->
                scope.launch { repo.setSoundsOn(v) }
            }
            SwitchRow(R.string.settings_vibration, vibrationOn) { v -> scope.launch { repo.setVibrationOn(v) } }
        }
    }
    val extras: @Composable () -> Unit = {
        WideButton(R.string.settings_about, onAbout)
        if (titleTaps >= 7) WideButton(R.string.speedtest_entry, onSpeedTest)
        if (testRow) {
            SectionCard { SwitchRow(R.string.settings_fast_clock, fast) { v -> scope.launch { repo.setFastClock(v) } } }
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Two columns only where each still has room for a label and its control side by side.
        val wide = maxWidth >= 840.dp
        Column(
            Modifier
                .widthIn(max = if (wide) 1208.dp else 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (maxWidth < 600.dp) 12.dp else 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(iconPainter(R.drawable.ic_settings), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(40.dp))
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    titleTaps++
                    if (titleTaps >= 7) toast?.cancel()
                    if (titleTaps in 4..6) {
                        toast?.cancel()
                        toast = android.widget.Toast.makeText(toastContext, toastContext.getString(R.string.speedtest_taps, 7 - titleTaps), android.widget.Toast.LENGTH_SHORT).also { it.show() }
                    }
                })
                Button(onClick = onDone, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.settings_done), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        timeCard()
                        securityCard()
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        kidCard()
                        soundCard()
                        extras()
                    }
                }
            } else {
                timeCard()
                kidCard()
                securityCard()
                soundCard()
                extras()
            }
        }
    }

    if (showGuide) PinningGuideSheet(onDismiss = { showGuide = false })
}

/** A card of settings under an optional icon and heading. Its rows bring their own divider lines. */
@Composable
private fun SectionCard(titleRes: Int? = null, iconRes: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp)) {
            if (titleRes != null && iconRes != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    Icon(iconPainter(iconRes), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(30.dp))
                    Text(stringResource(titleRes), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            content()
        }
    }
}

/**
 * A label on the left and its control on the right. The control drops under the label only when the two
 * cannot share the line (narrow phone, large text, long words), so nothing is ever squeezed or cut off.
 */
@Composable
private fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    control: @Composable () -> Unit,
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    Layout(
        contents = listOf<@Composable () -> Unit>(
            {
                Column {
                    Text(label, fontSize = 18.sp)
                    if (note != null) Text(note, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            control,
        ),
        modifier = modifier.fillMaxWidth().padding(vertical = 3.dp),
    ) { (labels, controls), constraints ->
        val width = constraints.maxWidth
        val gap = 16.dp.roundToPx()
        val right = controls.first().measure(Constraints(maxWidth = width))
        val text = labels.first()
        // Room the label wants: its longest word at least, and a readable line if it is long.
        val wanted = maxOf(
            text.minIntrinsicWidth(Constraints.Infinity),
            minOf(text.maxIntrinsicWidth(Constraints.Infinity), (140.dp * fontScale).roundToPx()),
        )
        val beside = right.width + gap + wanted <= width
        val left = text.measure(Constraints(maxWidth = if (beside) width - right.width - gap else width))
        val minHeight = 48.dp.roundToPx()
        if (beside) {
            val height = maxOf(left.height, right.height, minHeight)
            layout(width, height) {
                left.placeRelative(0, (height - left.height) / 2)
                right.placeRelative(width - right.width, (height - right.height) / 2)
            }
        } else {
            val between = 4.dp.roundToPx()
            layout(width, maxOf(left.height + between + right.height, minHeight)) {
                left.placeRelative(0, 0)
                right.placeRelative(width - right.width, left.height + between)
            }
        }
    }
}

/** A row that is one big switch: tapping anywhere on it flips the setting. */
@Composable
private fun SwitchRow(labelRes: Int, checked: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    SettingRow(
        stringResource(labelRes),
        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        note,
    ) {
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun StepperRow(
    labelRes: Int,
    value: Int,
    range: IntRange,
    step: Int,
    format: @Composable (Int) -> String,
    note: String? = null,
    onChange: (Int) -> Unit,
) {
    val label = stringResource(labelRes)
    SettingRow(label, note = note) { StepperControl(label, value, range, step, format, onChange) }
}

/** A limit that can be off (null): a switch, and a stepper beside it while it is on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LimitRow(labelRes: Int, value: Int?, range: IntRange, step: Int, defaultOn: Int, onChange: (Int?) -> Unit) {
    val label = stringResource(labelRes)
    SettingRow(label) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
            if (value != null) {
                StepperControl(label, value, range, step, { stringResource(R.string.settings_minutes, it) }, onChange = { onChange(it) })
            }
            Switch(
                checked = value != null,
                onCheckedChange = { on -> onChange(if (on) defaultOn else null) },
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
    }
}

/** The kid helper's switch, with how long it waits beside it while it is on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HelperRow(on: Boolean, afterSec: Int, onToggle: (Boolean) -> Unit, onDelay: (Int) -> Unit) {
    val label = stringResource(R.string.settings_helper)
    SettingRow(label) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
            if (on) {
                StepperControl(stringResource(R.string.settings_helper_after), afterSec, 10..60, 5, { stringResource(R.string.settings_seconds, it) }, onDelay)
            }
            Switch(checked = on, onCheckedChange = onToggle, modifier = Modifier.semantics { contentDescription = label })
        }
    }
}

/** [-]  value  [+] with big buttons; stays inside [range]. [name] says which setting the buttons change. */
@Composable
private fun StepperControl(name: String, value: Int, range: IntRange, step: Int, format: @Composable (Int) -> String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        StepButton("−", stringResource(R.string.settings_less_of, name), value > range.first) {
            onChange((value - step).coerceAtLeast(range.first))
        }
        Text(format(value), fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 92.dp))
        StepButton("+", stringResource(R.string.settings_more_of, name), value < range.last) {
            onChange((value + step).coerceAtMost(range.last))
        }
    }
}

@Composable
private fun StepButton(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    // Sized in dp: the sign is a symbol, and must not outgrow its round button with large text.
    val signSize = with(LocalDensity.current) { 26.dp.toSp() }
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
        contentPadding = PaddingValues(0.dp),
    ) { Text(sign, fontSize = signSize, fontWeight = FontWeight.Bold) }
}

@Composable
private fun RowButton(textRes: Int, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(textRes), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WideButton(textRes: Int, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(textRes), fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** One of a set of choices: tinted and outlined while it is the chosen one. */
@Composable
private fun Choice(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) { content() }
    }
}

/** Choices side by side at the end of a row, wrapping when they don't fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.selectableGroup(),
    ) { content() }
}

/** Which piece shape kid puzzles are cut in: one icon button per choice, under the label. */
@Composable
private fun KidShapeRow(value: KidShape, onChange: (KidShape) -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_kid_shape), fontSize = 18.sp)
        BoxWithConstraints(Modifier.selectableGroup()) {
            // Two rows of two where four across would break the names apart.
            val perRow = if (maxWidth >= 84.dp * LocalDensity.current.fontScale * 4) 4 else 2
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in KidShape.entries.chunked(perRow)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                        for (shape in row) {
                            val (icon, name) = when (shape) {
                                KidShape.CHUNKY -> R.drawable.ic_style_chunky to R.string.style_chunky
                                KidShape.HEARTS -> R.drawable.ic_style_hearts to R.string.style_hearts
                                KidShape.PARTY -> R.drawable.ic_style_party to R.string.style_party
                                KidShape.SURPRISE -> R.drawable.ic_style_surprise to R.string.kid_shape_surprise
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (shape == value) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (shape == value) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 80.dp)
                                    .selectable(selected = shape == value, role = Role.RadioButton, onClick = { onChange(shape) }),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                                    modifier = Modifier.padding(6.dp),
                                ) {
                                    Icon(iconPainter(icon), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(36.dp))
                                    Text(stringResource(name), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The finished-puzzle party for everyone (kid mode or not): a simple chime and confetti, or the big one.
 * The note under the label says what the chosen one does.
 */
@Composable
private fun CelebrationRow(big: Boolean, onChange: (Boolean) -> Unit) {
    val note = if (big) R.string.settings_celebration_big_note else R.string.settings_celebration_simple_note
    SettingRow(stringResource(R.string.settings_celebration), note = stringResource(note)) {
        Choices {
            for ((value, name) in listOf(false to R.string.settings_celebration_simple, true to R.string.settings_celebration_big)) {
                Choice(selected = big == value, onClick = { onChange(value) }) {
                    Text(stringResource(name), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** App language: English or Korean. Switching restarts the screen to apply it (see [AppLanguage]). */
@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    val activity = checkNotNull(LocalActivity.current)
    val current = AppLanguage.current(context)
    SettingRow(stringResource(R.string.settings_language)) {
        Choices {
            for ((tag, name) in listOf("en" to "English", "ko" to "한국어")) {
                val selected = current == tag
                Choice(selected = selected, onClick = { if (!selected) AppLanguage.set(activity, tag) }) {
                    Text(name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Which icons grown-ups see. Each choice previews its own set, whichever is in use now. */
@Composable
private fun IconStyleRow(onChange: (grownUp: Boolean) -> Unit) {
    val current = LocalIconStyle.current
    SettingRow(stringResource(R.string.settings_icons)) {
        Choices {
            for (style in IconStyle.entries) {
                val name = when (style) {
                    IconStyle.PLAYFUL -> R.string.settings_icons_playful
                    IconStyle.GROWN_UP -> R.string.settings_icons_grown_up
                }
                Choice(selected = style == current, onClick = { onChange(style == IconStyle.GROWN_UP) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        CompositionLocalProvider(LocalIconStyle provides style) {
                            for (icon in listOf(R.drawable.ic_home, R.drawable.ic_hint)) {
                                Icon(iconPainter(icon), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(22.dp))
                            }
                            Mascot(Modifier.size(22.dp), idle = MascotIdle.CALM)
                        }
                        Text(stringResource(name), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
}
