package com.example.lab7

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WeatherParsingTest {

    @Test
    fun parsesRealOpenWeatherResponseCorrectly() {
        val stream = javaClass.classLoader?.getResourceAsStream("sample_weather_response.json")
        assertNotNull("Nie znaleziono pliku sample_weather_response.json w src/test/resources", stream)

        val jsonText = stream!!.bufferedReader().use { it.readText() }
        val dto = WeatherNetworkClient.json.decodeFromString<WeatherResponseDto>(jsonText)

        assertEquals("Tarnów", dto.name)
        assertEquals(12.34, dto.main.temp, 0.001)
        assertEquals(11.45, dto.main.feelsLike, 0.001)
        assertEquals(76, dto.main.humidity)
        assertEquals(4.12, dto.wind?.speed ?: 0.0, 0.001)
        assertEquals("zachmurzenie umiarkowane", dto.weather.first().description)
        assertEquals("04n", dto.weather.first().icon)
    }

    @Test
    fun ignoresAdditionalUnknownFieldsWithoutChangingCode() {
        val jsonWithExtraFields = """
            {
              "name": "Tokyo",
              "extra_top_level_field": "nowe_pole_z_serwisu",
              "rain_probability": 0.42,
              "main": {
                "temp": 12.0,
                "feels_like": 10.8,
                "humidity": 65,
                "future_api_metric": 999
              },
              "weather": [
                {
                  "description": "bezchmurnie",
                  "icon": "01n",
                  "unmapped_flag": true
                }
              ],
              "wind": {
                "speed": 3.5,
                "gust_extra": 7.1
              }
            }
        """.trimIndent()

        val dto = WeatherNetworkClient.json.decodeFromString<WeatherResponseDto>(jsonWithExtraFields)

        assertEquals("Tokyo", dto.name)
        assertEquals(12.0, dto.main.temp, 0.001)
        assertEquals(10.8, dto.main.feelsLike, 0.001)
        assertEquals(65, dto.main.humidity)
        assertEquals("01n", dto.weather.first().icon)
    }
}