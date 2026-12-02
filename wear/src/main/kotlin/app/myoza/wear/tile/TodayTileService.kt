package app.myoza.wear.tile

import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import app.myoza.designsystem.MyozaThemes
import app.myoza.wear.MainActivity
import app.myoza.wear.R
import app.myoza.wear.WearApp
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.firstOrNull

/** Glanceable tile: today's workout (or live progress) with one tap into the app. */
class TodayTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture {
            val c = (application as WearApp).container
            val today = c.todayNow()
            val active = c.workout.active.firstOrNull()
            val p = MyozaThemes.byId(today?.settings?.themeId)
            val (overline, title, subtitle) = when {
                active != null -> Triple(getString(R.string.workout_active).uppercase(), active.plan.workoutName, "${active.totalCompletedWorkingSets}/${active.totalPlannedWorkingSets}")
                today == null -> Triple("MYOZA", "—", getString(R.string.open_phone))
                today.isRestDay -> Triple("MYOZA", getString(R.string.rest_day), today.nextWorkoutLabel ?: "")
                else -> Triple(getString(R.string.today), today.workoutName ?: "", getString(R.string.ex_sets_min, today.plan?.exercises?.size ?: 0, today.plan?.exercises?.sumOf { it.sets.size } ?: 0, today.estimatedMinutes ?: today.plan?.let { app.myoza.wear.ui.SessionMinutes.fallback(it) } ?: 0))
            }
            fun text(t: String, size: Float, color: Int, bold: Boolean = false) = LayoutElementBuilders.Text.Builder().setText(t).setMaxLines(2)
                .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setSize(sp(size)).setColor(argb(color)).setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL).build()).build()
            val click = ModifiersBuilders.Clickable.Builder().setId("open").setOnClick(
                ActionBuilders.LaunchAction.Builder().setAndroidActivity(
                    ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(MainActivity::class.java.name).build(),
                ).build(),
            ).build()
            val column = LayoutElementBuilders.Column.Builder()
                .addContent(text(overline, 12f, p.accent.toArgbInt(), true))
                .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(4f)).build())
                .addContent(text(title, 20f, 0xFFFFFFFF.toInt(), true))
                .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(4f)).build())
                .addContent(text(subtitle, 12f, p.textSecondary.toArgbInt()))
                .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(click).build())
                .build()
            val root = LayoutElementBuilders.Box.Builder().addContent(column)
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER).setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER).build()
            TileBuilders.Tile.Builder().setResourcesVersion("1").setFreshnessIntervalMillis(15 * 60_000L)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root)).build()
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture { ResourceBuilders.Resources.Builder().setVersion("1").build() }
}

private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int =
    ((alpha * 255).toInt() shl 24) or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()
