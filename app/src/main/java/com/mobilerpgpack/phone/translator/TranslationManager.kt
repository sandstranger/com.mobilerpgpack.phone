package com.mobilerpgpack.phone.translator

import android.content.res.Resources
import android.os.Build
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.main.KoinModulesProvider
import com.mobilerpgpack.phone.main.KoinModulesProvider.Companion.ACTIVE_TRANSLATION_MODEL_KEY
import com.mobilerpgpack.phone.main.KoinModulesProvider.Companion.TARGET_LOCALE_NAMES_KEY
import com.mobilerpgpack.phone.main.TRANSLATOR_NATIVE_LIB_NAME
import com.mobilerpgpack.phone.translator.models.ITranslationModel
import com.mobilerpgpack.phone.translator.models.TranslationType
import com.mobilerpgpack.phone.translator.sql.TranslationDatabase
import com.mobilerpgpack.phone.translator.sql.TranslationEntry
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

private fun interface IsTextTranslatedCallback : Callback {
    fun getTextPtr(ptr: Pointer, length: Int): Boolean
}

private fun interface TranslateTextCallback : Callback {
    fun translate(ptr: Pointer, length: Int, isTextFromDialogBox: Boolean)
}

private fun interface GetTranslatedTextCallback : Callback {
    fun getTranslation(ptr: Pointer, length: Int): String
}

private interface TranslationNativeBridge : Library {
    fun registerIsTranslatedDelegate(cb: IsTextTranslatedCallback)
    fun registerTranslateDelegate(cb: TranslateTextCallback)
    fun registerGetTranslationDelegate(cb: GetTranslatedTextCallback)
}

class TranslationManager : KoinComponent, ITranslationManager {

    // set on the UI thread, read on the game's thread (the native callbacks) and the background ones
    @Volatile
    private var _activeEngine: EngineTypes = EngineTypes.DefaultActiveEngine

    // reloads one at a time: two at once (the engine and the model changed) cleared and filled the map together,
    // and the one that ended last could leave another model's translations in it
    private val reloadMutex = Mutex()

    @Volatile
    private var _translationModel : ITranslationModel = get (named(ACTIVE_TRANSLATION_MODEL_KEY))

    private val targetLocale : String by inject (named(TARGET_LOCALE_NAMES_KEY))

    private val db: TranslationDatabase by inject ()

    private val scope : CoroutineScope by inject (
        named(KoinModulesProvider.BACKGROUND_THREAD_COROUTINE_KEY))

    private val intervalsTranslator : IntervalMarkerTranslator by inject()

    private val translationModels : Map<TranslationType, ITranslationModel> by inject()

    private val loadedTranslations = ConcurrentHashMap<String, TranslationEntry>()

    private val activeTranslations: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    private val activeTranslationsAwaitable = ConcurrentHashMap<String, Job>()

    private val isTranslatedCb : IsTextTranslatedCallback
    private val translateCb : TranslateTextCallback
    private val getTranslationCb : GetTranslatedTextCallback

    private val isTranslationSupportedFlow : Flow<Boolean> by lazy {
        flow {
            while (currentCoroutineContext().isActive) {
                emit(isTranslationSupported())
                delay(500)
            }
        }.distinctUntilChanged()
    }

    override val translationModel: ITranslationModel get() = _translationModel

    @Volatile
    override var inGame = false

    override var activeEngine: EngineTypes
        get() = _activeEngine
        set(value) {
            if (_activeEngine == value) {
                return
            }
            _activeEngine = value

            scope.launch {
                reloadSavedTranslations()
            }
        }

    override var activeTranslationType : TranslationType
        get() {
            return _translationModel.translationType
        }set(value) {
            changeTranslationModel(value)
        }

    init {
        isTranslatedCb = IsTextTranslatedCallback { input,length ->
            isTranslated(input.getByteArray(0,length)) }
        translateCb = TranslateTextCallback { input,length, isTextFromDialogBox -> translate(
            input.getByteArray(0,length), isTextFromDialogBox) }
        getTranslationCb = GetTranslatedTextCallback { input,length ->
            getTranslation(input.getByteArray(0,length)) }

        val translatorLib = Native.load(TRANSLATOR_NATIVE_LIB_NAME, TranslationNativeBridge::class.java)
        translatorLib.registerIsTranslatedDelegate (isTranslatedCb)
        translatorLib.registerTranslateDelegate (translateCb)
        translatorLib.registerGetTranslationDelegate (getTranslationCb)
    }

    override fun terminate() {
        db.close()
        activeTranslations.clear()
        loadedTranslations.clear()
        translationModels.values.forEach {
            it.release()
        }
        scope.coroutineContext.cancelChildren()
    }

    override fun isTranslationSupportedAsFlow() = isTranslationSupportedFlow
    
    override fun isTargetLocaleSupported () : Boolean = _translationModel.isLocaleSupported(targetLocale)

    private suspend fun isModelDownloaded () = !_translationModel.needToDownloadModel()

    private suspend fun isTranslationSupported() : Boolean =
        isModelDownloaded() && isTargetLocaleSupported() && targetLocale != SOURCE_LOCALE

