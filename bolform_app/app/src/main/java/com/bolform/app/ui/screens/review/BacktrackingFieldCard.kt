package com.bolform.app.ui.screens.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bolform.app.data.model.ReviewAction
import com.bolform.app.ui.theme.ErrorRed
import com.bolform.app.ui.theme.PrimaryBlue
import com.bolform.app.ui.theme.SuccessGreen
import com.bolform.app.ui.theme.WarningAmber

/**
 * Card displaying an extracted field with exact source clause backtracking,
 * explicit ASK BACK vs CONFIRM distinction, one-tap confirmation, and in-place editing.
 */
@Composable
fun BacktrackingFieldCard(
    fieldLabel: String,
    fieldName: String,
    currentValue: String?,
    sourceClause: String?,
    isIssue: Boolean,
    issueMessage: String?,
    reviewAction: ReviewAction = ReviewAction.NONE,
    onSaveValue: (String) -> Unit,
    onConfirmValue: (() -> Unit)? = null
) {
    var isEditing by remember { mutableStateOf(false) }
    var editInput by remember(currentValue) { mutableStateOf(currentValue ?: "") }

    val effectiveAction = when {
        reviewAction != ReviewAction.NONE -> reviewAction
        isIssue && currentValue.isNullOrBlank() -> ReviewAction.ASK_BACK
        isIssue -> ReviewAction.CONFIRM
        else -> ReviewAction.NONE
    }

    val borderColor = when (effectiveAction) {
        ReviewAction.ASK_BACK -> ErrorRed
        ReviewAction.CONFIRM -> WarningAmber
        ReviewAction.NONE -> Color(0xFFE0E0E0)
    }

    Card(
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = fieldLabel,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = Color.DarkGray
                    )
                    if (effectiveAction == ReviewAction.ASK_BACK) {
                        Surface(
                            color = Color(0xFFFFEBEE),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "ASK BACK",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ErrorRed,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (effectiveAction == ReviewAction.CONFIRM) {
                        Surface(
                            color = Color(0xFFFFF8E1),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "CONFIRM",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = WarningAmber,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (effectiveAction == ReviewAction.CONFIRM && !currentValue.isNullOrBlank() && onConfirmValue != null && !isEditing) {
                        IconButton(
                            onClick = onConfirmValue,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Confirm $fieldLabel",
                                tint = SuccessGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { isEditing = !isEditing },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit $fieldLabel",
                            tint = PrimaryBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (!isEditing) {
                Text(
                    text = currentValue ?: "Not Recorded / Missing",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (currentValue.isNullOrBlank()) ErrorRed else Color.Black,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = editInput,
                        onValueChange = { editInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSaveValue(editInput)
                            isEditing = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Text("Save", fontSize = 12.sp)
                    }
                }
            }

            // Backtracking source sentence view
            if (!sourceClause.isNullOrBlank()) {
                Surface(
                    color = Color(0xFFF5F5F5),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        Text(
                            text = "Source Clause (Dictated):",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Gray
                        )
                        Text(
                            text = "\"$sourceClause\"",
                            fontSize = 12.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            color = Color(0xFF37474F)
                        )
                    }
                }
            }

            // Issue explanation
            if (isIssue && !issueMessage.isNullOrBlank()) {
                val msgColor = if (effectiveAction == ReviewAction.ASK_BACK) ErrorRed else WarningAmber
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = msgColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = issueMessage,
                        fontSize = 12.sp,
                        color = msgColor,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
