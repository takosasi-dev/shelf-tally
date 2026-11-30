@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.takosasidev.shelftally.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category as CategoryIcon
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.shelftally.core.model.Category
import io.github.takosasidev.shelftally.ui.ShelfViewModel
import io.github.takosasidev.shelftally.ui.components.ConfirmDialog
import io.github.takosasidev.shelftally.ui.components.DialogConfirmButton
import io.github.takosasidev.shelftally.ui.components.EmptyState
import io.github.takosasidev.shelftally.ui.components.groupShape
import io.github.takosasidev.shelftally.ui.theme.ThemeColorChoices
import io.github.takosasidev.shelftally.ui.theme.categoryTones

/**
 * FR-13: カテゴリの作成・編集・削除・並び替えと、色の設定。
 * カテゴリの表(要件定義書 §4)にアイコンの列は無いので、ここで決められるのは名前と色。アイコンは品目ごとに選ぶ。
 */
@Composable
fun CategoryScreen(vm: ShelfViewModel, onBack: () -> Unit) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Category?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    // 行ごとに全品目を数え直さない
    val countByCategory = remember(items) { items.groupingBy { it.categoryId }.eachCount() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("カテゴリ") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = Category(name = "", colorArgb = ThemeColorChoices.first().second.toArgb(), sortOrder = 0) },
                // material3 1.5 alpha の ExtendedFAB は text を読み上げから外すので、ボタンの名前は icon に持たせる
                icon = { Icon(Icons.Filled.Add, contentDescription = "カテゴリを追加") },
                text = { Text("カテゴリを追加") },
            )
        },
    ) { padding ->
        if (categories.isEmpty()) {
            EmptyState(Icons.Filled.CategoryIcon, "カテゴリがありません", "右下の「カテゴリを追加」から作れます。", Modifier.padding(padding))
        } else {
            LazyColumn(
                Modifier.padding(padding),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(categories, key = { _, c -> c.id }) { index, category ->
                    Surface(
                        onClick = { editing = category },
                        shape = groupShape(index, categories.size),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            // 品目のアイコンと同じ「淡い地+濃い色」で、カテゴリの色を見せる
                            val (bg, fg) = categoryTones(Color(category.colorArgb))
                            Box(Modifier.size(40.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(16.dp).clip(CircleShape).background(fg))
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                                Text(category.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${countByCategory[category.id] ?: 0} 件の品目",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val muted = MaterialTheme.colorScheme.onSurfaceVariant
                            IconButton(enabled = index > 0, onClick = { vm.act { moveCategory(category.id, up = true) } }) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = "上へ")
                            }
                            IconButton(enabled = index < categories.lastIndex, onClick = { vm.act { moveCategory(category.id, up = false) } }) {
                                Icon(Icons.Filled.ArrowDownward, contentDescription = "下へ")
                            }
                            IconButton(onClick = { deleting = category }) { Icon(Icons.Outlined.Delete, contentDescription = "削除", tint = muted) }
                        }
                    }
                }
            }
        }
    }

    editing?.let { target ->
        EditDialog(
            target,
            onSave = {
                vm.act { saveCategory(it) }
                editing = null
            },
            onDismiss = { editing = null },
        )
    }

    deleting?.let { target ->
        val count = countByCategory[target.id] ?: 0
        // 品目が属しているときは、中止するか、未分類に移して消すかを選ばせる
        ConfirmDialog(
            title = "「${target.name}」を削除しますか",
            body = if (count > 0) "このカテゴリには $count 件の品目があります。削除すると、その品目は「未分類」に移ります(品目は消えません)。" else "このカテゴリに品目はありません。",
            confirmLabel = if (count > 0) "未分類に移して削除" else "削除",
            onConfirm = {
                vm.act { deleteCategory(target.id) }
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
internal fun EditDialog(original: Category, onSave: (Category) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(original.name) }
    var color by remember { mutableStateOf(original.colorArgb) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (original.id == 0L) "カテゴリを追加" else "カテゴリを編集") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名前") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("色", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ColorChoices(selected = color, onPick = { color = it })
            }
        },
        confirmButton = {
            DialogConfirmButton("保存", enabled = name.isNotBlank(), onClick = { onSave(original.copy(name = name.trim(), colorArgb = color)) })
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** 色の候補。選んでいる色は輪で囲む(色だけでなく、読み上げにも名前を渡す)。設定の画面でも使う。 */
@Composable
fun ColorChoices(selected: Int?, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ThemeColorChoices.forEach { (label, color) ->
            val argb = color.toArgb()
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = label) { onPick(argb) }
                    .then(if (selected == argb) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .padding(8.dp).clip(CircleShape).background(color),
            )
        }
    }
}
