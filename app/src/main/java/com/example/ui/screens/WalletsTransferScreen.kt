package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.EgyptianWallets
import com.example.domain.PortfolioMath
import com.example.model.SecuritySettings
import com.example.model.WalletAccount
import com.example.model.WalletProviderId
import com.example.ui.components.ConfirmModal
import com.example.ui.components.KhaznatyCard
import com.example.ui.components.KhaznatyDropdownField
import com.example.ui.components.LtrMonoText
import com.example.ui.components.SecurityPromptModal
import com.example.ui.theme.LocalKhaznatyColors
import com.example.ui.theme.monoNumStyle

private data class PendingTransferPayload(
    val mode: String,
    val sourceWalletId: String,
    val amountEgp: Double,
    val feeEgp: Double,
    val recipientPhone: String?,
    val recipientProvider: WalletProviderId?,
    val note: String?,
    val depositCategory: String?,
    val addToCashInHand: Boolean,
)

private val DEPOSIT_CATEGORIES = listOf(
    "استلام تحويل بنكي" to "استلام تحويل بنكي",
    "استلام من شخص" to "استلام فلوس من شخص",
    "راتب وعمل" to "راتب وعمل",
    "أرباح استثمار" to "أرباح استثمار",
    "أخرى" to "إيداع / أخرى",
)

