package com.cw.remote.download.app.data

enum class FileType { DIRECTORY, IMAGE, TEXT, VIDEO, UNKNOWN }

data class FileListItem(
    var icon: Int,
    var name: String,
    var path: String,
    var isShowPath: Boolean,
    val fileType: FileType,
    var timeText: String = "",
    var lastModified: Long = 0,
) {
    val isVideo: Boolean get() = fileType == FileType.VIDEO
    val isDirectory: Boolean get() = fileType == FileType.DIRECTORY
}
