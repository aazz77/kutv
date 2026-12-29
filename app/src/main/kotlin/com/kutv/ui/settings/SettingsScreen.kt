package com.kutv.ui.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kutv.TvMode
import com.kutv.data.ApiSourceStore
import com.kutv.data.CastPrefs
import com.kutv.data.History
import com.kutv.data.SiteFilter
import com.kutv.data.ThemePrefs
import com.kutv.data.UrlHistory
import com.kutv.data.VodPrefs
import com.kutv.data.WatchProgress
import com.kutv.data.live.LiveStore
import com.kutv.danmaku.DanmakuApi
import com.kutv.danmaku.DanmakuManager
import com.kutv.danmaku.DanmuSettings
import com.kutv.proxy.LocalProxy
import com.kutv.ui.AppShell
import com.kutv.ui.AppSnackbar
import com.kutv.ui.components.SectionHeader
import com.kutv.ui.components.TvDialogButton
import com.kutv.ui.components.TvFocusable
import com.kutv.ui.components.pageFocusGuard
import com.kutv.ui.components.rememberTvInputState
import com.kutv.ui.components.tvConfirmKeyboard
import com.kutv.ui.dialogs.DanmuApiDialog
import com.kutv.ui.dialogs.DanmuFullSettingDialog
import com.kutv.ui.dialogs.InfoDialog
import com.kutv.ui.dialogs.SinglePickSheet
import com.kutv.ui.dialogs.SiteBlacklistSheet
import com.kutv.ui.theme.KuTvShapes
import com.kutv.ui.theme.KuTvType
import kotlinx.coroutines.launch
import java.io.File

/**
 * KuTV 设置页: 采集站为唯一内容源配置, 直播源独立保留; 无点播配置/主 jar/线路概念.
 */
