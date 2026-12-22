package com.cw.remote.download.app.base

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

abstract class BaseViewModel(application: Application) : AndroidViewModel(application) {

    fun load(
        onError: (e: Throwable) -> Unit = {},
        onComplete: () -> Unit = {},
        block: suspend CoroutineScope.() -> Unit,
    ): Job {
        return viewModelScope.launch(CoroutineExceptionHandler { _, e ->
            e.printStackTrace()
            onError(e)
        }) {
            try {
                block.invoke(this)
            } finally {
                onComplete()
            }
        }
    }
}