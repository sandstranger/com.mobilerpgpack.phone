package com.mobilerpgpack.phone.utils

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

@Serializable
class MutableValue <T> (){

    @Serializable
    private var _value : T? = null

    @Transient
    private var wasInit = false

    @Transient
    private var onValueChanged : ( (newValue : T?) -> Unit)? = null

    // Made with the value (declared after it, so a decoded value is already there). It used to be set in an init
    // block, which also runs when a model is decoded: setValue threw off the main thread, and the model's loader
    // caught that and made a new model, so the user's mods settings were lost.
    @Transient
    private val _liveData = MutableLiveData <T?>(_value)

    val liveData get() : LiveData<T?> = _liveData

    var value
        get() = _value
        set(newValue) {
            _value = newValue
            publish(newValue)
            onValueChanged?.invoke(newValue)
        }

    fun initialize(initialValue : T, onValueChanged : ( (newValue : T?) -> Unit)? = null){
        if (!wasInit){
            if (_value==null){
                _value = initialValue
                publish(initialValue)
            }
            this.onValueChanged = onValueChanged
            wasInit = true
        }
    }

    // Set on the main thread; from any other thread (setValue threw) the main thread is asked to publish the value as
    // it is then, so a late post cannot put back an older value over one set on the main thread meanwhile. The logic
    // reads value (synchronous), the UI the LiveData.
    private fun publish(newValue: T?) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            _liveData.value = newValue
        } else {
            mainHandler.post { _liveData.value = _value }
        }
    }
}