package com.mobilerpgpack.phone.utils

import android.content.Context
import com.mobilerpgpack.phone.main.KoinModulesProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class AssetExtractor : IAssetExtractor, KoinComponent {
    private val preferencesStorage: PreferencesStorage by inject()
    private val context: Context by inject()
    private val userFolder: File by inject(named(KoinModulesProvider.ROOT_USER_DIRECTORY_KEY))
    @Volatile
    private var assetsCopying = false
    @Volatile
    private var _assetsCopied = true

    override val assetsCopied get() = _assetsCopied
    override val assetsStartedCopyListeners = MulticastAction()
    override val assetsFinishCopyListeners = MulticastAction()

    override fun clearSubscribers() {
        assetsStartedCopyListeners.clear()
        assetsFinishCopyListeners.clear()
    }

    // One copy at a time: a second start of it (the main activity made again while the first one copies, its view
    // model new: loadAllAssets again) wrote the same files from two threads at once. The second one waits, then
    // finds them copied (the saved state is set before the first one ends) unless it was forced.
    private val copyMutex = Mutex()

    override suspend fun copyAssetsContentToInternalStorage(copyForced: Boolean) = copyMutex.withLock {
        copyAssetsContentToInternalStorageLocked(copyForced)
    }

    private suspend fun copyAssetsContentToInternalStorageLocked(copyForced: Boolean) {
        // decided on the saved state: before the preferences are loaded these are the defaults (not copied,
        // version 0), and the wait for them came only after the decision
        waitUntil { !preferencesStorage.prefsWasLoaded }
        val needToCopyAssets = copyForced || !preferencesStorage.allAssetsCopied.value!! ||
                preferencesStorage.assetsCurrentVersion.value != ASSETS_CURRENT_VERSION
        if (!needToCopyAssets) {
            return
        }
        assetsCopying = true
        _assetsCopied = false
        userFolder.apply {
            mkdirs()
            withContext(Dispatchers.Main) { assetsStartedCopyListeners.invoke() }
            var copied = false
            try {
                copied = copyAssetsFolderToInternalStorage(GAME_FILES_ASSETS_FOLDER, this)
            } finally {
                withContext(Dispatchers.Main) {
                    // marked done only when all of it was copied: a copy that failed half way (a full storage)
                    // was marked complete, and never copied again
                    if (copied) {
                        preferencesStorage.setBooleanValueAsync(preferencesStorage.allAssetsCopiedPrefsKey, true)
                        preferencesStorage.setIntValueAsync(preferencesStorage.assetsCurrentVersionPrefsKey, ASSETS_CURRENT_VERSION)
                    }
                    assetsFinishCopyListeners.invoke()
                }
                _assetsCopied = true
                assetsCopying = false
            }
        }
    }

    // false when something could not be copied
    private fun copyAssetsFolderToInternalStorage(assetsFolder: String, destFolder: File) : Boolean {
        val assetManager = context.assets
        var allCopied = true
        try {
            val files = assetManager.list(assetsFolder)
            if (files != null) {
                if (!destFolder.exists()) {
                    destFolder.mkdirs()
                }
                for (filename in files) {
                    val assetPath =
                        if (assetsFolder.isEmpty()) filename else "$assetsFolder/$filename"
                    val outFile = File(destFolder, filename)

                    val subFiles = assetManager.list(assetPath)
                    if (subFiles != null && subFiles.isNotEmpty()) {
                        if (!copyAssetsFolderToInternalStorage(assetPath, outFile)) {
                            allCopied = false
                        }
                    } else {
                        assetManager.open(assetPath).use { inputStream ->
                            FileOutputStream(outFile).use { outputStream ->
                                inputStream.copyTo(outputStream)
                            }
                        }
                    }
                }
            }
        } catch (e: IOException) {
            e.printStackTrace()
            allCopied = false
        }
        return allCopied
    }

    private companion object {
        private const val GAME_FILES_ASSETS_FOLDER = "game_files"
        private const val ASSETS_CURRENT_VERSION = 63
    }
}