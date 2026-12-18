package com.cw.remote.download.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFramePercent
import com.cw.remote.download.app.ImageLoaderHolder
import com.cw.remote.download.app.R
import com.cw.remote.download.app.base.dpFromDesign
import com.cw.remote.download.app.base.spFromDesign
import com.cw.remote.download.app.data.FileListItem
import com.cw.remote.download.app.data.FileType
import com.cw.remote.download.app.data.MainUiState
import com.cw.remote.download.app.server.MainService
import com.cw.remote.download.app.ui.theme.ColorA9A9A9
import com.cw.remote.download.app.ui.theme.RemoteDownloadTheme
import com.cw.remote.download.app.ui.theme.compactTextStyle
import com.cw.remote.download.app.util.QrCodeUtil
import com.dylanc.longan.isWifiConnected
import com.dylanc.longan.toast
import com.permissionx.guolindev.PermissionX
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

class MainComposeActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        requestPermissions()
        startService(Intent(this, MainService::class.java))

        setContent {
            RemoteDownloadTheme {
                val uiState by viewModel.uiState.collectAsState()
                var selectedQrPath by remember { mutableStateOf<String?>(null) }
                var previewImagePath by remember { mutableStateOf<String?>(null) }
                // 待应用的滚动位置：(目标目录路径, index, offset)
                var pendingScroll by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
                val playingVideo by viewModel.playingVideo.collectAsStateWithLifecycle()

                // 每个目录用独立的 LazyListState，初始位置直接取记录的 index/offset，
                // 新列表第一次布局就在正确位置，不依赖组合后的滚动，所以不会闪动
                val listState = key(uiState.currentPath) {
                    val req = pendingScroll?.takeIf { it.first == uiState.currentPath }
                    val maxIndex = uiState.fileList.lastIndex.coerceAtLeast(0)
                    rememberLazyListState(
                        initialFirstVisibleItemIndex = (req?.second ?: 0).coerceIn(0, maxIndex),
                        initialFirstVisibleItemScrollOffset = req?.third ?: 0
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    FileListScreen(
                        uiState = uiState,
                        listState = listState,
                        onBack = {
                            if (uiState.rootPath.isEmpty()) {
                                finish()
                            } else {
                                navigateUp(uiState) { pendingScroll = it }
                            }
                        },
                        onItemClick = { item ->
                            when (item.fileType) {
                                FileType.VIDEO -> viewModel.openVideo(item)
                                FileType.IMAGE -> previewImagePath = item.path
                                FileType.DIRECTORY -> {
                                    val firstVisibleIndex = listState.firstVisibleItemIndex
                                    val firstVisibleOffset = listState.firstVisibleItemScrollOffset
                                    // 根目录的 key 为 ""，也一并记录
                                    viewModel.saveScrollPosition(uiState.currentPath, firstVisibleIndex, firstVisibleOffset)
                                    pendingScroll = Triple(item.path, 0, 0)
                                    viewModel.openDirectory(item.path)
                                }

                                else -> {}
                            }
                        },
                        onItemLongClick = { item ->
                            if (!item.isDirectory) {
                                if (isWifiConnected) {
                                    selectedQrPath = item.path
                                } else {
                                    toast(R.string.connect_wifi)
                                }
                            }
                        },
                        onNavigateUpClick = {
                            navigateUp(uiState) { pendingScroll = it }
                        }
                    )

                    // 视频播放全屏覆盖在列表之上
                    playingVideo?.let { item ->
                        PlayVideo(
                            videoPath = item.path,
                            onDismiss = { viewModel.onDismissPlayer() }
                        )
                    }

                    // 图片全屏预览覆盖在列表之上
                    previewImagePath?.let { path ->
                        ImagePreview(
                            filePath = path,
                            onDismiss = { previewImagePath = null }
                        )
                    }
                }

                selectedQrPath?.let { path ->
                    QrCodeDialog(
                        filePath = path,
                        onDismissRequest = { selectedQrPath = null }
                    )
                }
            }
        }
    }

    private fun navigateUp(
        uiState: MainUiState,
        onPendingScroll: (Triple<String, Int, Int>) -> Unit
    ) {
        val targetPath = if (uiState.currentPath == uiState.rootPath) {
            "" // 从存储卷返回根目录列表
        } else {
            File(uiState.currentPath).parent.orEmpty()
        }
        val (index, offset) = viewModel.savedScrollPosition(targetPath)
        // 在切换目录之前先把目标位置交给 UI，保证新目录第一次组合时就能拿到
        onPendingScroll(Triple(targetPath, index, offset))
        viewModel.navigateUp(uiState.currentPath)
    }

    private fun requestPermissions() {
        val permissionList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            mutableListOf(Manifest.permission.MANAGE_EXTERNAL_STORAGE)
        } else {
            mutableListOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        PermissionX.init(this)
            .permissions(permissionList)
            .onExplainRequestReason { scope, deniedList ->
                scope.showRequestReasonDialog(deniedList, "权限申请", "OK", "Cancel")
            }
            .request { allGranted, _, _ ->
                if (!allGranted) {
                    toast("拒绝文件管理权限,程序无法正常使用")
                }
            }
    }
}

