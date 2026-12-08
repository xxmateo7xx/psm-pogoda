package com.example.lab7

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class WeatherResponseDto(
    val name: String,
    val main: MainDto,
    val weather: List<WeatherConditionDto> = emptyList(),
    val wind: WindDto? = null
)

@Serializable
data class MainDto(
    val temp: Double,
    @SerialName("feels_like")
    val feelsLike: Double,
    val humidity: Int
)

@Serializable
data class WeatherConditionDto(
    val description: String = "",
    val icon: String = ""
)

@Serializable
data class WindDto(
    val speed: Double = 0.0
)

interface OpenWeatherApiService {
    @GET("weather")
    suspend fun getCurrentWeather(
        @Query("q") city: String,
        @Query("appid") apiKey: String,
        @Query("units") units: String = "metric",
        @Query("lang") lang: String = "pl"
    ): WeatherResponseDto
}

object WeatherNetworkClient {
    val json = Json {
        ignoreUnknownKeys = true
    }

    val api: OpenWeatherApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.openweathermap.org/data/2.5/")
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenWeatherApiService::class.java)
    }
}