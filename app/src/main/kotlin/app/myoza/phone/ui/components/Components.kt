package app.myoza.phone.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.myoza.phone.R
import app.myoza.phone.ui.theme.Numerals
import app.myoza.phone.ui.theme.rm
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun RmCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 18.dp, highlight: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val p = rm
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlight) Brush.linearGradient(listOf(p.accentDim, p.surfaceRaised)) else Brush.linearGradient(listOf(p.surfaceRaised, p.surfaceRaised)))
            .border(1.dp, if (highlight) p.accent.copy(alpha = 0.35f) else p.outline, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = rm.textTertiary) {
    Text(text.uppercase(Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = color, modifier = modifier)
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action, color = rm.accent, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, height: Dp = 60.dp) {
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }, enabled = enabled,
        modifier = modifier.height(height), shape = RoundedCornerShape(height / 2),
        colors = ButtonDefaults.buttonColors(containerColor = rm.accent, contentColor = rm.onAccent, disabledContainerColor = rm.surfaceHigh, disabledContentColor = rm.textTertiary),
        contentPadding = PaddingValues(horizontal = 24.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, height: Dp = 52.dp, danger: Boolean = false) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.height(height), shape = RoundedCornerShape(height / 2),
        border = BorderStroke(1.dp, if (danger) rm.danger.copy(alpha = 0.6f) else rm.outlineStrong),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (danger) rm.danger else rm.textPrimary, containerColor = rm.surface),
        contentPadding = PaddingValues(horizontal = 18.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = rm.textSecondary, background: Color = rm.surfaceHigh, icon: ImageVector? = null) {
    Row(modifier.clip(CircleShape).background(background).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(14.dp), tint = color); Spacer(Modifier.width(5.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}

@Composable
fun SelectPill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg by animateColorAsState(if (selected) rm.accent else rm.surfaceHigh, label = "pill")
    val fg by animateColorAsState(if (selected) rm.onAccent else rm.textSecondary, label = "pillfg")
    Box(
        modifier.clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1) }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null, valueColor: Color = rm.textPrimary) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(rm.surfaceRaised).border(1.dp, rm.outline, RoundedCornerShape(18.dp)).padding(14.dp)) {
        Overline(label)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = Numerals.small, color = valueColor)
            if (unit != null) { Spacer(Modifier.width(3.dp)); Text(unit, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(bottom = 2.dp)) }
        }
    }
}

/** Large stepper for weights and reps — designed for sweaty thumbs. */
@Composable
fun BigStepper(
    value: String, unit: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier,
    onValueClick: (() -> Unit)? = null, style: TextStyle = Numerals.big, minusDesc: String = "-", plusDesc: String = "+",
) {
    val haptic = LocalHapticFeedback.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        RoundIconButton(Icons.Rounded.Remove, minusDesc) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onMinus() }
        Row(
            Modifier.weight(1f).then(if (onValueClick != null) Modifier.clickable(onClick = onValueClick) else Modifier),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom,
        ) {
            Text(value, style = style, color = rm.textPrimary, textAlign = TextAlign.Center)
            if (unit.isNotEmpty()) { Spacer(Modifier.width(4.dp)); Text(unit, style = MaterialTheme.typography.titleMedium, color = rm.textTertiary, modifier = Modifier.padding(bottom = 8.dp)) }
        }
        RoundIconButton(Icons.Rounded.Add, plusDesc) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPlus() }
    }
}

@Composable
fun RoundIconButton(icon: ImageVector, description: String, size: Dp = 56.dp, background: Color = rm.surfaceHigh, tint: Color = rm.textPrimary, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(background).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.45f)) }
}

