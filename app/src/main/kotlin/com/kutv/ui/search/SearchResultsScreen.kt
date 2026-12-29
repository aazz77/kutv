package com.kutv.ui.search

import com.kutv.ui.components.tvClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.kutv.ui.components.TvGridFocus
import com.kutv.ui.components.tvGridItem
import com.kutv.ui.components.tvGridVerticalFocus
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.kutv.TvMode
import com.kutv.data.Site
import com.kutv.data.VodItem
import com.kutv.ui.components.NetworkImage
import com.kutv.ui.components.SimpleTopBar
import com.kutv.ui.components.TvFocusable
import com.kutv.ui.components.VodPoster
import com.kutv.ui.theme.KuTvColors
import com.kutv.ui.theme.KuTvShapes

/**
 * TV/平板结果卡片固定宽度 (dp): 与 5 列网格时同尺寸, 改回 4 列后不再随列宽变大,
 * 多出的列宽归入间距 (1080p TV 上卡片净间距约 49dp, 平板上约 22dp).
 */
private val tvPosterWidth = 150.dp

/** 手机端左侧站源栏宽度 (TV/平板仍为 160dp). */
private val phoneFilterWidth = 122.dp

/**
 * 搜索结果页 (与搜索页分离的独立页面):
 *   手机 = 单列列表 (封面 + 片名 + 源站 + 备注);
 *   TV/平板 = 4 列海报网格 (对照原版 item_search / V7GridLayoutManager:
 *            封面 + 左上源站角标 + 底部备注 + 片名), 卡片宽度固定 (见 [tvPosterWidth]).
 *
 * VM 存活期: 走 Activity 级 store 且以 query 为 key, **不**包 RouteOwned ——
 * 从结果页跳详情/播放页再返回时 VM 不销毁, 进行中的搜索协程继续, 已完成
 * 的部分结果保留 (对照页签保活语义; RouteOwned 的 pop 即 clear 会切断搜索).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultsScreen(
    searchSiteKey: String?,
    query: String,
    instanceId: Long,
    onBack: () -> Unit,
    onOpenDetail: (String, String, String) -> Unit,
    vm: SearchResultsViewModel = viewModel(
        key = "search_results_$instanceId",
        factory = viewModelFactory {
            initializer { SearchResultsViewModel(searchSiteKey, query) }
        },
    ),
) {
    val tv by TvMode.isTV.collectAsStateWithLifecycle()
    val remote by TvMode.isRemote.collectAsStateWithLifecycle()
    val sites by vm.sites.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val queryState by vm.query.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val done by vm.done.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val focusFirstResult by vm.focusFirstResult.collectAsStateWithLifecycle()

    // 退出结果页 (真正返回上一页): 停止搜索并释放结果, 这个 VM 不会再被复用.
    val exitPage: () -> Unit = {
        vm.stopSearch()
        vm.release()
        onBack()
    }

    // 进入详情/播放页前先彻底停止搜索, 避免搜索占着线程/网络拖慢详情加载.
    val openDetailAndStop: (String, String, String) -> Unit = { siteKey, vodId, name ->
        vm.stopSearch()
        onOpenDetail(siteKey, vodId, name)
    }

    LaunchedEffect(focusFirstResult) {
        if (focusFirstResult) {
            // autofocus 只在本帧生效, 下一帧清零防止后续重建抢焦点.
            vm.consumeFocusFirstResult()
        }
    }

    Scaffold(
        // TV 遥控器用返回键, 顶栏不放返回按钮.
        topBar = { SimpleTopBar(title = "搜索结果", onBack = if (remote) null else exitPage) },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            SearchResultsBody(
                vm = vm,
                tv = tv,
                query = queryState,
                running = running,
                done = done,
                sitesCount = sites.size,
                results = results,
                filter = filter,
                focusFirstResult = focusFirstResult,
                onOpenDetail = openDetailAndStop,
            )
        }
    }
}

@Composable
private fun SearchResultsBody(
    vm: SearchResultsViewModel,
    tv: Boolean,
    query: String,
    running: Boolean,
    done: Int,
    sitesCount: Int,
    results: Map<String, List<VodItem>>,
    filter: String?,
    focusFirstResult: Boolean,
    onOpenDetail: (String, String, String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (running) {
            LinearProgressIndicator(
                progress = { if (sitesCount > 0) done.toFloat() / sitesCount else 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
            )
        } else {
            Spacer(Modifier.height(3.dp))
        }
        if (results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (running) "正在搜索 (\"$query\") ..." else "没有搜索结果")
            }
            return@Column
        }
        if (tv) {
            // TV/平板: 左侧站源栏 + 结果区.
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.width(160.dp)) {
                    SiteFilterList(
                        compact = false,
                        sites = vm.sitesWithResults(),
                        filter = filter,
                        onFilter = vm::setFilter,
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    ResultsContent(vm, tv, filter, focusFirstResult, running, onOpenDetail)
                }
            }
        } else {
            // 手机: 顶部站源筛选条 (点开底部面板选源), 结果占满整宽.
            val siteList = vm.sitesWithResults()
            var showSitePicker by remember { mutableStateOf(false) }
            Column(modifier = Modifier.fillMaxSize()) {
                SiteFilterBar(
                    currentName = filter
                        ?.let { key -> siteList.firstOrNull { it.key == key }?.name }
                        ?: "全部源站",
                    siteCount = siteList.size,
                    onOpen = { showSitePicker = true },
                )
                Box(modifier = Modifier.weight(1f)) {
                    ResultsContent(vm, tv, filter, focusFirstResult, running, onOpenDetail)
                }
            }
            if (showSitePicker) {
                val options: List<Site?> = listOf(null) + siteList
                com.kutv.ui.dialogs.SinglePickSheet(
                    title = "筛选源站",
                    items = options,
                    labelOf = { it?.name ?: "全部源站" },
                    subtitleOf = { it?.key ?: "" },
                    current = filter?.let { key -> siteList.firstOrNull { it.key == key } },
                    isSelected = { (it?.key ?: "") == (filter ?: "") },
                    onPick = { picked ->
                        showSitePicker = false
                        vm.setFilter(picked?.key)
                    },
                    onDismiss = { showSitePicker = false },
                )
            }
        }
    }
}

/** 结果区: TV 网格 / 手机单列列表 (从 SearchResultsBody 拆出). */
@Composable
private fun ResultsContent(
    vm: SearchResultsViewModel,
    tv: Boolean,
    filter: String?,
    focusFirstResult: Boolean,
    running: Boolean,
    onOpenDetail: (String, String, String) -> Unit,
) {
    val flat = vm.flatten()
    if (flat.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(if (running) "正在搜索 ..." else "没有搜索结果")
        }
        return
    }
    if (tv) {
        // TV/平板: 4 列结果网格; 卡片固定宽度不随列宽拉伸
        // (VodPoster 是 fillMaxWidth + aspectRatio, 不固定就会随列数变大),
        // 列宽多出的空间归入卡片间距.
        val resultsGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        // 纵向换行保持同一列 (见 tvGridVerticalFocus); 筛选源站切换内容时重置.
        val gridFocus = remember(filter) { TvGridFocus() }
        LazyVerticalGrid(
            state = resultsGridState,
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxSize()
                .tvGridVerticalFocus(resultsGridState, gridFocus, flat.size, 20.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            itemsIndexed(flat) { index, hit ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(modifier = Modifier.width(tvPosterWidth)) {
                        VodPoster(
                            item = hit.item,
                            modifier = Modifier.tvGridItem(gridFocus, index),
                            onClick = {
                                onOpenDetail(hit.site.key, hit.item.id, hit.item.name)
                            },
                            badgeText = hit.site.name,
                            tvSizes = true,
                            autofocus = focusFirstResult && index == 0,
                        )
                    }
                }
            }
        }
    } else {
        // 手机: 单列列表.
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 2.dp, top = 4.dp, end = 8.dp, bottom = 12.dp),
        ) {
            items(flat) { hit ->
                SearchResultRow(
                    hit = hit,
                    onClick = { onOpenDetail(hit.site.key, hit.item.id, hit.item.name) },
                )
            }
        }
    }
}

