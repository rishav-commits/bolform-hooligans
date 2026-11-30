package com.bolform.app.ui.screens.report

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FillJobStatus
import com.bolform.app.ui.theme.*
import com.bolform.app.ui.viewmodel.BolFormViewModel

/**
 * Screen 3: Telemetry & Fill Job Status Report Screen.
 * Displays each job status (SAVED, NEEDS_ATTENTION, UNKNOWN),
 * failure reasons, duplicate check results, and detailed timings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    viewModel: BolFormViewModel,
    onNewVisit: () -> Unit
) {
    val allJobs by viewModel.allJobs.collectAsState()
    val dictationMs by viewModel.dictationMs.collectAsState()
    val editMs by viewModel.editMs.collectAsState()
    val validationMs by viewModel.validationMs.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("BolForm Execution Report", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PrimaryBlue,
                    titleContentColor = Color.White
                ),
                actions = {
                    IconButton(onClick = { viewModel.speakFullSavedReport() }) {
                        Icon(Icons.Default.VolumeUp, contentDescription = "Speak Full Details", tint = Color.White)
                    }
                    IconButton(onClick = { viewModel.stopTts() }) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop TTS", tint = Color.White)
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewVisit,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New Visit Dictation") },
                containerColor = PrimaryBlue,
                contentColor = Color.White
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Stage Timings Telemetry Summary
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(8.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Stage Latencies & Telemetry (On-Device):",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TimingBadge(label = "Dictation", ms = dictationMs)
                        TimingBadge(label = "Edit", ms = editMs)
                        TimingBadge(label = "Validation", ms = validationMs)
                    }
                }
            }

            // Fill Jobs List
            Text(
                text = "Form Fill Jobs (${allJobs.size}):",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )

            if (allJobs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No fill jobs executed yet. Dictate and approve a record to test auto-filling.",
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(allJobs) { job ->
                        JobReportCard(job)
                    }
                }
            }
        }
    }
}

@Composable
fun TimingBadge(label: String, ms: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 11.sp, color = Color.Gray)
        Text(
            text = if (ms > 1000) "${String.format("%.1f", ms / 1000.0)}s" else "${ms}ms",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = PrimaryBlue
        )
    }
}

@Composable
fun JobReportCard(job: FillJob) {
    val statusColor = when (job.status) {
        FillJobStatus.SAVED -> SuccessGreen
        FillJobStatus.NEEDS_ATTENTION -> ErrorRed
        FillJobStatus.UNKNOWN -> WarningAmber
        FillJobStatus.FILLING, FillJobStatus.VERIFYING -> PrimaryBlue
        else -> Color.Gray
    }

    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Profile: ${job.profileId}",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Surface(
                    color = statusColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = job.status.name,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "Job ID: ${job.jobId.take(8)}... | Visit: ${job.visitId.take(8)}...", fontSize = 11.sp, color = Color.Gray)

            // Timings
            if (job.status == FillJobStatus.SAVED) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(text = "Fill: ${job.fillMs}ms", fontSize = 12.sp, color = Color(0xFF2E7D32))
                    Text(text = "Verify: ${job.verifyMs}ms", fontSize = 12.sp, color = Color(0xFF2E7D32))
                    Text(text = "Attempts: ${job.attemptCount}", fontSize = 12.sp, color = Color.DarkGray)
                }
            }

            // Error details if failed
            if (job.status == FillJobStatus.NEEDS_ATTENTION || job.status == FillJobStatus.UNKNOWN) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = Color(0xFFFFF3E0),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        job.failedStep?.let {
                            Text(text = "Failed Step: $it", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color(0xFFD84315))
                        }
                        job.targetError?.let {
                            Text(text = "Detail: $it", fontSize = 11.sp, color = Color(0xFF4E342E))
                        }
                    }
                }
            }
        }
    }
}
