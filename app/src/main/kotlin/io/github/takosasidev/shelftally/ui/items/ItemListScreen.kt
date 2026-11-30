@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.takosasidev.shelftally.ui.items

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.shelftally.core.calc.Expiry
import io.github.takosasidev.shelftally.core.calc.ExpiryStatus
import io.github.takosasidev.shelftally.core.calc.Forecast
import io.github.takosasidev.shelftally.core.calc.ForecastResult
import io.github.takosasidev.shelftally.core.calc.ItemFilter
import io.github.takosasidev.shelftally.core.calc.ItemQuery
import io.github.takosasidev.shelftally.core.calc.ItemSort
import io.github.takosasidev.shelftally.core.calc.LevelFilter
import io.github.takosasidev.shelftally.core.calc.Stock
import io.github.takosasidev.shelftally.core.calc.StockLevel
import io.github.takosasidev.shelftally.core.model.Category
import io.github.takosasidev.shelftally.core.model.ChangeType
import io.github.takosasidev.shelftally.core.model.Item
import io.github.takosasidev.shelftally.core.model.ViewMode
import io.github.takosasidev.shelftally.ui.ShelfViewModel
import io.github.takosasidev.shelftally.ui.components.AmountDialog
import io.github.takosasidev.shelftally.ui.components.EmptyState
import io.github.takosasidev.shelftally.ui.components.ItemThumb
import io.github.takosasidev.shelftally.ui.components.groupShape
import io.github.takosasidev.shelftally.ui.components.StepButton
import io.github.takosasidev.shelftally.ui.components.StockBar
import io.github.takosasidev.shelftally.ui.components.stockText
import io.github.takosasidev.shelftally.ui.theme.LocalStockColors
import io.github.takosasidev.shelftally.ui.theme.categoryTones
import java.time.LocalDate
import java.time.ZoneId

/**
 * 一覧の 1 行に要る物をまとめた形。行の Composable の引数を減らす。
 * 予測・残量の割合・残量の文はここで 1 回だけ求める(どれも履歴をたどるので、描くたびに出さない)。
 * 値で比べられるようにして、1 品目の数を変えたときにほかの行の描き直しを飛ばす。
 */
@Immutable
private data class RowData(
    val item: Item,
    val category: Category?,
    val ratio: Float,
    /** [stockText] の文(「残り 2 個(満タン 3 個の 67%)」)。 */
    val stockLabel: String,
    val expiry: ExpiryStatus,
    /** 予測が出せるときだけ入る。一覧では「データ不足」を毎行に出さない(詳細の画面で出す)。 */
    val forecast: String?,
)

/**
 * 在庫の一覧(FR-02 / FR-14 / FR-23)。リストとグリッドを切り替えられ、どちらも行の上で ＋/− ができる
 * (NFR-03: 一覧から 2 タップ以内で数量を変えられる)。
 */
