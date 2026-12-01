package app.myoza.phone.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import app.myoza.domain.model.KartingConfig
import app.myoza.domain.model.WeightGoalKind
import app.myoza.phone.R

/** Icon that matches the person's weight goal (kart helmet, gloves, oar, bike…). */
fun weightGoalIcon(kind: WeightGoalKind): ImageVector = when (kind) {
    WeightGoalKind.KARTING -> Icons.Rounded.SportsMotorsports
    WeightGoalKind.MOTORSPORT -> Icons.Rounded.TwoWheeler
    WeightGoalKind.COMBAT -> Icons.Rounded.SportsMma
    WeightGoalKind.ROWING -> Icons.Rounded.Rowing
    WeightGoalKind.CYCLING -> Icons.Rounded.DirectionsBike
    WeightGoalKind.RUNNING -> Icons.AutoMirrored.Rounded.DirectionsRun
    WeightGoalKind.CLIMBING -> Icons.Rounded.Terrain
    WeightGoalKind.JOCKEY -> Icons.Rounded.EmojiEvents
    WeightGoalKind.BODYBUILDING -> Icons.Rounded.FitnessCenter
    WeightGoalKind.HEALTH -> Icons.Rounded.MonitorWeight
    WeightGoalKind.CUSTOM -> Icons.Rounded.Flag
}

@Composable
fun weightGoalKindLabel(kind: WeightGoalKind): String = stringResource(when (kind) {
    WeightGoalKind.KARTING -> R.string.wg_karting
    WeightGoalKind.MOTORSPORT -> R.string.wg_motorsport
    WeightGoalKind.COMBAT -> R.string.wg_combat
    WeightGoalKind.ROWING -> R.string.wg_rowing
    WeightGoalKind.CYCLING -> R.string.wg_cycling
    WeightGoalKind.RUNNING -> R.string.wg_running
    WeightGoalKind.CLIMBING -> R.string.wg_climbing
    WeightGoalKind.JOCKEY -> R.string.wg_jockey
    WeightGoalKind.BODYBUILDING -> R.string.wg_bodybuilding
    WeightGoalKind.HEALTH -> R.string.wg_health
    WeightGoalKind.CUSTOM -> R.string.wg_custom
})

/** Card title: the user's own name for a custom goal, otherwise the goal type ("Fight weight", "Karting weight"…). */
@Composable
fun weightGoalTitle(k: KartingConfig): String = k.label.takeIf { it.isNotBlank() } ?: weightGoalKindLabel(k.kind)

/** Goals where the limit is body + equipment (so 0 kg gear usually means "not set yet"). */
fun weightGoalUsesGear(kind: WeightGoalKind) = kind in setOf(WeightGoalKind.KARTING, WeightGoalKind.MOTORSPORT, WeightGoalKind.JOCKEY)
