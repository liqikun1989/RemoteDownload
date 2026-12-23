package com.cw.remote.download.app.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.application
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cw.remote.download.app.AppContainer
import com.cw.remote.download.app.MyApp
import com.cw.remote.download.app.R
import com.cw.remote.download.app.base.BaseViewModel
import com.cw.remote.download.app.data.AppVersionInfo
import com.cw.remote.download.app.data.FileListItem
import com.cw.remote.download.app.data.FileType
import com.cw.remote.download.app.data.MainUiState
import com.cw.remote.download.app.data.SortBy
import com.cw.remote.download.app.data.UpdateState
import com.cw.remote.download.app.net.UpdateRepository
import com.dylanc.longan.appVersionCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainViewModel(
    application: Application,
    private val updateRepository: UpdateRepository,
) : BaseViewModel(application) {

    companion object {
        private const val TAG = "MainViewModel"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MyApp
                MainViewModel(
                    application = app,
                    updateRepository = AppContainer.updateRepository,
                )
            }
        }
    }

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm",
        "m4v", "3gp", "ts", "m3u8", "rmvb", "mpg", "mpeg"
    )
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png")
    private val TEXT_EXTENSIONS = setOf("txt")
    private val FILE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    // 升级流程独立成单独的流，下载进度刷新不会触发文件列表重组
    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()
    private var downloadJob: Job? = null
    private val _currentSortBy = MutableStateFlow(SortBy.BY_NAME_ASC)
    val currentSortBy = _currentSortBy.asStateFlow()

    private val mLastLocationMap = mutableMapOf<String, Pair<Int, Int>>() // 保存各目录的滚动位置 (index, offset)

    init {
        loadRootData()
    }

    // 异步加载根目录（存储设备列表）
    fun loadRootData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val volumes = withContext(Dispatchers.IO) {
                getStorageVolumes(getApplication<Application>())
            }
            _uiState.update {
                it.copy(
                    rootPath = "",
                    currentPath = "",
                    fileList = volumes,
                    isLoading = false
                )
            }
        }
    }

    // 异步打开子目录
    fun openDirectory(path: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val (files, root) = withContext(Dispatchers.IO) {
                val file = File(path)
                val listFiles = file.listFiles()
                val items = sortList(listFiles?.map { f ->
                    buildFileListItem(f)
                })
                val newRootPath = if (_uiState.value.rootPath.isEmpty()) path else _uiState.value.rootPath
                Pair(items, newRootPath)
            }
            _uiState.update {
                it.copy(
                    rootPath = root,
                    currentPath = path,
                    fileList = files,
                    isLoading = false
                )
            }
        }
    }

    // 返回上一级目录
    fun navigateUp(currentPath: String) {
        viewModelScope.launch {
            val file = File(currentPath)
            if (_uiState.value.rootPath == file.path) {
                loadRootData()
            } else {
                file.parentFile?.let { parent ->
                    _uiState.update { it.copy(isLoading = true) }
                    val files = withContext(Dispatchers.IO) {
                        val listFiles = parent.listFiles()
                        sortList(listFiles?.map { f ->
                            buildFileListItem(f)
                        })
                    }
                    _uiState.update {
                        it.copy(
                            currentPath = parent.path,
                            fileList = files,
                            isLoading = false
                        )
                    }
                }
            }
        }
    }

    private fun buildFileListItem(f: File): FileListItem {
        val fileType = detectFileType(f)
        val lastMod = /*if (f.isDirectory) 0L else */f.lastModified()
        return FileListItem(
            icon = iconFor(fileType),
            name = f.name,
            path = f.path,
            isShowPath = false,
            fileType = fileType,
            timeText = if (lastMod > 0L) {
                FILE_TIME_FORMATTER.format(
                    Instant.ofEpochMilli(lastMod).atZone(ZoneId.systemDefault())
                )
            } else "",
            lastModified = lastMod,
        )
    }

    fun saveScrollPosition(path: String, index: Int, offset: Int) {
        mLastLocationMap[path] = Pair(index, offset)
    }

    fun savedScrollPosition(path: String): Pair<Int, Int> =
        mLastLocationMap[path] ?: Pair(0, 0)

    private fun sortList(fileListItem: List<FileListItem>?): List<FileListItem> {
        return fileListItem?.sortedWith { o1, o2 ->
            when (_currentSortBy.value) {
                SortBy.BY_NAME_ASC -> {
                    // 1. 文件夹在前，文件在后
                    if (o1.isDirectory != o2.isDirectory) {
                        if (o1.isDirectory) -1 else 1
                    } else {
                        // 2. 各自内部按名称正序 (A -> Z)
                        o1.name.compareTo(o2.name, ignoreCase = true)
                    }
                }
                SortBy.BY_TIME_DESC -> {
                    // 1. 文件在前，文件夹在后（还原 Win11 降序反转分组的效果）
                    if (o1.isDirectory != o2.isDirectory) {
                        if (!o1.isDirectory) -1 else 1
                    } else {
                        // 2. 各自内部按时间倒序 (新 -> 旧)
                        o2.lastModified.compareTo(o1.lastModified)
                    }
                }
            }
        } ?: emptyList()
    }

    fun detectFileType(file: File): FileType {
        if (file.isDirectory) return FileType.DIRECTORY
        val name = file.name
        // 隐藏文件 或 无扩展名 → 未知
        if (name.startsWith(".") || !name.contains(".")) return FileType.UNKNOWN

        return when (name.substringAfterLast('.').lowercase()) {
            in IMAGE_EXTENSIONS -> FileType.IMAGE
            in VIDEO_EXTENSIONS -> FileType.VIDEO
            in TEXT_EXTENSIONS -> FileType.TEXT
            else -> FileType.UNKNOWN
        }
    }

    fun iconFor(type: FileType): Int = when (type) {
        FileType.DIRECTORY -> R.drawable.icon_folder
        FileType.IMAGE -> R.drawable.icon_pictrue
        FileType.TEXT -> R.drawable.icon_txt_file
        FileType.VIDEO -> R.drawable.icon_video
        FileType.UNKNOWN -> R.drawable.icon_unknown_file
    }

    private fun getStorageVolumes(context: Context): List<FileListItem> {
        val result = mutableListOf<FileListItem>()
        val pathSet = mutableSetOf<String>()

        val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        if (storageManager != null) {
            try {
                val volumes = storageManager.storageVolumes
                for (volume in volumes) {
                    val state = volume.state
                    if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) {
                        continue
                    }

                    val path: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        volume.directory?.absolutePath
                    } else {
                        try {
                            val getPathMethod = volume.javaClass.getMethod("getPath")
                            getPathMethod.invoke(volume) as? String
                        } catch (e: Exception) {
                            null
                        }
                    }

                    if (!path.isNullOrEmpty() && File(path).exists() && !pathSet.contains(path)) {
                        pathSet.add(path)
                        val name = if (volume.isPrimary) {
                            "车机内部存储"
                        } else {
                            volume.getDescription(context) ?: if (path.contains("sdcard1", ignoreCase = true)) "外置SD卡" else "外置存储"
                        }
                        result.add(FileListItem(R.drawable.icon_folder, name, path, isShowPath = true, fileType = FileType.DIRECTORY))
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        val externalFilesDirs = context.getExternalFilesDirs(null)
        externalFilesDirs?.forEachIndexed { index, file ->
            file?.let {
                val appPath = it.absolutePath
                val androidIndex = appPath.indexOf("/Android/")
                val rootPath = if (androidIndex != -1) appPath.substring(0, androidIndex) else appPath
                if (File(rootPath).exists() && !pathSet.contains(rootPath)) {
                    pathSet.add(rootPath)
                    val name = if (index == 0) "车机内部存储" else "外置存储 (${index})"
                    result.add(FileListItem(R.drawable.icon_folder, name, rootPath, isShowPath = true, fileType = FileType.DIRECTORY))
                }
            }
        }

        val bydPossiblePaths = listOf(
            "/storage/sdcard1",
            "/storage/usb_storage",
            "/storage/usbotg"
        )
        bydPossiblePaths.forEach { path ->
            val file = File(path)
            if (file.exists() && file.canRead() && !pathSet.contains(path)) {
                pathSet.add(path)
                val name = if (path.contains("sdcard1")) "外置SD卡" else "外置U盘"
                result.add(FileListItem(R.drawable.icon_folder, name, path, isShowPath = true, fileType = FileType.DIRECTORY))
            }
        }

        if (result.none { !File(it.path).canWrite() }) {
            val defaultInternal = Environment.getExternalStorageDirectory().absolutePath
            if (!pathSet.contains(defaultInternal)) {
                result.add(0, FileListItem(R.drawable.icon_folder, "车机内部存储", defaultInternal, isShowPath = true, fileType = FileType.DIRECTORY))
            }
        }

        return result
    }

    fun checkUpdate() {
        val state = _updateState.value
        if (state !is UpdateState.Idle && state !is UpdateState.Error) return
        load(onError = { e ->
            Log.w(TAG, "checkUpdate failed", e)
        }) {
            val appVersionInfo = updateRepository.checkUpdate()
            if (appVersionCode < appVersionInfo.versionCode) {
                _updateState.update { UpdateState.Available(appVersionInfo) }
            } else {
                _updateState.update { UpdateState.Dismissed }
            }
        }
    }

    fun dismissUpdate(appVersionInfo: AppVersionInfo) {
        if (!appVersionInfo.forceUpdate) {
            _updateState.update { UpdateState.Dismissed }
        }
    }

    fun startUpdate(appVersionInfo: AppVersionInfo) {
        // 只允许从「发现新版本」或「下载失败」进入，防止快速重复点击启动多个下载协程
        val state = _updateState.value
        if (state !is UpdateState.Available && state !is UpdateState.Error) return
        downloadJob?.cancel()
        downloadJob = load(onError = { e ->
            Log.w(TAG, "downloadApk failed", e)
            _updateState.update { UpdateState.Error("下载失败，请检查网络后重试", appVersionInfo) }
        }) {
            val dir = application.externalCacheDir ?: application.cacheDir
            val safeVersion = appVersionInfo.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(dir, "RemoteDownload_v${safeVersion}.apk")
            updateRepository.downloadApk(appVersionInfo, targetFile).collect { newState ->
                _updateState.update { newState }
            }
        }
    }

    fun cancelDownload() {
        val state = _updateState.value
        if (state !is UpdateState.Downloading || state.info.forceUpdate) return
        downloadJob?.cancel()
        downloadJob = null
        _updateState.update { UpdateState.Dismissed }
    }

    fun changeSortBy() {
        _currentSortBy.value = when (_currentSortBy.value) {
            SortBy.BY_TIME_DESC -> SortBy.BY_NAME_ASC
            SortBy.BY_NAME_ASC -> SortBy.BY_TIME_DESC
        }
        _uiState.update { currentState ->
            currentState.copy(
                fileList = sortList(currentState.fileList)
            )
        }
    }
}