@Composable
fun ItemListScreen(vm: ShelfViewModel, onOpen: (Long) -> Unit, onAdd: () -> Unit, onScan: () -> Unit) {
    val items by vm.visibleItems.collectAsStateWithLifecycle()
    val allItems by vm.items.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val logsByItem by vm.logsByItem.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val chosenMode by vm.viewMode.collectAsStateWithLifecycle()
    val mode = chosenMode ?: settings?.defaultViewMode ?: ViewMode.LIST
    val leadDays = settings?.expiryAlertLeadDays ?: 3

    var searching by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var amountFor by remember { mutableStateOf<Pair<Item, ChangeType>?>(null) }
    // 開いた時点の日付で固めない。MainActivity が戻るたびに読み直す
    val today by vm.today.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val categoryById = remember(categories) { categories.associateBy { it.id } }
    val lowCount = remember(allItems) { allItems.count { !it.isArchived && Stock.isLow(it) } }
    val activeCount = remember(allItems) { allItems.count { !it.isArchived } }
    val locations = remember(allItems) { ItemFilter.locations(allItems) }

    // 個数の単位は 1 つずつ。量り売りの単位は幅を決められないので、量を入力させる
    val onStep: (Item, ChangeType) -> Unit = { item, type ->
        val step = Stock.defaultStep(item.unit)
        if (step == null) amountFor = item to type else vm.act { changeQuantity(item.id, type, step) }
    }

    val rows = remember(items, categoryById, logsByItem, leadDays, today) {
        items.map { item ->
            val logs = logsByItem[item.id].orEmpty()
            val result = Forecast.remainingDays(item.currentQuantity, logs, zone)
            RowData(
                item = item,
                category = categoryById[item.categoryId],
                ratio = Stock.ratio(item, logs),
                stockLabel = stockText(item, logs),
                expiry = Expiry.status(item.expiryDate, today, leadDays),
                forecast = if (result is ForecastResult.Days && item.currentQuantity > 0.0) Forecast.label(result, item.currentQuantity) else null,
            )
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        // 検索中は普通のバーなので、縮む動きをつながない(つなぐと最初のスワイプが見えない縮みに取られる)
        modifier = if (searching) Modifier else Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            val actions: @Composable RowScope.() -> Unit = {
                    IconButton(onClick = {
                        if (searching) vm.query.value = query.copy(text = "")
                        searching = !searching
                    }) {
                        Icon(if (searching) Icons.Filled.Close else Icons.Filled.Search, contentDescription = if (searching) "検索を閉じる" else "検索")
                    }
                    IconButton(onClick = { vm.viewMode.value = if (mode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST }) {
                        if (mode == ViewMode.LIST) {
                            Icon(Icons.Filled.GridView, contentDescription = "グリッドで表示")
                        } else {
                            Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = "リストで表示")
                        }
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "並び替え")
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            ItemSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text((if (query.sort == sort) "✓ " else "") + sort.label) },
                                    onClick = {
                                        vm.query.value = query.copy(sort = sort)
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onScan) { Icon(Icons.Filled.QrCodeScanner, contentDescription = "バーコードを読む") }
            }
            if (searching) {
                TopAppBar(
                    title = {
                        TextField(
                            value = query.text,
                            onValueChange = { vm.query.value = query.copy(text = it) },
                            placeholder = { Text("品名で検索") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    actions = actions,
                )
            } else {
                // 大きな見出しの下に、今の在庫の要約を出す。スクロールすると細いバーに縮む
                LargeFlexibleTopAppBar(
                    title = { Text("在庫") },
                    subtitle = { Text(if (lowCount > 0) "$activeCount 品目 ・ 少ない物が $lowCount 品" else "$activeCount 品目 ・ どれも足りています") },
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                // material3 1.5 alpha の ExtendedFAB は text を読み上げから外すので、ボタンの名前は icon に持たせる
                icon = { Icon(Icons.Filled.Add, contentDescription = "品目を追加") },
                text = { Text("品目を追加") },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            NotificationBanner()
            FilterRow(query, lowCount, categories, locations) { vm.query.value = it }

            when {
                // 並び替えだけを変えた状態は「絞り込んでいない」と数える
                rows.isEmpty() && query.copy(sort = ItemSort.NAME) == ItemQuery() -> EmptyState(
                    icon = Icons.Filled.Inventory2,
                    title = "まだ品目がありません",
                    body = "バーコードを読むか、右下の ＋ から、家の消耗品を登録しましょう。",
                    actionLabel = "バーコードで追加",
                    onAction = onScan,
                )

                rows.isEmpty() -> EmptyState(
                    icon = Icons.Filled.Search,
                    title = "当てはまる品目がありません",
                    body = "検索の文字や絞り込みを変えてみてください。",
                    actionLabel = "絞り込みを解除",
                    onAction = { vm.query.value = ItemQuery(sort = query.sort) },
                )

                // 1 つのまとまりとして見せる(端だけ大きく丸め、間は細い隙間)
                mode == ViewMode.LIST -> LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(rows, key = { _, it -> it.item.id }) { index, row ->
                        ItemRow(row, today, groupShape(index, rows.size), onOpen = { onOpen(row.item.id) }, onStep = { onStep(row.item, it) })
                    }
                }

                // 写真を主役にしたグリッド。列の数は画面の幅に合わせて変わる(1 枚 160dp 以上)
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    gridItems(rows, key = { it.item.id }) { row ->
                        ItemCell(row, today, onOpen = { onOpen(row.item.id) }, onStep = { onStep(row.item, it) })
                    }
                }
            }
        }
    }

    amountFor?.let { (item, type) ->
        AmountDialog(
            title = if (type == ChangeType.CONSUME) "${item.name} を使った量" else "${item.name} を補充した量",
            unit = item.unit,
            withPrice = type == ChangeType.RESTOCK,
            onConfirm = { amount, price ->
                vm.act { changeQuantity(item.id, type, amount, price) }
                amountFor = null
            },
            onDismiss = { amountFor = null },
        )
    }
}

/** FR-03 の通知は許可が無いと出せないので、許可が無い間だけ一覧の上で知らせる。 */
@Composable
private fun NotificationBanner() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    // 設定のアプリで許可して(または切って)戻ってきたときに、お知らせが古いまま残らないよう、戻るたびに読み直す
    LifecycleResumeEffect(context) {
        enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        enabled = granted
        // 断られた後は何度も出さない(設定の画面からやり直せる)
        dismissed = true
    }
    if (enabled || dismissed) return
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "通知が切れています。残り少ない物や期限のお知らせを受けるには、通知を許可してください。",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                TextButton(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("許可する") }
            }
            IconButton(onClick = { dismissed = true }) { Icon(Icons.Filled.Close, contentDescription = "閉じる") }
        }
    }
}

