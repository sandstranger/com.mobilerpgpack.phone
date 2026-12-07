package com.mobilerpgpack.phone.engine.engineinfo.uzdoom

import java.io.File
import java.util.zip.ZipFile

// Selaco on UZDoom: its IWAD (Selaco.ipk3) - its IWADINFO's Config "Selaco" is what makes UZDoom run it as Selaco.
// Told by the file's name, else by its IWADINFO (a zip's: a .wad is no Selaco); the answer for the last path asked
// is kept while the file stays the same.
object SelacoIWad {
    private var lastPath: String? = null
    private var lastModified = 0L
    private var lastLength = 0L
    private var lastResult = false

    @Synchronized
    fun isSelaco(pathToIWad: String?): Boolean {
        if (pathToIWad.isNullOrEmpty()) {
            return false
        }
        val file = File(pathToIWad)
        if (file.name.contains(SELACO, ignoreCase = true)) {
            return true
        }
        if (!file.isFile) {
            return false
        }
        val modified = file.lastModified()
        val length = file.length()
        if (pathToIWad == lastPath && modified == lastModified && length == lastLength) {
            return lastResult
        }
        lastResult = try {
            ZipFile(file).use { zip ->
                zip.entries().asSequence()
                    .firstOrNull { !it.isDirectory && !it.name.contains('/') &&
                            File(it.name).nameWithoutExtension.equals(IWADINFO, ignoreCase = true) }
                    ?.let { entry -> zip.getInputStream(entry).bufferedReader().use { it.readText() } }
                    ?.contains(SELACO, ignoreCase = true) ?: false
            }
        } catch (e: Throwable) {
            false
        }
        lastPath = pathToIWad
        lastModified = modified
        lastLength = length
        return lastResult
    }

    private const val SELACO = "selaco"
    private const val IWADINFO = "iwadinfo"
}
