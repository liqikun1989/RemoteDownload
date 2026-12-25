package com.lqk.core.ui.base

import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

fun Int.dpFromDesign(): Dp {
    return (this * scale).dp
}

fun Float.dpFromDesign(): Dp {
    return (this * scale).dp
}

fun Int.spFromDesign(): TextUnit {
    return (this * scale).sp
}

/**
 * 当前屏幕的实际逻辑宽度（dp）
 * 使用 get() 动态获取，确保手机/车机旋转横竖屏时能实时拿到最新宽度
 */
val screenWidthDp: Float
    get() = Resources.getSystem().displayMetrics.run {
        if (density > 0) {
            widthPixels / density
        } else {
            if (widthPixels > heightPixels) 960F else 480F
        }
    }

/**
 * 动态缩放比例：
 * - 横屏（widthPixels > heightPixels）：按车机/蓝湖横屏设计稿基准 960F 计算
 * - 竖屏（widthPixels <= heightPixels）：按手机/窄屏基准 480F 计算，防止手机竖屏下 UI 过小
 */
val scale: Float
    get() = Resources.getSystem().displayMetrics.run {
        val isLandscape = widthPixels > heightPixels
        val designBaseWidth = if (isLandscape) 960F else 480F
        screenWidthDp / designBaseWidth
    }

@Composable
fun BaseDialog(
    dismissOnBackPress: Boolean,
    dismissOnClickOutside: Boolean,
    onDismiss: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = { onDismiss.invoke() },
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false // 解除系统默认的窄窗口限制，把宽度控制权完全交给你的 Card
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 点击 Card 外部的透明区域时触发关闭（模拟原生 Dialog 行为）
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(12.dpFromDesign()),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .padding(horizontal = 24.dpFromDesign())
                    .widthIn(max = 420.dpFromDesign())// 限制最大宽度：横屏车机/平板上固定为 420.dpFromDesign()，不会太窄也不会太宽
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                content()
            }
        }
    }
}