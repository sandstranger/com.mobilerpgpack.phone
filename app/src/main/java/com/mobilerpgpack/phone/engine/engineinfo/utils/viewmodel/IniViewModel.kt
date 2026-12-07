package com.mobilerpgpack.phone.engine.engineinfo.utils.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.mobilerpgpack.phone.utils.IAssetExtractor
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

abstract class IniViewModel : ViewModel(), KoinComponent {

    private val assetsExtractor : IAssetExtractor = get()

    private val iniFilesLoaded = MutableLiveData(false)

    private var wasInitialized = false

    // kept to be removed again: the extractor is a single for the process and kept calling every view model it had
    private val onAssetsStartedCopy: () -> Unit = { unloadIniFiles() }
    private val onAssetsFinishCopy: () -> Unit = { reloadIniFiles() }

    val showView get() : LiveData<Boolean> = iniFilesLoaded

    fun initialize() {
        if (wasInitialized){
            return
        }
        wasInitialized = true

        if (assetsExtractor.assetsCopied){
            reloadIniFiles()
        }

        assetsExtractor.assetsStartedCopyListeners += onAssetsStartedCopy
        assetsExtractor.assetsFinishCopyListeners += onAssetsFinishCopy
    }

    override fun onCleared() {
        assetsExtractor.assetsStartedCopyListeners -= onAssetsStartedCopy
        assetsExtractor.assetsFinishCopyListeners -= onAssetsFinishCopy
        super.onCleared()
    }

    protected open fun unloadIniFiles(){
        iniFilesLoaded.value = false
    }

    protected open fun reloadIniFiles (){
        iniFilesLoaded.value = true
    }
}