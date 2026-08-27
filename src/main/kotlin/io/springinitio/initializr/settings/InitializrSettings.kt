package io.springinitio.initializr.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service(Service.Level.APP)
@State(name = "SpringInitializrWizardSettings", storages = [Storage("springInitializrWizard.xml")])
class InitializrSettings : PersistentStateComponent<InitializrSettings.State> {

    data class State(var serverUrl: String = DEFAULT_SERVER_URL)

    private var state = State()

    override fun getState(): State = state
    override fun loadState(state: State) { this.state = state }

    var serverUrl: String
        get() = state.serverUrl.ifBlank { DEFAULT_SERVER_URL }
        set(value) { state.serverUrl = value.trim().removeSuffix("/").ifBlank { DEFAULT_SERVER_URL } }

    companion object {
        const val DEFAULT_SERVER_URL = "https://start.spring.io"
        fun getInstance(): InitializrSettings =
            ApplicationManager.getApplication().getService(InitializrSettings::class.java)
    }
}
