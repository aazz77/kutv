package com.kutv.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kutv.TvMode
import com.kutv.data.DoubanLibrary
import com.kutv.data.VodItem
import com.kutv.ui.components.EmptyBox
import com.kutv.ui.components.ErrorBox
import com.kutv.ui.components.LoadingBox
import com.kutv.ui.components.NetworkImage
import com.kutv.ui.components.TvButton
import com.kutv.ui.components.TvFocusable
import com.kutv.ui.components.TvGridFocus
import com.kutv.ui.components.VodPoster
import com.kutv.ui.components.pageFocusGuard
import com.kutv.ui.components.tvGridItem
import com.kutv.ui.components.tvGridVerticalFocus
import com.kutv.ui.theme.KuTvColors
import com.kutv.ui.theme.KuTvShapes

/**
 * KuTV 首页 = 片库 (5 分类频道 + 最热/最新/高分 + 类型/地区/年份筛选 + 海报网格).
 *
 * 与 ubox 的差异点:
 *  - 顶栏以「搜索胶囊」为主入口 (区别于图标排);
 *  - 手机/TV 筛选统一默认收起, 由工具栏展开;
 *  - 网格上方有「热门榜单」横滑位 (带名次角标), 仅手机/平板展示;
 *  - 频道 Tab 使用下划线指示条.
 * 点击条目按片名搜索采集站.
 */
