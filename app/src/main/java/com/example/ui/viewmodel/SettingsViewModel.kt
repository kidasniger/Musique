package com.example.ui.viewmodel

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.MusicProApp
import com.example.data.preferences.AccentTheme
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.GlassStyle
import com.example.data.preferences.PlayerLayout
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.groq.GroqModelDto
import com.example.groq.GroqResult
import com.example.lyrics.BatchLyricsProgress
import com.example.updater.UpdateCheckState
import com.example.updater.UpdateInstallState
import com.example.updater.UpdaterRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

@Immutable
sealed class ConnectionTestState {
    data object Idle : ConnectionTestState()
    data object Testing : ConnectionTestState()
    data class Success(val usedModel: String) : ConnectionTestState()
    data class Error(val error: GroqResult<Nothing>) : ConnectionTestState()
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as MusicProApp).container
    private val prefsRepo = container.preferencesRepository
    private val updaterRepo = container.updaterRepository
    private val groqRepo = container.groqRepository
    private val lyricsRepo = container.lyricsRepository

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _updateInstallState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    val updateInstallState: StateFlow<UpdateInstallState> = _updateInstallState.asStateFlow()

    private val _groqModels = MutableStateFlow<List<GroqModelDto>>(emptyList())
    val groqModels: StateFlow<List<GroqModelDto>> = _groqModels.asStateFlow()

    private val _modelsLoading = MutableStateFlow(false)
    val modelsLoading: StateFlow<Boolean> = _modelsLoading.asStateFlow()

    private val _modelsError = MutableStateFlow<GroqResult<Nothing>?>(null)
    val modelsError: StateFlow<GroqResult<Nothing>?> = _modelsError.asStateFlow()

    private val _connectionTestState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val connectionTestState: StateFlow<ConnectionTestState> = _connectionTestState.asStateFlow()

    private val _batchLyricsProgress = MutableStateFlow<BatchLyricsProgress?>(null)
    val batchLyricsProgress: StateFlow<BatchLyricsProgress?> = _batchLyricsProgress.asStateFlow()

    private val _isBatchLyricsRunning = MutableStateFlow(false)
    val isBatchLyricsRunning: StateFlow<Boolean> = _isBatchLyricsRunning.asStateFlow()

    private val _batchLyricsCompletedResult = MutableStateFlow<BatchLyricsProgress?>(null)
    val batchLyricsCompletedResult: StateFlow<BatchLyricsProgress?> = _batchLyricsCompletedResult.asStateFlow()

    private var batchJob: Job? = null
    private var updateDownloadJob: Job? = null

    init {
        viewModelScope.launch {
            updaterRepo.cleanupStaleUpdates(getApplication())
            runSilentStartupUpdateCheck()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAccentTheme(accent: AccentTheme) {
        viewModelScope.launch { prefsRepo.setAccentTheme(accent) }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setAppLanguage(language)
            MusicProApp.applyAppLanguage(language)
        }
    }

    fun setGlassStyle(style: GlassStyle) {
        viewModelScope.launch { prefsRepo.setGlassStyle(style) }
    }

    fun setGlassBlurDp(blurDp: Float) {
        viewModelScope.launch { prefsRepo.setGlassBlurDp(blurDp) }
    }

    fun setGlassVeilOpacity(opacity: Float) {
        viewModelScope.launch { prefsRepo.setGlassVeilOpacity(opacity) }
    }

    fun setGlassRefractionEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlassRefractionEnabled(enabled) }
    }

    fun setGlassLiteMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlassLiteMode(enabled) }
    }

    fun setReduceTransparency(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setReduceTransparency(enabled) }
    }

    fun setHighContrastText(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHighContrastText(enabled) }
    }

    fun setPlayerLayout(layout: PlayerLayout) {
        viewModelScope.launch { prefsRepo.setPlayerLayout(layout) }
    }

    fun setGroqApiKey(key: String) {
        viewModelScope.launch {
            prefsRepo.setGroqApiKey(key)
            _connectionTestState.value = ConnectionTestState.Idle
            _modelsError.value = null
        }
    }

    fun setGroqTextModel(model: String) {
        viewModelScope.launch { prefsRepo.setGroqTextModel(model) }
    }

    fun setGroqWhisperModel(model: String) {
        viewModelScope.launch { prefsRepo.setGroqWhisperModel(model) }
    }

    fun setLyricsLanguage(languageCode: String) {
        viewModelScope.launch { prefsRepo.setLyricsLanguage(languageCode) }
    }

    fun setTranslationLanguage(languageCode: String) {
        viewModelScope.launch { prefsRepo.setTranslationLanguage(languageCode) }
    }

    fun setLyricsFolderTreeUri(uri: String?) {
        viewModelScope.launch { prefsRepo.setLyricsFolderTreeUri(uri) }
    }

    fun loadGroqModels() {
        if (_modelsLoading.value) return
        viewModelScope.launch {
            _modelsLoading.value = true
            _modelsError.value = null
            when (val res = groqRepo.fetchAvailableModels()) {
                is GroqResult.Success -> _groqModels.value = res.data
                is GroqResult.MissingApiKey -> _modelsError.value = res
                is GroqResult.Offline -> _modelsError.value = res
                is GroqResult.InvalidKey -> _modelsError.value = res
                is GroqResult.QuotaExceeded -> _modelsError.value = res
                is GroqResult.PayloadTooLarge -> _modelsError.value = res
                is GroqResult.ServerError -> _modelsError.value = res
                is GroqResult.Timeout -> _modelsError.value = res
                is GroqResult.ApiError -> _modelsError.value = res
            }
            _modelsLoading.value = false
        }
    }

    fun testGroqConnection() {
        if (_connectionTestState.value is ConnectionTestState.Testing) return
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestState.Testing
            when (val res = groqRepo.testConnection()) {
                is GroqResult.Success -> {
                    _connectionTestState.value = ConnectionTestState.Success(
                        res.usedModel ?: preferences.value.groqTextModel
                    )
                }
                is GroqResult.MissingApiKey -> _connectionTestState.value = ConnectionTestState.Error(res)
                is GroqResult.Offline -> _connectionTestState.value = ConnectionTestState.Error(res)
                is GroqResult.InvalidKey -> _connectionTestState.value = ConnectionTestState.Error(res)
                is GroqResult.QuotaExceeded -> _connectionTestState.value = ConnectionTestState.Error(res)
                is GroqResult.PayloadTooLarge -> _connectionTestState.value = ConnectionTestState.Error(res)
                is GroqResult.ServerError -> _connectionTestState.value = ConnectionTestState.Error(res)
                is GroqResult.Timeout -> _connectionTestState.value = ConnectionTestState.Error(res)
                is GroqResult.ApiError -> _connectionTestState.value = ConnectionTestState.Error(res)
            }
        }
    }

    fun clearModelsError() {
        _modelsError.value = null
    }

    fun startFillMissingLyrics() {
        if (_isBatchLyricsRunning.value) return
        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            _isBatchLyricsRunning.value = true
            _batchLyricsCompletedResult.value = null
            _batchLyricsProgress.value = BatchLyricsProgress(0, 0, 0, "")
            try {
                val finalProgress = lyricsRepo.fillMissingLibraryLyrics { progress ->
                    _batchLyricsProgress.value = progress
                }
                _batchLyricsCompletedResult.value = finalProgress
            } catch (_: CancellationException) {
                // Cancelled cleanly
            } finally {
                _isBatchLyricsRunning.value = false
            }
        }
    }

    fun cancelFillMissingLyrics() {
        batchJob?.cancel()
        batchJob = null
        _isBatchLyricsRunning.value = false
    }

    fun clearBatchCompletedResult() {
        _batchLyricsCompletedResult.value = null
    }

    private suspend fun runSilentStartupUpdateCheck() {
        val prefs = prefsRepo.preferencesFlow.first()
        val now = System.currentTimeMillis()
        if ((now - prefs.lastUpdateCheckMs) < UpdaterRepository.SILENT_CHECK_INTERVAL_MS) {
            val cachedApk = updaterRepo.findVerifiedCachedApk(getApplication())
            if (cachedApk != null && _updateInstallState.value is UpdateInstallState.Idle) {
                _updateInstallState.value = UpdateInstallState.ReadyToInstall(cachedApk.absolutePath)
            }
            return
        }
        val res = updaterRepo.checkForUpdate(BuildConfig.VERSION_CODE, forceRefresh = false)
        if (res is UpdateCheckState.UpToDate || res is UpdateCheckState.UpdateAvailable) {
            prefsRepo.setLastUpdateCheckMs(System.currentTimeMillis())
            _updateState.value = res
            if (res is UpdateCheckState.UpdateAvailable) {
                val cachedApk = updaterRepo.findVerifiedCachedApk(getApplication())
                if (cachedApk != null) {
                    _updateInstallState.value = UpdateInstallState.ReadyToInstall(cachedApk.absolutePath)
                }
            }
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _updateState.value = UpdateCheckState.Checking
            val res = updaterRepo.checkForUpdate(BuildConfig.VERSION_CODE, forceRefresh = true)
            if (res is UpdateCheckState.UpToDate || res is UpdateCheckState.UpdateAvailable) {
                prefsRepo.setLastUpdateCheckMs(System.currentTimeMillis())
            }
            _updateState.value = res
            if (res is UpdateCheckState.UpdateAvailable) {
                val cachedApk = updaterRepo.findVerifiedCachedApk(getApplication())
                if (cachedApk != null && _updateInstallState.value !is UpdateInstallState.Downloading) {
                    _updateInstallState.value = UpdateInstallState.ReadyToInstall(cachedApk.absolutePath)
                }
            } else if (res is UpdateCheckState.UpToDate) {
                _updateInstallState.value = UpdateInstallState.Idle
            }
        }
    }

    fun startUpdateDownload() {
        val available = _updateState.value as? UpdateCheckState.UpdateAvailable ?: return
        if (_updateInstallState.value is UpdateInstallState.Downloading) return

        val alreadyDownloaded = updaterRepo.findVerifiedCachedApk(getApplication())
        if (alreadyDownloaded != null) {
            _updateInstallState.value = UpdateInstallState.ReadyToInstall(alreadyDownloaded.absolutePath)
            installDownloadedApk()
            return
        }

        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateInstallState.value = UpdateInstallState.Downloading(0)
            val downloadResult = updaterRepo.downloadUpdateApk(
                context = getApplication(),
                apkDownloadUrl = available.apkDownloadUrl,
                onProgress = { pct ->
                    _updateInstallState.value = UpdateInstallState.Downloading(pct)
                }
            )
            downloadResult.fold(
                onSuccess = { apkFile ->
                    if (!updaterRepo.verifyDownloadedApk(getApplication(), apkFile)) {
                        apkFile.delete()
                        _updateInstallState.value = UpdateInstallState.Incompatible
                    } else {
                        _updateInstallState.value = UpdateInstallState.ReadyToInstall(apkFile.absolutePath)
                        installDownloadedApk()
                    }
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    _updateInstallState.value = UpdateInstallState.Failed
                }
            )
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _updateInstallState.value = UpdateInstallState.Idle
    }

    fun installDownloadedApk() {
        val context = getApplication<Application>()
        val path = (_updateInstallState.value as? UpdateInstallState.ReadyToInstall)?.apkFilePath
        val apkFile = path?.let(::File)?.takeIf { it.exists() }
            ?: updaterRepo.findVerifiedCachedApk(context)

        if (apkFile == null || !updaterRepo.verifyDownloadedApk(context, apkFile)) {
            apkFile?.delete()
            _updateInstallState.value = UpdateInstallState.Incompatible
            return
        }

        if (!updaterRepo.canRequestPackageInstalls(context)) {
            _updateInstallState.value = UpdateInstallState.PermissionRequired
            return
        }

        _updateInstallState.value = UpdateInstallState.ReadyToInstall(apkFile.absolutePath)
        if (!updaterRepo.launchApkInstaller(context, apkFile)) {
            _updateInstallState.value = UpdateInstallState.Failed
        }
    }

    fun onInstallPermissionReturned() {
        val context = getApplication<Application>()
        if (_updateInstallState.value is UpdateInstallState.PermissionRequired &&
            updaterRepo.canRequestPackageInstalls(context)
        ) {
            installDownloadedApk()
        }
    }
}
