package com.kutv.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kutv.TvMode
import com.kutv.data.History
import com.kutv.data.HistoryItem
import com.kutv.ui.AppSnackbar
import com.kutv.ui.components.NetworkImage
import com.kutv.ui.components.SimpleTopBar
import com.kutv.ui.components.TvFocusable
import com.kutv.ui.theme.KuTvColors
import com.kutv.ui.theme.KuTvShapes

/**
 * 观看历史页: 列表行布局 (封面 + 片名 + 集数 + 进度条 + 相对时间),
 * 与 ubox 的海报网格区分; 长按删除; 源未加载时提示.
 */
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpenDetail: (String, String, String) -> Unit,
) {
    val remote by TvMode.isRemote.collectAsStateWithLifecycle()
    // 同步读取初始列表 (本地存储, 很快): 返回时第一帧就有数据.
    var items by remember { mutableStateOf<List<HistoryItem>?>(History.list()) }
    val listState = rememberLazyListState()
    // 最近点开的条目: 看完返回时它已被 History.record 顶到最前, 若不在可视区就滚回去,
    // 否则焦点恢复不了.
    var openedKey by rememberSaveable { mutableStateOf<String?>(null) }

    fun reload() {
        items = History.list()
    }

    LaunchedEffect(Unit) {
        val key = openedKey ?: return@LaunchedEffect
        openedKey = null
        val idx = items?.indexOfFirst { it.siteKey + "#" + it.vodId == key } ?: -1
        if (idx < 0) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == idx }) {
            listState.scrollToItem(idx)
        }
    }

    androidx.compose.material3.Scaffold(
        topBar = { SimpleTopBar(title = "观看历史", onBack = if (remote) null else onBack) },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            HistoryContent(
                items = items,
                listState = listState,
                onOpenDetail = { siteKey, vodId, name ->
                    openedKey = "$siteKey#$vodId"
                    onOpenDetail(siteKey, vodId, name)
                },
                reload = ::reload,
            )
        }
    }
}

@Composable
private fun HistoryContent(
    items: List<HistoryItem>?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onOpenDetail: (String, String, String) -> Unit,
    reload: () -> Unit,
) {
    val list = items
    if (list == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp)
        }
        return
    }
    if (list.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("暂无观看记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(list, key = { _, item -> item.siteKey + "#" + item.vodId }) { _, item ->
            HistoryRow(
                item = item,
                onClick = {
                    val site = History.siteOf(item.siteKey)
                    if (site == null) {
                        AppSnackbar.show("${item.siteName}未加载, 请先应用配置")
                    } else {
                        onOpenDetail(item.siteKey, item.vodId, item.name)
                    }
                },
                onRemove = {
                    History.remove(item.siteKey, item.vodId)
                    reload()
                },
            )
        }
    }
}

/** 历史行: 左封面 + 右信息 (片名 + 集数胶囊 + 观看进度条 + 相对时间). */
@Composable
private fun HistoryRow(
    item: HistoryItem,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val accent = KuTvColors.accent()
    TvFocusable(
        onTap = onClick,
        onLongPress = onRemove,
        radius = 16.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KuTvShapes.Card)
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    KuTvShapes.Card,
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 88.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                if (item.cover.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                } else {
                    NetworkImage(url = item.cover, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(KuTvShapes.Chip)
                            .background(accent.copy(alpha = 0.14f))
                            .border(1.dp, accent.copy(alpha = 0.6f), KuTvShapes.Chip)
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = item.siteName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = accent,
                            fontSize = 11.sp,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (item.ep.isNotEmpty()) {
                        Text(
                            text = item.ep,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = relativeTime(item.ts),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (item.dur > 0) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = {
                            (item.pos.toFloat() / item.dur.toFloat()).coerceIn(0f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50)),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatDuration(item.pos) + " / " + formatDuration(item.dur),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun relativeTime(ts: Long): String {
    val diff = System.currentTimeMillis() - ts
    val minutes = diff / 60000
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "$minutes 分钟前"
        minutes < 60 * 24 -> "${minutes / 60} 小时前"
        minutes < 60 * 24 * 30 -> "${minutes / 60 / 24} 天前"
        else -> "${minutes / 60 / 24 / 30} 个月前"
    }
}

private fun formatDuration(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%d:%02d".format(m, s)
}
