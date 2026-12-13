package com.rozsazoltan.radminvpn.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.rozsazoltan.radminvpn.data.EngineRepository
import com.rozsazoltan.radminvpn.data.VpnRepository
import com.rozsazoltan.radminvpn.model.AppSettings
import kotlinx.coroutines.launch

/** Root ViewModel. The real repository is the [EngineRepository]. */
class AppViewModel(val repo: VpnRepository) : ViewModel() {

    val snapshot = repo.snapshot
    val status = repo.status
    val activity = repo.activity
    val settings = repo.settings

    fun connect() = viewModelScope.launch { repo.connect() }
    fun disconnect() = viewModelScope.launch { repo.disconnect() }
    fun retryInterface() = viewModelScope.launch { repo.retryInterface() }
    fun join(name: String, password: CharArray?) = viewModelScope.launch { repo.join(name, password) }
    fun leaveNetwork(id: String) = viewModelScope.launch { repo.leaveNetwork(id) }
    fun saveSettings(s: AppSettings) = viewModelScope.launch { repo.saveSettings(s) }
    fun resetIdentity() = viewModelScope.launch { repo.resetIdentity() }

    companion object {
        @Volatile private var shared: VpnRepository? = null

        fun factory(application: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppViewModel(repository(application)) }
        }

        /** One repository per process so the UI can be recreated without losing activity. */
        fun repository(application: Application): VpnRepository =
            shared ?: synchronized(this) { shared ?: EngineRepository(application).also { shared = it } }
    }
}
