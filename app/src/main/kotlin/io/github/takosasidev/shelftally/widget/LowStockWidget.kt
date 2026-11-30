package io.github.takosasidev.shelftally.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProviders
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders as m3ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.takosasidev.shelftally.MainActivity
import io.github.takosasidev.shelftally.core.calc.Format
import io.github.takosasidev.shelftally.core.calc.Stock
import io.github.takosasidev.shelftally.core.calc.StockLevel
import io.github.takosasidev.shelftally.core.model.AppSettings
import io.github.takosasidev.shelftally.core.model.DarkModeMode
import io.github.takosasidev.shelftally.core.model.Item
import io.github.takosasidev.shelftally.core.model.ThemeColorMode
import io.github.takosasidev.shelftally.data.ShelfRepository
import io.github.takosasidev.shelftally.ui.theme.DefaultSeed
import io.github.takosasidev.shelftally.ui.theme.schemeFromSeed
import kotlinx.coroutines.flow.catch

/** FR-16: ホーム画面のウィジェット。低在庫の品目を並べ、タップでアプリを開く。 */
class LowStockWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LowStockWidget
}

/** 並べる行の上限。3x2 の大きさに収まる数。残りは「ほか N 件」と書く。 */
private const val MAX_ROWS = 5

object LowStockWidget : GlanceAppWidget() {

    /** 残量が変わるたびに呼ぶ。30 分ごとの更新を待つと、低在庫になってもすぐに映らない。 */
    suspend fun refresh(context: Context) {
        runCatching { updateAll(context) }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // 最初の 1 回は provideContent の前に読み、失敗も握る。
        // ここで投げるとホーム画面に「読み込めません」が出る。
        val repo = ShelfRepository.get(context)
        val first = runCatching { repo.itemsOnce() }.getOrNull()
        val firstSettings = runCatching { repo.settingsOnce() }.getOrDefault(AppSettings())

        provideContent {
            // 描いている間(Glance のセッションが生きている数十秒)は、updateAll を呼んでも provideGlance は
            // 呼び直されない。先に読んだ一覧だけを描くと、続けて − を押した 2 回目(ちょうど低在庫に変わる回)が
            // 映らないので、DB の変化をここで見る。配色の設定も同じ理由で見る
            val items by remember { repo.items.catch { } }.collectAsState(first)
            val settings by remember { repo.settings.catch { } }.collectAsState(firstSettings)
            val colors = remember(settings.themeColorMode, settings.manualThemeColor, settings.darkModeMode) { widgetColors(settings) }
            Body(items?.let(::lowOf), colors)
        }
    }

    private fun lowOf(items: List<Item>): List<Item> =
        items.filter { !it.isArchived && Stock.isLow(it) }
            .sortedWith(compareBy<Item> { Stock.level(it).ordinal }.thenBy { it.name })
}

/**
 * アプリと同じ配色にする。「壁紙に合わせる」(Android 12 以上)は端末の動的な色、
 * それ以外はアプリと同じ種の色から作る(色を選んでいなければティール)。ライト/ダークの決め方もアプリに合わせる。
 * null は Glance の既定(動的な色)。
 */
private fun widgetColors(settings: AppSettings): ColorProviders? {
    if (settings.themeColorMode == ThemeColorMode.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return null
    val seed = Color(settings.manualThemeColor ?: DefaultSeed)
    val light = schemeFromSeed(seed, dark = false)
    val dark = schemeFromSeed(seed, dark = true)
    return when (settings.darkModeMode) {
        DarkModeMode.SYSTEM -> m3ColorProviders(light = light, dark = dark)
        DarkModeMode.LIGHT -> m3ColorProviders(light)
        DarkModeMode.DARK -> m3ColorProviders(dark)
    }
}

@Composable
private fun Body(low: List<Item>?, colors: ColorProviders?) {
    if (colors == null) GlanceTheme { Content(low) } else GlanceTheme(colors) { Content(low) }
}

@Composable
private fun Content(low: List<Item>?) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            // 端末のホーム画面のウィジェットに近い丸み(Android 12 未満では Glance が角を丸めない)
            .cornerRadius(24.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (low.isNullOrEmpty()) "在庫" else "残り少ない物",
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight(),
            )
            if (!low.isNullOrEmpty()) {
                Text(
                    text = "${low.size} 品",
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                )
            }
        }
        Spacer(GlanceModifier.height(2.dp))
        when {
            low == null -> Line("-", "")
            low.isEmpty() -> Line("少ない物はありません", "")
            else -> {
                low.take(MAX_ROWS).forEach { item ->
                    val out = Stock.level(item) == StockLevel.OUT
                    Line(
                        name = item.name,
                        // 色だけに頼らず、切れている物は文字でも分かるようにする
                        amount = if (out) "在庫切れ" else Format.quantity(item.currentQuantity, item.unit),
                        out = out,
                    )
                }
                if (low.size > MAX_ROWS) {
                    Text(
                        text = "ほか ${low.size - MAX_ROWS} 件",
                        maxLines = 1,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                        modifier = GlanceModifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Line(name: String, amount: String, out: Boolean = false) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(
            text = amount,
            maxLines = 1,
            style = TextStyle(
                color = if (out) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = GlanceModifier.padding(start = 8.dp),
        )
    }
}
