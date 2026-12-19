package app.devper.pharm.domain.repository.settings

import app.devper.pharm.domain.model.Settings
import app.devper.pharm.domain.param.settings.UpdateSettingsParam
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {

    val settings: StateFlow<Settings>

    val loaded: StateFlow<Boolean>

    suspend fun refresh(): Settings

    suspend fun update(param: UpdateSettingsParam): Settings
}