    // The engine's callback (Translator.cpp). One lookup: the translations reloaded (cleared) on another thread
    // between a check and the read threw in it. "" when there is none: the text itself was returned and the
    // native side kept it as its translation for the whole game.
    // JNA's native copy of a returned String lives only while that String is strongly reachable (a weak map):
    // a text no one else held could be collected, and its memory freed, before the native side copied it. The
    // last one returned is kept (the engine copies it before it asks again).
    private fun getTranslation(input: ByteArray) : String {
        val translation = loadedTranslations[input.sanitizeUtf8BytesToString()]?.value ?: ""
        lastTranslationGiven = translation
        return translation
    }

    @Volatile
    private var lastTranslationGiven : String = ""

    private fun getTranslation(text: String) = loadedTranslations[text]?.value ?: text

    private fun isTranslated(input: ByteArray) =
        loadedTranslations.containsKey(input.sanitizeUtf8BytesToString())

    private fun isTranslated(text : String) = loadedTranslations.containsKey(text)

    private fun translate(input: ByteArray, textCameFromDialog : Boolean ): String {
        val text = input.sanitizeUtf8BytesToString()

        if (SOURCE_LOCALE == targetLocale) {
            return text
        }

        if (isTranslated(text)) {
            return getTranslation(text)
        }

        if (activeTranslations.contains(text) || activeTranslationsAwaitable.containsKey(text)) {
            return text
        }

        scope.launch {
            translateAsync(text, textCameFromDialog)
        }
        return text
    }

    private fun translate(text: String, onTextTranslated: (String) -> Unit, textCameFromDialog : Boolean = false) {
        if (SOURCE_LOCALE == targetLocale){
            onTextTranslated(text)
            return
        }

        if (isTranslated(text)) {
            onTextTranslated(getTranslation(text))
            return
        }

        if (activeTranslations.contains(text) || activeTranslationsAwaitable.containsKey(text)) {
            onTextTranslated(text)
            return
        }

        scope.launch {
            onTextTranslated(translateAsync(text, textCameFromDialog))
        }
    }

    private suspend fun translateAsync(text: String, textCameFromDialog : Boolean = false ): String = coroutineScope  {
        if (SOURCE_LOCALE == targetLocale){
            return@coroutineScope text
        }

        val activeTranslationType = this@TranslationManager.activeTranslationType

        suspend fun saveTranslatedText(translatedText: String) {
            val translationEntry = TranslationEntry(
                key = text,
                lang = targetLocale,
                value = translatedText,
                engine = _activeEngine,
                translationModelType = activeTranslationType
            )
            db.translationDao().insertTranslation(translationEntry)
            loadedTranslations[text] = translationEntry
        }

        if (isTranslated(text)) {
            return@coroutineScope getTranslation(text)
        }

        if (!isTranslationSupported()){
            return@coroutineScope text
        }

        if (inGame) {
            if (activeTranslations.contains(text)) {
                return@coroutineScope text
            }
            activeTranslations.add(text)
        }
        else{
            val job = coroutineContext.job
            val existing = activeTranslationsAwaitable.putIfAbsent(text, job)
            existing?.join()
            if (isTranslated(text)) {
                return@coroutineScope getTranslation(text)
            }
        }

        try {
            val (translatedText, saveTextToSqlForced) = intervalsTranslator.translateWithFixedInterval (text,
                textCameFromDialog, inGame, _activeEngine) {
                cleanText -> _translationModel.translate(cleanText, SOURCE_LOCALE, targetLocale)
            }
            if (saveTextToSqlForced && activeTranslationType==this@TranslationManager.activeTranslationType) {
                saveTranslatedText(translatedText)
                return@coroutineScope translatedText
            }
            return@coroutineScope text
        }
        catch (ce: CancellationException) {
            throw ce
        }
        catch (_: Exception) {
            return@coroutineScope text
        } finally {
            activeTranslations.remove(text)
            activeTranslationsAwaitable.remove(text)
        }
    }

    private suspend fun loadSavedTranslations() {
        loadedTranslations.clear()
        val entries = db.translationDao().getTranslations(targetLocale, activeEngine, activeTranslationType)

        entries.forEach {
            loadedTranslations[it.key] = it
        }
    }

    // the engine, language and model are read inside the lock: the reload that runs last loads the current ones
    private suspend fun reloadSavedTranslations() = reloadMutex.withLock {
        activeTranslations.clear()
        activeTranslationsAwaitable.clear()
        loadSavedTranslations()
    }

    // The new model first, the old one released on a background thread: its release waits for a translation still
    // in it (the proxy frees the native translator under the lock a translation holds), which froze the settings
    // screen for as long as that translation took when done on the UI thread.
    private fun changeTranslationModel (targetTranslationType : TranslationType){
        if (activeTranslationType != targetTranslationType) {
            val previousModel = _translationModel
            _translationModel = translationModels[targetTranslationType]!!
            scope.launch {
                previousModel.release()
                reloadSavedTranslations()
            }
        }
    }

    companion object{
        const val RUSSIAN_LOCALE = "ru"

        const val ENGLISH_LOCALE = "en"

        const val SOURCE_LOCALE = ENGLISH_LOCALE

        fun getSystemLocale(): String {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                Resources.getSystem().configuration.locales.get(0).language
            } else {
                Resources.getSystem().configuration.locale.language
            }
        }
    }
}