/** 手机站源筛选条: 当前源名 + 源数 + 下拉箭头, 点击弹出底部面板. */
@Composable
private fun SiteFilterBar(
    currentName: String,
    siteCount: Int,
    onOpen: () -> Unit,
) {
    val accent = KuTvColors.accent()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clip(KuTvShapes.Chip)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                KuTvShapes.Chip,
            )
            .tvClickable(radius = 50.dp, onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = currentName,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = if (currentName == "全部源站") MaterialTheme.colorScheme.onSurface else accent,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "$siteCount 个源",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SiteFilterList(
    compact: Boolean,
    sites: List<Site>,
    filter: String?,
    onFilter: (String?) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = if (compact) {
            PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 12.dp)
        } else {
            PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 12.dp)
        },
    ) {
        item {
            SiteFilterTile(
                compact = compact,
                name = "全部",
                selected = filter == null,
                onClick = { onFilter(null) },
            )
        }
        items(sites) { site ->
            SiteFilterTile(
                compact = compact,
                name = site.name,
                selected = filter == site.key,
                onClick = { onFilter(site.key) },
            )
        }
    }
}

@Composable
private fun SiteFilterTile(
    compact: Boolean,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = KuTvColors.accent()
    Box(
        modifier = Modifier
            .padding(vertical = 3.dp)
            .fillMaxWidth()
            .clip(KuTvShapes.Chip)
            .background(if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = KuTvShapes.Chip,
            )
            .tvClickable(radius = 50.dp, onClick = onClick)
            .padding(
                horizontal = if (compact) 14.dp else 20.dp,
                vertical = if (compact) 10.dp else 14.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            // 手机窄栏允许两行, 避免站名被截成 "玩偶哥哥 | 4..." 这样.
            maxLines = if (compact) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = if (compact) 13.sp else 17.sp,
                lineHeight = if (compact) 17.sp else 24.sp,
            ),
        )
    }
}

/** 手机单列结果行: 圆角卡片 + 封面 + 片名 + 强调色胶囊站标 + 备注. */
@Composable
private fun SearchResultRow(
    hit: SearchHit,
    onClick: () -> Unit,
) {
    val accent = KuTvColors.accent()
    TvFocusable(
        radius = 16.dp,
        onTap = onClick,
        modifier = Modifier.padding(vertical = 4.dp),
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
                .padding(all = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(130.dp)
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                NetworkImage(
                    url = hit.item.cover,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = hit.item.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .clip(KuTvShapes.Chip)
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.7f), KuTvShapes.Chip)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = hit.site.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                val remark = hit.item.remark
                if (!remark.isNullOrEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = remark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
