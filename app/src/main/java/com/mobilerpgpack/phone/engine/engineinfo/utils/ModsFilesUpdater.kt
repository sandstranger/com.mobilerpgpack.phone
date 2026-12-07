package com.mobilerpgpack.phone.engine.engineinfo.utils

import java.io.File

class ModsFilesUpdater private constructor(private val modsModel: ModsModel){
    private fun updateFilesInModsFolder(){
        modsModel.apply {
            // the values, not their LiveData: the model is made by whichever thread asks for it first, and set
            // there the LiveData are published later (their !! threw at a fresh install)
            if (pathToModsFolder.value.isNullOrEmpty() || enableModsAutoUpdateInFolder.value != true){
                return
            }

            var newFoundedModsCount = 0

            getModsFromModsFolder()?.let {
                it.forEach { file ->
                    if (!mods.any{mod -> mod.pathToMod.value == file.absolutePath}){
                        val mod = Mod()
                        mod.pathToMod.value = file.absolutePath
                        mods +=mod
                        ++newFoundedModsCount
                    }
                }

                if (newFoundedModsCount >0){
                    modsCount +=newFoundedModsCount
                    save()
                    updateComposeModsList()
                }
            }
        }
    }

    private fun findFilesInModsFolder(){
        modsModel.apply {
            if (pathToModsFolder.value.isNullOrEmpty()){
                return
            }

            getModsFromModsFolder()?.let {
                mods.clear()

                it.forEach { file ->
                    val mod = Mod()
                    mod.pathToMod.value = file.absolutePath
                    mods +=mod
                }
                modsCount = it.count()
                updateComposeModsList()
                save()
            }
        }
    }

    private fun removeNotExistingMods(){
        modsModel.apply {
            val modsToRemove = mutableSetOf<Mod>()

            mods.forEach {
                val pathToMod = it.pathToMod.value
                if (!pathToMod.isNullOrEmpty() && !File(pathToMod).exists()){
                    modsToRemove += it
                }
            }

            mods.removeAll(modsToRemove)
            modsCount -= modsToRemove.count()

            if (modsToRemove.count() >0){
                save()
                updateComposeModsList()
            }
        }
    }

    private fun getModsFromModsFolder () = modsModel.pathToModsFolder.value.let { folder ->
        if (folder.isNullOrEmpty()) null else File(folder).listFiles()?.filter { file -> file.isMod }?.toList()
    }

    // any case of the extension: a mixed one (.Wad, .Pk3) was not found in the folder, though the file picker took it
    private val File.isMod get() = this.isFile &&
            modsModel.allowedModsExtensions.any { it.equals(this.extension, ignoreCase = true) }

    companion object{
        @Suppress("UNCHECKED_CAST")
        fun <T> ModsModel.updateFiles(): T where T : ModsModel {
            return ModsFilesUpdater(this).let { filesUpdater ->
                pathToModsFolder.initialize("") {
                    filesUpdater.findFilesInModsFolder()
                    this.save()
                }
                filesUpdater.removeNotExistingMods()
                filesUpdater.updateFilesInModsFolder()
                this as T
            }
        }
    }
}
