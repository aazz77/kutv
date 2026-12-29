package com.kutv.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.CircularProgressIndicator
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kutv.TvMode
import com.kutv.danmaku.DanmakuManager
import com.kutv.danmaku.DanmuSettings
import com.kutv.ui.components.TvDialogButton
import com.kutv.ui.components.TvFocusable
import com.kutv.ui.components.formatDuration
import master.flame.danmaku.ui.widget.DanmakuView
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** 播放页进度条/高亮用的品牌金 (与 KuTvColors.Accent 同值; 直播页选中态仍用 LiveColors.Blue). */
internal val PlayerAccent = Color(0xFFE6B566)

/** 金色高亮端 (渐变亮端, 与主题 primaryContainer 字色同值). */
internal val PlayerAccentBright = Color(0xFFF6D9A8)

/** 金色深端 (渐变暗端). */
internal val PlayerAccentDeep = Color(0xFFB67A2E)

/** 金底上的深色文字 (播放器按钮选中态). */
internal val OnGoldDark = Color(0xFF241A08)

// ---------------------------------------------------------------- UI 状态

/** 手势/遥控器操作时在画面中央显示的提示 (快进时间 / 亮度 / 音量). */
data class PlayerOsd(
    val icon: ImageVector,
    val text: String,
    /** 0..1, 非空时画一条进度 (亮度/音量). */
    val progress: Float? = null,
)

/**
 * 播放页界面状态 (三端共用): 控制层显隐 + 自动隐藏计时、锁屏、全屏、提示、各类弹层开关.
 * 控制层显隐放在界面层而不是 ViewModel: 它只和触摸/按键交互有关.
 */
@Stable
class PlayerUiState {
    var fullscreen by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var overlay by mutableStateOf(true)
    var overlayTick by mutableIntStateOf(0)
    var lockHint by mutableStateOf(false)
    var lockHintTick by mutableIntStateOf(0)
    var osd by mutableStateOf<PlayerOsd?>(null)

    var showEpisodes by mutableStateOf(false)
    var showSpeed by mutableStateOf(false)
    var showScale by mutableStateOf(false)
    var showSkip by mutableStateOf(false)
    var showDanmuSetting by mutableStateOf(false)
    var showDanmuSearch by mutableStateOf(false)

    /** 任何交互都调用: 重置自动隐藏计时. */
    fun poke() {
        overlayTick++
    }

    fun showOverlay() {
        overlay = true
        overlayTick++
    }

    fun hideOverlay() {
        overlay = false
    }

    fun toggleOverlay() {
        if (overlay) overlay = false else showOverlay()
    }

    fun flashLock() {
        lockHint = true
        lockHintTick++
    }

    /** 是否有弹层/面板打开 (自动隐藏计时暂停). */
    val anyPanelOpen: Boolean
        get() = showEpisodes || showSpeed || showScale || showSkip ||
            showDanmuSetting || showDanmuSearch
}

// ---------------------------------------------------------------- 工具

/** ContextWrapper 链上找 Activity (屏幕方向 / 亮度). */
internal fun Context.findPlayerActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal fun fmtTime(ms: Long): String = formatDuration(ms.coerceAtLeast(0L))

// ---------------------------------------------------------------- 进度条

/**
 * 播放进度条 (三端共用):
 *   - 触摸: 点按跳转, 拖动时只更新预览, **松手才 seek** (原 Slider 每个 move 都 seek, 会狂刷);
 *   - 遥控器: 获得焦点后 左/右 键累计快进 (首次 10s, 连按 800ms 内每次 20s, 对照 NovaTV tvSlideStart),
 *     停手 600ms 后提交.
 * [onPreview] 回调预览位置 (null = 预览结束), 供外层显示时间.
 */
