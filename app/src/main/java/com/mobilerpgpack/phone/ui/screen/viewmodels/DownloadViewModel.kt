package com.mobilerpgpack.phone.ui.screen.viewmodels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.mobilerpgpack.phone.main.KoinModulesProvider
import com.mobilerpgpack.phone.translator.ITranslationModelsDownloader
import com.mobilerpgpack.phone.utils.IAssetExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import org.koin.core.qualifier.named

class DownloadViewModel : ViewModel(), KoinComponent {
    private val scope : CoroutineScope by inject (
        named(KoinModulesProvider.BACKGROUND_THREAD_COROUTINE_KEY))
    private val assetsExtractor : IAssetExtractor by inject ()
    private val translationModelsDownloader : ITranslationModelsDownloader = get()
    private var currentTranslationModelType : String? = null
    private var downloadJob: Job? = null
    val isLoading = MutableLiveData(false)
    val downloadProgress = MutableLiveData("")

    // kept to be removed again: the extractor is a single for the process and called every view model it had
    private val onAssetsStartedCopy: () -> Unit = { cancelDownload() }

    init {
        assetsExtractor.assetsStartedCopyListeners += onAssetsStartedCopy
    }

    // The settings screen gone (the activity finished): its download ends with it. It went on in the app's background
    // scope, and the next screen's view model, knowing nothing of it, started another one into the same file.
    override fun onCleared() {
        assetsExtractor.assetsStartedCopyListeners -= onAssetsStartedCopy
        cancelDownload()
        super.onCleared()
    }

    fun onTranslationTypeChanged(translationModelType : String){
        if (currentTranslationModelType != translationModelType){
            currentTranslationModelType = translationModelType
            cancelDownload()
        }
    }

    fun startDownload() {
        if (isLoading.value!!) return

        isLoading.value = true

        // downloadJob is the UI thread's only (its end is handled there too). A job cancelled and still ending
        // (cancellation waits for the download's next read) is waited for: both wrote the same file
        if (downloadJob?.isActive != true) {
            val previousJob = downloadJob
            downloadJob = scope.launch {
                val job = coroutineContext[Job]
                try {
                    previousJob?.join()
                    downloadProgress.postValue("")
                    translationModelsDownloader.downloadModelIfNeeded { newValue ->
                        downloadProgress.postValue(newValue)
                    }
                }
                finally {
                    // only this job's own state: a cancelled one ending late cleared the next one's (its dialog
                    // closed while it went on, and a third one could start beside it)
                    withContext(NonCancellable + Dispatchers.Main) {
                        if (downloadJob === job) {
                            isLoading.value = false
                        }
                    }
                }
            }
        }
    }

    fun cancelDownload() {
        isLoading.value = false
        // kept: the next download waits for it to end
        downloadJob?.cancel()
        translationModelsDownloader.cancelDownloadModel()
    }
}