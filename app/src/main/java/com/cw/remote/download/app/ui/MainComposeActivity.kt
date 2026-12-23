package com.cw.remote.download.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.videoFramePercent
import com.cw.remote.download.app.R
import com.cw.remote.download.app.base.BaseDialog
import com.cw.remote.download.app.base.dpFromDesign
import com.cw.remote.download.app.base.spFromDesign
import com.cw.remote.download.app.data.AppVersionInfo
import com.cw.remote.download.app.data.FileListItem
import com.cw.remote.download.app.data.FileType
import com.cw.remote.download.app.data.MainUiState
import com.cw.remote.download.app.data.SortBy
import com.cw.remote.download.app.data.UpdateState
import com.cw.remote.download.app.server.MainService
import com.cw.remote.download.app.ui.theme.ColorA9A9A9
import com.cw.remote.download.app.ui.theme.RemoteDownloadTheme
import com.cw.remote.download.app.ui.theme.compactTextStyle
import com.cw.remote.download.app.util.QrCodeUtil
import com.dylanc.longan.isWifiConnected
import com.dylanc.longan.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

class MainComposeActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    private val legacyStoragePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.values.any { !it }) {
                toast("拒绝文件管理权限,程序无法正常使用")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        startService(Intent(this, MainService::class.java))

        setContent {
            RemoteDownloadTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val updateState by viewModel.updateState.collectAsStateWithLifecycle()
                val sortBy by viewModel.currentSortBy.collectAsStateWithLifecycle()
                var selectedQrPath by remember { mutableStateOf<String?>(null) }
                var previewImagePath by remember { mutableStateOf<String?>(null) }
                var playingVideoPath by remember { mutableStateOf<String?>(null) }
                // 待应用的滚动位置：(目标目录路径, index, offset)
                var pendingScroll by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }

                var showPermissionDialog by rememberSaveable {
                    mutableStateOf(!hasStoragePermission())
                }
                var downloadMinimized by rememberSaveable { mutableStateOf(false) }
                val isDownloading = updateState is UpdateState.Downloading
                LaunchedEffect(isDownloading) {
                    if (!isDownloading) downloadMinimized = false
                }

                LaunchedEffect(Unit) {
                    viewModel.checkUpdate()
                }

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
                        sortBy = sortBy,
                        onBack = {
                            if (uiState.rootPath.isEmpty()) {
                                finish()
                            } else {
                                navigateUp(uiState) { pendingScroll = it }
                            }
                        },
                        onItemClick = { item ->
                            when (item.fileType) {
                                FileType.VIDEO -> playingVideoPath = item.path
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
                        },
                        onSorterClick = {
                            viewModel.changeSortBy()
                        }
                    )

                    // 视频播放全屏覆盖在列表之上
                    playingVideoPath?.let { path ->
                        PlayVideo(
                            videoPath = path,
                            onDismiss = { playingVideoPath = null }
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

                when (val state = updateState) {
                    UpdateState.Idle, UpdateState.Dismissed -> {}

                    is UpdateState.Available -> {
                        UpdateDialog(
                            info = state.info,
                            onUpdate = { viewModel.startUpdate(state.info) },
                            onDismiss = { viewModel.dismissUpdate(state.info) },
                        )
                    }

                    is UpdateState.Error -> {
                        UpdateDialog(
                            info = state.info,
                            isErrorRetry = true,
                            errorMessage = state.message,
                            onUpdate = { viewModel.startUpdate(state.info) },
                            onDismiss = { viewModel.dismissUpdate(state.info) },
                        )
                    }

                    is UpdateState.Downloading -> {
                        if (!downloadMinimized) {
                            DownloadingDialog(
                                downloading = state,
                                onDismiss = { viewModel.cancelDownload() },
                                onBackgroundDownload = {
                                    downloadMinimized = true
                                }
                            )
                        }
                    }

                    is UpdateState.ReadyToInstall -> {
                        InstallDialog(
                            ready = state,
                            onInstall = { installApk(state.apkFile) },
                            onDismiss = { viewModel.dismissUpdate(state.info) },
                        )
                    }
                }

                if (showPermissionDialog) {
                    PermissionRequestDialog(
                        permissionName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            "所有文件访问权限"
                        } else {
                            "存储空间读写权限"
                        },
                        onConfirm = {
                            showPermissionDialog = false
                            requestStoragePermission()
                        },
                        onDismiss = {
                            showPermissionDialog = false
                            toast("拒绝文件管理权限,程序无法正常使用")
                        }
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

    private fun installApk(apkFile: File) {
        if (!apkFile.exists()) {
            toast("安装包不存在，请重新下载")
            return
        }
        // Android 8+ 需要「安装未知应用」权限，未授权时引导用户去系统设置
        if (!packageManager.canRequestPackageInstalls()) {
            toast("请允许本应用安装未知应用后重试")
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:$packageName".toUri()
                    )
                )
            } catch (e: Exception) {
                Log.w("MainComposeActivity", "open install permission settings failed", e)
            }
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.w("MainComposeActivity", "install apk failed", e)
            toast("无法启动安装器")
        }
    }

