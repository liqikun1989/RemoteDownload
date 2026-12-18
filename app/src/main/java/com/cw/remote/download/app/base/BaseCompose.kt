package com.cw.remote.download.app.base

import android.content.res.Resources
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun Int.dpFromDesign(): Dp {
    return (this * scale).dp
}

fun Float.dpFromDesign(): Dp {
    return (this * scale).dp
}

fun Int.spFromDesign(): TextUnit {
    return (this * scale).sp
}

// 1. 获取当前屏幕的实际宽度（单位：dp）
val screenWidthDp: Float = Resources.getSystem().displayMetrics.run {
    if (density > 0) minOf(widthPixels, heightPixels) / density else 540F
}

// 2. 360dp是设计尺寸,蓝湖也需要跟这个尺寸相同
val scale: Float = screenWidthDp / 540F