@Composable
fun LibraryScreen(
    onOpenSearch: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: LibraryViewModel = viewModel(),
) {
    val tv by TvMode.isTV.collectAsStateWithLifecycle()
    val channel by vm.channel.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val genre by vm.genre.collectAsStateWithLifecycle()
    val region by vm.region.collectAsStateWithLifecycle()
    val year by vm.year.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val loadingMore by vm.loadingMore.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val hasMore by vm.hasMore.collectAsStateWithLifecycle()

    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val gridFocus = remember { TvGridFocus() }
    val density = LocalDensity.current
    val spacing = if (tv) 16.dp else 8.dp
    val thresholdPx = with(density) { 200.dp.toPx() }
    // 头部条目数: 频道 Tab + 工具栏 (+ 筛选面板) (+ 手机榜单位).
    val hasFeatured = !tv && items.isNotEmpty()
    val headerCount = 2 + (if (filtersExpanded) 1 else 0) + (if (hasFeatured) 1 else 0)

    LaunchedEffect(channel, sort, genre, region, year) {
        if (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0) {
            gridState.scrollToItem(0)
        }
    }
    LaunchedEffect(gridState, items.size, hasMore, headerCount) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull() ?: return@snapshotFlow false
            last.index >= headerCount &&
                last.offset.y + last.size.height >= info.viewportEndOffset - thresholdPx
        }.collect { nearBottom ->
            if (nearBottom && hasMore && !loadingMore && items.isNotEmpty()) vm.loadMore()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LibraryHomeBar(
            tv = tv,
            onSearch = { onOpenSearch("") },
            onFavorites = onOpenFavorites,
            onHistory = onOpenHistory,
            onLive = onOpenLive,
            onDownloads = onOpenDownloads,
            onSettings = onOpenSettings,
        )
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = if (tv) 190.dp else 108.dp),
            contentPadding = PaddingValues(
                horizontal = if (tv) 20.dp else 10.dp,
                vertical = if (tv) 8.dp else 4.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(if (tv) 14.dp else 10.dp),
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (tv) {
                        Modifier.tvGridVerticalFocus(
                            state = gridState,
                            helper = gridFocus,
                            itemCount = headerCount + items.size,
                            spacing = spacing,
                            firstItemIndex = headerCount,
                        )
                    } else Modifier,
                ),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ChannelTabs(selected = channel, tv = tv, onSelect = vm::selectChannel)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                FilterToolbar(
                    sort = sort,
                    hasFilters = genre.isNotEmpty() || region.isNotEmpty() || year.isNotEmpty(),
                    expanded = filtersExpanded,
                    tv = tv,
                    onSelectSort = vm::selectSort,
                    onClear = vm::clearFilters,
                    onToggle = { filtersExpanded = !filtersExpanded },
                )
            }
            if (filtersExpanded) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FilterPanel(
                        channel = channel,
                        genre = genre,
                        region = region,
                        year = year,
                        tv = tv,
                        onSelectGenre = { vm.selectGenre(it); filtersExpanded = false },
                        onSelectRegion = { vm.selectRegion(it); filtersExpanded = false },
                        onSelectYear = { vm.selectYear(it); filtersExpanded = false },
                    )
                }
            }
            if (hasFeatured) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FeaturedRail(items = items, onOpenSearch = onOpenSearch)
                }
            }

            when {
                loading && items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().height(320.dp)) { LoadingBox() }
                }
                items.isEmpty() && error.isNotEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().height(320.dp)) {
                        ErrorBox(message = error, onRetry = vm::reload)
                    }
                }
                items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().height(320.dp)) { EmptyBox("暂无数据") }
                }
                else -> {
                    itemsIndexed(items) { index, item ->
                        VodPoster(
                            item = item,
                            onClick = { onOpenSearch(item.name) },
                            modifier = Modifier.tvGridItem(gridFocus, index),
                            showYearBadge = true,
                            tvSizes = tv,
                        )
                    }
                    if (hasMore || loadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 首页顶栏: 品牌 + 主搜索胶囊 + 功能入口 (TV 为胶囊按钮排). */
@Composable
private fun LibraryHomeBar(
    tv: Boolean,
    onSearch: () -> Unit,
    onFavorites: () -> Unit,
    onHistory: () -> Unit,
    onLive: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
) {
    val accent = KuTvColors.accent()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (tv) 16.dp else 10.dp,
                vertical = if (tv) 10.dp else 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(if (tv) 36.dp else 30.dp)
                    .background(accent, KuTvShapes.Chip),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "K",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = (if (tv) 21 else 17).sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "KuTV",
                style = if (tv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Spacer(Modifier.width(if (tv) 14.dp else 10.dp))
        if (tv) {
            TvButton(label = "搜索 影片 / 演员", icon = Icons.Filled.Search, height = 50.dp, onTap = onSearch)
            Spacer(Modifier.width(6.dp))
            TvButton(label = "收藏", icon = Icons.Filled.FavoriteBorder, height = 50.dp, onTap = onFavorites)
            Spacer(Modifier.width(6.dp))
            TvButton(label = "历史", icon = Icons.Filled.History, height = 50.dp, onTap = onHistory)
            Spacer(Modifier.width(6.dp))
            TvButton(label = "直播", icon = Icons.Filled.LiveTv, height = 50.dp, onTap = onLive)
            Spacer(Modifier.width(6.dp))
            TvButton(label = "下载", icon = Icons.Filled.Download, height = 50.dp, onTap = onDownloads)
            Spacer(Modifier.width(6.dp))
            TvButton(label = "设置", icon = Icons.Filled.Settings, height = 50.dp, onTap = onSettings)
        } else {
            // 手机: 主搜索胶囊占据剩余宽度, 其余入口收成圆角图标钮.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(KuTvShapes.Chip)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        KuTvShapes.Chip,
                    )
                    .clickable(onClick = onSearch)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "搜索影片 / 演员",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            HomeIcon(Icons.Filled.FavoriteBorder, "收藏", onFavorites)
            HomeIcon(Icons.Filled.History, "历史", onHistory)
            HomeIcon(Icons.Filled.LiveTv, "直播", onLive)
            HomeIcon(Icons.Filled.Download, "下载", onDownloads)
            HomeIcon(Icons.Filled.Settings, "设置", onSettings)
        }
    }
}

@Composable
private fun HomeIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .size(34.dp)
            .clip(KuTvShapes.Chip)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                KuTvShapes.Chip,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 热门榜单横滑位: 名次角标 + 海报的榜单卡, 与下方普通网格区分. */
@Composable
private fun FeaturedRail(items: List<VodItem>, onOpenSearch: (String) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = 14.dp)
                    .background(KuTvColors.accent(), KuTvShapes.Chip),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "热门榜单",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "TOP ${minOf(items.size, 12)}",
                style = MaterialTheme.typography.labelSmall,
                color = KuTvColors.accent(),
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(8.dp))
        val featured = items.take(12)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        ) {
            itemsIndexed(featured) { idx, item ->
                RankCard(rank = idx + 1, item = item, onClick = { onOpenSearch(item.name) })
            }
        }
    }
}

