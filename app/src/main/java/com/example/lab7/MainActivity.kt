package com.example.lab7

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lab7.ui.theme.Lab7Theme

const val EXTRA_CITY = "com.example.lab7.EXTRA_CITY"
const val EXTRA_ERROR_MESSAGE = "com.example.lab7.EXTRA_ERROR_MESSAGE"
const val PREFS_NAME = "weather_prefs"
const val KEY_LAST_CITY = "last_valid_city"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Lab7Theme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    CityInputScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = "Brak dostępu do internetu — sprawdź połączenie sieciowe",
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
fun CityInputScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val networkMonitor = remember(context) { NetworkMonitor(context) }
    val isOnline by networkMonitor.isOnlineFlow.collectAsStateWithLifecycle(
        initialValue = networkMonitor.isCurrentlyValidatedOnline()
    )

    val prefs = remember {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    var city by rememberSaveable {
        mutableStateOf(prefs.getString(KEY_LAST_CITY, "") ?: "")
    }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var isNavigating by remember { mutableStateOf(false) }

    val weatherLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isNavigating = false
        if (result.resultCode == Activity.RESULT_CANCELED) {
            val returnedError = result.data?.getStringExtra(EXTRA_ERROR_MESSAGE)
            if (!returnedError.isNullOrBlank()) {
                errorMessage = returnedError
            }
        }
    }

    LaunchedEffect(Unit) {
        isNavigating = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!isOnline) {
            OfflineBanner()
        }

        Text(
            text = "Pogoda",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = city,
            onValueChange = {
                city = it
                errorMessage = null
            },
            label = { Text("Nazwa miasta") },
            isError = errorMessage != null,
            supportingText = {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                if (!isNavigating && city.isNotBlank() && isOnline) {
                    isNavigating = true
                    errorMessage = null
                    val intent = Intent(context, WeatherActivity::class.java).apply {
                        putExtra(EXTRA_CITY, city.trim())
                    }
                    weatherLauncher.launch(intent)
                }
            },
            enabled = city.isNotBlank() && !isNavigating && isOnline,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(text = "Sprawdź pogodę", fontSize = 16.sp)
        }
    }
}