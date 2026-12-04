package com.example.lab7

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
import com.example.lab7.ui.theme.Lab7Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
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

class WeatherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val city = intent?.getStringExtra(EXTRA_CITY).orEmpty()

        enableEdgeToEdge()
        setContent {
            Lab7Theme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    WeatherScreen(
                        city = city,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun WeatherScreen(city: String, modifier: Modifier = Modifier) {
    var weather by remember { mutableStateOf<WeatherData?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(city) {
        try {
            weather = fetchWeather(city)
        } catch (e: Exception) {
            Log.e("Lab7_HTTP", "Błąd pobierania pogody", e)
            errorMessage = "Błąd: ${e.message}"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        when {
            weather != null -> {
                val data = weather!!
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
            errorMessage != null -> {
                Text(text = errorMessage!!, color = MaterialTheme.colorScheme.error, fontSize = 16.sp)
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

private suspend fun fetchWeather(city: String): WeatherData = withContext(Dispatchers.IO) {
    val encodedCity = URLEncoder.encode(city, StandardCharsets.UTF_8.name())
    val lang = Locale.getDefault().language
    val apiKey = BuildConfig.OPENWEATHER_API_KEY

    val urlString = "https://api.openweathermap.org/data/2.5/weather" +
            "?q=$encodedCity&appid=$apiKey&units=metric&lang=$lang"

    val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 5000
        readTimeout = 5000
    }

    try {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream.bufferedReader().use { it.readText() }
        Log.d("Lab7_HTTP", "HTTP $code: $body")

        if (code !in 200..299) {
            throw RuntimeException("Kod HTTP $code")
        }

        val json = JSONObject(body)
        val cityName = json.optString("name", city)
        val main = json.getJSONObject("main")
        val temp = main.getDouble("temp").roundToInt()
        val feelsLike = main.getDouble("feels_like").roundToInt()
        val humidity = main.getInt("humidity")

        val weatherObj = json.getJSONArray("weather").getJSONObject(0)
        val description = weatherObj.optString("description", "")
        val windSpeed = json.optJSONObject("wind")?.optDouble("speed", 0.0) ?: 0.0

        WeatherData(
            cityName = cityName,
            temperature = temp,
            description = description,
            feelsLike = feelsLike,
            humidity = humidity,
            windSpeed = windSpeed
        )
    } finally {
        connection.disconnect()
    }
}