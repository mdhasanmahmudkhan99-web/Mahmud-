package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MemberStatus
import com.example.data.model.NoticePriority
import com.example.data.model.Somiti
import com.example.data.model.SomitiMember
import com.example.data.model.SomitiNotice
import com.example.data.model.SomitiPayment
import com.example.data.model.SomitiRole
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldSoft
import com.example.util.formatDateBn
import com.example.util.formatTaka
import com.example.util.isValidEmail
import com.example.util.normalizeEmail
import com.example.util.todayIsoDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberEditorDialog(
    initialMember: SomitiMember?,
    defaultMonthlyFee: Long,
    canAssignPresident: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        memberCode: String,
        name: String,
        phone: String,
        email: String,
        role: SomitiRole,
        status: MemberStatus,
        monthlyFee: Long,
        totalExpected: Long,
        address: String,
    ) -> Unit,
) {
    val isSoleSuperAdminRecord = initialMember?.linkedEmail ==
        com.example.data.repository.SomitiRepository.BOOTSTRAPPED_ADMIN_EMAIL
    var memberCode by remember { mutableStateOf(initialMember?.memberCode ?: "") }
    var name by remember { mutableStateOf(initialMember?.name ?: "") }
    var phone by remember { mutableStateOf(initialMember?.phone ?: "") }
    var email by remember { mutableStateOf(initialMember?.email ?: "") }
    var role by remember {
        mutableStateOf(
            when {
                isSoleSuperAdminRecord -> SomitiRole.ADMIN
                initialMember?.parsedRole == SomitiRole.ADMIN -> SomitiRole.MEMBER
                else -> initialMember?.parsedRole ?: SomitiRole.MEMBER
            }
        )
    }
    var status by remember {
        mutableStateOf(
            if (isSoleSuperAdminRecord) MemberStatus.APPROVED
            else initialMember?.parsedStatus ?: MemberStatus.APPROVED
        )
    }
    var monthlyFee by remember { mutableStateOf((initialMember?.monthlyFee ?: defaultMonthlyFee).toString()) }
    var totalExpected by remember { mutableStateOf((initialMember?.totalExpected ?: (defaultMonthlyFee * 12)).toString()) }
    var address by remember { mutableStateOf(initialMember?.address ?: "") }

    var roleMenuExpanded by remember { mutableStateOf(false) }
    var statusMenuExpanded by remember { mutableStateOf(false) }

    val normalizedEmail = remember(email) { normalizeEmail(email) }
    val emailValid = remember(normalizedEmail) { isValidEmail(normalizedEmail) }
    val canSubmit = !isBusy &&
        name.isNotBlank() &&
        (normalizedEmail.isBlank() || emailValid) &&
        (emailValid || phone.trim().length >= 6)

    val availableRoles = remember(canAssignPresident, isSoleSuperAdminRecord) {
        if (isSoleSuperAdminRecord) {
            listOf(SomitiRole.ADMIN)
        } else {
            SomitiRole.entries.filter { candidate ->
                candidate != SomitiRole.ADMIN &&
                    (canAssignPresident || candidate != SomitiRole.PRESIDENT)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialMember == null) "নতুন সদস্য অনুমোদন" else "সদস্যের তথ্য সম্পাদনা",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("সদস্যের পূর্ণ নাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = memberCode,
                        onValueChange = { memberCode = it },
                        label = { Text("সদস্য আইডি") },
                        placeholder = { Text("M-105") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("মোবাইল নম্বর") },
                        placeholder = { Text("017XXXXXXXX") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1.2f),
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { if (!isSoleSuperAdminRecord) email = it },
                    readOnly = isSoleSuperAdminRecord,
                    label = { Text("লগইন ইমেইল (Gmail) *") },
                    placeholder = { Text("example@gmail.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    isError = normalizedEmail.isNotBlank() && !emailValid,
                    supportingText = {
                        when {
                            isSoleSuperAdminRecord -> {
                                Text("একমাত্র সুপার অ্যাডমিনের Gmail সংরক্ষিত ও অপরিবর্তনীয়।", color = EmeraldDark)
                            }
                            normalizedEmail.isNotBlank() && !emailValid -> {
                                Text("সঠিক Gmail / ইমেইল ঠিকানা লিখুন।", color = DangerRed)
                            }
                            emailValid -> {
                                Text(
                                    "এই Gmail দিয়ে OTP ছাড়াই সরাসরি অ্যাপে প্রবেশ করতে পারবেন।",
                                    color = EmeraldDark,
                                )
                            }
                            else -> {
                                Text("সদস্যকে OTP ছাড়া প্রবেশের অনুমতি দিতে তার Gmail দিন।")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                ExposedDropdownMenuBox(
                    expanded = !isSoleSuperAdminRecord && roleMenuExpanded,
                    onExpandedChange = { if (!isSoleSuperAdminRecord) roleMenuExpanded = it },
                ) {
                    OutlinedTextField(
                        value = role.labelBn,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("কমিটিতে পদবী") },
                        trailingIcon = {
                            if (!isSoleSuperAdminRecord) {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = roleMenuExpanded)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = !isSoleSuperAdminRecord && roleMenuExpanded,
                        onDismissRequest = { roleMenuExpanded = false },
                    ) {
                        availableRoles.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.labelBn) },
                                onClick = {
                                    role = item
                                    roleMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = !isSoleSuperAdminRecord && statusMenuExpanded,
                    onExpandedChange = { if (!isSoleSuperAdminRecord) statusMenuExpanded = it },
                ) {
                    OutlinedTextField(
                        value = status.labelBn,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("অনুমোদন অবস্থা") },
                        trailingIcon = {
                            if (!isSoleSuperAdminRecord) {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusMenuExpanded)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = !isSoleSuperAdminRecord && statusMenuExpanded,
                        onDismissRequest = { statusMenuExpanded = false },
                    ) {
                        MemberStatus.entries.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.labelBn) },
                                onClick = {
                                    status = item
                                    statusMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = monthlyFee,
                        onValueChange = { monthlyFee = it.filter(Char::isDigit) },
                        label = { Text("মাসিক চাঁদা (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = totalExpected,
                        onValueChange = { totalExpected = it.filter(Char::isDigit) },
                        label = { Text("মোট ধার্যকৃত (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("ঠিকানা / পেশা") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        memberCode,
                        name,
                        phone,
                        normalizedEmail,
                        role,
                        status,
                        monthlyFee.toLongOrNull() ?: defaultMonthlyFee,
                        totalExpected.toLongOrNull() ?: (defaultMonthlyFee * 12),
                        address,
                    )
                },
                enabled = canSubmit,
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentEditorDialog(
    members: List<SomitiMember>,
    initialPayment: SomitiPayment?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        member: SomitiMember,
        amount: Long,
        paymentDate: String,
        monthLabel: String,
        method: String,
        note: String,
    ) -> Unit,
) {
    val defaultMember = members.firstOrNull { it.id == initialPayment?.memberId } ?: members.firstOrNull()
    var selectedMember by remember { mutableStateOf(defaultMember) }
    var amount by remember {
        mutableStateOf(
            (initialPayment?.amount ?: defaultMember?.monthlyFee ?: 500L).toString()
        )
    }
    var paymentDate by remember { mutableStateOf(initialPayment?.paymentDate ?: todayIsoDate()) }
    var monthLabel by remember { mutableStateOf(initialPayment?.monthLabel ?: "ডিসেম্বর ২০২৬") }
    var method by remember { mutableStateOf(initialPayment?.method ?: "নগদ (Cash)") }
    var note by remember { mutableStateOf(initialPayment?.note ?: "") }

    var memberDropdown by remember { mutableStateOf(false) }
    var methodDropdown by remember { mutableStateOf(false) }

    val methods = listOf(
        "নগদ (Cash)",
        "বিকাশ (bKash)",
        "নগদ অ্যাপ (Nagad)",
        "ব্যাংক ট্রান্সফার",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialPayment == null) "নতুন চাঁদা জমা এন্ট্রি" else "জমা তথ্য সম্পাদনা",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (members.isEmpty()) {
                    Text(
                        text = "চাঁদা জমা দেওয়ার আগে অন্তত একজন সদস্য যোগ করুন।",
                        color = DangerRed,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    ExposedDropdownMenuBox(
                        expanded = memberDropdown,
                        onExpandedChange = { memberDropdown = it },
                    ) {
                        OutlinedTextField(
                            value = selectedMember?.name ?: "সদস্য নির্বাচন করুন",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("সদস্য নির্বাচন *") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = memberDropdown) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = memberDropdown,
                            onDismissRequest = { memberDropdown = false },
                        ) {
                            members.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("${m.name} (${m.memberCode})") },
                                    onClick = {
                                        selectedMember = m
                                        if (initialPayment == null) {
                                            amount = m.monthlyFee.toString()
                                        }
                                        memberDropdown = false
                                    },
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter(Char::isDigit) },
                        label = { Text("জমার পরিমাণ (৳) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = paymentDate,
                        onValueChange = { paymentDate = it },
                        label = { Text("তারিখ (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.1f),
                    )
                }

                OutlinedTextField(
                    value = monthLabel,
                    onValueChange = { monthLabel = it },
                    label = { Text("মাস / বিবরণ *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                ExposedDropdownMenuBox(
                    expanded = methodDropdown,
                    onExpandedChange = { methodDropdown = it },
                ) {
                    OutlinedTextField(
                        value = method,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("মাধ্যম *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = methodDropdown) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = methodDropdown,
                        onDismissRequest = { methodDropdown = false },
                    ) {
                        methods.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item) },
                                onClick = {
                                    method = item
                                    methodDropdown = false
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("মন্তব্য / রশিদ রেফারেন্স") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            val chosen = selectedMember
            val parsedAmount = amount.toLongOrNull() ?: 0L
            Button(
                onClick = {
                    if (chosen != null) {
                        onSave(chosen, parsedAmount, paymentDate, monthLabel, method, note)
                    }
                },
                enabled = !isBusy && chosen != null && parsedAmount > 0L && monthLabel.isNotBlank(),
            ) {
                Text("জমা সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticeEditorDialog(
    initialNotice: SomitiNotice?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, body: String, priority: NoticePriority) -> Unit,
) {
    var title by remember { mutableStateOf(initialNotice?.title ?: "") }
    var body by remember { mutableStateOf(initialNotice?.body ?: "") }
    var priority by remember { mutableStateOf(initialNotice?.parsedPriority ?: NoticePriority.NORMAL) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialNotice == null) "নতুন নোটিশ প্রকাশ" else "নোটিশ সম্পাদনা",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("নোটিশের শিরোনাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                ) {
                    OutlinedTextField(
                        value = priority.labelBn,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("গুরুত্বের ধরন") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        NoticePriority.entries.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.labelBn) },
                                onClick = {
                                    priority = item
                                    expanded = false
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("বিস্তারিত বিবরণ *") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, body, priority) },
                enabled = !isBusy && title.isNotBlank() && body.isNotBlank(),
            ) {
                Text("প্রকাশ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

@Composable
fun DigitalReceiptDialog(
    somiti: Somiti,
    payment: SomitiPayment,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val shareText = buildString {
        appendLine("🧾 ${somiti.committeeName}")
        appendLine("ডিজিটাল চাঁদা জমার রশিদ")
        appendLine("----------------------------")
        appendLine("রশিদ নং: ${payment.receiptCode}")
        appendLine("সদস্যের নাম: ${payment.memberName}")
        appendLine("তারিখ: ${formatDateBn(payment.paymentDate)}")
        appendLine("মাস/বিবরণ: ${payment.monthLabel}")
        appendLine("মাধ্যম: ${payment.method}")
        appendLine("আদায়কারী: ${payment.collector}")
        if (payment.note.isNotBlank()) appendLine("মন্তব্য: ${payment.note}")
        appendLine("মোট জমা: ${formatTaka(payment.amount)}")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("ডিজিটাল জমার রশিদ", style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(EmeraldDark)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(1.5.dp, com.example.ui.theme.GoldLight),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.somiti_logo),
                                contentDescription = "সমিতির লোগো",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = somiti.committeeName,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "✓ ভেরিফাইড ডিজিটাল পেমেন্ট রশিদ",
                            style = MaterialTheme.typography.labelSmall,
                            color = com.example.ui.theme.GoldLight,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReceiptLine("রশিদ নং", payment.receiptCode)
                        ReceiptLine("সদস্য", payment.memberName)
                        ReceiptLine("তারিখ", formatDateBn(payment.paymentDate))
                        ReceiptLine("বিবরণ", payment.monthLabel)
                        ReceiptLine("মাধ্যম", payment.method)
                        ReceiptLine("আদায়কারী", payment.collector)
                        if (payment.note.isNotBlank()) {
                            ReceiptLine("মন্তব্য", payment.note)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldSoft,
                            border = BorderStroke(1.dp, EmeraldDark.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "মোট পরিশোধিত",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmeraldDark,
                                )
                                Text(
                                    text = formatTaka(payment.amount),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = EmeraldDark,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, "রশিদ শেয়ার করুন"))
                    },
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("শেয়ার")
                }
                Button(onClick = onDismiss) {
                    Text("বন্ধ করুন")
                }
            }
        },
    )
}

@Composable
private fun ReceiptLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
            ) {
                Text("নিশ্চিত করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}
