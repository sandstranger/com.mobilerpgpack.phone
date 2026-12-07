package com.mobilerpgpack.phone.engine.engineinfo.psydoom

enum class PeerType{
    Client,
    Server;

    companion object {
        // a saved name that is no peer type is the client (enumValueOf threw: at the game's start)
        fun fromName(name: String?): PeerType = entries.firstOrNull { it.name == name } ?: Client
    }
}