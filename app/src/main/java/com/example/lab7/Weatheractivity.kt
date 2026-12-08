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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lab7.ui.theme.Lab7Theme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt

data class WeatherData(
    val cityName: String,
    val temperature: Int,
    val description: String,
    val feelsLike: Int,
    val humidity: Int,
    val windSpeed: Double,
    val iconCode: String
)

data class WeatherScreenUiState(
    val cityQuery: String = "",
    val weather: WeatherData? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val fatalReturnError: String? = null
)

class WeatherViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(WeatherScreenUiState())
    val uiState: StateFlow<WeatherScreenUiState> = _uiState.asStateFlow()

    private var initialized = false

    fun initialize(city: String) {
        if (initialized) return
        initialized = true

        _uiState.update { it.copy(cityQuery = city) }
        fetchWeather(city = city, isInitialLoad = true)
    }

    private fun fetchWeather(city: String, isInitialLoad: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val lang = Locale.getDefault().language
                val dto = WeatherNetworkClient.api.getCurrentWeather(
                    city = city,
                    apiKey = BuildConfig.OPENWEATHER_API_KEY,
                    lang = lang
                )
                Log.d("Lab8_HTTP", "WeatherViewModel fetch success for '$city': $dto")

                val condition = dto.weather.firstOrNull()
                val weatherData = WeatherData(
                    cityName = dto.name.ifBlank { city },
                    temperature = dto.main.temp.roundToInt(),
                    description = condition?.description.orEmpty(),
                    feelsLike = dto.main.feelsLike.roundToInt(),
                    humidity = dto.main.humidity,
                    windSpeed = dto.wind?.speed ?: 0.0,
                    iconCode = condition?.icon.orEmpty()
                )

                _uiState.update {
                    it.copy(
                        weather = weatherData,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            } catch (e: HttpException) {
                Log.e("Lab8_HTTP", "HTTP ${e.code()}", e)
                val msg = when (e.code()) {
                    404 -> "Nie znaleziono miasta „$city”. Sprawdź pisownię."
                    401 -> "Błąd autoryzacji (nieprawidłowy klucz API)."
                    else -> "Błąd serwera (kod HTTP ${e.code()})."
                }
                handleError(msg, isInitialLoad)
            } catch (e: IOException) {
                Log.e("Lab8_HTTP", "Brak sieci lub timeout", e)
                handleError("Brak połączenia z internetem lub przekroczono limit czasu.", isInitialLoad)
            } catch (e: SerializationException) {
                Log.e("Lab8_HTTP", "Nieoczekiwany format JSON", e)
                handleError("Otrzymano nieprawidłową odpowiedź z serwera.", isInitialLoad)
            } catch (e: Exception) {
                Log.e("Lab8_HTTP", "Nieoczekiwany błąd", e)
                handleError("Wystąpił nieoczekiwany błąd podczas pobierania danych.", isInitialLoad)
            }
        }
    }

    private fun handleError(message: String, isInitialLoad: Boolean) {
        if (isInitialLoad && _uiState.value.weather == null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    fatalReturnError = message
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = message
                )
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
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun WeatherScreen(uiState: WeatherScreenUiState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        when {
            uiState.isLoading && uiState.weather == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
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
                Text(
                    text = data.cityName,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${data.temperature}°C",
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = data.description.replaceFirstChar { it.uppercase() },
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.primary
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