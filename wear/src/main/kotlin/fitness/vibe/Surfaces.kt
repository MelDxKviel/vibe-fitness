package fitness.vibe

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders as Layout
import androidx.wear.protolayout.ModifiersBuilders as Mods
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.*
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private data class Glance(val level: Int, val points: Int, val need: Int, val ongoing: Boolean)

private fun Context.glance(): Glance = getSharedPreferences("surface", Context.MODE_PRIVATE).run {
    Glance(getInt("level", 0), getInt("points", 0), getInt("need", 250), getBoolean("ongoing", false))
}

class WatchApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val store = Store.get(this)
        // A complication callback must reply quickly, even before Room is open.
        CoroutineScope(Dispatchers.Default).launch {
            store.state.filterNotNull().map { state ->
                val stats = Progress.stats(state, System.currentTimeMillis())
                Glance(stats.level, stats.within, stats.need, state.active != null)
            }.distinctUntilChanged().collect { g ->
                if (g == glance()) return@collect
                getSharedPreferences("surface", MODE_PRIVATE).edit {
                    putInt("level", g.level)
                    putInt("points", g.points)
                    putInt("need", g.need)
                    putBoolean("ongoing", g.ongoing)
                }
                runCatching { TileService.getUpdater(this@WatchApp).requestUpdate(VibeTile::class.java) }
                runCatching {
                    ComplicationDataSourceUpdateRequester.create(this@WatchApp,
                        ComponentName(this@WatchApp, XpSource::class.java)).requestUpdateAll()
                }
            }
        }
    }
}

class XpSource : ComplicationDataSourceService() {
    override fun onComplicationRequest(request: ComplicationRequest, listener: ComplicationRequestListener) {
        listener.onComplicationData(data(request.complicationType, glance()))
    }

    override fun getPreviewData(type: ComplicationType) = data(type, Glance(12, 340, 490, false))

    private fun data(type: ComplicationType, g: Glance): ComplicationData? {
        val text = PlainComplicationText.Builder("Ур.${g.level}").build()
        val description = PlainComplicationText.Builder("Vibe Fitness · уровень ${g.level}").build()
        val tap = PendingIntent.getActivity(this, 1, Intent(this, WatchActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val max = g.need.coerceAtLeast(1).toFloat()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text, description)
                .setTapAction(tap).build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                if (g.level == 100) max else g.points.toFloat().coerceIn(0f, max), 0f, max, description
            ).setText(text).setTapAction(tap).build()
            else -> null
        }
    }
}

class VibeTile : TileService() {
    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest) =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest) =
        Futures.immediateFuture(TileBuilders.Tile.Builder().setResourcesVersion("1")
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(tile(glance()))).build())

    private fun tile(g: Glance): Layout.Box {
        val launch = ActionBuilders.LaunchAction.Builder().setAndroidActivity(
            ActionBuilders.AndroidActivity.Builder().setPackageName(packageName)
                .setClassName(WatchActivity::class.java.name).build()).build()
        fun label(value: String, size: Float, color: Long) = Layout.Text.Builder()
            .setText(value)
            .setFontStyle(Layout.FontStyle.Builder().setSize(sp(size)).setColor(argb(color.toInt())).build())
            .build()
        fun panel(color: Long, radius: Float) = Mods.Background.Builder().setColor(argb(color.toInt()))
            .setCorner(Mods.Corner.Builder().setRadius(dp(radius)).build()).build()
        val button = Layout.Box.Builder().setWidth(dp(124f)).setHeight(dp(48f))
            .setModifiers(Mods.Modifiers.Builder().setBackground(panel(0xFFFF78A3, 24f)).build())
            .addContent(label(if (g.ongoing) "Продолжить" else "Открыть", 15f, 0xFF130F22)).build()
        val content = Layout.Column.Builder()
            .addContent(label("VIBE  /  FITNESS", 12f, 0xFFFF78A3))
            .addContent(label("Уровень ${g.level}", 20f, 0xFFFFFFFF))
            .addContent(label(if (g.level == 100) "Легенда" else "${g.points} / ${g.need} XP", 13f, 0xFF75E8D3))
            .addContent(Layout.Spacer.Builder().setHeight(dp(10f)).build())
            .addContent(button).build()
        return Layout.Box.Builder().setWidth(expand()).setHeight(expand())
            .setModifiers(Mods.Modifiers.Builder().setBackground(panel(0xFF130F22, 0f))
                .setClickable(Mods.Clickable.Builder().setId("workout").setOnClick(launch).build()).build())
            .addContent(content).build()
    }
}
