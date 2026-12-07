package com.mobilerpgpack.phone.engine.engineinfo.utils.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.mobilerpgpack.phone.engine.engineinfo.utils.ModsModel
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File

class ModsExporterViewModel : ViewModel(), KoinComponent {
    private val context : Context by inject ()

    fun importMods(modsModel: ModsModel, pathToFile : String){
        File(pathToFile).let { modsFile ->
            if (modsFile.exists()){
                // a file that cannot be read (no permission for it, gone meanwhile) is not imported, not a crash
                val text = try { modsFile.readText() } catch (_: Exception) { return }
                modsModel.load(text)
            }
        }
    }

    fun exportMods(uri: Uri, text: String): Boolean {
        return try {
            // no stream for the document: nothing was written (it reported success)
            val stream = context.contentResolver.openOutputStream(uri) ?: return false
            stream.use {
                it.write(text.toByteArray(Charsets.UTF_8))
                it.flush()
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}