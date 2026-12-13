package com.mobilerpgpack.phone.engine.engineinfo.daikatana

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import com.mobilerpgpack.phone.R
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.IEngineUIController
import com.mobilerpgpack.phone.engine.engineinfo.utils.AstcTextureSettingsItems
import com.mobilerpgpack.phone.ui.items.prefsitems.DrawCommandLinePreferences
import com.mobilerpgpack.phone.ui.items.prefsitems.DrawHorizontalDivider
import com.mobilerpgpack.phone.ui.items.prefsitems.RequestPath
import com.mobilerpgpack.phone.ui.items.prefsitems.RequestPathMode
import com.mobilerpgpack.phone.ui.items.prefsitems.SwitchPreferenceItem
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

class DaikatanaComposeSettings : IEngineUIController {
    @Composable
    override fun DrawSettings(navController: NavHostController) {
        val prefsStorage: DaikatanaPreferencesStorage = koinInject(named(EngineTypes.Daikatana.name))
        prefsStorage.run {
            DrawCommandLinePreferences(daikatanaCommandLineArgs, daikatanaCommandLineArgsPrefsKey.name)

            DrawHorizontalDivider()

            RequestPath(stringResource(R.string.path_to_daikatana_resources),
                pathToDaikatanaFolder,
                key = pathToDaikatanaFolderPrefsKey,
                requestMode = RequestPathMode.Directory)

            DrawHorizontalDivider()

            // the OpenGL ES 3.2 path's ASTC textures (each item ends with a divider)
            SwitchPreferenceItem(stringResource(R.string.enable_astc_textures_cache),
                enableDaikatanaASTCTextureCache, enableDaikatanaASTCTextureCachePrefsKey.name)

            DrawHorizontalDivider()

            AstcTextureSettingsItems(daikatanaAstcTextureSettings)
        }
    }
}
