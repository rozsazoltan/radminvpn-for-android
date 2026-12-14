package com.rozsazoltan.radminvpn.ui

import android.annotation.SuppressLint
import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.rozsazoltan.radminvpn.data.EngineRepository
import com.rozsazoltan.radminvpn.data.VpnRepository
import com.rozsazoltan.radminvpn.model.AppSettings
import com.rozsazoltan.radminvpn.update.ReleaseInfo
import com.rozsazoltan.radminvpn.update.UpdateChannel
import com.rozsazoltan.radminvpn.update.UpdateManager
import kotlinx.coroutines.launch

/** Root ViewModel. The real repository is the [EngineRepository]. */
class AppViewModel(val repo: VpnRepository, private val updater: UpdateManager) : ViewModel() {

    val snapshot = repo.snapshot
    val status = repo.status
    val activity = repo.activity
    val settings = repo.settings
    val updateState = updater.state

    fun connect() = viewModelScope.launch { repo.connect() }
    fun disconnect() = viewModelScope.launch { repo.disconnect() }
    fun retryInterface() = viewModelScope.launch { repo.retryInterface() }
    fun join(name: String, password: CharArray?) = viewModelScope.launch { repo.join(name, password) }
    fun leaveNetwork(id: String) = viewModelScope.launch { repo.leaveNetwork(id) }
    fun saveSettings(s: AppSettings) = viewModelScope.launch { repo.saveSettings(s) }
    fun resetIdentity() = viewModelScope.launch { repo.resetIdentity() }

    fun checkForUpdates(channel: String) = viewModelScope.launch {
        updater.check(UpdateChannel.from(channel))
    }
    fun installUpdate(release: ReleaseInfo, prNumber: Int? = null) = viewModelScope.launch {
        updater.install(release, prNumber)
    }
    fun installPr(number: Int) = viewModelScope.launch { updater.installPr(number) }
    fun resetUpdateState() = updater.reset()

    companion object {
        @Volatile private var shared: VpnRepository? = null
        @SuppressLint("StaticFieldLeak") // UpdateManager stores only applicationContext.
        @Volatile private var sharedUpdater: UpdateManager? = null

        fun factory(application: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppViewModel(repository(application), updater(application)) }
        }

        /** One repository per process so the UI can be recreated without losing activity. */
        fun repository(application: Application): VpnRepository =
            shared ?: synchronized(this) { shared ?: EngineRepository(application).also { shared = it } }

        private fun updater(application: Application): UpdateManager =
            sharedUpdater ?: synchronized(this) {
                sharedUpdater ?: UpdateManager(application.applicationContext).also { sharedUpdater = it }
            }
    }
}
