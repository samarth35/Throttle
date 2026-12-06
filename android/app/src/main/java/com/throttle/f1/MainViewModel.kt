package com.throttle.f1

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.throttle.f1.data.model.AbuDhabiDossier
import com.throttle.f1.data.model.CalendarRace
import com.throttle.f1.data.model.CircuitMeta
import com.throttle.f1.data.model.GridDriver
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.data.model.StandingsResponse
import com.throttle.f1.data.network.StreamEvent
import com.throttle.f1.data.network.ThrottleApiClient
import com.throttle.f1.data.prefs.AppearancePreferencesRepository
import com.throttle.f1.data.prefs.UserUiPreferences
import com.throttle.f1.updater.InAppUpdater
import com.throttle.f1.updater.UpdateState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val prefsRepo = AppearancePreferencesRepository(application)
    val apiClient = ThrottleApiClient()
    val updater = InAppUpdater(application, apiClient)

    val preferences: StateFlow<UserUiPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserUiPreferences(),
    )

    val updateState: StateFlow<UpdateState> = updater.state

    private val _snapshot = MutableStateFlow<LiveSnapshot?>(null)
    val snapshot: StateFlow<LiveSnapshot?> = _snapshot.asStateFlow()

    private val _wsState = MutableStateFlow("connecting")
    val wsState: StateFlow<String> = _wsState.asStateFlow()

    private val _selectedDrivers = MutableStateFlow<List<String>>(emptyList())
    val selectedDrivers: StateFlow<List<String>> = _selectedDrivers.asStateFlow()

    private val _dossier = MutableStateFlow<AbuDhabiDossier?>(null)
    val dossier: StateFlow<AbuDhabiDossier?> = _dossier.asStateFlow()

    private val _circuits = MutableStateFlow<Map<String, CircuitMeta>>(emptyMap())
    val circuits: StateFlow<Map<String, CircuitMeta>> = _circuits.asStateFlow()

    private val _standings = MutableStateFlow<StandingsResponse?>(null)
    val standings: StateFlow<StandingsResponse?> = _standings.asStateFlow()

    private val _calendar = MutableStateFlow<List<CalendarRace>>(emptyList())
    val calendar: StateFlow<List<CalendarRace>> = _calendar.asStateFlow()

    private val _gridDrivers = MutableStateFlow<List<GridDriver>>(emptyList())
    val gridDrivers: StateFlow<List<GridDriver>> = _gridDrivers.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private var streamJob: Job? = null

    init {
        viewModelScope.launch {
            preferences
                .map { it.serverUrl }
                .distinctUntilChanged()
                .collectLatest { baseUrl ->
                    restartStream(baseUrl)
                    loadStaticResources(baseUrl)
                    updater.checkForUpdates(baseUrl)
                }
        }
    }

    private fun restartStream(baseUrl: String) {
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            try {
                val initial = apiClient.getSnapshot(baseUrl, _selectedDrivers.value)
                _snapshot.value = initial
                if (_selectedDrivers.value.isEmpty() && initial.selectedDrivers.isNotEmpty()) {
                    _selectedDrivers.value = initial.selectedDrivers.take(2)
                }
            } catch (_: Exception) {
            }

            apiClient.observeLiveStream(
                baseUrl = baseUrl,
                selectedDriversProvider = { _selectedDrivers.value },
                throttleMsProvider = {
                    val p = preferences.value
                    if (p.lowLagMode) maxOf(1000L, p.streamRefreshMs.toLong()) else p.streamRefreshMs.toLong()
                },
            ).collect { ev ->
                when (ev) {
                    is StreamEvent.State -> _wsState.value = ev.status
                    is StreamEvent.Snapshot -> {
                        _snapshot.value = ev.snapshot
                        if (_selectedDrivers.value.isEmpty() && ev.snapshot.selectedDrivers.isNotEmpty()) {
                            _selectedDrivers.value = ev.snapshot.selectedDrivers.take(2)
                        }
                    }
                }
            }
        }
    }

    private fun loadStaticResources(baseUrl: String) {
        viewModelScope.launch {
            runCatching { apiClient.getAbuDhabiDossier(baseUrl) }.onSuccess { _dossier.value = it }
            runCatching { apiClient.getCircuits(baseUrl) }.onSuccess { _circuits.value = it.circuits }
            runCatching { apiClient.getStandings(baseUrl) }.onSuccess { _standings.value = it }
            runCatching { apiClient.getCalendar(baseUrl) }.onSuccess { _calendar.value = it.races }
            runCatching { apiClient.getDrivers(baseUrl) }.onSuccess { _gridDrivers.value = it.drivers }
        }
    }

    fun toggleDriverTelemetry(racingNumber: String) {
        val cur = _selectedDrivers.value
        val next = when {
            cur.contains(racingNumber) -> cur.filterNot { it == racingNumber }
            cur.size >= 2 -> listOf(cur[1], racingNumber)
            else -> cur + racingNumber
        }
        _selectedDrivers.value = next
        viewModelScope.launch {
            runCatching { apiClient.getSnapshot(preferences.value.serverUrl, next) }
                .onSuccess { _snapshot.value = it }
        }
    }

    fun setLiveMode(mode: String) {
        viewModelScope.launch {
            runCatching { apiClient.setLiveMode(preferences.value.serverUrl, mode = mode) }
                .onSuccess { _snapshot.value = it }
        }
    }

    fun toggleRecording(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { apiClient.setLiveMode(preferences.value.serverUrl, recording = enabled) }
                .onSuccess { _snapshot.value = it }
        }
    }

    fun updatePreferences(transform: (UserUiPreferences) -> UserUiPreferences) {
        viewModelScope.launch {
            prefsRepo.update(transform)
        }
    }

    fun resetPreferences() {
        viewModelScope.launch {
            prefsRepo.resetDefaults()
            _syncMessage.value = "Reset UI preferences to defaults."
        }
    }

    fun importSyncInput(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val offlineMap = prefsRepo.decodeOfflineSyncToken(trimmed)
            if (offlineMap != null) {
                prefsRepo.applySyncJsonMap(offlineMap)
                _syncMessage.value = "Applied UI preferences from offline token."
                return@launch
            }
            if (trimmed.length in 4..10 && trimmed.all { it.isLetterOrDigit() }) {
                try {
                    val res = apiClient.fetchPreferenceSyncCode(preferences.value.serverUrl, trimmed)
                    prefsRepo.applySyncJsonMap(res.preferences)
                    _syncMessage.value = "Synced UI preferences using code ${res.code}."
                } catch (_: Exception) {
                    _syncMessage.value = "Sync code not found or expired on server."
                }
                return@launch
            }
            _syncMessage.value = "Unrecognized sync code or token."
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            updater.checkForUpdates(preferences.value.serverUrl)
        }
    }

    fun downloadAndInstallUpdate() {
        val st = updateState.value
        if (st is UpdateState.Available) {
            viewModelScope.launch {
                updater.downloadAndInstall(st.info)
            }
        }
    }

    fun installReadyApk() {
        val st = updateState.value
        if (st is UpdateState.ReadyToInstall) {
            updater.launchPackageInstaller(st.apkFile)
        }
    }
}