    private fun hasStoragePermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

    // 用户确认弹窗后才真正发起权限申请
    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ 的「所有文件访问权限」是特殊权限，无法通过运行时弹窗申请，只能跳系统设置
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        "package:$packageName".toUri()
                    )
                )
            } catch (e: Exception) {
                Log.w("MainComposeActivity", "open all files access settings failed", e)
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (e2: Exception) {
                    Log.w("MainComposeActivity", "open all files access settings failed", e2)
                }
            }
        } else {
            legacyStoragePermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                )
            )
        }
    }
}

@Composable
fun FileListScreen(
    uiState: MainUiState,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    sortBy: SortBy,
    onBack: () -> Unit,
    onItemClick: (FileListItem) -> Unit,
    onItemLongClick: (FileListItem) -> Unit,
    onNavigateUpClick: () -> Unit,
    onSorterClick: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()

    // 物理返回键处理
    BackHandler(enabled = true, onBack = onBack)

    Scaffold(
        modifier = modifier
            .fillMaxSize(),
//        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        // 这个是控制innerPadding如何计算,这里写什么值,innerPadding就能拿到什么值
        // 给「没有 topBar/bottomBar 的方向」和左右方向提供默认 inset 值，它本身只是一组「系统栏占位高度」
        // （比如 WindowInsets.navigationBars 就是底部导航栏/手势条高度）
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dpFromDesign(), end = 16.dpFromDesign(), bottom = 10.dpFromDesign())
                    // statusBarsPadding在同一条祖先→后代路径上，同一类 inset 只会生效一次；因为消费是按子树向下传播的（不是全局状态），所以不同分支、兄弟节点可以各自用。
                    .statusBarsPadding()
            ) {
                Row {
                    Text(
                        text = "文件下载",
                        fontSize = 20.spFromDesign(),
                        lineHeight = 20.spFromDesign(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (uiState.currentPath.isNotEmpty()) {
                        Text(
                            text = "(↩︎返回上一级)",
                            fontSize = 15.spFromDesign(),
                            lineHeight = 15.spFromDesign(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(bottom = 2.dpFromDesign())
                                .align(Alignment.Bottom)
                                .clickable {
                                    onNavigateUpClick.invoke()
                                }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dpFromDesign()))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(
                        text = uiState.currentPath.ifEmpty { "根目录 / 存储设备" },
                        fontSize = 14.spFromDesign(),
                        lineHeight = 14.spFromDesign(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1F)
                    )
                    Row(modifier = Modifier.clickable {
                        onSorterClick.invoke()
                    }) {
                        Image(
                            painter = when (sortBy) {
                                SortBy.BY_NAME_ASC -> painterResource(R.drawable.icon_sort_by_name)
                                SortBy.BY_TIME_DESC -> painterResource(R.drawable.icon_sort_by_time)
                            },
                            contentDescription = null,
                            modifier = Modifier.size(17.dpFromDesign())
                        )
                        Spacer(modifier = Modifier.height(10.dpFromDesign()))
                        Text(
                            text = when (sortBy) {
                                SortBy.BY_NAME_ASC -> "按名称排序"
                                SortBy.BY_TIME_DESC -> "按时间排序"
                            },
                            fontSize = 14.spFromDesign(),
                            lineHeight = 14.spFromDesign(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    // 点击平滑滚动回列表顶部
                    coroutineScope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                shape = CircleShape, // 关键：从默认的圆角矩形改成正圆形
                containerColor = Color.White, // 浅色背景衬托纯黑图标，立体感最明显
                modifier = Modifier.size(45.dpFromDesign())
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.icon_back_to_top),
                    contentDescription = "回到顶部",
                    modifier = Modifier.size(21.dpFromDesign()),
                    tint = Color.Black
                )
            }

        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                // 给子组件的标记,某些padding已经被消费过,不用再处理,就算加了没用
                // 比如statusBarsPadding()和navigationBarsPadding()
                // 也包括子组件直接读取 WindowInsets.navigationBars、嵌套 Scaffold(contentWindowInsets = ...)、
                // LazyColumn(contentPadding = WindowInsets...) 等所有向下查询 inset 的地方——「已经由父级的 padding 处理过，子级不要再加一遍」
                .consumeWindowInsets(innerPadding)
                .fillMaxSize()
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
                imageLoader = context.imageLoader, // ImageLoaderFactory 提供的全局 ImageLoader（含 VideoFrameDecoder）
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
            imageLoader = context.imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun PermissionRequestDialog(
    modifier: Modifier = Modifier,
    permissionName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        )
    ) {
        Card(
            shape = RoundedCornerShape(12.dpFromDesign()),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dpFromDesign())
        ) {
            Column(modifier = Modifier.padding(20.dpFromDesign())) {
                Text(
                    text = "需要文件管理权限",
                    fontSize = 18.spFromDesign(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dpFromDesign()))
                Text(
                    text = "为了正常浏览、预览和分享设备中的文件，需要授予「$permissionName」。",
                    fontSize = 14.spFromDesign(),
                    lineHeight = 20.spFromDesign(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dpFromDesign()))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "取消",
                            fontSize = 15.spFromDesign()
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dpFromDesign()))
                    Button(onClick = onConfirm) {
                        Text(
                            text = "去授权",
                            fontSize = 15.spFromDesign()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateDialog(
    modifier: Modifier = Modifier,
    info: AppVersionInfo,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
    isErrorRetry: Boolean = false,
    errorMessage: String? = null,
) {
    val forceUpdate = info.forceUpdate
    BaseDialog(
        modifier = modifier,
        dismissOnBackPress = !forceUpdate,
        dismissOnClickOutside = !forceUpdate,
        onDismiss = { if (!forceUpdate) onDismiss() },
    ) {
        // 强制更新时由弹窗自行消费返回键，避免返回事件穿透到 Activity 导致退出
        if (forceUpdate) {
            BackHandler(enabled = true) {}
        }
        Column(modifier = Modifier.padding(20.dpFromDesign())) {
            Text(
                text = "发现新版本 v${info.versionName}",
                fontSize = 18.spFromDesign(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dpFromDesign()))
            Text(
                text = info.updateLog,
                fontSize = 14.spFromDesign(),
                lineHeight = 20.spFromDesign(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dpFromDesign())
                    .verticalScroll(rememberScrollState())
            )
            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dpFromDesign()))
                Text(
                    text = errorMessage,
                    fontSize = 13.spFromDesign(),
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (forceUpdate) {
                Spacer(modifier = Modifier.height(8.dpFromDesign()))
                Text(
                    text = "此版本为强制更新，升级后才能继续使用",
                    fontSize = 12.spFromDesign(),
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(modifier = Modifier.height(20.dpFromDesign()))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!forceUpdate) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "稍后再说",
                            fontSize = 15.spFromDesign()
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dpFromDesign()))
                }
                Button(onClick = onUpdate) {
                    Text(
                        text = if (isErrorRetry) "重试" else "立即更新",
                        fontSize = 15.spFromDesign()
                    )
                }
            }
        }
    }
}

@Composable
fun InstallDialog(
    modifier: Modifier = Modifier,
    ready: UpdateState.ReadyToInstall,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val forceUpdate = ready.info.forceUpdate
    Dialog(
        onDismissRequest = { if (!forceUpdate) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !forceUpdate,
            dismissOnClickOutside = !forceUpdate,
        )
    ) {
        if (forceUpdate) {
            BackHandler(enabled = true) {}
        }
        Card(
            shape = RoundedCornerShape(12.dpFromDesign()),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dpFromDesign())
        ) {
            Column(modifier = Modifier.padding(20.dpFromDesign())) {
                Text(
                    text = "下载完成",
                    fontSize = 18.spFromDesign(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dpFromDesign()))
                Text(
                    text = "新版本 v${ready.info.versionName} 已下载完成，是否立即安装？",
                    fontSize = 14.spFromDesign(),
                    lineHeight = 20.spFromDesign(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dpFromDesign()))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!forceUpdate) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "稍后再说",
                                fontSize = 15.spFromDesign()
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dpFromDesign()))
                    }
                    Button(onClick = onInstall) {
                        Text(
                            text = "立即安装",
                            fontSize = 15.spFromDesign()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadingDialog(
    modifier: Modifier = Modifier,
    downloading: UpdateState.Downloading,
    onDismiss: () -> Unit, onBackgroundDownload: () -> Unit
) {
    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(
            // 不可返回键和空白区域点击取消弹窗,必须是非强制更新状态下,由取消按钮取消下载或者后台下载按钮关闭弹窗
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        )
    ) {
        Card(
            shape = RoundedCornerShape(12.dpFromDesign()),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dpFromDesign())
        ) {
            Column(modifier = Modifier.padding(20.dpFromDesign())) {
                Text(
                    text = "下载新版本",
                    fontSize = 18.spFromDesign(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dpFromDesign()))
                LinearProgressIndicator(
                    progress = { downloading.progress / 100f }, // 注意：必须是 0f ~ 1f 的浮点数，且用大括号包裹
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dpFromDesign())
                        .clip(RoundedCornerShape(4.dpFromDesign())), // 加圆角更美观
                    color = MaterialTheme.colorScheme.primary,        // 已完成进度颜色
                    trackColor = MaterialTheme.colorScheme.surfaceVariant, // 背景轨道颜色
//                    drawStopIndicator = {}     // 传空即可隐藏最右侧的紫色小圆点
                )
                Spacer(modifier = Modifier.height(8.dpFromDesign()))
                Text(
                    text = "正在下载更新... ${downloading.progress}%",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!downloading.info.forceUpdate) {
                    Spacer(modifier = Modifier.height(20.dpFromDesign()))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "取消",
                                fontSize = 15.spFromDesign()
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dpFromDesign()))
                        Button(onClick = onBackgroundDownload) {
                            Text(
                                text = "后台下载",
                                fontSize = 15.spFromDesign()
                            )
                        }
                    }
                }
            }
        }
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
