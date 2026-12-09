package com.mobilerpgpack.phone.engine

enum class EngineTypes {
    WolfensteinRpg,
    DoomRpg,
    Doom2Rpg,
    Doom64ExPlus,
    Doom64ExPlusEnhanced,
    PsyDoom,
    UZDoom,
    PerfectDark,
    ArxLibertatis,
    FTEQW,
    Widelands,
    VanillaConquer,
    Classic_RBDOOM_3_BFG,
    Daikatana,
    Prey;

    companion object{
        val DefaultActiveEngine = WolfensteinRpg

        // a saved name of an engine removed from the app (Dhewm3, OpenXRAY) is the default engine
        fun fromName(name: String?): EngineTypes = entries.firstOrNull { it.name == name } ?: DefaultActiveEngine
    }
}