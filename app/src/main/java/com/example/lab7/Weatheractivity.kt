package com.example.lab7

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.example.lab7.ui.theme.Lab7Theme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

data class WeatherData(
    val cityName: String,
    val temperature: Int,
    val description: String,
    val feelsLike: Int,
    val humidity: Int,
    val windSpeed: Double,
    val iconCode: String,
    val lastUpdatedTime: String
)

data class WeatherScreenUiState(
    val cityQuery: String = "",
    val weather: WeatherData? = null,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val refreshErrorMessage: String? = null,
    val fatalReturnError: String? = null
)

class WeatherViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(WeatherScreenUiState())
    val uiState: StateFlow<WeatherScreenUiState> = _uiState.asStateFlow()

    private var initialized = false
    private var autoRefreshJob: Job? = null
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun initialize(city: String) {
        if (initialized) return
        initialized = true

        _uiState.update { it.copy(cityQuery = city) }
        fetchWeather(city = city, reason = "INITIAL", isInitialLoad = true)
    }

    fun refreshManually() {
        val city = _uiState.value.cityQuery
        if (city.isBlank() || _uiState.value.isRefreshing) return
        fetchWeather(city = city, reason = "PULL_TO_REFRESH", isInitialLoad = false)
    }

    fun startAutoRefresh() {
        if (autoRefreshJob?.isActive == true) return
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(5 * 60 * 1000L)
                val city = _uiState.value.cityQuery
                if (city.isNotBlank() && !_uiState.value.isRefreshing) {
                    fetchWeather(city = city, reason = "AUTO_5_MIN", isInitialLoad = false)
                }
            }
        }
    }

    fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    private fun fetchWeather(city: String, reason: String, isInitialLoad: Boolean) {
        viewModelScope.launch {
            val requestTime = LocalTime.now().format(timeFormatter)
            Log.d("Lab8_HTTP", "[$requestTime] Start zapytania ($reason) dla: $city")

            _uiState.update {
                it.copy(
                    isInitialLoading = isInitialLoad && it.weather == null,
                    isRefreshing = !isInitialLoad,
                    refreshErrorMessage = null
                )
            }

            try {
                val lang = Locale.getDefault().language
                val dto = WeatherNetworkClient.api.getCurrentWeather(
                    city = city,
                    apiKey = BuildConfig.OPENWEATHER_API_KEY,
                    lang = lang
                )
                val doneTime = LocalTime.now().format(timeFormatter)
                Log.d("Lab8_HTTP", "[$doneTime] Sukces ($reason): $dto")

                val condition = dto.weather.firstOrNull()
                val weatherData = WeatherData(
                    cityName = dto.name.ifBlank { city },
                    temperature = dto.main.temp.roundToInt(),
                    description = condition?.description.orEmpty(),
                    feelsLike = dto.main.feelsLike.roundToInt(),
                    humidity = dto.main.humidity,
                    windSpeed = dto.wind?.speed ?: 0.0,
                    iconCode = condition?.icon.orEmpty(),
                    lastUpdatedTime = doneTime
                )

                _uiState.update {
                    it.copy(
                        weather = weatherData,
                        refreshErrorMessage = null
                    )
                }
            } catch (e: HttpException) {
                Log.e("Lab8_HTTP", "HTTP ${e.code()} ($reason)", e)
                val msg = when (e.code()) {
                    404 -> "Nie znaleziono miasta „$city”. Sprawdź pisownię."
                    401 -> "Błąd autoryzacji (nieprawidłowy klucz API)."
                    else -> "Błąd serwera (kod HTTP ${e.code()})."
                }
                handleError(msg, isInitialLoad)
            } catch (e: IOException) {
                Log.e("Lab8_HTTP", "Brak sieci lub timeout ($reason)", e)
                handleError("Brak połączenia z internetem. Pokazano ostatnie pobrane dane.", isInitialLoad)
            } catch (e: SerializationException) {
                Log.e("Lab8_HTTP", "Nieoczekiwany format JSON ($reason)", e)
                handleError("Otrzymano nieprawidłową odpowiedź z serwera.", isInitialLoad)
            } catch (e: Exception) {
                Log.e("Lab8_HTTP", "Nieoczekiwany błąd ($reason)", e)
                handleError("Wystąpił nieoczekiwany błąd podczas odświeżania.", isInitialLoad)
            } finally {
                _uiState.update {
                    it.copy(
                        isInitialLoading = false,
                        isRefreshing = false
                    )
                }
            }
        }
    }

    private fun handleError(message: String, isInitialLoad: Boolean) {
        if (isInitialLoad && _uiState.value.weather == null) {
            _uiState.update {
                it.copy(fatalReturnError = message)
            }
        } else {
            _uiState.update {
                it.copy(refreshErrorMessage = message)
            }
        }
    }
}

class WeatherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val city = intent?.getStringExtra(EXTRA_CITY).orEmpty()

        enableEdgeToEdge()
        setContent {
            val viewModel: WeatherViewModel = viewModel()
            LaunchedEffect(city) {
                viewModel.initialize(city)
            }

            LifecycleEventEffect(Lifecycle.Event.ON_START) {
                viewModel.startAutoRefresh()
            }

            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                viewModel.stopAutoRefresh()
            }

            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.weather) {
                if (uiState.weather != null) {
                    getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_LAST_CITY, city.trim())
                        .apply()
                }
            }

            LaunchedEffect(uiState.fatalReturnError) {
                val returnError = uiState.fatalReturnError
                if (returnError != null) {
                    val resultIntent = Intent().apply {
                        putExtra(EXTRA_ERROR_MESSAGE, returnError)
                    }
                    setResult(Activity.RESULT_CANCELED, resultIntent)
                    finish()
                }
            }

            Lab7Theme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    WeatherScreen(
                        uiState = uiState,
                        onRefresh = { viewModel.refreshManually() },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    uiState: WeatherScreenUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when {
                uiState.isInitialLoading && uiState.weather == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text("Pobieranie aktualnej pogody...", fontSize = 16.sp)
                        }
                    }
                }
                uiState.weather != null -> {
                    val data = uiState.weather

                    if (uiState.refreshErrorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.refreshErrorMessage,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                                fontSize = 14.sp
                            )
                        }
                    }

                    Text(
                        text = data.cityName,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (data.iconCode.isNotBlank()) {
                            AsyncImage(
                                model = "https://openweathermap.org/img/wn/${data.iconCode}@2x.png",
                                contentDescription = data.description.ifBlank { "Ikona warunków pogodowych" },
                                placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceVariant),
                                error = ColorPainter(MaterialTheme.colorScheme.errorContainer),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(72.dp)
                            )
                        }
                        Text(
                            text = "${data.temperature}°C",
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = data.description.replaceFirstChar { it.uppercase() },
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Ostatnia aktualizacja: ${data.lastUpdatedTime}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider()

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Temperatura odczuwalna: ${data.feelsLike}°C", fontSize = 16.sp)
                            Text("Wilgotność: ${data.humidity}%", fontSize = 16.sp)
                            Text("Prędkość wiatru: ${data.windSpeed} m/s", fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}