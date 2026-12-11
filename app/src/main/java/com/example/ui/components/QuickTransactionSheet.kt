package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.EgyptianWallets
import com.example.domain.PortfolioMath
import com.example.domain.QuickTxAccountChannel
import com.example.model.TransactionType
import com.example.model.WalletAccount
import com.example.model.WalletProviderId
import com.example.ui.theme.LocalKhaznatyColors
import java.time.LocalDate

private val INCOME_CATEGORIES = listOf(
    "استلام تحويل بنكي",
    "استلام من شخص",
    "راتب وعمل",
    "أرباح استثمار",
    "أخرى",
)

private val EXPENSE_CATEGORIES = listOf(
    "مشتريات ومعيشة",
    "فواتير واشتراكات",
    "سحب نقدي",
    "تحويل محفظة",
    "أخرى",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickTransactionSheet(
    open: Boolean,
    wallets: List<WalletAccount>,
    onClose: () -> Unit,
    onSubmit: (
        type: TransactionType,
        category: String,
        title: String,
        amountEgp: Double,
        accountChannel: QuickTxAccountChannel,
        walletId: String?,
        dateIso: String,
        notes: String?,
    ) -> Unit,
) {
    if (!open) return

    val ext = LocalKhaznatyColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var category by remember { mutableStateOf(EXPENSE_CATEGORIES.first()) }
    var title by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf(QuickTxAccountChannel.CASH) }
    var selectedWalletId by remember { mutableStateOf("") }
    var dateInput by remember { mutableStateOf(LocalDate.now().toString()) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    val cashAccount = wallets.firstOrNull { it.providerEnum == WalletProviderId.CASH }
    val bankAccounts = wallets.filter {
        it.providerEnum == WalletProviderId.BANK || it.providerEnum == WalletProviderId.INSTAPAY
    }
    val eWalletAccounts = wallets.filter { EgyptianWallets.isMobileWalletProvider(it.providerEnum) }

    val effectiveWalletId: String? = when (channel) {
        QuickTxAccountChannel.CASH -> cashAccount?.id
        QuickTxAccountChannel.BANK -> bankAccounts.firstOrNull { it.id == selectedWalletId }?.id ?: bankAccounts.firstOrNull()?.id
        QuickTxAccountChannel.EWALLET -> eWalletAccounts.firstOrNull { it.id == selectedWalletId }?.id ?: eWalletAccounts.firstOrNull()?.id
        QuickTxAccountChannel.NONE -> null
    }

    val categories = if (txType == TransactionType.INCOME) INCOME_CATEGORIES else EXPENSE_CATEGORIES

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "تسجيل معاملة أو استقبال أموال",
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "إغلاق")
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = txType == TransactionType.EXPENSE,
                    onClick = {
                        txType = TransactionType.EXPENSE
                        category = EXPENSE_CATEGORIES.first()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text("مصروف / دفع (خصم)", style = MaterialTheme.typography.labelMedium)
                }
                SegmentedButton(
                    selected = txType == TransactionType.INCOME,
                    onClick = {
                        txType = TransactionType.INCOME
                        category = INCOME_CATEGORIES.first()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text("دخل / استقبال (إضافة)", style = MaterialTheme.typography.labelMedium)
                }
            }

            Text(
                text = if (txType == TransactionType.INCOME) "تم استلام المبلغ في:" else "تم الدفع من:",
                style = MaterialTheme.typography.labelSmall,
                color = ext.mutedText,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChannelPill(
                    label = "كاش في اليد",
                    icon = Icons.Rounded.Payments,
                    selected = channel == QuickTxAccountChannel.CASH,
                    modifier = Modifier.weight(1f).testTag("channel_cash"),
                    onClick = {
                        channel = QuickTxAccountChannel.CASH
                        errorMsg = ""
                    },
                )
                ChannelPill(
                    label = "حساب بنكي",
                    icon = Icons.Rounded.AccountBalance,
                    selected = channel == QuickTxAccountChannel.BANK,
                    modifier = Modifier.weight(1f).testTag("channel_bank"),
                    onClick = {
                        channel = QuickTxAccountChannel.BANK
                        selectedWalletId = bankAccounts.firstOrNull()?.id ?: ""
                        errorMsg = ""
                    },
                )
                ChannelPill(
                    label = "محفظة",
                    icon = Icons.Rounded.Smartphone,
                    selected = channel == QuickTxAccountChannel.EWALLET,
                    modifier = Modifier.weight(1f).testTag("channel_ewallet"),
                    onClick = {
                        channel = QuickTxAccountChannel.EWALLET
                        selectedWalletId = eWalletAccounts.firstOrNull()?.id ?: ""
                        errorMsg = ""
                    },
                )
                ChannelPill(
                    label = "بدون محفظة",
                    icon = Icons.Rounded.Description,
                    selected = channel == QuickTxAccountChannel.NONE,
                    modifier = Modifier.weight(1f).testTag("channel_none"),
                    onClick = {
                        channel = QuickTxAccountChannel.NONE
                        errorMsg = ""
                    },
                )
            }

            when (channel) {
                QuickTxAccountChannel.CASH -> {
                    Text(
                        text = if (cashAccount != null) {
                            "رصيد الكاش الحالي: ${PortfolioMath.formatEgp(cashAccount.balanceEgp)} ج.م"
                        } else {
                            "سيتم إنشاء خانة الفلوس النقدي (كاش) وتحديث رصيدها تلقائياً."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText,
                    )
                }
                QuickTxAccountChannel.BANK -> {
                    if (bankAccounts.isNotEmpty()) {
                        val selectedBank = bankAccounts.firstOrNull { it.id == effectiveWalletId } ?: bankAccounts.first()
                        KhaznatyDropdownField(
                            label = "الحساب البنكي / إنستاباي",
                            selectedText = "${selectedBank.name} (${PortfolioMath.formatEgp(selectedBank.balanceEgp)} ج.م)",
                            options = bankAccounts.map { it.id to "${it.name} (${PortfolioMath.formatEgp(it.balanceEgp)} ج.م)" },
                            onSelect = { selectedWalletId = it },
                        )
                    } else {
                        Text(
                            text = "سيتم إنشاء «حساب بنكي» تلقائياً وإضافة/خصم المبلغ منه.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.mutedText,
                        )
                    }
                }
                QuickTxAccountChannel.EWALLET -> {
                    if (eWalletAccounts.isNotEmpty()) {
                        val selectedEw = eWalletAccounts.firstOrNull { it.id == effectiveWalletId } ?: eWalletAccounts.first()
                        KhaznatyDropdownField(
                            label = "المحفظة الإلكترونية",
                            selectedText = "${selectedEw.name} (${PortfolioMath.formatEgp(selectedEw.balanceEgp)} ج.م)",
                            options = eWalletAccounts.map { it.id to "${it.name} (${PortfolioMath.formatEgp(it.balanceEgp)} ج.م)" },
                            onSelect = { selectedWalletId = it },
                        )
                    } else {
                        Text(
                            text = "لا توجد محافظ موبايل مضافة حالياً. يمكنك اختيار «كاش في اليد» أو «حساب بنكي» أو «بدون محفظة».",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
                QuickTxAccountChannel.NONE -> {
                    Text(
                        text = "سيتم تسجيل المعاملة في الملخص الشهري والسجل فقط دون تعديل أرصدة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("المبلغ (ج.م)") },
                    placeholder = { Text("750") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_tx_amount"),
                )
                OutlinedTextField(
                    value = dateInput,
                    onValueChange = { dateInput = it },
                    label = { Text("التاريخ (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("الوصف") },
                placeholder = {
                    Text(
                        if (txType == TransactionType.INCOME) "مثال: تحويل بنكي من محمد"
                        else "مثال: مشتريات نقدية / مصاريف يومية",
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_tx_title"),
            )

            KhaznatyDropdownField(
                label = "التصنيف",
                selectedText = category,
                options = categories.map { it to it },
                onSelect = { category = it },
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات (اختياري)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (errorMsg.isNotEmpty()) {
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("إلغاء")
                }
                Button(
                    onClick = {
                        val num = amountInput.toDoubleOrNull()
                        if (title.isBlank()) {
                            errorMsg = "يرجى كتابة وصف المعاملة"
                            return@Button
                        }
                        if (num == null || num <= 0.0) {
                            errorMsg = "يرجى إدخال مبلغ صحيح أكبر من صفر"
                            return@Button
                        }
                        if (channel == QuickTxAccountChannel.EWALLET && effectiveWalletId == null) {
                            errorMsg = "لا توجد محفظة إلكترونية مسجلة حالياً"
                            return@Button
                        }
                        val validDate = runCatching { LocalDate.parse(dateInput.trim()).toString() }
                            .getOrDefault(LocalDate.now().toString())
                        onSubmit(
                            txType,
                            category,
                            title.trim(),
                            num,
                            channel,
                            effectiveWalletId,
                            "${validDate}T12:00:00.000Z",
                            notes.trim().takeIf { it.isNotEmpty() },
                        )
                        onClose()
                    },
                    modifier = Modifier
                        .weight(1.5f)
                        .testTag("submit_quick_tx_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("حفظ المعاملة")
                }
            }
        }
    }
}

@Composable
private fun ChannelPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val ext = LocalKhaznatyColors.current
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else ext.subtleSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else ext.cardBorder,
        ),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else ext.mutedText,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
