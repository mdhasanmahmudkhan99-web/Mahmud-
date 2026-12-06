package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.SomitiRole
import com.example.ui.SomitiUiState
import com.example.ui.theme.DangerRed

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SomitiUiState.Ready,
    isBusy: Boolean,
    onSaveSettings: (name: String, tagline: String, defaultFee: Long, ticker: String) -> Unit,
    onSelectPreviewRole: (SomitiRole?) -> Unit,
    onResetDemoDataClick: () -> Unit,
) {
    var name by remember(state.somiti.committeeName) { mutableStateOf(state.somiti.committeeName) }
    var tagline by remember(state.somiti.tagline) { mutableStateOf(state.somiti.tagline) }
    var feeText by remember(state.somiti.defaultMonthlyFee) { mutableStateOf(state.somiti.defaultMonthlyFee.toString()) }
    var ticker by remember(state.somiti.tickerBanner) { mutableStateOf(state.somiti.tickerBanner) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("settings_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("অ্যাপ কন্ট্রোল ও সেটিংস", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "সমিতির তথ্য, ব্যানার ঘোষণা এবং রোল প্রিভিউ নিয়ন্ত্রণ করুন",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Society Branding & Settings Form
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("সমিতির পরিচিতি ও ঘোষণা", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("সমিতির নাম *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_name_input"),
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = tagline,
                        onValueChange = { tagline = it },
                        label = { Text("ঠিকানা ও স্লোগান") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = { feeText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("ডিফল্ট মাসিক চাঁদা (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = ticker,
                        onValueChange = { ticker = it },
                        label = { Text("লাইভ টিকার ব্যানার (উপরের ঘোষণা)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Button(
                        onClick = {
                            onSaveSettings(
                                name,
                                tagline,
                                feeText.toLongOrNull() ?: 500L,
                                ticker,
                            )
                        },
                        enabled = !isBusy && name.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("save_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("সেটিংস সংরক্ষণ করুন")
                    }
                }
            }
        }

        // Role Preview Switcher
        if (state.canPreviewRoles) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("রোল প্রিভিউ মোড", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "অন্যান্য পদবীর সদস্যরা অ্যাপটি কীভাবে দেখেন তা তাৎক্ষণিক পরীক্ষা করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SomitiRole.entries.forEach { role ->
                                FilterChip(
                                    selected = state.effectiveRole == role,
                                    onClick = {
                                        onSelectPreviewRole(if (role == state.actualRole) null else role)
                                    },
                                    label = { Text(role.labelBn) },
                                    modifier = Modifier.testTag("preview_role_chip_${role.wireValue}"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Reset Demo Data
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("নমুনা ডাটা রিসেট", style = MaterialTheme.typography.titleMedium, color = DangerRed)
                    Text(
                        text = "বর্তমান সদস্য, লেনদেন ও নোটিশ মুছে দিয়ে প্রাথমিক নমুনা ডাটা পুনরায় লোড করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onResetDemoDataClick,
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        border = BorderStroke(1.dp, DangerRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("reset_demo_data_button"),
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("প্রাথমিক ডাটা রিসেট করুন")
                    }
                }
            }
        }
    }
}