@Composable
fun SettingsScreen() {
    val tv by TvMode.isTV.collectAsStateWithLifecycle()
    val remoteMode by TvMode.isRemote.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val apiUrlNow by ApiSourceStore.url.collectAsStateWithLifecycle()
    val apiSites by ApiSourceStore.sites.collectAsStateWithLifecycle()
    var apiUrlInput by remember { mutableStateOf(apiUrlNow) }
    var apiNameInput by remember {
        mutableStateOf(UrlHistory.nameOf(UrlHistory.KIND_API, apiUrlNow))
    }
    LaunchedEffect(apiUrlNow) {
        apiUrlInput = apiUrlNow
        apiNameInput = UrlHistory.nameOf(UrlHistory.KIND_API, apiUrlNow)
    }

    var liveUrlInput by remember { mutableStateOf(LiveStore.liveUrl.value) }
    var liveNameInput by remember {
        mutableStateOf(UrlHistory.nameOf(UrlHistory.KIND_LIVE, LiveStore.liveUrl.value))
    }
    val liveUrlNow by LiveStore.liveUrl.collectAsStateWithLifecycle()
    LaunchedEffect(liveUrlNow) {
        if (liveUrlInput.trim() != liveUrlNow) {
            liveUrlInput = liveUrlNow
            liveNameInput = UrlHistory.nameOf(UrlHistory.KIND_LIVE, liveUrlNow)
        }
    }

    var showApiDialog by remember { mutableStateOf(false) }
    var showLiveDialog by remember { mutableStateOf(false) }
    var historyKind by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showSiteFilter by remember { mutableStateOf(false) }
    var showTvModePicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    val themeMode by ThemePrefs.mode.collectAsStateWithLifecycle()
    val autoSwitchLine by VodPrefs.autoSwitchLine.collectAsStateWithLifecycle()
    val castReceiverOn by CastPrefs.receiverEnabled.collectAsStateWithLifecycle()
    val siteBlacklist by SiteFilter.keywords.collectAsStateWithLifecycle()
    val danmuRevision by DanmuSettings.revision.collectAsStateWithLifecycle()
    var showDanmuSetting by remember { mutableStateOf(false) }
    var showDanmuApi by remember { mutableStateOf(false) }
    var showEngineLog by remember { mutableStateOf(false) }
    var engineLogText by remember { mutableStateOf("") }

    fun say(msg: String) = AppSnackbar.show(msg)

    fun saveLiveUrl() {
        val changed = LiveStore.setLiveUrl(liveUrlInput.trim())
        val nameChanged = liveUrlInput.trim().isNotEmpty() &&
            UrlHistory.nameOf(UrlHistory.KIND_LIVE, liveUrlInput) != liveNameInput.trim()
        UrlHistory.setName(UrlHistory.KIND_LIVE, liveUrlInput, liveNameInput)
        say(
            if (changed || nameChanged) {
                if (liveUrlInput.trim().isEmpty()) "直播源已清除" else "直播源已保存"
            } else "直播源无变化",
        )
    }

    val shellTab by AppShell.tabIndex.collectAsStateWithLifecycle()
    val firstItemRequester = remember { FocusRequester() }
    LaunchedEffect(shellTab) {
        if (remoteMode && shellTab == AppShell.SETTINGS_TAB) {
            repeat(8) {
                androidx.compose.runtime.withFrameNanos { }
                val ok = try {
                    firstItemRequester.requestFocus()
                    true
                } catch (_: IllegalStateException) {
                    false
                }
                if (ok) return@LaunchedEffect
            }
        }
    }

    val anyDialog = showSiteFilter || showTvModePicker || showThemePicker ||
        showDanmuSetting || showDanmuApi || showEngineLog ||
        showApiDialog || showLiveDialog || historyKind != null

    BackHandler(enabled = shellTab == AppShell.SETTINGS_TAB) {
        if (anyDialog) {
            showSiteFilter = false
            showTvModePicker = false
            showThemePicker = false
            showDanmuSetting = false
            showDanmuApi = false
            showEngineLog = false
            showApiDialog = false
            showLiveDialog = false
            historyKind = null
        } else {
            AppShell.selectTab(AppShell.HOME_TAB)
        }
    }

    val divider: @Composable () -> Unit = {
        Spacer(Modifier.height(16.dp))
    }

    // ---------------- 采集站 ----------------
    val apiSection: @Composable () -> Unit = {
        SectionHeader("采集站")
        Spacer(Modifier.height(6.dp))
        SettingsCard {
        ListItem(
            headlineContent = { Text("采集站配置") },
            supportingContent = {
                Text(
                    apiUrlNow.trim().let { u ->
                        if (u.isEmpty()) "未设置 (导入 JSON 链接)"
                        else "${apiSites.size} 个采集站 · ${UrlHistory.displayOf(UrlHistory.KIND_API, u)}"
                    },
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            },
            leadingContent = { Icon(Icons.Filled.Link, contentDescription = null) },
            trailingContent = { Icon(Icons.Filled.Tune, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickableSetting(firstItemRequester) { showApiDialog = true },
        )
        ListItem(
            headlineContent = { Text("站源黑名单") },
            supportingContent = {
                Text(
                    when {
                        siteBlacklist.isEmpty() -> "未设置 (使用全部采集站)"
                        apiSites.isEmpty() -> "${siteBlacklist.size} 个关键词 (导入配置后生效)"
                        else -> "${siteBlacklist.size} 个关键词, 当前屏蔽 ${
                            apiSites.count { SiteFilter.isBlocked(it, siteBlacklist) }
                        } / ${apiSites.size} 个源"
                    },
                )
            },
            leadingContent = { Icon(Icons.Filled.Tune, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickableSetting { showSiteFilter = true },
        )
        }
    }

    // ---------------- 直播 ----------------
    val liveSection: @Composable () -> Unit = {
        SectionHeader("直播")
        Spacer(Modifier.height(6.dp))
        SettingsCard {
        ListItem(
            headlineContent = { Text("直播源设置") },
            supportingContent = {
                Text(
                    liveUrlInput.trim().let { u ->
                        if (u.isEmpty()) "未设置" else liveNameInput.trim().ifEmpty { u }
                    },
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            },
            leadingContent = { Icon(Icons.Filled.LiveTv, contentDescription = null) },
            trailingContent = { Icon(Icons.Filled.Tune, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickableSetting { showLiveDialog = true },
        )
        }
    }

    // ---------------- 界面 ----------------
    val uiSection: @Composable () -> Unit = {
        SectionHeader("界面")
        Spacer(Modifier.height(6.dp))
        SettingsCard {
        ListItem(
            headlineContent = { Text("界面模式") },
            supportingContent = { Text(TvMode.currentLabel()) },
            leadingContent = { Icon(Icons.Filled.Tv, contentDescription = null) },
            trailingContent = { Icon(Icons.Filled.Tune, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickableSetting { showTvModePicker = true },
        )
        ListItem(
            headlineContent = { Text("主题模式") },
            supportingContent = { Text(ThemePrefs.label(themeMode)) },
            leadingContent = { Icon(Icons.Filled.Palette, contentDescription = null) },
            trailingContent = { Icon(Icons.Filled.Tune, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickableSetting { showThemePicker = true },
        )
        if (remoteMode) {
            SwitchRow(
                title = "TV 投屏接收",
                subtitle = "允许其他设备投屏到本机",
                icon = Icons.Filled.Tv,
                checked = castReceiverOn,
                onCheckedChange = { v -> CastPrefs.setReceiverEnabled(v) },
            )
        }
        }
    }

    // ---------------- 播放 ----------------
    val playSection: @Composable () -> Unit = {
        SectionHeader("播放")
        Spacer(Modifier.height(6.dp))
        SettingsCard {
        Text(
            text = "ExoPlayer · MediaCodec 硬解",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        SwitchRow(
            title = "播放失败自动换线路",
            subtitle = "点播播放失败时自动尝试下一条线路",
            checked = autoSwitchLine,
            onCheckedChange = VodPrefs::setAutoSwitchLine,
        )
        }
    }

    // ---------------- 弹幕 ----------------
    val danmuSection: @Composable () -> Unit = {
        SectionHeader("弹幕")
        Spacer(Modifier.height(6.dp))
        SettingsCard {
        val danmuOpen = remember(danmuRevision) { DanmuSettings.open }
        val danmuApiText = remember(danmuRevision) {
            DanmakuApi.getDisplayApiUrl().ifEmpty { "内置弹幕库 (腾讯 / 爱奇艺 / 优酷 / 芒果 / B站)" }
        }
        SwitchRow(
            title = "弹幕开关",
            subtitle = "播放时自动搜索并加载弹幕",
            checked = danmuOpen,
            onCheckedChange = { v ->
                DanmuSettings.setOpen(v)
                DanmakuManager.applySettings()
            },
        )
        ListItem(
            headlineContent = { Text("弹幕设置") },
            supportingContent = { Text("文字颜色 / 字号 / 行数 / 速度 / 透明度 / 行间距 / 顶部边距") },
            leadingContent = { Icon(Icons.Filled.Tune, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickableSetting { showDanmuSetting = true },
        )
        ListItem(
            headlineContent = { Text("弹幕地址") },
            supportingContent = { Text(danmuApiText) },
            leadingContent = { Icon(Icons.Filled.Link, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickableSetting { showDanmuApi = true },
        )
        }
    }

    // ---------------- 引擎 ----------------
    val engineSection: @Composable () -> Unit = {
        SectionHeader("引擎")
        Spacer(Modifier.height(6.dp))
        SettingsCard {
        Text(
            text = "本机代理: ${LocalProxy.baseUrl()}proxy?go=live",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionButton(
                label = "清除观看数据",
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        History.clearAll()
                        WatchProgress.clearAll()
                        com.kutv.data.Ctx.prefs.edit().remove("favorites").apply()
                        busy = false
                        say("收藏/历史/播放进度已清除")
                    }
                },
            )
            SettingsActionButton(
                label = "查看引擎日志",
                enabled = !busy,
                onClick = {
                    scope.launch {
                        engineLogText = try {
                            val file = File(context.filesDir, "engine.log")
                            if (file.exists()) file.readText() else ""
                        } catch (_: Exception) {
                            ""
                        }
                        showEngineLog = true
                    }
                },
            )
        }
        }
    }

    // ---------------- 关于 ----------------
    val aboutSection: @Composable () -> Unit = {
        SectionHeader("关于")
        Spacer(Modifier.height(6.dp))
        SettingsCard {
        Text(
            text = "KuTV\n播放器: ExoPlayer (media3) · MediaCodec 硬解\n" +
                "内容源: 采集站 CMS API\n本机代理端口: ${LocalProxy.PORT}\n" +
                "内置弹幕库遵循 AGPL-3.0 许可",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
        }
        Spacer(Modifier.height(24.dp))
    }

    Column(modifier = Modifier.fillMaxSize()) {
    SettingsBackBar(tv = tv)
    if (tv) {
        Row(modifier = Modifier.fillMaxSize().padding(all = 12.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(com.kutv.ui.components.TvFocusRoom),
            ) {
                apiSection()
                divider()
                liveSection()
                divider()
                playSection()
                divider()
                engineSection()
                Spacer(Modifier.height(24.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(com.kutv.ui.components.TvFocusRoom),
            ) {
                uiSection()
                divider()
                danmuSection()
                divider()
                aboutSection()
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(all = 12.dp),
        ) {
            SettingsSummaryCard(
                siteCount = apiSites.size,
                siteConfigured = apiUrlNow.trim().isNotEmpty(),
                liveConfigured = liveUrlNow.trim().isNotEmpty(),
            )
            Spacer(Modifier.height(14.dp))
            apiSection()
            divider()
            liveSection()
            divider()
            uiSection()
            divider()
            playSection()
            divider()
            danmuSection()
            divider()
            engineSection()
            divider()
            aboutSection()
        }
    }
    }

    if (showApiDialog) {
        ApiSourceDialog(
            urlInput = apiUrlInput,
            onUrlInput = { apiUrlInput = it },
            nameInput = apiNameInput,
            onNameInput = { apiNameInput = it },
            busy = busy,
            onSave = {
                scope.launch {
                    busy = true
                    val (_, msg) = ApiSourceStore.applyInput(apiUrlInput)
                    if (apiUrlInput.trim().isNotEmpty()) {
                        UrlHistory.setName(UrlHistory.KIND_API, apiUrlInput.trim(), apiNameInput)
                    }
                    busy = false
                    say(msg)
                }
            },
            onClear = {
                scope.launch {
                    ApiSourceStore.clear()
                    apiUrlInput = ""
                    say("采集站配置已清除")
                }
            },
            onHistory = { historyKind = UrlHistory.KIND_API },
            onDismiss = { showApiDialog = false },
        )
    }
    if (showLiveDialog) {
        LiveConfigDialog(
            liveUrlInput = liveUrlInput,
            onLiveUrlInput = { liveUrlInput = it },
            nameInput = liveNameInput,
            onNameInput = { liveNameInput = it },
            onSave = { saveLiveUrl() },
            onHistory = { historyKind = UrlHistory.KIND_LIVE },
            onDismiss = { showLiveDialog = false },
        )
    }
    historyKind?.let { kind ->
        UrlHistoryDialog(
            kind = kind,
            onPick = { v ->
                val name = UrlHistory.nameOf(kind, v)
                if (kind == UrlHistory.KIND_API) {
                    apiUrlInput = v
                    apiNameInput = name
                } else {
                    liveUrlInput = v
                    liveNameInput = name
                }
                historyKind = null
            },
            onDismiss = { historyKind = null },
        )
    }
    if (showSiteFilter) {
        SiteBlacklistSheet(
            sites = apiSites,
            keywords = siteBlacklist,
            onAdd = { SiteFilter.add(it) },
            onRemove = { SiteFilter.remove(it) },
            onDismiss = { showSiteFilter = false },
        )
    }
    if (showTvModePicker) {
        SinglePickSheet(
            title = "界面模式",
            items = listOf("auto", "on", "pad", "off"),
            labelOf = { TvMode.overrideLabel(it) },
            current = TvMode.override,
            isSelected = { it == TvMode.override },
            onPick = {
                TvMode.setOverride(it)
                showTvModePicker = false
            },
            onDismiss = { showTvModePicker = false },
        )
    }
    if (showThemePicker) {
        SinglePickSheet(
            title = "主题模式",
            items = listOf(
                ThemePrefs.MODE_FOLLOW_SYSTEM,
                ThemePrefs.MODE_LIGHT,
                ThemePrefs.MODE_DARK,
            ),
            labelOf = { ThemePrefs.label(it) },
            current = themeMode,
            isSelected = { it == themeMode },
            onPick = {
                ThemePrefs.setMode(it)
                showThemePicker = false
            },
            onDismiss = { showThemePicker = false },
        )
    }
    if (showDanmuSetting) {
        DanmuFullSettingDialog(onDismiss = { showDanmuSetting = false })
    }
    if (showDanmuApi) {
        DanmuApiDialog(onDismiss = { showDanmuApi = false })
    }
    if (showEngineLog) {
        InfoDialog(title = "引擎日志", text = engineLogText.ifEmpty { "暂无日志" }, onDismiss = { showEngineLog = false })
    }
}

/** 开关行 (TV 投屏接收 / 缓存配置 / 播放换线 / 弹幕开关). */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector = Icons.Outlined.Palette,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (subtitle != null) {
            { Text(subtitle) }
        } else {
            null
        },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
            )
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickableSetting { onCheckedChange(!checked) },
    )
}

/** 名称输入框 (选填). TV: 聚焦不弹输入法, 确认键才弹, 与链接输入框一致. */
@Composable
private fun NameField(
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    val remoteMode by TvMode.isRemote.collectAsStateWithLifecycle()
    val inputState = rememberTvInputState()
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text("名称 (选填)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            if (remoteMode) inputState.close()
            onSave()
        }),
        readOnly = remoteMode && !inputState.editing,
        modifier = Modifier
            .fillMaxWidth()
            .pageFocusGuard()
            .then(if (remoteMode) Modifier.tvConfirmKeyboard(inputState) else Modifier),
    )
}


/** 直播源弹窗: 输入框 + 保存直播源 / 历史. */
@Composable
private fun LiveConfigDialog(
    liveUrlInput: String,
    onLiveUrlInput: (String) -> Unit,
    nameInput: String,
    onNameInput: (String) -> Unit,
    onSave: () -> Unit,
    onHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val remoteMode by TvMode.isRemote.collectAsStateWithLifecycle()
    val inputState = rememberTvInputState()
    val focusRequester = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("直播源") },
        text = {
            Column {
                OutlinedTextField(
                    value = liveUrlInput,
                    onValueChange = onLiveUrlInput,
                    placeholder = { Text("直播源地址 (m3u / txt / json)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (remoteMode) inputState.close()
                        onSave()
                    }),
                    // TV: 聚焦不弹输入法, 确认键才弹.
                    readOnly = remoteMode && !inputState.editing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pageFocusGuard()
                        .focusRequester(focusRequester)
                        .then(if (remoteMode) Modifier.tvConfirmKeyboard(inputState) else Modifier),
                )
                Spacer(Modifier.height(8.dp))
                NameField(value = nameInput, onValueChange = onNameInput, onSave = onSave)
                Spacer(Modifier.height(10.dp))
                Row {
                    SettingsActionButton(
                        label = "保存",
                        filled = true,
                        onClick = onSave,
                    )
                    Spacer(Modifier.width(8.dp))
                    SettingsActionButton(
                        label = "历史",
                        onClick = onHistory,
                    )
                }
            }
        },
        confirmButton = { TvDialogButton("关闭", onDismiss) },
    )

    if (remoteMode) {
        LaunchedEffect(Unit) {
            repeat(8) {
                androidx.compose.runtime.withFrameNanos { }
                val ok = try {
                    focusRequester.requestFocus()
                    true
                } catch (_: IllegalStateException) {
                    false
                }
                if (ok) return@LaunchedEffect
            }
        }
    }
}

/** 采集站配置弹窗: 导入 {key,name,api} JSON 链接 (或直接粘贴 JSON), 历史 / 清除. */
@Composable
private fun ApiSourceDialog(
    urlInput: String,
    onUrlInput: (String) -> Unit,
    nameInput: String,
    onNameInput: (String) -> Unit,
    busy: Boolean,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val remoteMode by TvMode.isRemote.collectAsStateWithLifecycle()
    val inputState = rememberTvInputState()
    val focusRequester = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("采集站配置") },
        text = {
            Column {
                Text(
                    "导入采集站 JSON 链接（如 https://f.166001.xyz/api_source.json），开启下方开关后搜索时会并行搜索这些采集站。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlInput,
                    placeholder = { Text("采集站 JSON 地址 / JSON 文本") },
                    singleLine = true,
                    trailingIcon = {
                        if (busy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.width(18.dp).height(18.dp),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (remoteMode) inputState.close()
                        onSave()
                    }),
                    readOnly = remoteMode && !inputState.editing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pageFocusGuard()
                        .focusRequester(focusRequester)
                        .then(if (remoteMode) Modifier.tvConfirmKeyboard(inputState) else Modifier),
                )
                Spacer(Modifier.height(8.dp))
                NameField(value = nameInput, onValueChange = onNameInput, onSave = onSave)
                Spacer(Modifier.height(10.dp))
                Row {
                    SettingsActionButton(label = "保存", filled = true, enabled = !busy, onClick = onSave)
                    Spacer(Modifier.width(8.dp))
                    SettingsActionButton(label = "历史", enabled = !busy, onClick = onHistory)
                    Spacer(Modifier.width(8.dp))
                    SettingsActionButton(label = "清除", enabled = !busy, onClick = onClear)
                }
            }
        },
        confirmButton = { TvDialogButton("关闭", onDismiss) },
    )

    if (remoteMode) {
        LaunchedEffect(Unit) {
            repeat(8) {
                androidx.compose.runtime.withFrameNanos { }
                val ok = try {
                    focusRequester.requestFocus()
                    true
                } catch (_: IllegalStateException) {
                    false
                }
                if (ok) return@LaunchedEffect
            }
        }
    }
}

/**
 * 动作按钮 (对照 Flutter 版 _actionButton):
 * TV 模式下外层包 TvFocusable (焦点白描边), 内层 onPressed 置空防止触摸/OK 双触发;
 * 手机模式就是普通按钮.
 */
@Composable
private fun SettingsActionButton(
    label: String,
    filled: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tv by TvMode.isTV.collectAsStateWithLifecycle()
    val remote by TvMode.isRemote.collectAsStateWithLifecycle()
    val textStyle = if (tv) {
        MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp)
    } else {
        null
    }
    val button: @Composable () -> Unit = {
        if (filled) {
            androidx.compose.material3.Button(
                onClick = if (remote) ({}) else onClick,
                enabled = enabled && !remote,
                modifier = Modifier.height(if (tv) 48.dp else 40.dp),
            ) {
                Text(label, style = textStyle ?: MaterialTheme.typography.bodyMedium)
            }
        } else {
            OutlinedButton(
                onClick = if (remote) ({}) else onClick,
                enabled = enabled && !remote,
                modifier = Modifier.height(if (tv) 48.dp else 40.dp),
            ) {
                Text(label, style = textStyle ?: MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (!remote) {
        button()
        return
    }
    TvFocusable(onTap = if (enabled) onClick else ({}), radius = 8.dp) {
        button()
    }
}

/** ListItem 的可点击修饰 (手机模式); TV 下所在页签不可见时退出焦点遍历. */
@Composable
private fun Modifier.clickableSetting(
    requester: FocusRequester? = null,
    onClick: () -> Unit,
): Modifier {
    val tv by TvMode.isRemote.collectAsStateWithLifecycle()
    // requester 必须在 pageFocusGuard / clickable 之前, 才能绑定到下面的 clickable 焦点节点.
    val guarded = (if (requester != null) this.focusRequester(requester) else this).pageFocusGuard()
    if (!tv) return guarded.clickable(onClick = onClick)
    // TV: 遥控器焦点与全 App 统一 (tv-material 光晕 + 外 accent 描边 + 内 2dp 白描边, 圆角 8dp) + 淡 accent 底.
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    // 修饰链结构必须恒定: 原先焦点时在 clickable 之前插入 border, 修饰链结构变化会让
    // clickable (focusable) 节点被重建 -> 焦点丢失 -> 描边消失, 表现为"没有焦点".
    // 现在 clickable 在前、background/border 恒在后, 仅切换颜色.
    val accent = com.kutv.ui.theme.KuTvColors.accent()
    val accentDeep = com.kutv.ui.theme.KuTvColors.accentDeep()
    val focusStroke = com.kutv.ui.theme.KuTvColors.focusStroke()
    return guarded
        .clickable(interactionSource = source, indication = null, onClick = onClick)
        .background(
            if (focused) accent.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent,
            androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
        )
        .border(
            3.dp,
            if (focused) accentDeep.copy(alpha = 0.62f) else androidx.compose.ui.graphics.Color.Transparent,
            androidx.compose.foundation.shape.RoundedCornerShape(9.dp),
        )
        .border(
            2.dp,
            if (focused) focusStroke else androidx.compose.ui.graphics.Color.Transparent,
            androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
        )
}

/** 配置 / 直播地址历史弹窗: 点条目回填输入框, 右侧"删除"移除该条. */
@Composable
private fun UrlHistoryDialog(
    kind: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var items by remember { mutableStateOf(com.kutv.data.UrlHistory.list(kind)) }
    val title = if (kind == com.kutv.data.UrlHistory.KIND_API) "采集站历史" else "直播源历史"
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (items.isEmpty()) {
                Text("暂无历史记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(com.kutv.ui.components.TvFocusRoom),
                ) {
                    items(items.size) { i ->
                        val value = items[i]
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            TvFocusable(
                                autofocus = i == 0,
                                radius = 8.dp,
                                onTap = { onPick(value) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = com.kutv.data.UrlHistory.displayOf(kind, value),
                                    maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            TvDialogButton("删除") {
                                com.kutv.data.UrlHistory.remove(kind, value)
                                items = com.kutv.data.UrlHistory.list(kind)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TvDialogButton("关闭", onDismiss) },
    )
}

/** 设置页顶部返回片库入口 (无固定导航栏后, 手机/平板/TV 均可见). */
@Composable
private fun SettingsBackBar(tv: Boolean) {
    val accent = com.kutv.ui.theme.KuTvColors.accent()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(horizontal = if (tv) 16.dp else 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvFocusable(onTap = { AppShell.selectTab(AppShell.HOME_TAB) }, radius = 50.dp) {
            Row(
                modifier = Modifier
                    .clip(KuTvShapes.Chip)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        KuTvShapes.Chip,
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "返回片库",
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "返回片库",
                    style = KuTvType.Label,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "设置",
            style = KuTvType.Section,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

/** 设置项分组卡片: 16dp 圆角 + 细描边, 取代 ubox 的无边框平铺列表. */
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KuTvShapes.Card)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                KuTvShapes.Card,
            )
            .padding(vertical = 4.dp),
        content = content,
    )
}

/** 设置页汇总横幅: 采集站 / 直播源 状态一目了然 (区别于 ubox 的纯列表首屏). */
@Composable
private fun SettingsSummaryCard(
    siteCount: Int,
    siteConfigured: Boolean,
    liveConfigured: Boolean,
) {
    val accent = com.kutv.ui.theme.KuTvColors.accent()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KuTvShapes.Panel)
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.18f), MaterialTheme.colorScheme.surface),
                ),
            )
            .border(
                1.dp,
                accent.copy(alpha = 0.45f),
                KuTvShapes.Panel,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (siteConfigured) "内容源就绪" else "尚未配置内容源",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    !siteConfigured -> "在下方导入采集站 API 后即可搜索与播放"
                    else -> "已加载 $siteCount 个采集站 · 直播源${if (liveConfigured) "已配置" else "未配置"}"
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "$siteCount",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "源",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
