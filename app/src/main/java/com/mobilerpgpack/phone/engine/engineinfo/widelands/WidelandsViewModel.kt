package com.mobilerpgpack.phone.engine.engineinfo.widelands

import android.content.Context
import android.util.Log
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.mobilerpgpack.phone.engine.engineinfo.widelands.WidelandsEngineInfo.Companion.WIDELANDS_FILES_CONTENT_CURRENT_VERSION
import com.mobilerpgpack.phone.main.KoinModulesProvider
import com.mobilerpgpack.phone.main.RESOURCES_DOWNLOADER_ID
import com.mobilerpgpack.phone.net.IDriveDownloader
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.isWifiConnected
import com.mobilerpgpack.phone.utils.unzipArchive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class WidelandsViewModel : ViewModel(), KoinComponent {
    private val context : Context by inject()
    private val scope : CoroutineScope by inject (
        named(KoinModulesProvider.BACKGROUND_THREAD_COROUTINE_KEY))
    private val engineInfo : WidelandsEngineInfo by inject()
    private val prefsStorage : PreferencesStorage by inject()
    private val downloader : IDriveDownloader by inject { parametersOf(RESOURCES_DOWNLOADER_ID) }
    private val zipFile : File by inject { parametersOf("data.zip") }
    private val allowDownloading get() = prefsStorage.allowWidelandsDownloadsOverMobile.value!! || context.isWifiConnected()
    private var downloadJob: Job? = null
    val downloadProgress = MutableLiveData("")
    val isLoading = MutableLiveData(false)

    init {
        if (WIDELANDS_FILES_CONTENT_CURRENT_VERSION != prefsStorage.widelandsFilesContentVersion.value!! ||
            !engineInfo.widelandsDataFolder.exists()){
            prefsStorage.setBooleanValue(prefsStorage.widelandsFilesContentDownloadedPrefsKey, false)
        }
    }

    fun startDownload() {
        if (isLoading.value!! || !allowDownloading) {
            return
        }
        isLoading.value = true
        // downloadJob is the UI thread's only (its end is handled there too). A job cancelled and still ending
        // (cancellation waits for the download's next read) is waited for: both wrote data.zip, and the
        // cancelled one deleted it under the new one at its end
        if (downloadJob?.isActive != true) {
            val previousJob = downloadJob
            downloadJob = scope.launch {
                val job = coroutineContext[Job]
                try {
                    previousJob?.join()
                    downloadProgress.postValue("")
                    downloader.download(ZIP_FILE_ID, zipFile){
                        downloadProgress.postValue(it)
                    }
                    if(unzipArchive(zipFile, engineInfo.widelandsRootFolder.absolutePath,
                        ZIP_FILE_SHA256)) {
                        withContext(Dispatchers.Main) {
                            prefsStorage.setIntValue(
                                prefsStorage.widelandsFilesContentVersionPrefsKey,
                                WIDELANDS_FILES_CONTENT_CURRENT_VERSION
                            )
                            prefsStorage.setBooleanValue(
                                prefsStorage.widelandsFilesContentDownloadedPrefsKey,
                                true
                            )
                        }
                    }
                }
                catch (e: CancellationException) {
                    throw e
                }
                // the network gone mid-download (or a full storage while unpacking) threw out of the launch:
                // the app crashed. Nothing is marked downloaded, the download can be started again
                catch (e: Exception) {
                    Log.e(TAG, "Widelands data download failed", e)
                    zipFile.delete()
                }
                finally {
                    // only this job's own state: a cancelled one ending late cleared the next one's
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
    }

    // The screen gone (the activity finished): its download ends with it. It went on in the app's background scope,
    // and the next screen's view model, knowing nothing of it, started another one into the same data.zip.
    override fun onCleared() {
        cancelDownload()
        super.onCleared()
    }

    private companion object {
        const val TAG = "WidelandsDownload"
        const val ZIP_FILE_ID = "1lrYm6t6bf6kpavxaEZUBbWOOezuYpKl7"
        const val ZIP_FILE_SHA256 = "9ca3d79b0560ecee7b361b76d431567f23f6366126aeb52398273da4719a57ab"
    }
}