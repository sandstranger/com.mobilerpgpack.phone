package com.mobilerpgpack.phone.utils

import android.os.Looper
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.collections.List

@Serializable
class ComposeImmutableList <T> () {

    @Serializable
    private val _sourceList = arrayListOf<T>()

    @Serializable
    private val _count = MutableValue<Int>()

    @Transient
    private lateinit var defaultValue: (Int) -> T

    @Transient
    private var onCountValueChanged: (()-> Unit)? = null

    @Transient
    private var wasInit = false

    // Made with the list (declared after it, so a decoded list is already there). It used to be set in the init
    // block, which threw off the main thread when a model was decoded there.
    @Transient
    private val _composeList = MutableLiveData(_sourceList.toList())

    val sourceList get() = _sourceList

    val composeList get() : LiveData<List<T>> = _composeList

    val countAsLiveData get() : LiveData<Int?> = _count.liveData

    var count
        get() = _count.value!!
        set(value) {
            _count.value = value
            publish(_sourceList.let {
                if (value == 0) {
                    it.clear()
                } else {
                    it.resizeTo(value) { index ->
                        defaultValue(index)
                    }
                }
                it.toList()
            })
            onCountValueChanged?.invoke()
        }

    init {
        _count.value ?: run { _count.value = 0 }
    }

    fun initialize( defaultValue: (Int) -> T, onCountValueChanged: (()-> Unit)? = null){
        if (!wasInit) {
            this.defaultValue = defaultValue
            this.onCountValueChanged = onCountValueChanged
            wasInit = true
        }
    }

    fun updateComposeList () {
        publish(_sourceList.toList())
    }

    // set on the main thread, posted there from any other thread (setValue threw)
    private fun publish(list: List<T>) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            _composeList.value = list
        } else {
            _composeList.postValue(list)
        }
    }
}