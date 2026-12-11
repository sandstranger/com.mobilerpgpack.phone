package com.mobilerpgpack.phone.engine.engineinfo.prey

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import com.mobilerpgpack.phone.R
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.IEngineUIController
import com.mobilerpgpack.phone.ui.items.prefsitems.DrawCommandLinePreferences
import com.mobilerpgpack.phone.ui.items.prefsitems.DrawHorizontalDivider
import com.mobilerpgpack.phone.ui.items.prefsitems.RequestPath
import com.mobilerpgpack.phone.ui.items.prefsitems.RequestPathMode
import com.mobilerpgpack.phone.ui.items.prefsitems.SwitchPreferenceItem
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

class PreyComposeSettings : IEngineUIController {
    @Composable
    override fun DrawSettings(navController: NavHostController) {
        val prefsStorage: PreyPreferencesStorage = koinInject(named(EngineTypes.Prey.name))
        prefsStorage.run {
            DrawCommandLinePreferences(preyCommandLineArgs, preyCommandLineArgsPrefsKey.name)

            DrawHorizontalDivider()

            SwitchPreferenceItem(stringResource(R.string.prey_use_gles3_renderer),
                useGLES3Renderer,
                useGLES3RendererPrefsKey.name)

            DrawHorizontalDivider()

            RequestPath(stringResource(R.string.path_to_prey_resources),
                pathToPreyFolder,
                key = pathToPreyFolderPrefsKey,
                requestMode = RequestPathMode.Directory)
        }
    }
}
