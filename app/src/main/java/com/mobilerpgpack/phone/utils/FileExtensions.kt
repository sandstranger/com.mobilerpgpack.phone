package com.mobilerpgpack.phone.utils

import android.util.Log
import java.io.File
import java.io.IOException

private val fileWriteLock = Any()

// The text goes into a file beside this one, which then takes its place. The file used to be deleted first and
// written afterwards, so a write cut short (the app killed, a full storage) left it missing or half written, and a
// mods model read back from it was reset. One write at a time, since they share the temporary file name.
// A storage that cannot be written at all is logged: the callers save from value-change callbacks on the main
// thread, where the exception crashed the app.
fun File.writeTextSafely (textToWrite : String){
    synchronized(fileWriteLock) {
        parentFile?.mkdirs()
        val tempFile = File(parentFile, "$name.tmp")
        try {
            tempFile.writeText(textToWrite)
            if (tempFile.renameTo(this)) {
                return
            }
        } catch (_: IOException) {
        }
        // no temporary file could be made there: written in place, as before
        tempFile.delete()
        try {
            writeText(textToWrite)
        } catch (e: IOException) {
            Log.e("writeTextSafely", "Could not write $this: $e")
        }
    }
}