@Composable
fun FileListScreen(
    uiState: MainUiState,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onBack: () -> Unit,
    onItemClick: (FileListItem) -> Unit,
    onItemLongClick: (FileListItem) -> Unit,
    onNavigateUpClick: () -> Unit,
) {
    // 物理返回键处理
    BackHandler(enabled = true, onBack = onBack)

    Scaffold(
        modifier = modifier,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dpFromDesign())
            ) {
                Row {
                    Text(
                        text = "文件下载",
                        fontSize = 20.spFromDesign(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (uiState.currentPath.isNotEmpty()) {
                        Text(
                            text = "(↩︎返回上一级)",
                            fontSize = 15.spFromDesign(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(bottom = 1.dpFromDesign())
                                .align(Alignment.Bottom)
                                .clickable {
                                    onNavigateUpClick.invoke()
                                }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dpFromDesign()))
                Text(
                    text = uiState.currentPath.ifEmpty { "根目录 / 存储设备" },
                    fontSize = 14.spFromDesign(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.fileList, key = { it.path }) { item ->
                    FileListItemRow(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongClick = { onItemLongClick(item) }
                    )
                }
            }

            // 加载中指示器（防卡顿感知）
            if (uiState.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

@Composable
fun FileListItemRow(
    item: FileListItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dpFromDesign(), vertical = 5.dpFromDesign()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val context = LocalContext.current
        val needRealThumbnail =
            item.fileType == FileType.VIDEO || item.fileType == FileType.IMAGE
        if (needRealThumbnail) {
            val density = LocalDensity.current
            val wPx = with(density) { 48.dpFromDesign().roundToPx() }
//            val hPx = with(density) { 48.dpFromDesign().roundToPx() }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(File(item.path))          // 视频/图片都传 File
                    .size(wPx, wPx)                 // 像素，约 2x 显示尺寸，避免解码原图
                    .videoFramePercent(0.1)        // 视频取 10% 处，避开首帧黑屏；图片无效但无害
                    .crossfade(true)
                    .build(),
                imageLoader = ImageLoaderHolder.instance, // 之前注册了 VideoFrameDecoder 的 ImageLoader
                contentDescription = item.name,
                modifier = Modifier
                    .size(48.dpFromDesign())
                    .clip(
                        shape = RoundedCornerShape(4.dpFromDesign())
                    ),
                contentScale = ContentScale.Crop,
                placeholder = painterResource(id = item.icon),
                error = painterResource(id = item.icon),     // 解码失败回退类型图标
                fallback = painterResource(id = item.icon),   // data 为空时回退
            )
        } else {
            Image(
                painter = painterResource(id = item.icon),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dpFromDesign())
            )
        }
        Spacer(modifier = Modifier.width(16.dpFromDesign()))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = compactTextStyle(16.spFromDesign()),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (item.isShowPath) {
                Spacer(modifier = Modifier.height(6.dpFromDesign()))
                Text(
                    text = item.path,
                    style = compactTextStyle(12.spFromDesign()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!item.isDirectory) {
                Spacer(modifier = Modifier.height(6.dpFromDesign()))
                Text(
                    text = item.timeText,
                    style = compactTextStyle(12.spFromDesign()),
                    color = ColorA9A9A9,
                )
            }
        }
    }
}

@Composable
fun QrCodeDialog(filePath: String, onDismissRequest: () -> Unit) {
    // 异步生成二维码 Bitmap，避免阻塞主线程
    val qrBitmapState by produceState<Bitmap?>(initialValue = null, key1 = filePath) {
        value = withContext(Dispatchers.IO) {
            val ip = getLocalIpv4Address() ?: return@withContext null
            val url = "http://$ip:8080/download?path=$filePath"
            QrCodeUtil.createQRImage(url, 500, 500)
        }
    }

    Dialog(onDismissRequest = onDismissRequest) {
        Card(
            shape = RoundedCornerShape(12.dpFromDesign()),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.padding(16.dpFromDesign())
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(260.dpFromDesign())
                    .padding(16.dpFromDesign())
            ) {
                val bitmap = qrBitmapState
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR Code",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayVideo(videoPath: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current

    // 拦截返回键：关闭播放器，而不是退出 Activity
    BackHandler(enabled = true) { onDismiss() }

    // 进入播放页创建播放器，离开时释放
    val exoPlayer = remember(videoPath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
            // 播完即停，不循环
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = true
        }
    }

    // 跟随宿主生命周期：退后台自动暂停，回前台恢复（用户手动暂停的不自动恢复）
    DisposableEffect(lifecycleOwner, exoPlayer) {
        var wasPlaying = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    wasPlaying = exoPlayer.playWhenReady
                    exoPlayer.pause()
                }

                Lifecycle.Event.ON_START -> if (wasPlaying) exoPlayer.play()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    // 沉浸式全屏：隐藏状态栏/导航栏，退出时恢复
    DisposableEffect(view) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            window?.let {
                WindowCompat.getInsetsController(it, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // 全屏覆盖层：黑色背景 + PlayerView（自带播放/暂停、进度条、自动隐藏控制条）
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    // 保持原始比例，完整显示不裁切
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 左上角圆形返回按钮（始终显示，不随控制条隐藏）
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dpFromDesign())
                .size(40.dpFromDesign())
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable { onDismiss() }
        ) {
            Image(
                painter = painterResource(id = R.drawable.icon_title_layout_back),
                contentDescription = "返回",
                contentScale = ContentScale.Inside,
                modifier = Modifier.size(24.dpFromDesign())
            )
        }
    }
}

// 图片全屏预览：黑底、等比完整显示，点击任意位置关闭
@Composable
fun ImagePreview(filePath: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current

    BackHandler(enabled = true) { onDismiss() }

    // 沉浸式全屏：隐藏状态栏/导航栏，退出时恢复
    DisposableEffect(view) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            window?.let {
                WindowCompat.getInsetsController(it, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8F))
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onDismiss() }
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(File(filePath))
                .crossfade(true)
                .build(),
            imageLoader = ImageLoaderHolder.instance,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

// 辅助方法：获取局域网 IPv4 地址（优先匹配活跃的 WiFi / 以太网接口，并兼容所有非回环非虚拟网卡）
private fun getLocalIpv4Address(): String? {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        val candidates = mutableListOf<Pair<String, String>>() // name to ip

        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            for (addr in intf.inetAddresses) {
                if (!addr.isLoopbackAddress && addr is Inet4Address) {
                    val ip = addr.hostAddress ?: continue
                    candidates.add(intf.name to ip)
                }
            }
        }

        // 优先匹配 wlan (WiFi) 或 eth (有线)
        candidates.firstOrNull { it.first.startsWith("wlan", ignoreCase = true) }?.let { return it.second }
        candidates.firstOrNull { it.first.startsWith("eth", ignoreCase = true) }?.let { return it.second }
        // 兜底返回第一个非回环 IPv4
        return candidates.firstOrNull()?.second
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return null
}
