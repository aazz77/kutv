package com.kutv.ui.vod

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kutv.data.JsonUtil
import com.kutv.ui.player.OnGoldDark
import com.kutv.ui.player.PlayerAccent
import com.kutv.ui.player.PlayerOptions
import com.kutv.ui.player.PlayerSeekBar
import com.kutv.ui.player.fmtTime

// ---------------------------------------------------------------- 信息 / 源 / 剧集

@Composable
internal fun MetaLine(label: String, value: String) {
    if (value.isEmpty()) return
    Text("$label: $value", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** 源 (线路) 标签: 选中 = 蓝字 + 蓝色下划线 (对照 NovaBox item_series_flag). */
@Composable
internal fun FlagChip(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    interactive: Boolean = true,
    // TV 详情页的源标签: 放大字号与点击 / 聚焦区域.
    large: Boolean = false,
) {
    Column(
        modifier = Modifier
            .then(if (interactive) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = if (large) 18.dp else 10.dp, vertical = if (large) 8.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = name,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else null,
            fontSize = if (large) 21.sp else 15.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(if (large) 5.dp else 3.dp))
        Box(
            modifier = Modifier
                .height(if (large) 4.dp else 3.dp)
                .width(if (large) 40.dp else 28.dp)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    RoundedCornerShape(2.dp),
                ),
        )
    }
}

/**
 * 剧集网格 (非懒加载, 可放进竖向滚动容器; 手机 / 平板共用).
 * 列数按最长集名与可用宽度自适应 (集名短则一行放更多, 窄的平板右栏自动少放),
 * 卡片等宽并铺满行宽 (整体左右对称居中), 不满一行的最后一行靠左, 与上方各列对齐.
 */
@Composable
internal fun EpisodeFlow(
    eps: List<String>,
    current: Int,
    onSelect: (Int) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val gap = 8.dp
        val fontSize = 14.sp
        // 估算最长集名所需宽度: 全角字符约 1em, ASCII 约 0.55em, 再加左右内边距.
        val longest = eps.mapIndexed { i, n -> n.ifEmpty { "第${i + 1}集" } }
            .maxOfOrNull { n -> n.fold(0) { acc, c -> acc + (if (c.code < 128) 55 else 100) } } ?: 300
        val needed = (fontSize.value * longest / 100f).dp + 20.dp
        val minCell = maxOf(needed, 44.dp)
        // 一行最多 6 个, 最少 2 个 (超长集名在格内自动换行, 完整显示, 同一行的格子等高).
        val cols = ((maxWidth + gap) / (minCell + gap)).toInt().coerceIn(2, 6)
        val cell = (maxWidth - gap * (cols - 1)) / cols
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            eps.withIndex().toList().chunked(cols).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(gap), // 与上面各行同列对齐: 最后一行靠左
                ) {
                    row.forEach { (i, name) ->
                        val selected = i == current
                        Box(
                            modifier = Modifier
                                .width(cell)
                                .fillMaxHeight()
                                .heightIn(min = 44.dp)
                                .background(
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable(onClick = { onSelect(i) })
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = name.ifEmpty { "第${i + 1}集" },
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                fontSize = fontSize,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 影视信息卡 (hero 版): 封面背景延伸 + 悬浮海报卡 + 元信息胶囊,
 * 与 ubox 的「纯文字列表」详情区分. [compact] = 平板右栏 (窄): 保留传统排版.
 */
@Composable
internal fun VodInfoCard(
    vm: VodViewModel,
    vod: org.json.JSONObject?,
    fav: Boolean,
    switching: Boolean,
    compact: Boolean,
    onToggleFav: () -> Unit,
    onSwitchMenu: () -> Unit,
    onDownloadClick: () -> Unit,
    onCastClick: () -> Unit,
) {
    if (compact) {
        // 平板右栏窄空间: 保留传统文字排版.
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = vm.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            ActionRow(
                fav = fav,
                switching = switching,
                onToggleFav = onToggleFav,
                onSwitchMenu = onSwitchMenu,
                onDownloadClick = onDownloadClick,
                onCastClick = onCastClick,
            )
            val actor = JsonUtil.optStringOrNull(vod, "vod_actor").orEmpty()
            if (actor.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("演员: $actor", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            val des = JsonUtil.optStringOrNull(vod, "vod_content").orEmpty()
            if (des.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "简介: $des",
                    fontSize = 13.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    val accent = com.kutv.ui.theme.KuTvColors.accent()
    val cover = JsonUtil.optStringOrNull(vod, "vod_pic").orEmpty()
    Column(modifier = Modifier.fillMaxWidth()) {
        // ===== hero 头图: 封面作背景延伸, 底部压深色渐变并叠海报卡 =====
        Box(modifier = Modifier.fillMaxWidth().height(210.dp)) {
            if (cover.isNotEmpty()) {
                com.kutv.ui.components.NetworkImage(
                    url = cover,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.5f),
                )
            }
            // 底部渐变压到背景色, 与下方内容自然衔接.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.6f to MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                            1f to MaterialTheme.colorScheme.background,
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // 悬浮海报卡.
                Box(
                    modifier = Modifier
                        .size(width = 86.dp, height = 122.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            RoundedCornerShape(12.dp),
                        ),
                ) {
                    if (cover.isNotEmpty()) {
                        com.kutv.ui.components.NetworkImage(
                            url = cover,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vm.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    // 元信息胶囊: 年份 / 地区 / 类型 / 来源.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            "来源" to vm.siteName,
                            "年份" to JsonUtil.optStringOrNull(vod, "vod_year").orEmpty(),
                            "地区" to JsonUtil.optStringOrNull(vod, "vod_area").orEmpty(),
                            "类型" to JsonUtil.optStringOrNull(vod, "vod_type").orEmpty(),
                        ).forEach { (label, value) ->
                            if (value.isNotEmpty()) {
                                MetaPill(label = label, value = value, accent = accent)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        ActionRow(
            fav = fav,
            switching = switching,
            onToggleFav = onToggleFav,
            onSwitchMenu = onSwitchMenu,
            onDownloadClick = onDownloadClick,
            onCastClick = onCastClick,
        )
        val actor = JsonUtil.optStringOrNull(vod, "vod_actor").orEmpty()
        if (actor.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("演员: $actor", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        val director = JsonUtil.optStringOrNull(vod, "vod_director").orEmpty()
        if (director.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("导演: $director", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val des = JsonUtil.optStringOrNull(vod, "vod_content").orEmpty()
        if (des.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "简介: $des",
                fontSize = 13.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 元信息小胶囊: 标签弱化 + 值强调色. */
@Composable
private fun MetaPill(label: String, value: String, accent: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = accent,
            maxLines = 1,
        )
    }
}

/** 收藏 / 换源 / 下载 / 投屏 四个操作按钮. */
@Composable
internal fun ActionRow(
    fav: Boolean,
    switching: Boolean,
    onToggleFav: () -> Unit,
    onSwitchMenu: () -> Unit,
    onDownloadClick: () -> Unit,
    onCastClick: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 平板右栏较窄时, 图标与文字改为上下排列, 否则四个按钮放不下.
        val stacked = maxWidth < 320.dp
        Row(horizontalArrangement = Arrangement.spacedBy(if (stacked) 6.dp else 8.dp)) {
            OpButton(
                modifier = Modifier.weight(1f),
                label = if (fav) "已收藏" else "收藏",
                icon = if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                selected = fav,
                stacked = stacked,
                onClick = onToggleFav,
            )
            OpButton(
                modifier = Modifier.weight(1f),
                label = if (switching) "换源中" else "换源",
                icon = Icons.Filled.SwapHoriz,
                selected = false,
                stacked = stacked,
                onClick = { if (!switching) onSwitchMenu() },
            )
            OpButton(
                modifier = Modifier.weight(1f),
                label = "下载",
                icon = Icons.Filled.Download,
                selected = false,
                stacked = stacked,
                onClick = onDownloadClick,
            )
            OpButton(
                modifier = Modifier.weight(1f),
                label = "投屏",
                icon = Icons.Filled.Cast,
                selected = false,
                stacked = stacked,
                onClick = onCastClick,
            )
        }
    }
}

@Composable
private fun OpButton(
    modifier: Modifier,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    stacked: Boolean,
    onClick: () -> Unit,
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val container = modifier
        .height(if (stacked) 48.dp else 40.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            else MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 2.dp)
    val content: @Composable () -> Unit = {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        if (!stacked) Spacer(Modifier.width(4.dp))
        Text(text = label, fontSize = if (stacked) 12.sp else 14.sp, maxLines = 1, color = tint)
    }
    if (stacked) {
        Column(container, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { content() }
    } else {
        Row(container, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) { content() }
    }
}

// ---------------------------------------------------------------- 小屏控制层 (叠在视频上)

/**
 * 小屏预览窗的控制浮层 (KuTV 风格):
 *   顶行 = 返回 (左) + 锁屏 (右); 中央 = 金色圆形播放/暂停钮; 底行 = 金色当前时间 + 进度 + 总时长 + 全屏.
 * 由外层按 overlay 显隐, 3 秒无操作自动收.
 */
@Composable
internal fun BoxScope.MiniControls(
    tablet: Boolean,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    locked: Boolean,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPreview: (Long?) -> Unit,
    onPoke: () -> Unit,
    onFullscreen: () -> Unit,
    onLock: () -> Unit,
) {
    val barH = if (tablet) 44.dp else 40.dp
    val centerSize = if (tablet) 52.dp else 48.dp
    // 顶行
    Row(
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .height(barH)
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.ArrowBackIosNew, contentDescription = "返回", tint = Color.White)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onLock) {
            Icon(
                imageVector = if (locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                contentDescription = if (locked) "解锁" else "锁定",
                tint = if (locked) PlayerAccent else Color.White,
            )
        }
    }
    // 中央播放/暂停: 品牌金色圆钮 (KuTV 标识).
    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .size(centerSize)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(PlayerAccent)
            .clickable(onClick = onPlayPause),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (playing) "暂停" else "播放",
            tint = OnGoldDark,
            modifier = Modifier.size(centerSize * 0.58f),
        )
    }
    // 底行
    Row(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .height(barH)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(fmtTime(positionMs), color = PlayerAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        PlayerSeekBar(
            positionMs = positionMs,
            durationMs = durationMs,
            bufferedMs = bufferedMs,
            onSeek = onSeek,
            onInteract = onPoke,
            onPreview = onPreview,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text(fmtTime(durationMs), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
        IconButton(onClick = onFullscreen) {
            Icon(Icons.Filled.Fullscreen, contentDescription = "全屏", tint = Color.White)
        }
    }
}

// ---------------------------------------------------------------- 全屏控制层 (触摸端)

/**
 * 全屏控制层 (KuTV 悬浮面板风格, 区别于通顶通底的渐变遮条):
 *   顶行 = 圆形玻璃返回钮 + 标题·分辨率胶囊;
 *   底部 = 圆角悬浮玻璃面板: 金色时间 + 进度条 + 时长, 下接控制行
 *          (下一集 · 金色播放钮 · 弹幕 · 搜弹幕 · 倍速 · 画面 · 选集 · 退出全屏).
 * 面板随刘海/手势区避让, 沉浸式隐藏系统栏时 insets 为 0 自动贴边.
 */
@Composable
internal fun BoxScope.FullscreenControls(
    title: String,
    resolution: String = "",
    positionMs: Long,
    playPosMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    playing: Boolean,
    hasNext: Boolean,
    speed: Float,
    scaleType: Int,
    danmuOpen: Boolean,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onPreview: (Long?) -> Unit,
    onPoke: () -> Unit,
    onToggleDanmu: () -> Unit,
    onDanmuSearch: () -> Unit,
    onSpeed: () -> Unit,
    onScale: () -> Unit,
    onEpisodes: () -> Unit,
    onExitFullscreen: () -> Unit,
) {
    // 顶行: 玻璃返回圆钮 + 标题·分辨率胶囊.
    Row(
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.ArrowBackIosNew,
                contentDescription = "退出全屏",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x66121A26))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 15.sp,
                fontWeight = FontWeight.W600,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (resolution.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, PlayerAccent.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(resolution, color = PlayerAccent, fontSize = 11.sp)
                }
            }
        }
    }
    // 底部: 悬浮玻璃面板.
    Column(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xD9121720))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            // 行 1: 金色当前时间 + 进度条 + 总时长.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    fmtTime(positionMs),
                    color = PlayerAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                PlayerSeekBar(
                    positionMs = playPosMs,
                    durationMs = durationMs,
                    bufferedMs = bufferedMs,
                    onSeek = onSeek,
                    onInteract = onPoke,
                    onPreview = onPreview,
                    height = 30.dp,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                )
                Text(fmtTime(durationMs), color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
            }
            // 行 2: 控制行 — 左侧功能, 右侧退出全屏.
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (hasNext) {
                    FsIconButton(icon = Icons.Filled.SkipNext, desc = "下一集", onClick = onNext)
                }
                // 播放/暂停: 品牌金色圆钮.
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PlayerAccent)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "暂停" else "播放",
                        tint = OnGoldDark,
                        modifier = Modifier.size(24.dp),
                    )
                }
                FsTextButton(
                    text = if (danmuOpen) "弹幕" else "弹幕",
                    selected = danmuOpen,
                    onClick = onToggleDanmu,
                )
                FsTextButton(text = "搜弹幕", selected = false, onClick = onDanmuSearch)
                FsTextButton(
                    text = "倍速 ${PlayerOptions.speedLabel(speed)}",
                    selected = speed != 1.0f,
                    onClick = onSpeed,
                )
                FsTextButton(
                    text = "画面 ${PlayerOptions.SCALE_NAMES[scaleType]}",
                    selected = scaleType != 0,
                    onClick = onScale,
                )
                FsTextButton(text = "选集", selected = false, onClick = onEpisodes)
                Spacer(Modifier.weight(1f))
                FsIconButton(icon = Icons.Filled.FullscreenExit, desc = "退出全屏", onClick = onExitFullscreen)
            }
        }
    }
}

@Composable
private fun FsIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun FsTextButton(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) PlayerAccent else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) OnGoldDark else Color.White,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
