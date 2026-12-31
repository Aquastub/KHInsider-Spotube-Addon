package com.aquastub.khinsider.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.swiftzer.semver.SemVer
import org.spotube.plugin_interfaces.plugin_apis.core.CoreAPI
import org.spotube.plugin_interfaces.plugin_apis.core.PluginUpdateInfo

class RealCoreAPI : CoreAPI {
    override val requiresAuthentication: Boolean = false

    private val authenticationState = MutableStateFlow(true)
    override val loggedInFlow: StateFlow<Boolean> = authenticationState.asStateFlow()

    override suspend fun checkPluginUpdates(currentVersion: SemVer): PluginUpdateInfo? = null

    override fun supportMarkdownText(currentVersion: SemVer): String =
        "KHInsider audio source for publicly accessible game soundtrack pages. No account is required. This plugin does not bypass login, payment, regional, or anti-bot restrictions."

    override suspend fun login() {
        authenticationState.value = true
    }

    override suspend fun logout() {
        authenticationState.value = true
    }
}
