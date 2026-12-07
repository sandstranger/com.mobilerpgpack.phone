package com.mobilerpgpack.phone.utils.sharesprefs

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.mobilerpgpack.phone.main.KoinModulesProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.qualifier.named
import org.koin.java.KoinJavaComponent.get
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

// The values live in LiveData, set on the main thread. The getters may be called from any thread (an engine's
// storage, a lazy Koin single, is made by whichever thread asks for it first), the setters too.
open class SharedPrefsRepository {
    val prefsWasLoaded get() = _prefsWasLoaded

    suspend fun loadAllEntriesAsync () = SharedPrefsRepository.loadAllEntriesAsync()

    // Its LiveData made with the current value and fed by the string's on the main thread: observeForever only works
    // there (it threw when a storage was made on another thread)
    fun <T : Enum<T>> getEnumValue(key: String, enumClass: Class<T>, defaultValue: T): MutableLiveData<T> {
        val source = loadedEntries.getOrPut(key) { buildSharedPrefsValue(key, defaultValue) }.stringValue

        fun parse(stringValue: String?): T = try {
            if (!stringValue.isNullOrEmpty()) {
                java.lang.Enum.valueOf(enumClass, stringValue)
            } else {
                defaultValue
            }
        } catch (_: Exception) {
            defaultValue
        }

        val result = MutableLiveData(parse(source.value))
        runOnMainThread {
            source.observeForever { stringValue -> result.value = parse(stringValue) }
        }
        return result
    }

    fun <T : Enum<T>> getEnumValue(key: Key<T>, enumClass: Class<T>, defaultValue: T): LiveData<T> =
        getEnumValue(key.name, enumClass, defaultValue)

    fun getStringValue(key: String, defaultValue: String = "") : LiveData<String> =
        loadedEntries.getOrPut(key) { buildSharedPrefsValue(key, defaultValue) }.stringValue

    fun getStringValue(key: Key<String>, defaultValue: String = "") : LiveData<String> =
        getStringValue(key.name, defaultValue)

    fun getIntValue(key: String, defaultValue: Int = 0) : LiveData<Int> =
        loadedEntries.getOrPut(key) { buildSharedPrefsValue(key, defaultValue) }.intValue

    fun getIntValue(key: Key<Int>, defaultValue: Int = 0) : LiveData<Int> = getIntValue(key.name, defaultValue)

    fun getLongValue(key: String, defaultValue: Long = 0L) : LiveData<Long> =
        loadedEntries.getOrPut(key) { buildSharedPrefsValue(key, defaultValue) }.longValue

    fun getLongValue(key: Key<Long>, defaultValue: Long = 0L) : LiveData<Long> = getLongValue(key.name, defaultValue)

    fun getBooleanValue(key: String, defaultValue: Boolean = false) : LiveData<Boolean> =
        loadedEntries.getOrPut(key) { buildSharedPrefsValue(key, defaultValue) }.booleanValue

    fun getBooleanValue(key: Key<Boolean>, defaultValue: Boolean = false) : LiveData<Boolean> =
        getBooleanValue(key.name, defaultValue)

    fun getFloatValue(key: Key<Float>, defaultValue: Float = 0.0f) : LiveData<Float> =
        getFloatValue(key.name, defaultValue)

    fun getFloatValue(key: String, defaultValue: Float = 0.0f) : LiveData<Float> =
        loadedEntries.getOrPut(key) { buildSharedPrefsValue(key, defaultValue) }.floatValue

    fun getDoubleValue(key: Key<Double>, defaultValue: Double = 0.0) : LiveData<Double> =
        getDoubleValue(key.name, defaultValue)

    fun getDoubleValue(key: String, defaultValue: Double = 0.0) : LiveData<Double> =
        loadedEntries.getOrPut(key) { buildSharedPrefsValue(key, defaultValue) }.doubleValue

    fun setStringValue(key: Key<String>, value: String) = setStringValue(key.name, value)

    fun setStringValue(key: String, value: String) = scope.launch { setStringValueAsync(key, value) }

    suspend fun setStringValueAsync(key: Key<String>, value: String) = setStringValueAsync(key.name, value)

    suspend fun setStringValueAsync(key: String, value: String) =
        update(key, { buildSharedPrefsValue(key, value) }) {
            prefsEntry.stringValue = value
            stringValue.value = value
        }