/** The 1–5 difficulty scale with RIR hints. */
@Composable
fun DifficultySelector(selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val labels = listOf(R.string.diff_1, R.string.diff_2, R.string.diff_3, R.string.diff_4, R.string.diff_5)
    val hints = listOf(R.string.diff_1_hint, R.string.diff_2_hint, R.string.diff_3_hint, R.string.diff_4_hint, R.string.diff_5_hint)
    val haptic = LocalHapticFeedback.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..5).forEach { d ->
            val isSel = selected == d
            val col = rm.difficulty[d - 1]
            val bg by animateColorAsState(if (isSel) col else rm.surfaceHigh, label = "d")
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(bg)
                    .border(1.dp, if (isSel) col else rm.outline, RoundedCornerShape(16.dp))
                    .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onSelect(d) }
                    .padding(vertical = if (compact) 10.dp else 14.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("$d", style = Numerals.small, color = if (isSel) rm.onAccent else rm.textPrimary)
                Text(stringResource(labels[d - 1]), style = MaterialTheme.typography.labelSmall, color = if (isSel) rm.onAccent else rm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!compact) Text(stringResource(hints[d - 1]), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal), color = if (isSel) rm.onAccent.copy(alpha = 0.8f) else rm.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Progress ring used for rest timers and completion. */
@Composable
fun Ring(progress: Float, modifier: Modifier = Modifier, stroke: Dp = 10.dp, color: Color = rm.accent, track: Color = rm.surfaceHigh, content: @Composable BoxScope.() -> Unit = {}) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(450), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val d = min(size.width, size.height) - s
            val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
            drawArc(track, -90f, 360f, false, tl, Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
            drawArc(color, -90f, 360f * animated, false, tl, Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Minimal line chart (values in order); draws an accent line with soft gradient fill. */
@Composable
fun LineChart(values: List<Double>, modifier: Modifier = Modifier, color: Color = rm.accent, showDots: Boolean = true, labels: List<String> = emptyList(), description: String = "") {
    val grid = rm.outline
    val labelColor = rm.textTertiary
    Column(modifier.semantics { if (description.isNotEmpty()) contentDescription = description }) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            if (values.isEmpty()) return@Canvas
            val minV = values.min(); val maxV = values.max()
            val span = if (abs(maxV - minV) < 1e-6) 1.0 else maxV - minV
            val pad = 8.dp.toPx()
            fun x(i: Int) = if (values.size == 1) size.width / 2 else pad + (size.width - 2 * pad) * i / (values.size - 1)
            fun y(v: Double) = (size.height - pad) - ((v - minV) / span * (size.height - 2 * pad)).toFloat()
            for (g in 0..3) { val gy = pad + (size.height - 2 * pad) * g / 3f; drawLine(grid, Offset(0f, gy), Offset(size.width, gy), 1f) }
            val path = Path(); val fill = Path()
            values.forEachIndexed { i, v -> if (i == 0) { path.moveTo(x(i), y(v)); fill.moveTo(x(i), size.height) ; fill.lineTo(x(i), y(v)) } else { path.lineTo(x(i), y(v)); fill.lineTo(x(i), y(v)) } }
            fill.lineTo(x(values.lastIndex), size.height); fill.close()
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
            drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            if (showDots) values.forEachIndexed { i, v -> drawCircle(color, 3.5.dp.toPx(), Offset(x(i), y(v))) }
        }
        if (labels.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(labels.first(), style = MaterialTheme.typography.labelSmall, color = labelColor)
            if (labels.size > 1) Text(labels.last(), style = MaterialTheme.typography.labelSmall, color = labelColor)
        }
    }
}

/** Horizontal bars with labels (e.g. weekly sets per muscle group). */
@Composable
fun BarList(items: List<Pair<String, Int>>, modifier: Modifier = Modifier, highlight: Set<String> = emptySet()) {
    val maxV = max(1, items.maxOfOrNull { it.second } ?: 1)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (label, v) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.width(96.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.weight(1f).height(12.dp).clip(CircleShape).background(rm.surfaceHigh)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(v / maxV.toFloat()).clip(CircleShape).background(if (label in highlight) rm.accent else rm.accentBright.copy(alpha = 0.55f)))
                }
                Text("$v", style = MaterialTheme.typography.labelLarge, color = rm.textPrimary, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, icon: ImageVector? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) { Icon(icon, null, tint = rm.textTertiary, modifier = Modifier.size(40.dp)); Spacer(Modifier.height(12.dp)) }
        Text(title, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, textAlign = TextAlign.Center)
        if (action != null && onAction != null) { Spacer(Modifier.height(16.dp)); SecondaryButton(action, onAction) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RmTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = rm.background, titleContentColor = rm.textPrimary, navigationIconContentColor = rm.textPrimary, actionIconContentColor = rm.textSecondary),
    )
}

@Composable
fun SettingRow(title: String, subtitle: String? = null, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(rm.surfaceHigh), contentAlignment = Alignment.Center) { Icon(icon, null, tint = rm.accent, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
        }
        trailing?.invoke()
    }
}

@Composable
fun RmSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(checked, onChange, colors = SwitchDefaults.colors(checkedThumbColor = rm.onAccent, checkedTrackColor = rm.accent, uncheckedThumbColor = rm.textTertiary, uncheckedTrackColor = rm.surfaceHigh, uncheckedBorderColor = rm.outlineStrong))
}

fun fmtKg(v: Double?): String = when {
    v == null -> "—"
    v % 1.0 == 0.0 -> v.toInt().toString()
    else -> String.format(Locale.getDefault(), "%.1f", v).trimEnd('0').trimEnd('.', ',')
}

fun fmtClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60; val s = total % 60
    return if (m >= 60) String.format(Locale.getDefault(), "%d:%02d:%02d", m / 60, m % 60, s) else String.format(Locale.getDefault(), "%d:%02d", m, s)
}


/** Isolates a numeric/latin run (e.g. "2 × 10–12", "80×12") so RTL layouts don't reorder it. */
fun ltr(s: String): String = "⁦" + s + "⁩"