@Composable
private fun RankCard(rank: Int, item: VodItem, onClick: () -> Unit) {
    val accent = KuTvColors.accent()
    TvFocusable(radius = 12.dp, onTap = onClick, modifier = Modifier.width(116.dp)) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clip(KuTvShapes.Poster)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        KuTvShapes.Poster,
                    ),
            ) {
                NetworkImage(url = item.cover, modifier = Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.65f),
                            ),
                        ),
                )
                Text(
                    text = item.name,
                    color = Color.White,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                // 名次徽章: 亮底黑字圆形, 呼应品牌 K 徽章.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(24.dp)
                        .background(accent, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = rank.toString(),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

/** 设计系统胶囊 chip: 选中态暖金填充, 未选中低对比表面. */
@Composable
private fun KuTvChip(
    text: String,
    selected: Boolean,
    tv: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chip: @Composable () -> Unit = {
        val accent = KuTvColors.accent()
        val bg = if (selected) accent.copy(alpha = 0.16f)
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
        val borderColor = if (selected) accent
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        val content = Modifier
            .then(modifier)
            .background(bg, KuTvShapes.Chip)
            .border(1.dp, borderColor, KuTvShapes.Chip)
            .padding(horizontal = if (tv) 20.dp else 14.dp, vertical = if (tv) 8.dp else 6.dp)
        Box(
            modifier = content,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = (if (tv) 15 else 12).sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) KuTvColors.accent()
                else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    if (tv) {
        TvFocusable(radius = 50.dp, onTap = onClick) {
            Box(
                modifier = Modifier
                    .pageFocusGuard()
                    .focusProperties { canFocus = false },
            ) { chip() }
        }
    } else {
        Box(modifier = Modifier.clickable(onClick = onClick)) { chip() }
    }
}

/** 频道栏: 下划线指示条 Tab (区别于 ubox 的胶囊频道栏). */
@Composable
private fun ChannelTabs(selected: String, tv: Boolean, onSelect: (String) -> Unit) {
    val accent = KuTvColors.accent()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (tv) 16.dp else 8.dp),
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(if (tv) 4.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(DoubanLibrary.CHANNELS) { ch ->
                val active = ch.id == selected
                val tab: @Composable () -> Unit = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(
                            horizontal = if (tv) 18.dp else 12.dp,
                            vertical = if (tv) 10.dp else 8.dp,
                        ),
                    ) {
                        Text(
                            text = ch.label,
                            fontSize = (if (tv) 16 else 13).sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(if (tv) 6.dp else 4.dp))
                        Box(
                            modifier = Modifier
                                .size(width = if (active) 26.dp else 0.dp, height = 3.dp)
                                .background(accent, KuTvShapes.Chip),
                        )
                    }
                }
                if (tv) {
                    TvFocusable(radius = 12.dp, onTap = { onSelect(ch.id) }) {
                        Box(
                            Modifier
                                .pageFocusGuard()
                                .focusProperties { canFocus = false },
                        ) { tab() }
                    }
                } else {
                    Box(Modifier.clickable { onSelect(ch.id) }) { tab() }
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        )
    }
}

@Composable
private fun FilterToolbar(
    sort: DoubanLibrary.Sort,
    hasFilters: Boolean,
    expanded: Boolean,
    tv: Boolean,
    onSelectSort: (DoubanLibrary.Sort) -> Unit,
    onClear: () -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SortSegment(selected = sort, tv = tv, onSelect = onSelectSort)
        Spacer(Modifier.weight(1f))
        if (hasFilters) {
            TvFocusable(radius = 8.dp, onTap = onClear) {
                Text(
                    text = "清空筛选",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .pageFocusGuard()
                        .focusProperties { canFocus = false }
                        .clickable(onClick = onClear)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
        TvFocusable(radius = 8.dp, onTap = onToggle) {
            Row(
                modifier = Modifier
                    .pageFocusGuard()
                    .focusProperties { canFocus = false }
                    .clickable(onClick = onToggle)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, KuTvShapes.Chip)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    text = if (expanded) "收起筛选" else "筛选",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SortSegment(selected: DoubanLibrary.Sort, tv: Boolean, onSelect: (DoubanLibrary.Sort) -> Unit) {
    Box(
        modifier = Modifier
            .clip(KuTvShapes.Chip)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                KuTvShapes.Chip,
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DoubanLibrary.Sort.entries.forEach { s ->
                KuTvChip(
                    text = s.label,
                    selected = s == selected,
                    tv = tv,
                    onClick = { onSelect(s) },
                )
            }
        }
    }
}

@Composable
private fun FilterPanel(
    channel: String,
    genre: String,
    region: String,
    year: String,
    tv: Boolean,
    onSelectGenre: (String) -> Unit,
    onSelectRegion: (String) -> Unit,
    onSelectYear: (String) -> Unit,
) {
    Column(
        modifier = if (tv) {
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer, KuTvShapes.Panel)
                .padding(vertical = 4.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .clip(KuTvShapes.Panel)
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    KuTvShapes.Panel,
                )
                .padding(vertical = 4.dp)
        },
    ) {
        FilterRow("类型", DoubanLibrary.genres(channel), genre, tv, onSelectGenre)
        FilterRow("地区", DoubanLibrary.regions, region, tv, onSelectRegion)
        FilterRow("年份", DoubanLibrary.years(), year, tv, onSelectYear)
    }
}

@Composable
private fun FilterRow(
    label: String,
    options: List<String>,
    selected: String,
    tv: Boolean,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(if (tv) 44.dp else 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = (if (tv) 14 else 12).sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(if (tv) 48.dp else 36.dp),
        )
        LazyRow(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(if (tv) 8.dp else 6.dp),
        ) {
            items(listOf("") + options) { value ->
                KuTvChip(
                    text = value.ifEmpty { "全部" },
                    selected = value == selected,
                    tv = tv,
                    onClick = { onSelect(value) },
                )
            }
        }
    }
}
