package com.bolform.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.bolform.app.ui.navigation.Screen
import com.bolform.app.ui.screens.link.LinkAppsScreen
import com.bolform.app.ui.screens.report.ReportScreen
import com.bolform.app.ui.screens.review.ReviewScreen
import com.bolform.app.ui.screens.transcript.TranscriptScreen
import com.bolform.app.ui.theme.BolFormTheme
import com.bolform.app.ui.viewmodel.BolFormViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: BolFormViewModel by viewModels()
    private var initialRoute by mutableStateOf<String>(Screen.Dictation.route)

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Request notification permission on Android 13+ (minSdk 33)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        handleIntent(intent)

        setContent {
            BolFormTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var currentScreen by remember { mutableStateOf(initialRoute) }

                    Scaffold(
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = currentScreen == Screen.Dictation.route,
                                    onClick = { currentScreen = Screen.Dictation.route },
                                    icon = { Icon(Icons.Default.Mic, contentDescription = "Dictate") },
                                    label = { Text("Dictate") }
                                )
                                NavigationBarItem(
                                    selected = currentScreen == Screen.Review.route,
                                    onClick = { currentScreen = Screen.Review.route },
                                    icon = { Icon(Icons.Default.FactCheck, contentDescription = "Review") },
                                    label = { Text("Review") }
                                )
                                NavigationBarItem(
                                    selected = currentScreen == Screen.LinkPortals.route,
                                    onClick = { currentScreen = Screen.LinkPortals.route },
                                    icon = { Icon(Icons.Default.Link, contentDescription = "Link Apps") },
                                    label = { Text("Link") }
                                )
                                NavigationBarItem(
                                    selected = currentScreen == Screen.Report.route,
                                    onClick = { currentScreen = Screen.Report.route },
                                    icon = { Icon(Icons.Default.Assignment, contentDescription = "Report") },
                                    label = { Text("Report") }
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.padding(innerPadding)) {
                            when (currentScreen) {
                                Screen.Dictation.route -> {
                                    TranscriptScreen(
                                        viewModel = viewModel,
                                        onNavigateToReview = { currentScreen = Screen.Review.route }
                                    )
                                }
                                Screen.Review.route -> {
                                    ReviewScreen(
                                        viewModel = viewModel,
                                        onNavigateToReport = { currentScreen = Screen.Report.route },
                                        onBack = { currentScreen = Screen.Dictation.route }
                                    )
                                }
                                Screen.LinkPortals.route -> {
                                    LinkAppsScreen(viewModel = viewModel)
                                }
                                Screen.Report.route -> {
                                    ReportScreen(
                                        viewModel = viewModel,
                                        onNewVisit = {
                                            viewModel.startNextPersonSameHousehold()
                                            currentScreen = Screen.Dictation.route
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getStringExtra("NAVIGATE_TO") == "REPORT") {
            initialRoute = Screen.Report.route
        }
    }
}