@Composable
private fun FilterRow(
    query: ItemQuery,
    lowCount: Int,
    categories: List<Category>,
    locations: List<String>,
    onChange: (ItemQuery) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LevelFilter.entries.forEach { level ->
            FilterChip(
                selected = query.level == level,
                onClick = { onChange(query.copy(level = level)) },
                // アプリの中のバッジ: 少ない物の数をいつも見せる
                label = { Text(if (level == LevelFilter.LOW) "${level.label}($lowCount)" else level.label) },
            )
        }
        FilterChip(
            selected = query.expiringOnly,
            onClick = { onChange(query.copy(expiringOnly = !query.expiringOnly)) },
            label = { Text("期限が近い") },
        )
        val categoryOptions = listOf<Pair<Long?, String>>(null to "すべてのカテゴリ") +
            categories.map { it.id to it.name } + (ItemFilter.UNCATEGORIZED to "未分類")
        MenuChip(
            label = categoryOptions.firstOrNull { it.first == query.categoryId && it.first != null }?.second ?: "カテゴリ",
            selected = query.categoryId != null,
            options = categoryOptions,
            onPick = { onChange(query.copy(categoryId = it)) },
        )
        if (locations.isNotEmpty()) {
            MenuChip(
                label = query.location ?: "保管場所",
                selected = query.location != null,
                options = listOf<Pair<String?, String>>(null to "すべての場所") + locations.map { it to it },
                onPick = { onChange(query.copy(location = it)) },
            )
        }
        FilterChip(
            selected = query.archived,
            onClick = { onChange(query.copy(archived = !query.archived)) },
            label = { Text("アーカイブ") },
        )
    }
}

/** 押すと選択肢が開くチップ。 */
@Composable
private fun <T> MenuChip(label: String, selected: Boolean, options: List<Pair<T, String>>, onPick: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected = selected, onClick = { expanded = true }, label = { Text(label) })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onPick(value)
                        expanded = false
                    },
                )
            }
        }
    }
}