@Composable
fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onInteract: () -> Unit = {},
    onPreview: (Long?) -> Unit = {},
    height: Dp = 28.dp,
) {
    val remote by TvMode.isRemote.collectAsStateWithLifecycle()
    var dragFrac by remember { mutableStateOf<Float?>(null) }
    var kbTarget by remember { mutableStateOf<Long?>(null) }
    var lastKeyAt by remember { mutableLongStateOf(0L) }
    var focused by remember { mutableStateOf(false) }
    var barW by remember { mutableIntStateOf(0) }
    var bubbleW by remember { mutableIntStateOf(0) }
    val dur = durationMs.coerceAtLeast(0L)
    val onSeekState by rememberUpdatedState(onSeek)
    val onInteractState by rememberUpdatedState(onInteract)
    val onPreviewState by rememberUpdatedState(onPreview)

    // 遥控器: 停止按键 600ms 后提交 (每次按键重启计时).
    LaunchedEffect(kbTarget, lastKeyAt) {
        val t = kbTarget ?: return@LaunchedEffect
        delay(600)
        onSeekState(t)
        kbTarget = null
        onPreviewState(null)
    }

    val frac = when {
        dragFrac != null -> dragFrac!!
        kbTarget != null && dur > 0 -> kbTarget!!.toFloat() / dur
        dur > 0 -> positionMs.toFloat() / dur
        else -> 0f
    }.coerceIn(0f, 1f)
    val bufFrac = if (dur > 0) (bufferedMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
    // 拖动 / 遥控选点时的目标时间 (气泡预览).
    val bubbleMs: Long? = when {
        dragFrac != null && dur > 0 -> (dragFrac!! * dur).toLong()
        kbTarget != null -> kbTarget
        else -> null
    }

    Box(
        modifier = modifier
            .height(height)
            .onSizeChanged { barW = it.width }
            .onFocusChanged { focused = it.isFocused }
            .then(if (remote) Modifier.focusable() else Modifier)
            .onPreviewKeyEvent { e ->
                if (!remote || dur <= 0 || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val dir = when (e.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> return@onPreviewKeyEvent false
                }
                onInteractState()
                val now = System.currentTimeMillis()
                val base = kbTarget ?: positionMs
                val step = if (kbTarget != null && now - lastKeyAt <= 800) 20_000L else 10_000L
                val t = (base + dir * step).coerceIn(0L, dur)
                kbTarget = t
                lastKeyAt = now
                onPreviewState(t)
                true
            }
            .pointerInput(dur) {
                detectTapGestures { off ->
                    if (dur > 0) {
                        onInteractState()
                        onSeekState(((off.x / size.width).coerceIn(0f, 1f) * dur).toLong())
                    }
                }
            }
            .pointerInput(dur) {
                detectHorizontalDragGestures(
                    onDragStart = { off ->
                        if (dur > 0) {
                            val f = (off.x / size.width).coerceIn(0f, 1f)
                            dragFrac = f
                            onInteractState()
                            onPreviewState((f * dur).toLong())
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (dur > 0) {
                            change.consume()
                            val f = (change.position.x / size.width).coerceIn(0f, 1f)
                            dragFrac = f
                            onInteractState()
                            onPreviewState((f * dur).toLong())
                        }
                    },
                    onDragEnd = {
                        dragFrac?.let { onSeekState((it * dur).toLong()) }
                        dragFrac = null
                        onPreviewState(null)
                    },
                    onDragCancel = {
                        dragFrac = null
                        onPreviewState(null)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // KuTV 金色进度条: 细底槽 + 缓冲段 + 带光晕的金色渐变主进度 + 金环白心圆点.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val active = focused || dragFrac != null || kbTarget != null
            val trackH = (if (active) 6.dp else 4.dp).toPx()
            val r = CornerRadius(trackH / 2f)
            val y = (size.height - trackH) / 2f
            drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, y), Size(size.width, trackH), r)
            if (bufFrac > frac) {
                drawRoundRect(Color.White.copy(alpha = 0.38f), Offset(0f, y), Size(size.width * bufFrac, trackH), r)
            }
            if (frac > 0f) {
                // 主进度: 金色渐变 (暗 -> 亮), 渐变锚定整条轨道而不是已播放段.
                val brush = Brush.horizontalGradient(
                    listOf(PlayerAccentDeep, PlayerAccent),
                    startX = 0f, endX = size.width,
                )
                drawRoundRect(brush, Offset(0f, y), Size(size.width * frac, trackH), r)
                // 光晕: 比主进度更宽更透的一层 (只在交互时加深).
                drawRoundRect(
                    PlayerAccent.copy(alpha = if (active) 0.30f else 0.16f),
                    Offset(0f, y - trackH * 0.65f),
                    Size(size.width * frac, trackH * 2.3f),
                    CornerRadius(trackH * 1.15f),
                )
            }
            val thumbR = (if (active) 9.dp else 6.dp).toPx()
            val cx = size.width * frac
            val cy = size.height / 2f
            drawCircle(Color.White, thumbR, Offset(cx, cy))
            drawCircle(PlayerAccent, thumbR * 0.72f, Offset(cx, cy))
            drawCircle(Color.White, thumbR * 0.34f, Offset(cx, cy))
        }
        // 拖动/选点预览气泡: 金底深字, 跟随圆点 (两端不越出轨道).
        if (bubbleMs != null) {
            Text(
                text = fmtTime(bubbleMs!!),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = OnGoldDark,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .onSizeChanged { bubbleW = it.width }
                    .offset { IntOffset((frac * barW).roundToInt() - bubbleW / 2, 0) }
                    .clip(RoundedCornerShape(999.dp))
                    .background(PlayerAccent)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- 手势层

/**
 * 触摸手势层 (对照 NovaBox BaseController):
 *   单击 = 显示/隐藏控制层; 双击 = 播放/暂停; 长按 = 3x 加速 (松手恢复);
 *   水平滑动 = 进度 (整屏宽 = 120s, 松手生效); 左半屏竖滑 = 亮度; 右半屏竖滑 = 音量;
 *   屏幕边缘 (系统手势区) 起手的滑动忽略.
 * [enabled] = false (锁屏) 时只响应单击.
 */
@Composable
fun PlayerGestureLayer(
    modifier: Modifier,
    enabled: Boolean,
    getPositionMs: () -> Long,
    getDurationMs: () -> Long,
    onSeekCommit: (Long) -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onBoost: (Boolean) -> Unit,
    onOsd: (PlayerOsd?) -> Unit,
) {
    val context = LocalContext.current
    val window = remember(context) { context.findPlayerActivity()?.window }
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val getPos by rememberUpdatedState(getPositionMs)
    val getDur by rememberUpdatedState(getDurationMs)
    val seekCommit by rememberUpdatedState(onSeekCommit)
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val boost by rememberUpdatedState(onBoost)
    val osd by rememberUpdatedState(onOsd)

    // 离开播放页时把窗口亮度还给系统.
    DisposableEffect(window) {
        onDispose {
            window?.let {
                val lp = it.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                it.attributes = lp
            }
        }
    }

    fun currentBrightness(): Float {
        val cur = window?.attributes?.screenBrightness ?: -1f
        if (cur >= 0f) return cur
        return try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
        } catch (_: Exception) {
            0.5f
        }
    }

    Box(
        modifier = modifier
            .pointerInput(enabled) {
                var boosting = false
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = { if (enabled) doubleTap() },
                    onLongPress = {
                        if (enabled) {
                            boosting = true
                            boost(true)
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (boosting) {
                            boosting = false
                            boost(false)
                        }
                    },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                // 0 = 未判定, 1 = 进度, 2 = 亮度, 3 = 音量, -1 = 忽略
                var mode = 0
                var total = Offset.Zero
                var startPos = 0L
                var target = 0L
                var startBright = 0.5f
                var startVol = 0
                var maxVol = 1
                detectDragGestures(
                    onDragStart = { off ->
                        total = Offset.Zero
                        val ex = 32.dp.toPx()
                        val ey = 24.dp.toPx()
                        mode = if (off.x < ex || off.x > size.width - ex || off.y < ey || off.y > size.height - ey) -1 else 0
                    },
                    onDrag = { change, amount ->
                        if (mode == -1) return@detectDragGestures
                        total += amount
                        if (mode == 0) {
                            mode = when {
                                abs(total.x) >= abs(total.y) -> if (getDur() > 0) 1 else -1
                                change.position.x > size.width / 2f -> 3
                                else -> 2
                            }
                            startPos = getPos()
                            target = startPos
                            startBright = currentBrightness()
                            maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            startVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                        }
                        if (mode == -1) return@detectDragGestures
                        change.consume()
                        when (mode) {
                            1 -> {
                                val dur = getDur()
                                target = (startPos + total.x / size.width * 120_000f).toLong().coerceIn(0L, dur)
                                osd(
                                    PlayerOsd(
                                        icon = if (target >= startPos) PlayerIcons.FastForward else PlayerIcons.FastRewind,
                                        text = "${fmtTime(target)} / ${fmtTime(dur)}",
                                    )
                                )
                            }
                            2 -> {
                                // 向上滑为增 (整屏高度的一半 = 满量程, 同 NovaBox deltaY * 2 / height).
                                val b = (startBright - total.y * 2f / size.height).coerceIn(0.01f, 1f)
                                window?.let {
                                    val lp = it.attributes
                                    lp.screenBrightness = b
                                    it.attributes = lp
                                }
                                osd(PlayerOsd(PlayerIcons.Brightness, "${(b * 100).toInt()}%", b))
                            }
                            3 -> {
                                val v = (startVol - total.y * 2f / size.height * maxVol).coerceIn(0f, maxVol.toFloat())
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.toInt(), 0)
                                osd(PlayerOsd(PlayerIcons.Volume, "${(v / maxVol * 100).toInt()}%", v / maxVol))
                            }
                        }
                    },
                    onDragEnd = {
                        if (mode == 1) seekCommit(target)
                        mode = -1
                        osd(null)
                    },
                    onDragCancel = {
                        mode = -1
                        osd(null)
                    },
                )
            },
    )
}

// ---------------------------------------------------------------- OSD / 指示器

@Composable
fun PlayerOsdView(osd: PlayerOsd, modifier: Modifier = Modifier) {
    // KuTV OSD: 深色圆盘 + 金色圆环进度 (亮度/音量), 图标与数值居中.
    Box(modifier = modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(Color(0xD90D1118), radius = r)
            val ringW = 5.dp.toPx()
            val ringR = r - ringW
            drawCircle(
                Color.White.copy(alpha = 0.14f),
                radius = ringR,
                style = Stroke(width = ringW),
            )
            osd.progress?.let { p ->
                val sweep = 360f * p.coerceIn(0f, 1f)
                drawArc(
                    color = PlayerAccent,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = Stroke(width = ringW, cap = StrokeCap.Round),
                )
                // 环端点小圆点 (扫过角度接近 0 时会太小, 忽略).
                val ang = (-90f + sweep) * (PI.toFloat() / 180f)
                drawCircle(
                    PlayerAccentBright,
                    radius = ringW * 0.75f,
                    center = center + Offset(ringR * cos(ang), ringR * sin(ang)),
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Icon(osd.icon, contentDescription = null, tint = PlayerAccent, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(7.dp))
            Text(
                osd.text,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** 长按 3x 加速指示 (顶部居中): 金色渐变胶囊, 深色字. */
@Composable
fun BoostIndicator(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(
                Brush.horizontalGradient(listOf(PlayerAccentDeep, PlayerAccent)),
                RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            PlayerIcons.FastForward,
            contentDescription = null,
            tint = OnGoldDark,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "${PlayerOptions.speedLabel(PlayerOptions.BOOST_SPEED).uppercase()} 倍速中",
            color = OnGoldDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

// ---------------------------------------------------------------- 小部件

/** 触摸端的小胶囊按钮 (倍速 / 画面 / 弹幕 ...). */
@Composable
fun ToolChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    dark: Boolean = true,
) {
    // dark=true 是视频覆盖层 (黑底白字, 选中 = 品牌金底深字); 普通页面走主题强调色.
    val selectedAccent = if (dark) PlayerAccent else MaterialTheme.colorScheme.primary
    val bg = when {
        selected -> selectedAccent
        dark -> Color.White.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            maxLines = 1,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = when {
                selected && dark -> OnGoldDark
                dark || selected -> Color.White
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

/** 选集面板的集名. */
internal fun epLabel(names: List<String>, i: Int): String =
    if (i in names.indices && names[i].isNotEmpty()) names[i] else "第${i + 1}集"

/**
 * 选集面板 (手机下方 / 平板右栏 / 全屏侧栏共用, 对照 NovaBox mGridView + mSeriesGroupView + mSeriesSortTv):
 * 超过 30 集自动分组 (1-30, 31-60 ...), 可倒序.
 */
@Composable
fun EpisodePanel(
    epNames: List<String>,
    count: Int,
    currentIdx: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    columns: Int = 0,
) {
    if (count <= 0) return
    val groupSize = 30
    val groups = (count + groupSize - 1) / groupSize
    var group by remember(count) { mutableIntStateOf((currentIdx / groupSize).coerceIn(0, groups - 1)) }
    var reverse by remember { mutableStateOf(false) }
    // 换集 (含片尾自动下一集) 跟随到当前集所在分组.
    LaunchedEffect(currentIdx) { group = (currentIdx / groupSize).coerceIn(0, groups - 1) }

    val fg = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    // dark=true 是视频覆盖层, 选中 = 金底深字; 否则用主题强调色, 避免浅色主题下对比度不足.
    val selectedAccent = if (dark) PlayerAccent else MaterialTheme.colorScheme.primary
    val from = group * groupSize
    val to = minOf(count, from + groupSize)
    val base = (from until to).toList()
    val indices = if (reverse) base.reversed() else base

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("选集", color = fg, fontSize = 16.sp, modifier = Modifier.padding(end = 10.dp))
            if (groups > 1) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items((0 until groups).toList()) { g ->
                        ToolChip(
                            label = "${g * groupSize + 1}-${minOf(count, (g + 1) * groupSize)}",
                            selected = g == group,
                            dark = dark,
                            onClick = { group = g },
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { reverse = !reverse }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.SwapVert, contentDescription = null, tint = fg.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                Text(if (reverse) "倒序" else "正序", color = fg.copy(alpha = 0.8f), fontSize = 13.sp)
            }
        }
        LazyVerticalGrid(
            columns = if (columns > 0) GridCells.Fixed(columns) else GridCells.Adaptive(76.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(indices) { i ->
                val selected = i == currentIdx
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                selected -> selectedAccent.copy(alpha = if (dark) 0.25f else 0.12f)
                                dark -> Color.White.copy(alpha = 0.12f)
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        )
                        .then(if (selected) Modifier.border(1.dp, selectedAccent, RoundedCornerShape(8.dp)) else Modifier)
                        .clickable(
                            enabled = !selected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(i) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // 长集名自动换行完整显示 (不再单行省略).
                    Text(
                        text = epLabel(epNames, i),
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp,
                        color = if (selected) selectedAccent else fg,
                    )
                }
            }
        }
    }
}

/**
 * 全屏选集弹窗 (对照 NovaBox EpisodeSelectDialog):
 * 居中对话框, 宽度约为屏幕 80%, 网格列数按集名长度自适应, 标题栏 56dp + 右上角关闭.
 */
@Composable
fun EpisodeSelectDialog(
    epNames: List<String>,
    count: Int,
    currentIdx: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    if (count <= 0) return
    val maxLen = (0 until count).maxOfOrNull { epLabel(epNames, it).length } ?: 3
    val columns = when {
        maxLen <= 3 -> 6
        maxLen <= 6 -> 5
        maxLen <= 10 -> 4
        maxLen <= 16 -> 3
        else -> 2
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("选集", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TvDialogButton(label = "关闭", onClick = onDismiss)
            }
        },
        text = {
            // 先滚到当前集附近, 再让当前集 autofocus (懒网格里未组合的项无法获得焦点).
            val pickState = rememberLazyGridState(
                initialFirstVisibleItemIndex = maxOf(0, currentIdx - columns),
            )
            LazyVerticalGrid(
                state = pickState,
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                contentPadding = PaddingValues(com.kutv.ui.components.TvFocusRoom),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(count) { i ->
                    val selected = i == currentIdx
                    TvFocusable(
                        onTap = { onSelect(i) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        autofocus = selected,
                        radius = 8.dp,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                )
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            // 长集名自动换行完整显示 (不再 2 行省略).
                            Text(
                                text = epLabel(epNames, i),
                                textAlign = TextAlign.Center,
                                fontSize = if (selected) 15.sp else 14.sp,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TvDialogButton(label = "取消", onClick = onDismiss)
        },
    )
}

/** 播放页用到的图标 (集中一处, 手势层/OSD 共用). */
internal object PlayerIcons {
    val FastForward: ImageVector get() = Icons.Filled.FastForward
    val FastRewind: ImageVector get() = Icons.Filled.FastRewind
    val Brightness: ImageVector get() = Icons.Filled.Brightness6
    val Volume: ImageVector get() = Icons.AutoMirrored.Filled.VolumeUp
}

// ================================================================ 弹幕层 + 加载/错误态

/**
 * 弹幕覆盖层: 弹幕大师 (DanmakuFlameMaster) 的 DanmakuView.
 * 顶部边距用 offset 整体下移 (对照原版 KuTV FrameLayout.LayoutParams.topMargin:
 * view 高度保持铺满, 轨道范围由行数设置决定, 两者互相独立).
 */
@Composable
internal fun DanmakuLayer(modifier: Modifier = Modifier) {
    val revision by DanmuSettings.revision.collectAsStateWithLifecycle()
    // 设置变更 (参数/开关) -> 热更新库参数 / 关闭时收画面 (对照 applySettings).
    // 布局类参数 (行数/边距/字号) 的完整重备由弹幕设置弹窗关闭时触发 (reload=true).
    LaunchedEffect(revision) {
        DanmakuManager.onSettingsChanged(reload = false)
    }
    if (!DanmuSettings.open) return
    val density = LocalDensity.current
    val topMargin = with(density) { DanmuSettings.topMarginPx.toDp() }
    // clipToBounds: 弹幕 View 下移 (topMargin) 后底部 / 左右不得越出播放区 (平板非全屏会溢出到信息栏).
    Box(modifier = modifier.clipToBounds()) {
        AndroidView(
            factory = { ctx ->
                DanmakuView(ctx).also { DanmakuManager.attach(it) }
            },
            onRelease = { view ->
                // 只摘掉"自己": 切换布局分支时新视图的 factory 先于旧视图的 onRelease,
                // 无条件 detach 会把刚 attach 的新视图摘掉 -> 全屏/重建后弹幕消失.
                DanmakuManager.detach(view)
                try {
                    view.release()
                } catch (_: Exception) {
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .offset(y = topMargin),
        )
    }
}

@Composable
internal fun StatusView(
    error: String,
    onRetry: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (error.isEmpty()) {
                CircularProgressIndicator(
                    color = PlayerAccent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(38.dp),
                )
            } else {
                Text(
                    text = error,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Spacer(Modifier.height(8.dp))
                TvDialogButton(label = "重试", onClick = onRetry)
            }
        }
    }
}
