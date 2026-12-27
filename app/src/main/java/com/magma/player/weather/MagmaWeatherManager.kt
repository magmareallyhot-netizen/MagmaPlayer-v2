package com.magma.player.weather

import com.magma.player.R
import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

data class WeatherUiState(
    val settings: AtmosphereSettings,
    val snapshot: WeatherSnapshot? = null,
    val now: Long = Instant.now().epochSecond,
    val updating: Boolean = false,
    val offline: Boolean = false,
    val status: Int? = null,
    val cities: List<WeatherPlace> = emptyList(),
    val searching: Boolean = false,
    val searchStatus: Int? = null,
) {
    val stale: Boolean
        get() = snapshot != null && (offline || status != null || now - snapshot.fetchedAt >= 3600)
}

class MagmaWeatherManager(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("magma-atmosphere", 0)
    private val location = MagmaLocationManager(application)
    private val cache = WeatherCache(application)
    private val connectivity = application.getSystemService(ConnectivityManager::class.java)
    private val cacheLock = Mutex()
    private val mutable = MutableStateFlow(WeatherUiState(AtmosphereSettings.load(prefs)))
    val state = mutable.asStateFlow()
    private var updateJob: Job? = null
    private var searchJob: Job? = null
    private var lastAttempt = -60_000L
    private var lastSearch = -5_000L
    private var foreground = false
    private var cacheLoaded = false
    private var generation = 0

    init {
        viewModelScope.launch {
            val initialGeneration = generation
            val stored = withContext(Dispatchers.IO) { cacheLock.withLock { cache.read() } }
            val settings = mutable.value.settings
            if (initialGeneration == generation && stored?.source == settings.sourceKey &&
                (!settings.useLocation || location.allowed()) && mutable.value.snapshot == null
            ) mutable.update { it.copy(snapshot = stored?.snapshot) }
            cacheLoaded = true
            if (foreground) refresh()
        }
    }

    suspend fun foregroundUpdates() {
        foreground = true
        try {
            while (true) {
                val now = Instant.now().epochSecond
                mutable.update { it.copy(now = now, offline = !online()) }
                if (mutable.value.settings.useLocation && !location.allowed()) {
                    change { it.copy(useLocation = false) }
                    if (mutable.value.settings.city == null) {
                        mutable.update { it.copy(status = R.string.weather_needs_source) }
                    }
                }
                refresh()
                delay(30_000)
            }
        } finally {
            foreground = false
            updateJob?.cancel()
            searchJob?.cancel()
        }
    }

    fun change(transform: (AtmosphereSettings) -> AtmosphereSettings) {
        val previous = mutable.value.settings
        val settings = transform(previous)
        if (previous == settings) return
        settings.save(prefs)
        if (previous.sourceKey != settings.sourceKey) {
            generation++
            updateJob?.cancel()
            updateJob = null
            mutable.update { it.copy(settings = settings, snapshot = null, status = null, updating = false) }
            viewModelScope.launch(Dispatchers.IO) { cacheLock.withLock { cache.clear() } }
            if (settings.sourceKey != null) refresh(force = true, newSource = true)
        } else {
            mutable.update { it.copy(settings = settings) }
            if (foreground && settings.refreshAutomatically && !previous.refreshAutomatically) refresh()
        }
    }

    fun refresh(force: Boolean = false) = refresh(force, newSource = false)

    private fun refresh(force: Boolean, newSource: Boolean) {
        if (!cacheLoaded && !force) return
        val current = mutable.value
        val settings = current.settings
        val source = settings.sourceKey ?: return
        if (updateJob?.isActive == true || (!force && !settings.refreshAutomatically)) return
        val now = Instant.now().epochSecond
        if (!force && current.snapshot?.let { now - it.fetchedAt in 0 until AUTO_REFRESH_SECONDS } == true) return
        val recentAttempt = prefs.getLong("lastForecastAttempt", 0)
        if (!force && now - recentAttempt in 0 until AUTO_REFRESH_SECONDS) return
        if (now < prefs.getLong("forecastRetry", 0)) {
            mutable.update { it.copy(status = R.string.weather_limit) }
            return
        }
        if (!online()) {
            mutable.update { it.copy(offline = true, status = R.string.weather_offline) }
            return
        }
        val elapsed = SystemClock.elapsedRealtime()
        val cooldown = if (force) 15_000L else AUTO_REFRESH_SECONDS * 1000
        if (!newSource && lastAttempt >= 0 && elapsed - lastAttempt < cooldown) return
        val requestGeneration = generation
        lastAttempt = elapsed
        updateJob = viewModelScope.launch {
            mutable.update { it.copy(updating = true, offline = false, status = null) }
            try {
                val place = if (settings.useLocation) location.nearby() else settings.city
                if (place == null) {
                    mutable.update { it.copy(status = R.string.weather_no_location) }
                    return@launch
                }
                prefs.edit().putLong("lastForecastAttempt", Instant.now().epochSecond).apply()
                val raw = OpenMeteo.forecast(place)
                val fetchedAt = Instant.now().epochSecond
                val snapshot = withContext(Dispatchers.Default) { OpenMeteo.parse(place, fetchedAt, raw) }
                mutable.update { it.copy(snapshot = snapshot, now = fetchedAt) }
                withContext(Dispatchers.IO) { cacheLock.withLock { cache.write(source, snapshot, raw) } }
            } catch (error: CancellationException) {
                if (requestGeneration == generation) lastAttempt = -1L
                throw error
            } catch (error: Exception) {
                recordLimit(error, "forecastRetry")
                mutable.update { it.copy(status = errorMessage(error)) }
            } finally {
                if (requestGeneration == generation) mutable.update { it.copy(updating = false) }
            }
        }
    }

    fun search(name: String) {
        val query = name.trim().take(100)
        if (query.length < 2 || searchJob?.isActive == true) return
        val now = Instant.now().epochSecond
        if (now < prefs.getLong("cityRetry", 0)) {
            mutable.update { it.copy(searchStatus = R.string.weather_limit) }
            return
        }
        val elapsed = SystemClock.elapsedRealtime()
        if (elapsed - lastSearch < 1500) return
        lastSearch = elapsed
        searchJob = viewModelScope.launch {
            mutable.update { it.copy(searching = true, cities = emptyList(), searchStatus = null) }
            try {
                val results = OpenMeteo.cities(query)
                mutable.update { it.copy(cities = results, searchStatus = if (results.isEmpty()) R.string.weather_no_city else null) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                recordLimit(error, "cityRetry")
                mutable.update { it.copy(searchStatus = errorMessage(error)) }
            } finally {
                mutable.update { it.copy(searching = false) }
            }
        }
    }

    fun chooseCity(place: WeatherPlace) {
        mutable.update { it.copy(cities = emptyList(), searchStatus = null) }
        change { it.copy(city = place, useLocation = false) }
    }

    private companion object {
        const val AUTO_REFRESH_SECONDS = 30 * 60L
    }

    private fun online(): Boolean {
        val active = connectivity?.activeNetwork ?: return false
        return connectivity.getNetworkCapabilities(active)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    private fun recordLimit(error: Exception, key: String) {
        if (error is WeatherHttpError && error.status == 429) {
            prefs.edit().putLong(key, Instant.now().epochSecond +
                (error.retrySeconds ?: 3600L).coerceAtLeast(60L)).apply()
        }
    }

    private fun errorMessage(error: Exception): Int = when {
        error is WeatherHttpError && error.status == 429 -> R.string.weather_limit
        error is org.json.JSONException || error is IllegalArgumentException -> R.string.weather_invalid
        else -> R.string.weather_unreachable
    }
}
