package com.lqk.core.update

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lqk.core.ui.base.BaseDialog
import com.lqk.core.ui.base.dpFromDesign
import com.lqk.core.ui.base.spFromDesign
import com.lqk.core.update.data.UpdateState

@Composable
fun UpdateDialog(
    updateManager: UpdateManager,
) {
    val updateState by updateManager.updateState.collectAsStateWithLifecycle()
    var downloadMinimized by rememberSaveable { mutableStateOf(false) }
    val isDownloading = updateState is UpdateState.Downloading

    LaunchedEffect(Unit) {
        // 启动静默检查
        updateManager.checkUpdate()
    }

    LaunchedEffect(isDownloading) {
        if (!isDownloading) downloadMinimized = false
    }
    // downloadMinimized 只控制「下载中」是否隐藏进度弹窗；
    // 下载完成（ReadyToInstall）无论是否最小化都统一弹出确认弹窗
    val dialogState = when (val state = updateState) {
        UpdateState.Idle, UpdateState.Dismissed -> null

        is UpdateState.Downloading -> state.takeIf { !downloadMinimized }
        is UpdateState.Available,
        is UpdateState.DownloadError,
        is UpdateState.ReadyToInstall -> state

        is UpdateState.CheckFailed -> null
    }
    val dialogInfo = dialogState?.info
    if (dialogState != null && dialogInfo != null) {
        val forceUpdate = dialogInfo.forceUpdate
        // 只有「发现新版本 / 下载失败」在非强制更新状态下允许返回键或点击外部关闭；下载中、待安装一律不可 dismiss
        val dismissable = !forceUpdate &&
                (dialogState is UpdateState.Available || dialogState is UpdateState.DownloadError)
        val readyToInstall = dialogState as? UpdateState.ReadyToInstall
        BaseDialog(
            dismissOnBackPress = dismissable,
            dismissOnClickOutside = dismissable,
            onDismiss = { if (dismissable) updateManager.dismissUpdate(dialogInfo) },
        ) {
            UpdateDialogContent(
                updateState = dialogState,
                onLaterRemind = { updateManager.dismissUpdate(dialogInfo) },
                onUpdate = { updateManager.startUpdate(dialogInfo) },
                onCancel = { updateManager.cancelDownload() },
                onBackgroundDownload = { downloadMinimized = true },
                onInstall = { readyToInstall?.let { updateManager.installApk(it.apkFile) } }
            )
        }
    }
}

@Composable
fun UpdateDialogContent(
    updateState: UpdateState,
    onLaterRemind: () -> Unit = {},
    onUpdate: () -> Unit = {},
    onCancel: () -> Unit = {},
    onBackgroundDownload: () -> Unit = {},
    onInstall: () -> Unit = {},
) {
    val forceUpdate = updateState.info?.forceUpdate ?: false
    // 强制更新时由弹窗自行消费返回键，避免返回事件穿透到 Activity 导致退出
    if (forceUpdate) {
        BackHandler(enabled = true) {}
    }
    Column(modifier = Modifier.padding(20.dpFromDesign())) {
        Text(
            text = "发现新版本 v${updateState.info?.versionName}",
            fontSize = 18.spFromDesign(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(12.dpFromDesign()))
        Text(
            text = updateState.info?.updateLog ?: "",
            fontSize = 14.spFromDesign(),
            lineHeight = 20.spFromDesign(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 200.dpFromDesign())
                .verticalScroll(rememberScrollState())
        )
        if (forceUpdate) {
            Spacer(modifier = Modifier.height(8.dpFromDesign()))
            Text(
                text = "此版本为强制更新，升级后才能继续使用",
                fontSize = 12.spFromDesign(),
                color = MaterialTheme.colorScheme.error
            )
        }

        var lastProgress by remember { mutableIntStateOf(0) }
        when (updateState) {
            is UpdateState.Downloading -> lastProgress = updateState.progress
            is UpdateState.ReadyToInstall -> lastProgress = 100
            else -> Unit
        }
        AnimatedVisibility(
            visible = updateState is UpdateState.Downloading || updateState is UpdateState.ReadyToInstall,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top
            ) + fadeIn(animationSpec = tween(durationMillis = 300)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top
            ) + fadeOut(animationSpec = tween(durationMillis = 250))
        ) {
            Column {
                Spacer(modifier = Modifier.height(15.dpFromDesign()))
                LinearProgressIndicator(
                    progress = { lastProgress / 100f }, // 注意：必须是 0f ~ 1f 的浮点数，且用大括号包裹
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
                    text = if (updateState is UpdateState.Downloading) "正在下载更新... ${lastProgress}%" else "下载完成",
                    fontSize = 14.spFromDesign()
                )
            }
        }

        when (updateState) {
            UpdateState.Idle -> {}

            is UpdateState.Available -> {
                UpdateDialogBtn(
                    "稍后再说", "立即更新", forceUpdate,
                    onLeftBtnClick = onLaterRemind, onRightBtnClick = onUpdate
                )
            }

            UpdateState.Dismissed -> {}
            is UpdateState.Downloading -> {
                UpdateDialogBtn(
                    "取消", "后台下载", forceUpdate,
                    onLeftBtnClick = onCancel, onRightBtnClick = onBackgroundDownload
                )
            }

            is UpdateState.DownloadError -> {
                Spacer(modifier = Modifier.height(15.dpFromDesign()))
                Text(
                    text = updateState.message,
                    fontSize = 13.spFromDesign(),
                    color = MaterialTheme.colorScheme.error
                )
                UpdateDialogBtn(
                    "取消", "重试", forceUpdate,
                    onLeftBtnClick = onLaterRemind, onRightBtnClick = onUpdate
                )
            }

            is UpdateState.ReadyToInstall -> {
                UpdateDialogBtn(
                    "稍后再说", "立即安装", forceUpdate,
                    onLeftBtnClick = onLaterRemind, onRightBtnClick = onInstall
                )
            }

            is UpdateState.CheckFailed -> {}
        }
    }
}

@Composable
fun UpdateDialogBtn(
    leftText: String,
    rightText: String,
    forceUpdate: Boolean,
    onLeftBtnClick: () -> Unit,
    onRightBtnClick: () -> Unit,
) {
    Spacer(modifier = Modifier.height(15.dpFromDesign()))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!forceUpdate) {
            TextButton(onClick = onLeftBtnClick) {
                Text(
                    text = leftText,
                    fontSize = 15.spFromDesign()
                )
            }
            Spacer(modifier = Modifier.width(8.dpFromDesign()))
        }
        Button(onClick = onRightBtnClick) {
            Text(
                text = rightText,
                fontSize = 15.spFromDesign()
            )
        }
    }
}