    fun setIntValue(key: Key<Int>, value: Int) = setIntValue(key.name, value)

    fun setIntValue(key: String, value: Int) = scope.launch { setIntValueAsync(key, value) }

    suspend fun setIntValueAsync(key: Key<Int>, value: Int) = setIntValueAsync(key.name, value)

    suspend fun setIntValueAsync(key: String, value: Int) =
        update(key, { buildSharedPrefsValue(key, value) }) {
            prefsEntry.intValue = value
            intValue.value = value
        }

    fun setLongValue(key: Key<Long>, value: Long) = setLongValue(key.name, value)

    fun setLongValue(key: String, value: Long) = scope.launch { setLongValueAsync(key, value) }

    suspend fun setLongValueAsync(key: Key<Long>, value: Long) = setLongValueAsync(key.name, value)

    suspend fun setLongValueAsync(key: String, value: Long) =
        update(key, { buildSharedPrefsValue(key, value) }) {
            prefsEntry.longValue = value
            longValue.value = value
        }

    fun setBooleanValue(key: Key<Boolean>, value: Boolean) = setBooleanValue(key.name, value)

    fun setBooleanValue(key: String, value: Boolean) = scope.launch { setBooleanValueAsync(key, value) }

    suspend fun setBooleanValueAsync(key: Key<Boolean>, value: Boolean) = setBooleanValueAsync(key.name, value)

    suspend fun setBooleanValueAsync(key: String, value: Boolean) =
        update(key, { buildSharedPrefsValue(key, value) }) {
            prefsEntry.booleanValue = value
            booleanValue.value = value
        }

    fun setFloatValue(key: String, value: Float) = scope.launch { setFloatValueAsync(key, value) }

    fun setFloatValue(key: Key<Float>, value: Float) = setFloatValue(key.name, value)

    suspend fun setFloatValueAsync(key: Key<Float>, value: Float) = setFloatValueAsync(key.name, value)

    suspend fun setFloatValueAsync(key: String, value: Float) =
        update(key, { buildSharedPrefsValue(key, value) }) {
            prefsEntry.floatValue = value
            floatValue.value = value
        }

    fun setDoubleValue(key: Key<Double>, value: Double) = setDoubleValue(key.name, value)

    fun setDoubleValue(key: String, value: Double) = scope.launch { setDoubleValueAsync(key, value) }

    suspend fun setDoubleValueAsync(key: Key<Double>, value: Double) = setDoubleValueAsync(key.name, value)

    suspend fun setDoubleValueAsync(key: String, value: Double) =
        update(key, { buildSharedPrefsValue(key, value) }) {
            prefsEntry.doubleValue = value
            doubleValue.value = value
        }

    fun <T : Enum<T>> setEnumValue(key: String, value: T) = scope.launch { setEnumValueAsync(key, value) }

    fun <T : Enum<T>> setEnumValue(key: Key<T>, value: T) = setEnumValue(key.name, value)

    suspend fun <T : Enum<T>> setEnumValueAsync(key: Key<T>, value: T) = setEnumValueAsync(key.name, value)

    suspend fun <T : Enum<T>> setEnumValueAsync(key: String, value: T) =
        setStringValueAsync(key, value.name)

    // The LiveData are constructed with the entry's values: setValue throws off the main thread, and a getter there
    // threw. They are changed, and the entry written, on the main thread only.
    private class SharedPrefsValue(var prefsEntry: SharedPrefsEntry) {
        val floatValue = MutableLiveData(prefsEntry.floatValue)
        val stringValue = MutableLiveData(prefsEntry.stringValue)
        val intValue = MutableLiveData(prefsEntry.intValue)
        val booleanValue = MutableLiveData(prefsEntry.booleanValue)
        val longValue = MutableLiveData(prefsEntry.longValue)
        val doubleValue = MutableLiveData(prefsEntry.doubleValue)

        fun updateEntry(newPrefsEntry: SharedPrefsEntry) {
            prefsEntry = newPrefsEntry
            newPrefsEntry.also {
                floatValue.value = it.floatValue
                stringValue.value = it.stringValue
                doubleValue.value = it.doubleValue
                booleanValue.value = it.booleanValue
                intValue.value = it.intValue
                longValue.value = it.longValue
            }
        }
    }

