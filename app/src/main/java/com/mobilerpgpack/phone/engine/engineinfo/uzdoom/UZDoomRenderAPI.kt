package com.mobilerpgpack.phone.engine.engineinfo.uzdoom

enum class UZDoomRenderAPI (val value : Int){
    OpenGLES (2),
    OpenGL (0);

    companion object {
        // vid_preferbackend set to a backend the app has not (Vulkan, softpoly: from the console or an
        // old ini) threw here, in the settings and at the engine's start: the GLES renderer is used
        fun fromValue(value: Int): UZDoomRenderAPI {
            return entries.find { it.value == value } ?: OpenGLES
        }
    }
}