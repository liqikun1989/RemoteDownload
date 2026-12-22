package com.cw.remote.download.app.data

data class MainUiState(
    val rootPath: String = "",
    val currentPath: String = "",
    val fileList: List<FileListItem> = emptyList(),
    val isLoading: Boolean = false,
    val updateState: UpdateState = UpdateState.Idle,
)
