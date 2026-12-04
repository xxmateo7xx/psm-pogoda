package com.example.lab7

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.lab7.ui.theme.Lab7Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.roundToInt

data class WeatherData(
    val cityName: String,
    val temperature: Int,
    val description: String,
    val feelsLike: Int,
    val humidity: Int,
    val windSpeed: Double
)

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val data: WeatherData) : WeatherUiState
    data class Error(val message: String) : WeatherUiState
}

class WeatherViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private var requestStarted = false

    fun loadWeatherOnce(city: String) {
        if (requestStarted) return
        requestStarted = true

        viewModelScope.launch {
            _uiState.value = WeatherUiState.Loading
            _uiState.value = fetchWeatherResult(city)
        }
    }
}

class WeatherActivity : ComponentActivity() {
    private val viewModel: WeatherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val city = intent?.getStringExtra(EXTRA_CITY).orEmpty()

        viewModel.loadWeatherOnce(city)

        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsState()

            LaunchedEffect(uiState) {
                when (val state = uiState) {
                    is WeatherUiState.Success -> {
                        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putString(KEY_LAST_CITY, city.trim())
                            .apply()
                    }
                    is WeatherUiState.Error -> {
                        val resultIntent = Intent().apply {
                            putExtra(EXTRA_ERROR_MESSAGE, state.message)
                        }
                        setResult(Activity.RESULT_CANCELED, resultIntent)
                        finish()
                    }
                    is WeatherUiState.Loading -> Unit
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
fun WeatherScreen(uiState: WeatherUiState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        when (uiState) {
            is WeatherUiState.Loading -> {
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
            is WeatherUiState.Success -> {
                val data = uiState.data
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
            is WeatherUiState.Error -> {
            }
        }
    }
}

private suspend fun fetchWeatherResult(city: String): WeatherUiState = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        val encodedCity = URLEncoder.encode(city, StandardCharsets.UTF_8.name())
        val lang = Locale.getDefault().language
        val apiKey = BuildConfig.OPENWEATHER_API_KEY

        val urlString = "https://api.openweathermap.org/data/2.5/weather" +
                "?q=$encodedCity&appid=$apiKey&units=metric&lang=$lang"

        connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        Log.d("Lab7_HTTP", "HTTP $code: $body")

        when (code) {
            in 200..299 -> {
                val json = JSONObject(body)
                val cityName = json.optString("name", city)
                val main = json.getJSONObject("main")
                val temp = main.getDouble("temp").roundToInt()
                val feelsLike = main.getDouble("feels_like").roundToInt()
                val humidity = main.getInt("humidity")

                val weatherObj = json.getJSONArray("weather").getJSONObject(0)
                val description = weatherObj.optString("description", "")
                val windSpeed = json.optJSONObject("wind")?.optDouble("speed", 0.0) ?: 0.0

                WeatherUiState.Success(
                    WeatherData(
                        cityName = cityName,
                        temperature = temp,
                        description = description,
                        feelsLike = feelsLike,
                        humidity = humidity,
                        windSpeed = windSpeed
                    )
                )
            }
            404 -> WeatherUiState.Error("Nie znaleziono miasta „$city”. Sprawdź pisownię.")
            401 -> WeatherUiState.Error("Błąd autoryzacji (nieprawidłowy klucz API).")
            else -> WeatherUiState.Error("Błąd serwera (kod HTTP $code).")
        }
    } catch (e: IOException) {
        Log.e("Lab7_HTTP", "Brak sieci lub timeout", e)
        WeatherUiState.Error("Brak połączenia z internetem lub przekroczono limit czasu.")
    } catch (e: JSONException) {
        Log.e("Lab7_HTTP", "Nieoczekiwany format JSON", e)
        WeatherUiState.Error("Otrzymano nieprawidłową odpowiedź z serwera.")
    } catch (e: Exception) {
        Log.e("Lab7_HTTP", "Nieoczekiwany błąd", e)
        WeatherUiState.Error("Wystąpił nieoczekiwany błąd podczas pobierania danych.")
    } finally {
        connection?.disconnect()
    }
}