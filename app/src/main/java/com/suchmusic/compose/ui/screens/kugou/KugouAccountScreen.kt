package com.suchmusic.compose.ui.screens.kugou

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.kugou.KugouAccount
import com.suchmusic.compose.kugou.KugouApi
import com.suchmusic.compose.kugou.KugouConfig
import com.suchmusic.compose.kugou.KugouCredentials
import com.suchmusic.compose.kugou.KugouPlatform
import com.suchmusic.compose.kugou.KugouQrSession
import com.suchmusic.compose.kugou.KugouSign
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.currentDialogBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph
import java.util.Base64
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface QrUiState {
    data object Preparing : QrUiState
    data class Ready(val session: KugouQrSession, val message: String) : QrUiState
    data class Failed(val message: String) : QrUiState
}

/**
 * 酷狗账号页：扫码登录（自动轮询 / 过期自动换码）、概念版每日领 VIP、手动 Token 录入。
 */
@Composable
fun KugouAccountScreen(route: AppRoute.KugouAccount, nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val platform = route.platform
    val api: KugouApi = if (platform == KugouPlatform.Lite) graph.kugouLiteApi else graph.kugouStdApi
    val credentials = graph.kugouCredentials
    val accounts by credentials.accounts.collectAsState()
    val account = accounts[platform] ?: KugouAccount(platform)

    var qrState by remember { mutableStateOf<QrUiState>(QrUiState.Preparing) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var showLogout by remember { mutableStateOf(false) }

    var tokenInput by remember { mutableStateOf("") }
    var userIdInput by remember { mutableStateOf("") }
    var vipBusy by remember { mutableStateOf(false) }

    LaunchedEffect(platform, refreshNonce, account.isLoggedIn) {
        if (account.isLoggedIn) return@LaunchedEffect
        qrState = QrUiState.Preparing
        // 设备注册放后台并发，不阻塞二维码展示
        val dfidJob = scope.launch { graph.kugouDeviceManager.ensureDfid(platform) }
        val initial = api.createQr()
        if (initial == null) {
            qrState = QrUiState.Failed("获取二维码失败，请检查网络后点「刷新二维码」")
            return@LaunchedEffect
        }
        var session: KugouQrSession = initial
        qrState = QrUiState.Ready(session, "请使用 ${platform.label} App 扫码")

        val startedAt = System.currentTimeMillis()
        var consecutiveErrors = 0
        while (isActive) {
            delay(2000)
            if (!isActive) break
            if (System.currentTimeMillis() - startedAt > 180_000L) {
                qrState = QrUiState.Failed("登录超时，请点击「刷新二维码」重新扫码")
                break
            }
            if (System.currentTimeMillis() > session.expiresAtMs) {
                val fresh = api.createQr()
                if (fresh == null) {
                    qrState = QrUiState.Failed("二维码刷新失败，请点击「刷新二维码」")
                    break
                }
                session = fresh
                qrState = QrUiState.Ready(session, "二维码已刷新，请重新扫码")
            }
            val poll = api.pollQr(session.key)
            if (poll == null) {
                consecutiveErrors++
                if (consecutiveErrors > 5) {
                    qrState = QrUiState.Failed("网络异常，请点击「刷新二维码」重试")
                    break
                }
            } else {
                consecutiveErrors = 0
                when (poll.status) {
                    0 -> {
                        val fresh = api.createQr()
                        if (fresh != null) {
                            session = fresh
                            qrState = QrUiState.Ready(session, "二维码已过期，已自动为你换新")
                        }
                    }
                    1 -> qrState = QrUiState.Ready(session, "等待扫码…请用 ${platform.label} 扫描")
                    2, 3 -> qrState = QrUiState.Ready(session, "已扫码，请在手机上确认登录")
                    4 -> {
                        val t = poll.token
                        val uid = poll.userId
                        if (!t.isNullOrBlank() && !uid.isNullOrBlank()) {
                            credentials.save(platform, t, uid)
                            dfidJob.cancel()
                            Toast.makeText(context, "${platform.label}登录成功", Toast.LENGTH_SHORT).show()
                            return@LaunchedEffect
                        } else {
                            qrState = QrUiState.Failed("登录返回缺少 token，请重试")
                            break
                        }
                    }
                    else -> Unit
                }
            }
        }
        dfidJob.cancel()
    }

    PageScaffold(
        title = platform.label,
        onBack = { nav.pop() },
        recordKey = "kugou-account-${platform.name}",
    ) { behavior, pads ->
        PageRecordOnChange(account.isLoggedIn, qrState, vipBusy)
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .scrollEdge(listState, behavior),
            contentPadding = pads,
        ) {
            if (!account.isLoggedIn) {
                item(key = "qr-title") { SmallTitle(text = "扫码登录", modifier = Modifier.padding(start = 20.dp)) }
                item(key = "qr-card") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(20.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            when (val state = qrState) {
                                is QrUiState.Preparing -> Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 44.dp),
                                ) {
                                    CircularProgressIndicator(progress = null, size = 26.dp)
                                    NexioText(
                                        text = "正在生成二维码…",
                                        style = NexioTheme.textStyles.footnote1,
                                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.padding(top = 12.dp),
                                    )
                                }

                                is QrUiState.Failed -> NexioText(
                                    text = state.message,
                                    style = NexioTheme.textStyles.body2,
                                    color = NexioTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 44.dp, horizontal = 12.dp),
                                )

                                is QrUiState.Ready -> {
                                    val bitmap = remember(state.session.key) {
                                        decodeQrImage(state.session.imageDataUri, state.session.key)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(216.dp)
                                            .continuousBackground(NexioTheme.colorScheme.surface, 20.dp)
                                            .padding(8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (bitmap != null) {
                                            Image(
                                                bitmap = bitmap,
                                                contentDescription = "登录二维码",
                                                modifier = Modifier.size(200.dp),
                                            )
                                        }
                                    }
                                    NexioText(
                                        text = state.message,
                                        style = NexioTheme.textStyles.body2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 14.dp),
                                    )
                                }
                            }

                            Button(
                                onClick = { refreshNonce++ },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                                modifier = Modifier.padding(top = 16.dp),
                            ) {
                                NexioText("刷新二维码", style = NexioTheme.textStyles.button)
                            }
                            NexioText(
                                text = "二维码仅用于获取你自己的登录凭证，token 只保存在本机",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }

                item(key = "manual-title") { SmallTitle(text = "手动填写凭证（可选）", modifier = Modifier.padding(start = 20.dp)) }
                item(key = "manual-card") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(16.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            TextField(
                                value = tokenInput,
                                onValueChange = { tokenInput = it },
                                label = "token",
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.padding(top = 10.dp))
                            TextField(
                                value = userIdInput,
                                onValueChange = { userIdInput = it },
                                label = "userid",
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(modifier = Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = {
                                        // 支持直接把整段 Cookie 粘进 token 框
                                        if (userIdInput.isBlank() && tokenInput.contains("userid", ignoreCase = true)) {
                                            val (t, u) = KugouCredentials.parsePastedText(tokenInput)
                                            if (t != null) tokenInput = t
                                            if (u != null) userIdInput = u
                                        }
                                        val ok = credentials.save(platform, tokenInput, userIdInput)
                                        Toast.makeText(
                                            context,
                                            if (ok) "凭证已保存" else "请填写有效的 token 与 userid",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        if (ok) {
                                            tokenInput = ""
                                            userIdInput = ""
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                ) {
                                    NexioText("保存凭证", style = NexioTheme.textStyles.button)
                                }
                                Spacer(Modifier.width(12.dp))
                                FlatTextButton(
                                    text = "从剪贴板识别",
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val text = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        val (t, u) = KugouCredentials.parsePastedText(text)
                                        if (t != null) tokenInput = t
                                        if (u != null) userIdInput = u
                                        Toast.makeText(
                                            context,
                                            if (t != null || u != null) "已识别剪贴板中的字段" else "剪贴板里未识别到 token / userid",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    colors = ButtonDefaults.textButtonColors(),
                                    textColor = NexioTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "account-card") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(16.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        NexioText(
                            text = "已登录 ${platform.label}",
                            style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
                            color = NexioTheme.colorScheme.primary,
                        )
                        NexioText(
                            text = "用户 ID：${account.userId}\ntoken：${KugouSign.maskToken(account.token)}",
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Row(modifier = Modifier.padding(top = 12.dp)) {
                            FlatTextButton(
                                text = "退出登录",
                                onClick = { showLogout = true },
                                colors = ButtonDefaults.textButtonColors(),
                                textColor = NexioTheme.colorScheme.error,
                            )
                        }
                    }
                }

                if (platform == KugouPlatform.Lite) {
                    item(key = "vip-title") { SmallTitle(text = "概念版每日免费 VIP", modifier = Modifier.padding(start = 20.dp)) }
                    item(key = "vip-card") {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            cornerRadius = CardDefaults.CornerRadius,
                            insideMargin = PaddingValues(16.dp),
                            colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                        ) {
                            NexioText(
                                text = "每天可领 1 天畅听 VIP，领完后酷狗 VIP 曲库可直接完整播放",
                                style = NexioTheme.textStyles.body2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.padding(top = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {
                                        if (vipBusy) return@Button
                                        vipBusy = true
                                        scope.launch {
                                            val msg = api.claimDailyVip()
                                            vipBusy = false
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = !vipBusy,
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                ) {
                                    if (vipBusy) {
                                        CircularProgressIndicator(progress = null, size = 18.dp, strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    NexioText("领取今日 VIP", style = NexioTheme.textStyles.button)
                                }
                                Spacer(Modifier.width(12.dp))
                                FlatTextButton(
                                    text = "升级为概念版 VIP",
                                    onClick = {
                                        if (vipBusy) return@FlatTextButton
                                        vipBusy = true
                                        scope.launch {
                                            val msg = api.upgradeVip()
                                            vipBusy = false
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.textButtonColors(),
                                    textColor = NexioTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

            }

            item(key = "features-title") { SmallTitle(text = "酷狗功能", modifier = Modifier.padding(start = 20.dp)) }
            item(key = "features-card") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(vertical = 4.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    ArrowPreference(
                        title = "我的酷狗歌单",
                        summary = if (account.isLoggedIn) {
                            "查看并播放该账号下的全部歌单"
                        } else {
                            "推荐歌单、排行榜与链接导入（登录后同步我的收藏）"
                        },
                        onClick = { nav.push(AppRoute.KugouPlaylists) },
                    )
                    HorizontalDivider()
                    ArrowPreference(
                        title = "每日推荐",
                        summary = "酷狗为你精选的今日歌单（免登录可用）",
                        onClick = { nav.push(AppRoute.KugouFeed("daily", platform.code)) },
                    )
                    HorizontalDivider()
                    ArrowPreference(
                        title = "私人 FM",
                        summary = when {
                            platform != KugouPlatform.Lite -> "当前平台不支持私人 FM"
                            account.isLoggedIn -> "登录态个性化电台推荐"
                            else -> "未登录概念版，先用每日推荐兜底"
                        },
                        enabled = platform == KugouPlatform.Lite,
                        onClick = { nav.push(AppRoute.KugouFeed("personal_fm", platform.code)) },
                    )
                }
            }

            item(key = "hint") {
                NexioText(
                    text = if (platform == KugouPlatform.Lite) {
                        "小提示：未登录也能使用酷狗概念版搜索、榜单与免费歌曲；开启「跨源自动回退」后，酷狗无完整版权的歌曲会自动匹配网易云完整版。"
                    } else {
                        "酷狗音乐（标准版）与概念版权益不通用，请在对应平台 App 内扫码授权。"
                    },
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
                )
            }
        }

        OverlayDialog(
            show = showLogout,
            title = "退出 ${platform.label} 登录？",
            summary = "将清除本机保存的 token 与 userid，不影响本地收藏和歌单。",
            liquidGlassBackdrop = currentDialogBackdrop(),
            enableWindowDim = true,
            onDismissRequest = { showLogout = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            ) {
                FlatTextButton(
                    text = "取消",
                    onClick = { showLogout = false },
                    colors = ButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = "退出登录",
                    onClick = {
                        showLogout = false
                        credentials.clear(platform)
                        qrState = QrUiState.Preparing
                    },
                    colors = ButtonDefaults.textButtonColors(),
                    textColor = NexioTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 优先用服务端返回的 base64 图片；缺失时用 ZXing 本地生成二维码。 */
private fun decodeQrImage(dataUri: String, key: String): ImageBitmap? {
    if (dataUri.startsWith("data:image")) {
        val b64 = dataUri.substringAfter("base64,", "")
        if (b64.isNotBlank()) {
            runCatching {
                val bytes = Base64.getDecoder().decode(b64)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()?.let { return it }
        }
    }
    return runCatching {
        val content = "${KugouConfig.QR_BASE}?qrcode=$key"
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 512, 512)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                pixels[y * width + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        bmp.asImageBitmap()
    }.getOrNull()
}
