package com.bolform.app.ui.screens.link

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bolform.app.accessibility.BolFormAccessibilityService
import com.bolform.app.ui.theme.ErrorRed
import com.bolform.app.ui.theme.PrimaryBlue
import com.bolform.app.ui.theme.SuccessGreen
import com.bolform.app.ui.viewmodel.BolFormViewModel

/**
 * Tab for linking external target apps / government portals to BolForm's UI Navigator.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkAppsScreen(viewModel: BolFormViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val allProfiles by viewModel.allProfiles.collectAsState()
    var isServiceActive by remember { mutableStateOf(BolFormAccessibilityService.instance != null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isServiceActive = BolFormAccessibilityService.instance != null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var packageInput by remember { mutableStateOf("com.bolform.govmock") }
    var titleInput by remember { mutableStateOf("e-Swasthya Govt Portal") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Link Target Portals", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PrimaryBlue,
                    titleContentColor = Color.White
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Accessibility UI Navigator Status Card
            Surface(
                color = if (isServiceActive) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isServiceActive) "UI Navigator: ACTIVE" else "UI Navigator: DISABLED",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (isServiceActive) SuccessGreen else ErrorRed
                        )
                        Text(
                            text = if (isServiceActive) {
                                "Accessibility service is ready to crawl & fill linked apps."
                            } else {
                                "Enable BolForm Accessibility Service to auto-fill external portals."
                            },
                            fontSize = 11.sp,
                            color = Color.DarkGray
                        )
                    }
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isServiceActive) PrimaryBlue else ErrorRed
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (isServiceActive) "Settings" else "Enable", fontSize = 12.sp)
                    }
                }
            }

            // Link a New App / Portal Card
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Link New App / Government Portal",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = PrimaryBlue
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = packageInput == "com.bolform.govmock",
                            onClick = {
                                packageInput = "com.bolform.govmock"
                                titleInput = "e-Swasthya Govt Portal"
                            },
                            label = { Text("e-Swasthya", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = packageInput == "com.bolform.govsmall",
                            onClick = {
                                packageInput = "com.bolform.govsmall"
                                titleInput = "RCH Mini Govt Portal"
                            },
                            label = { Text("RCH Mini", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = packageInput == "org.odk.collect.android",
                            onClick = {
                                packageInput = "org.odk.collect.android"
                                titleInput = "ODK Collect Form"
                            },
                            label = { Text("ODK Collect", fontSize = 11.sp) }
                        )
                    }

                    OutlinedTextField(
                        value = packageInput,
                        onValueChange = { packageInput = it },
                        label = { Text("Target App Package Name", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Portal / Form Display Title", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val version = try {
                                context.packageManager.getPackageInfo(packageInput.trim(), 0).longVersionCode
                            } catch (_: Exception) { 1L }
                            viewModel.linkPortal(packageInput, titleInput, version)
                        },
                        enabled = packageInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                    ) {
                        Icon(Icons.Default.AddLink, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Link Portal for UI Crawling", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Linked Target Apps List
            Text(
                text = "Linked Target Apps (${allProfiles.size})",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )

            allProfiles.forEach { profile ->
                val installedVersion = remember(profile.targetPackage) {
                    try {
                        context.packageManager.getPackageInfo(profile.targetPackage, 0).longVersionCode
                    } catch (_: Exception) {
                        null
                    }
                }
                val isInstalled = installedVersion != null

                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = profile.formTitle, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(text = profile.targetPackage, fontSize = 11.sp, color = Color.Gray)
                            }
                            Surface(
                                color = if (isInstalled) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (isInstalled) "Installed (v$installedVersion)" else "Not Installed",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isInstalled) SuccessGreen else ErrorRed,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isInstalled) {
                                OutlinedButton(
                                    onClick = {
                                        val launchIntent = context.packageManager.getLaunchIntentForPackage(profile.targetPackage)
                                        if (launchIntent != null) {
                                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(launchIntent)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Open App", fontSize = 12.sp)
                                }
                            }
                            if (profile.profileId.startsWith("custom_")) {
                                OutlinedButton(
                                    onClick = { viewModel.unlinkPortal(profile.profileId) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed)
                                ) {
                                    Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Unlink", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