@Composable
fun WalletsTransferScreen(
    wallets: List<WalletAccount>,
    security: SecuritySettings,
    onAddWallet: (name: String, provider: WalletProviderId, phone: String?, accountHint: String?, balance: Double) -> Unit,
    onDeleteWallet: (walletId: String) -> Unit,
    onUpdateWalletBalance: (walletId: String, newBalanceEgp: Double) -> Unit,
    onExecuteTransferOrWithdrawal: (
        mode: String,
        sourceWalletId: String,
        amountEgp: Double,
        feeEgp: Double,
        recipientPhone: String?,
        recipientProvider: WalletProviderId?,
        note: String?,
        depositCategory: String?,
        addToCashInHand: Boolean,
        onCompleted: (Boolean) -> Unit,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ext = LocalKhaznatyColors.current

    var mode by remember { mutableStateOf("transfer") } // transfer | deposit | withdrawal
    var sourceWalletId by remember(wallets) { mutableStateOf(wallets.firstOrNull()?.id ?: "") }
    var amountInput by remember { mutableStateOf("") }
    var recipientPhone by remember { mutableStateOf("") }
    var depositCategory by remember { mutableStateOf("استلام تحويل بنكي") }
    var addToCashInHand by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf("") }
    var successMsg by remember { mutableStateOf("") }
    var copiedUssd by remember { mutableStateOf(false) }

    var editingWalletId by remember { mutableStateOf<String?>(null) }
    var editingBalanceDraft by remember { mutableStateOf("") }

    var showAddWallet by remember { mutableStateOf(false) }
    var newWalletName by remember { mutableStateOf("") }
    var newProvider by remember { mutableStateOf(WalletProviderId.VODAFONE_CASH) }
    var newPhone by remember { mutableStateOf("") }
    var newBalance by remember { mutableStateOf("") }
    var addWalletError by remember { mutableStateOf("") }

    var pendingAction by remember { mutableStateOf<PendingTransferPayload?>(null) }
    var walletToDelete by remember { mutableStateOf<WalletAccount?>(null) }

    val hasCashAccount = wallets.any { it.providerEnum == WalletProviderId.CASH }
    val hasBankAccount = wallets.any { it.providerEnum == WalletProviderId.BANK }
    val isAutoDepositTarget = mode == "deposit" && (sourceWalletId == "__auto_cash__" || sourceWalletId == "__auto_bank__")

    val effectiveSourceId = when {
        isAutoDepositTarget -> sourceWalletId
        wallets.any { it.id == sourceWalletId } -> sourceWalletId
        wallets.isNotEmpty() -> wallets.first().id
        mode == "deposit" -> "__auto_cash__"
        else -> ""
    }
    val sourceWallet = wallets.firstOrNull { it.id == effectiveSourceId }

    val cleanRecipientPhone = EgyptianWallets.normalizeEgyptianPhone(recipientPhone)
    val detectedRecipientProvider = if (mode == "transfer") {
        EgyptianWallets.detectEgyptianWalletFromPhone(cleanRecipientPhone)
    } else null
    val requiresRecipientMobile = mode == "transfer" && sourceWallet != null && sourceWallet.providerEnum != WalletProviderId.CASH
    val isPhoneValid = !requiresRecipientMobile || EgyptianWallets.isValidEgyptianMobile(cleanRecipientPhone)

    val numericAmount = amountInput.toDoubleOrNull() ?: 0.0
    val estimatedFee = if (mode == "deposit" || sourceWallet == null) {
        0.0
    } else {
        EgyptianWallets.estimateWalletFee(
            sourceProvider = sourceWallet.providerEnum,
            recipientProvider = detectedRecipientProvider,
            amountEgp = numericAmount,
            isWithdrawal = mode == "withdrawal",
        )
    }
    val totalDeduction = if (mode == "deposit") numericAmount else numericAmount + estimatedFee
    val generatedUssd = if (mode != "deposit" && sourceWallet != null) {
        EgyptianWallets.buildWalletUssdCode(
            sourceProvider = sourceWallet.providerEnum,
            isWithdrawal = mode == "withdrawal",
            recipientPhone = cleanRecipientPhone,
            amountEgp = numericAmount,
        )
    } else null

    val executePayload: (PendingTransferPayload) -> Unit = { payload ->
        onExecuteTransferOrWithdrawal(
            payload.mode,
            payload.sourceWalletId,
            payload.amountEgp,
            payload.feeEgp,
            payload.recipientPhone,
            payload.recipientProvider,
            payload.note,
            payload.depositCategory,
            payload.addToCashInHand,
        ) { ok ->
            if (ok) {
                amountInput = ""
                recipientPhone = ""
                note = ""
                successMsg = when (payload.mode) {
                    "deposit" -> "تم تسجيل استقبال وإضافة ${PortfolioMath.formatEgp(payload.amountEgp)} ج.م بنجاح"
                    "transfer" -> "تم تسجيل التحويل بمبلغ ${PortfolioMath.formatEgp(payload.amountEgp)} ج.م بنجاح"
                    else -> "تم تسجيل السحب النقدي بمبلغ ${PortfolioMath.formatEgp(payload.amountEgp)} ج.م بنجاح"
                }
            }
        }
        pendingAction = null
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Smart Transfer, Deposit & Cash Withdrawal Form
        item {
            KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                Text("تحويل، استقبال، وسحب أموال", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "إدارة التحويلات أو استقبال أموال على البنك والكاش والمحافظ",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText,
                )
                Spacer(modifier = Modifier.height(12.dp))

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("transfer" to "تحويل لمحفظة", "deposit" to "استقبال / إيداع", "withdrawal" to "سحب ATM")
                        .forEachIndexed { idx, (key, lbl) ->
                            SegmentedButton(
                                selected = mode == key,
                                onClick = {
                                    mode = key
                                    formError = ""
                                    successMsg = ""
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                            ) {
                                Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val walletOptions = buildList {
                    wallets.forEach { w ->
                        add(w.id to "${w.name} — ${PortfolioMath.formatEgp(w.balanceEgp)} ج.م")
                    }
                    if (mode == "deposit" && !hasCashAccount) {
                        add("__auto_cash__" to "كاش في اليد (إنشاء خانة نقدي تلقائياً)")
                    }
                    if (mode == "deposit" && !hasBankAccount) {
                        add("__auto_bank__" to "حساب بنكي (إنشاء حساب بنكي تلقائياً)")
                    }
                }
                val selectedWalletLabel = walletOptions.firstOrNull { it.first == effectiveSourceId }?.second ?: "اختر حساباً"
                KhaznatyDropdownField(
                    label = if (mode == "deposit") "استلام الفلوس في حساب / محفظة:" else "اختر المحفظة أو الحساب الذي معك",
                    selectedText = selectedWalletLabel,
                    options = walletOptions,
                    onSelect = { sourceWalletId = it },
                )

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text(if (mode == "deposit") "المبلغ المستلم (ج.م)" else "المبلغ المطلوب (ج.م)") },
                    placeholder = { Text("500") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_amount_input"),
                )

                if (mode == "deposit") {
                    Spacer(modifier = Modifier.height(12.dp))
                    KhaznatyDropdownField(
                        label = "نوع الإيداع / الاستقبال",
                        selectedText = DEPOSIT_CATEGORIES.firstOrNull { it.first == depositCategory }?.second ?: depositCategory,
                        options = DEPOSIT_CATEGORIES,
                        onSelect = { depositCategory = it },
                    )
                }

                if (mode == "transfer" && requiresRecipientMobile) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "رقم المحفظة المستلمة (تحديد تلقائي للشبكة)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText,
                        )
                        if (detectedRecipientProvider != null) {
                            Text(
                                text = EgyptianWallets.metaFor(detectedRecipientProvider).nameAr,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("detected_carrier_label"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = recipientPhone,
                        onValueChange = { recipientPhone = it },
                        placeholder = { Text("010xxxxxxxx / 011 / 012 / 015") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transfer_recipient_phone"),
                    )
                    if (cleanRecipientPhone.length >= 3 && detectedRecipientProvider == null) {
                        Text(
                            text = "يجب أن يبدأ الرقم المصري بـ 010 أو 011 أو 012 أو 015",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                if (mode == "withdrawal" && sourceWallet != null && sourceWallet.providerEnum != WalletProviderId.CASH) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Checkbox(
                            checked = addToCashInHand,
                            onCheckedChange = { addToCashInHand = it },
                        )
                        Text(
                            text = "إضافة المبلغ المسحوب تلقائياً إلى الكاش في اليد",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(if (mode == "deposit") "من المرسل / البيان (اختياري)" else "بيان / ملاحظة (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(12.dp))
                if (mode != "deposit") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = ext.subtleSurface,
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("الرسوم التقديرية", style = MaterialTheme.typography.bodySmall, color = ext.mutedText)
                                Text(
                                    text = "${PortfolioMath.formatEgp(estimatedFee)} ج.م",
                                    style = monoNumStyle(MaterialTheme.typography.labelLarge),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("إجمالي المخصوم من الرصيد", style = MaterialTheme.typography.bodySmall, color = ext.mutedText)
                                Text(
                                    text = "${PortfolioMath.formatEgp(totalDeduction)} ج.م",
                                    style = monoNumStyle(MaterialTheme.typography.titleSmall),
                                )
                            }
                            if (generatedUssd != null) {
                                HorizontalDivider(color = ext.cardBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("كود التنفيذ السريع (USSD)", style = MaterialTheme.typography.labelSmall, color = ext.mutedText)
                                        LtrMonoText(
                                            text = generatedUssd,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.testTag("ussd_preview"),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(generatedUssd))
                                                copiedUssd = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (copiedUssd) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                contentDescription = "نسخ كود USSD",
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (copiedUssd) "تم" else "نسخ", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Button(
                                            onClick = {
                                                val intent = Intent(
                                                    Intent.ACTION_DIAL,
                                                    Uri.parse("tel:" + Uri.encode(generatedUssd)),
                                                )
                                                runCatching { context.startActivity(intent) }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Phone,
                                                contentDescription = "اتصال",
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("اتصال", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("إجمالي المضاف للرصيد", style = MaterialTheme.typography.bodySmall)
                            LtrMonoText(
                                text = "+${PortfolioMath.formatEgp(numericAmount)} ج.م",
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.positive,
                            )
                        }
                    }
                }

                if (formError.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(formError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (successMsg.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(successMsg, style = MaterialTheme.typography.bodySmall, color = ext.positive)
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        formError = ""
                        successMsg = ""
                        if (mode != "deposit" && sourceWallet == null) {
                            formError = "يرجى إضافة محفظة أو حساب أولاً"
                            return@Button
                        }
                        if (mode == "deposit" && sourceWallet == null && !isAutoDepositTarget) {
                            formError = "يرجى اختيار الحساب المستلم"
                            return@Button
                        }
                        if (numericAmount <= 0.0) {
                            formError = "يرجى إدخال مبلغ صحيح أكبر من صفر"
                            return@Button
                        }
                        if (mode == "transfer" && requiresRecipientMobile && !isPhoneValid) {
                            formError = "يرجى إدخال رقم موبايل مصري صحيح مكون من 11 رقم"
                            return@Button
                        }
                        if (mode != "deposit" && sourceWallet != null && totalDeduction > sourceWallet.balanceEgp) {
                            formError = "الرصيد غير كافٍ في ${sourceWallet.name}. المطلوب ${PortfolioMath.formatEgp(totalDeduction)} ج.م."
                            return@Button
                        }
                        val payload = PendingTransferPayload(
                            mode = mode,
                            sourceWalletId = effectiveSourceId,
                            amountEgp = numericAmount,
                            feeEgp = estimatedFee,
                            recipientPhone = if (mode == "transfer" && isPhoneValid) cleanRecipientPhone else null,
                            recipientProvider = detectedRecipientProvider,
                            note = note.trim().takeIf { it.isNotEmpty() },
                            depositCategory = if (mode == "deposit") depositCategory else null,
                            addToCashInHand = mode == "withdrawal" && sourceWallet != null && sourceWallet.providerEnum != WalletProviderId.CASH && addToCashInHand,
                        )
                        if (mode != "deposit" && security.pinEnabled && security.requireAuthOnTransfer) {
                            pendingAction = payload
                        } else {
                            executePayload(payload)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("submit_transfer_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (mode != "deposit" && security.pinEnabled && security.requireAuthOnTransfer) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        when (mode) {
                            "deposit" -> "تأكيد الاستقبال وإضافة الرصيد"
                            "transfer" -> "تأكيد التحويل وخصم المبلغ"
                            else -> "تأكيد السحب النقدي"
                        },
                    )
                }
            }
        }

        // Wallets Header & Add Wallet Section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("محافظي وحساباتي (${wallets.size})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "فودافون، اتصالات، أورنج، وي باي، إنستاباي، والنقدي",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText,
                    )
                }
                OutlinedButton(
                    onClick = { showAddWallet = !showAddWallet },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("toggle_add_wallet_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("إضافة محفظة")
                }
            }
        }

        if (showAddWallet) {
            item {
                KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                    Text("إضافة محفظة إلكترونية أو حساب جديد", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newWalletName,
                        onValueChange = { newWalletName = it },
                        label = { Text("اسم المحفظة") },
                        placeholder = { Text("مثال: أورنج كاش الشخصي") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val providerOptions = WalletProviderId.entries.map {
                        it to EgyptianWallets.metaFor(it).nameAr
                    }
                    KhaznatyDropdownField(
                        label = "النوع / المزود",
                        selectedText = EgyptianWallets.metaFor(newProvider).nameAr,
                        options = providerOptions,
                        onSelect = { newProvider = it },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { valStr ->
                            newPhone = valStr
                            EgyptianWallets.detectEgyptianWalletFromPhone(valStr)?.let { newProvider = it }
                        },
                        label = {
                            Text(
                                if (EgyptianWallets.isMobileWalletProvider(newProvider)) "رقم الموبايل المصري"
                                else "رقم الحساب أو الوصف",
                            )
                        },
                        placeholder = {
                            Text(if (EgyptianWallets.isMobileWalletProvider(newProvider)) "012xxxxxxxx" else "مثال: CIB ****4321")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newBalance,
                        onValueChange = { newBalance = it },
                        label = { Text("الرصيد الحالي (ج.م)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (addWalletError.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(addWalletError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { showAddWallet = false }, modifier = Modifier.weight(1f)) {
                            Text("إلغاء")
                        }
                        Button(
                            onClick = {
                                addWalletError = ""
                                val bal = newBalance.toDoubleOrNull()
                                if (newWalletName.isBlank()) {
                                    addWalletError = "يرجى كتابة اسم المحفظة"
                                    return@Button
                                }
                                if (bal == null || bal < 0.0) {
                                    addWalletError = "يرجى إدخال رصيد ابتدائي صحيح"
                                    return@Button
                                }
                                val cleanPh = EgyptianWallets.normalizeEgyptianPhone(newPhone)
                                val isMobile = EgyptianWallets.isMobileWalletProvider(newProvider)
                                if (isMobile && !EgyptianWallets.isValidEgyptianMobile(cleanPh)) {
                                    addWalletError = "يرجى إدخال رقم موبايل مصري صحيح (11 رقم)"
                                    return@Button
                                }
                                val detected = if (isMobile) {
                                    EgyptianWallets.detectEgyptianWalletFromPhone(cleanPh) ?: newProvider
                                } else newProvider
                                onAddWallet(
                                    newWalletName.trim(),
                                    detected,
                                    if (isMobile) cleanPh else null,
                                    if (!isMobile) newPhone.trim().takeIf { it.isNotEmpty() } else null,
                                    bal,
                                )
                                newWalletName = ""
                                newPhone = ""
                                newBalance = ""
                                showAddWallet = false
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("حفظ المحفظة")
                        }
                    }
                }
            }
        }

        // Wallet Cards List
        items(wallets, key = { it.id }) { wallet ->
            val meta = EgyptianWallets.metaFor(wallet.providerEnum)
            val isSelected = wallet.id == effectiveSourceId
            val monthlyPct = if (meta.monthlyLimitEgp > 0.0) {
                ((wallet.monthlyUsedEgp / meta.monthlyLimitEgp) * 100.0).coerceIn(0.0, 100.0)
            } else 0.0

            KhaznatyCard(
                modifier = Modifier.widthIn(max = 840.dp),
                borderColor = if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = meta.accentColor,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        wallet.providerEnum == WalletProviderId.CASH -> Icons.Rounded.Payments
                                        wallet.providerEnum == WalletProviderId.BANK -> Icons.Rounded.AccountBalance
                                        EgyptianWallets.isMobileWalletProvider(wallet.providerEnum) -> Icons.Rounded.Smartphone
                                        else -> Icons.Rounded.AccountBalanceWallet
                                    },
                                    contentDescription = meta.nameAr,
                                    tint = androidx.compose.ui.graphics.Color.White,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = wallet.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${meta.shortNameAr}${wallet.phoneNumber?.let { " · $it" } ?: wallet.accountHint?.let { " · $it" } ?: ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (wallets.size > 1) {
                        IconButton(onClick = { walletToDelete = wallet }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "حذف ${wallet.name}",
                                tint = ext.mutedText,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (editingWalletId == wallet.id) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = editingBalanceDraft,
                            onValueChange = { editingBalanceDraft = it },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                val v = editingBalanceDraft.toDoubleOrNull()
                                if (v != null && v >= 0.0) {
                                    onUpdateWalletBalance(wallet.id, v)
                                    editingWalletId = null
                                }
                            },
                        ) { Text("حفظ") }
                        TextButton(onClick = { editingWalletId = null }) { Text("إلغاء") }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = PortfolioMath.formatEgp(wallet.balanceEgp),
                                style = monoNumStyle(MaterialTheme.typography.titleLarge),
                            )
                            Text("ج.م", style = MaterialTheme.typography.bodySmall, color = ext.mutedText)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    editingWalletId = wallet.id
                                    editingBalanceDraft = wallet.balanceEgp.toString()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تعديل", style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { sourceWalletId = wallet.id },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(if (isSelected) "مختارة" else "اختيار", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (meta.monthlyLimitEgp > 0.0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("الحد الشهري المستخدم", style = MaterialTheme.typography.labelSmall, color = ext.mutedText)
                        Text(
                            text = "${PortfolioMath.formatEgp(wallet.monthlyUsedEgp)} / ${PortfolioMath.formatEgp(meta.monthlyLimitEgp)} ج.م",
                            style = monoNumStyle(MaterialTheme.typography.labelSmall),
                            color = ext.mutedText,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (monthlyPct / 100.0).toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                }
            }
        }
    }

    SecurityPromptModal(
        open = pendingAction != null,
        security = security,
        actionTitle = pendingAction?.let {
            "تأكيد ${if (it.mode == "transfer") "تحويل" else "سحب"} مبلغ ${PortfolioMath.formatEgp(it.amountEgp)} ج.م"
        } ?: "",
        onSuccess = { pendingAction?.let(executePayload) },
        onCancel = { pendingAction = null },
    )

    ConfirmModal(
        open = walletToDelete != null,
        title = "حذف المحفظة",
        description = "هل أنت متأكد من حذف \"${walletToDelete?.name}\"؟ لن يتم حذف سجل المعاملات السابقة المرتبط بها.",
        confirmLabel = "حذف المحفظة",
        destructive = true,
        onConfirm = {
            walletToDelete?.let { onDeleteWallet(it.id) }
            walletToDelete = null
        },
        onCancel = { walletToDelete = null },
    )
}