/** リストの 1 行。右へスワイプで ＋、左へスワイプで −(行は元の位置に戻る)。[shape] はまとまりの中の位置で変わる。 */
@Composable
private fun ItemRow(row: RowData, today: LocalDate, shape: Shape, onOpen: () -> Unit, onStep: (ChangeType) -> Unit) {
    // スワイプの状態は最初の onStep を覚えてしまうので、常に最新の物を呼ぶ
    val currentOnStep by rememberUpdatedState(onStep)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> currentOnStep(ChangeType.RESTOCK)
                SwipeToDismissBoxValue.EndToStart -> currentOnStep(ChangeType.CONSUME)
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
        positionalThreshold = { distance -> distance * 0.35f },
    )
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val adding = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Row(
                Modifier.fillMaxSize().clip(shape)
                    .background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (adding) Arrangement.Start else Arrangement.End,
            ) {
                Icon(
                    if (adding) Icons.Filled.Add else Icons.Filled.Remove,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        },
    ) {
        Card(onClick = onOpen, shape = shape, colors = cardColors(row.expiry), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ItemThumb(row.item, row.category, 52.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(row.item.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Tags(row)
                    StockBar(row.item, row.ratio, Modifier.padding(vertical = 4.dp))
                    StatusLines(row, today)
                }
                StepButton(Icons.Filled.Remove, "減らす", enabled = row.item.currentQuantity > 0.0) { onStep(ChangeType.CONSUME) }
                StepButton(Icons.Filled.Add, "増やす") { onStep(ChangeType.RESTOCK) }
            }
        }
    }
}

/** グリッドの 1 枚。写真を大きく見せる。 */
@Composable
private fun ItemCell(row: RowData, today: LocalDate, onOpen: () -> Unit, onStep: (ChangeType) -> Unit) {
    Card(onClick = onOpen, shape = RoundedCornerShape(24.dp), colors = cardColors(row.expiry)) {
        // サムネイルはカードの内側に余白を取って置く(角の丸みはカードより一段小さく)
        ItemThumb(row.item, row.category, 120.dp, Modifier.padding(6.dp).fillMaxWidth().aspectRatio(1.3f), reqPx = 256, corner = 18.dp)
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(row.item.name, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            StockBar(row.item, row.ratio)
            StatusLines(row, today)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StepButton(Icons.Filled.Remove, "減らす", enabled = row.item.currentQuantity > 0.0) { onStep(ChangeType.CONSUME) }
                StepButton(Icons.Filled.Add, "増やす") { onStep(ChangeType.RESTOCK) }
            }
        }
    }
}

/**
 * 期限切れの品目はカードの地の色を変えて目立たせる(FR-09)。文字でも「期限切れ」と書く。
 * ダークの errorContainer は濃い赤で浮くので、カードの地へ半分寄せる。
 */
@Composable
private fun cardColors(expiry: ExpiryStatus) =
    if (expiry == ExpiryStatus.EXPIRED) {
        val scheme = MaterialTheme.colorScheme
        val dark = scheme.surface.luminance() < 0.5f
        CardDefaults.cardColors(
            containerColor = if (dark) lerp(scheme.surfaceContainerHighest, scheme.errorContainer, 0.5f) else scheme.errorContainer,
        )
    } else {
        CardDefaults.cardColors()
    }

/** 「日用品 ・ 洗面所」。カテゴリはサムネイルと同じ色の文字にして、色の札を重ねない。 */
@Composable
private fun Tags(row: RowData) {
    val category = row.category
    val location = row.item.locationTag
    if (category == null && location == null) return
    val categoryColor = category?.let { categoryTones(Color(it.colorArgb)).second }
    Text(
        buildAnnotatedString {
            if (category != null) withStyle(SpanStyle(color = categoryColor!!, fontWeight = FontWeight.Medium)) { append(category.name) }
            if (category != null && location != null) append(" ・ ")
            if (location != null) append(location)
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 残りの数と割合、予測、期限。色だけでなく文字で書く。 */
@Composable
private fun StatusLines(row: RowData, today: LocalDate) {
    Text(
        row.stockLabel,
        style = MaterialTheme.typography.bodySmall,
        color = if (Stock.level(row.item) == StockLevel.OUT) MaterialTheme.colorScheme.error else Color.Unspecified,
    )
    row.forecast?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val expiryDate = row.item.expiryDate
    if (expiryDate != null && (row.expiry == ExpiryStatus.SOON || row.expiry == ExpiryStatus.EXPIRED)) {
        val color = if (row.expiry == ExpiryStatus.EXPIRED) MaterialTheme.colorScheme.error else LocalStockColors.current.low
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Text(Expiry.label(expiryDate, today), style = MaterialTheme.typography.bodySmall, color = color)
        }
    }
}