    private companion object {
        private const val TAG = "SharedPrefs"

        private val scope : CoroutineScope = get(CoroutineScope::class.java,
            named(KoinModulesProvider.MAIN_THREAD_COROUTINE_KEY))
        private val dao: SharedPrefsDao = get(SharedPrefsDao::class.java)
        // read from any thread (the getters): concurrent, each entry added once (putIfAbsent)
        private val loadedEntries = ConcurrentHashMap<String, SharedPrefsValue>()
        // The writes go one at a time, in the order they were asked for, each with a copy of the entry as it was then.
        // They ran in parallel on the IO pool with the entry object itself: two quick changes of one value (the
        // editor's alpha and size buttons) could be written in the other order, and the older value came back at the
        // next start.
        private val dbScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        private val mainHandler = Handler(Looper.getMainLooper())
        // Keys set before the saved values were loaded: the load does not put the saved (older) value back over
        // them. Main thread only.
        private val keysSetBeforeLoad = HashSet<String>()
        private val loadAllEntriesWasCalled = AtomicBoolean(false)
        @Volatile
        private var _prefsWasLoaded = false

        private fun runOnMainThread(action: () -> Unit) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                action()
            } else {
                mainHandler.post(action)
            }
        }

        // The value is changed on the main thread (its LiveData; a setter called from another thread threw), and its
        // write is queued from there, in order, and waited for, so a restart right after it keeps it.
        private suspend fun update(key: String, create: () -> SharedPrefsValue, change: SharedPrefsValue.() -> Unit) {
            val write = withContext(Dispatchers.Main.immediate) {
                val value = loadedEntries.getOrPut(key, create)
                value.change()
                if (!_prefsWasLoaded) {
                    keysSetBeforeLoad += key
                }
                val snapshot = value.prefsEntry.copy()
                dbScope.launch {
                    try {
                        dao.upsert(snapshot)
                    } catch (e: Exception) {
                        if (e is CancellationException) {
                            throw e
                        }
                        // a full storage: the value lives on until the next start, and the app does not crash
                        Log.e(TAG, "Could not save $key: $e")
                    }
                }
            }
            write.join()
        }

        // Loaded once (atomically: two calls could both load). If the database cannot be read, the app goes on with
        // the defaults; before, it waited for the load forever.
        suspend fun loadAllEntriesAsync() {
            if (!loadAllEntriesWasCalled.compareAndSet(false, true)) {
                return
            }
            val entries = try {
                dao.getAllEntries()
            } catch (e: Exception) {
                if (e is CancellationException) {
                    throw e
                }
                Log.e(TAG, "Could not load the preferences: $e")
                emptyList()
            }
            withContext(Dispatchers.Main) {
                entries.forEach { entry ->
                    if (entry.key in keysSetBeforeLoad) {
                        return@forEach
                    }
                    // Put if absent: a value made meanwhile by a getter on another thread used to be replaced in the
                    // map, and the LiveData it had handed out was never updated again.
                    loadedEntries.putIfAbsent(entry.key, buildSharedPrefsValue(entry))?.updateEntry(entry)
                }
                keysSetBeforeLoad.clear()
                _prefsWasLoaded = true
            }
        }

        private fun buildSharedPrefsValue(entry: SharedPrefsEntry) = SharedPrefsValue(entry)

        private fun buildSharedPrefsValue(key: String, value: String) =
            SharedPrefsValue(SharedPrefsEntry(key, stringValue = value))

        private fun buildSharedPrefsValue(key: String, value: Int) =
            SharedPrefsValue(SharedPrefsEntry(key, intValue = value))

        private fun buildSharedPrefsValue(key: String, value: Float) =
            SharedPrefsValue(SharedPrefsEntry(key, floatValue = value))

        private fun buildSharedPrefsValue(key: String, value: Double) =
            SharedPrefsValue(SharedPrefsEntry(key, doubleValue = value))

        private fun buildSharedPrefsValue(key: String, value: Long) =
            SharedPrefsValue(SharedPrefsEntry(key, longValue = value))

        private fun buildSharedPrefsValue(key: String, value: Boolean) =
            SharedPrefsValue(SharedPrefsEntry(key, booleanValue = value))

        private fun <T : Enum<T>> buildSharedPrefsValue(key: String, value: T) =
            SharedPrefsValue(SharedPrefsEntry(key, stringValue = value.name))
    }
}