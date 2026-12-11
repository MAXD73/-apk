package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.PortfolioMath
import com.example.model.AlertAssetKey
import com.example.model.AlertRuleCondition
import com.example.model.MarketRates
import com.example.model.PriceAlertRule
import com.example.model.TriggeredAlert
import com.example.ui.components.KhaznatyCard
import com.example.ui.components.KhaznatyDropdownField
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.LocalKhaznatyColors
import com.example.ui.theme.monoNumStyle
import com.example.util.NotificationHelper
import kotlin.math.roundToInt

private val REFRESH_INTERVALS = listOf(
    60 to "كل دقيقة (موصى به)",
    300 to "كل 5 دقائق",
    0 to "يدوي فقط",
)

@Composable
fun AlertsScreen(
    rules: List<PriceAlertRule>,
    triggeredAlerts: List<TriggeredAlert>,
    rates: MarketRates,
    autoRefreshSeconds: Int,
    onChangeAutoRefresh: (Int) -> Unit,
    onAddRule: (asset: AlertAssetKey, condition: AlertRuleCondition, threshold: Double) -> Unit,
    onToggleRule: (PriceAlertRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAlerts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ext = LocalKhaznatyColors.current

    var notificationsAllowed by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsAllowed = granted
    }

    var asset by remember { mutableStateOf(AlertAssetKey.GOLD_21K) }
    var condition by remember { mutableStateOf(AlertRuleCondition.PCT_CHANGE) }
    var threshold by remember { mutableStateOf("2") }
    var formError by remember { mutableStateOf("") }

    val currentAssetPrice = PortfolioMath.getAlertAssetPriceEgp(asset, rates)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Auto-Refresh & Notifications Preferences
        item {
            KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                Text("إعدادات المراقبة التلقائية للأسعار", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "يتم فحص قواعد التنبيه تلقائياً مع كل تحديث لأسعار الصرف والذهب الحية",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText,
                )
                Spacer(modifier = Modifier.height(12.dp))
                KhaznatyDropdownField(
                    label = "فترة التحديث التلقائي",
                    selectedText = REFRESH_INTERVALS.firstOrNull { it.first == autoRefreshSeconds }?.second ?: "كل دقيقة",
                    options = REFRESH_INTERVALS,
                    onSelect = onChangeAutoRefresh,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        enabled = !notificationsAllowed,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("enable_notifications_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (notificationsAllowed) "إشعارات النظام مفعلة" else "تفعيل إشعارات التنبيه")
                    }
                }
            }
        }

        // Add Alert Rule & Rules List
        item {
            KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                Text("قواعد التنبيه الذكية (${rules.size})", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "احصل على تنبيه فوري عند تغير سعر الذهب أو الدولار بنسبة كبيرة أو عند بلوغ سعر مستهدف",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText,
                )

                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = ext.subtleSurface,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KhaznatyDropdownField(
                            label = "الأصل / العملة",
                            selectedText = asset.labelAr,
                            options = AlertAssetKey.entries.map { it to it.labelAr },
                            onSelect = { asset = it },
                        )
                        KhaznatyDropdownField(
                            label = "شرط التنبيه",
                            selectedText = condition.labelAr,
                            options = AlertRuleCondition.entries.map { it to it.labelAr },
                            onSelect = { next ->
                                condition = next
                                threshold = if (next == AlertRuleCondition.PCT_CHANGE) {
                                    "2"
                                } else {
                                    PortfolioMath.getAlertAssetPriceEgp(asset, rates).roundToInt().toString()
                                }
                            },
                        )
                        OutlinedTextField(
                            value = threshold,
                            onValueChange = { threshold = it },
                            label = {
                                Text(
                                    if (condition == AlertRuleCondition.PCT_CHANGE) "نسبة التغير (%)"
                                    else "السعر المستهدف (ج.م)",
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (formError.isNotEmpty()) {
                            Text(formError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "السعر الحالي: ${PortfolioMath.formatNumber(currentAssetPrice, 2)} ج.م",
                                style = monoNumStyle(MaterialTheme.typography.labelSmall),
                                color = ext.mutedText,
                            )
                            Button(
                                onClick = {
                                    formError = ""
                                    val num = threshold.toDoubleOrNull()
                                    if (num == null || num <= 0.0) {
                                        formError = "يرجى إدخال قيمة صحيحة أكبر من صفر"
                                        return@Button
                                    }
                                    onAddRule(asset, condition, num)
                                    threshold = if (condition == AlertRuleCondition.PCT_CHANGE) "2"
                                    else currentAssetPrice.roundToInt().toString()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("add_alert_rule_button"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("إضافة قاعدة", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                if (rules.isEmpty()) {
                    Text(
                        text = "لا توجد قواعد تنبيه مضافة حالياً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText,
                    )
                } else {
                    rules.forEachIndexed { idx, rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.assetEnum.labelAr, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = when (rule.conditionEnum) {
                                        AlertRuleCondition.PCT_CHANGE ->
                                            "عند تغير السعر ±${rule.threshold}% عن ${PortfolioMath.formatNumber(rule.baselinePriceEgp, 2)} ج.م"
                                        AlertRuleCondition.ABOVE_PRICE ->
                                            "عند الصعود فوق ${PortfolioMath.formatNumber(rule.threshold, 2)} ج.م"
                                        AlertRuleCondition.BELOW_PRICE ->
                                            "عند الهبوط دون ${PortfolioMath.formatNumber(rule.threshold, 2)} ج.م"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.mutedText,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    onClick = { onToggleRule(rule) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = if (rule.enabled) "مفعل" else "متوقف",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rule.enabled) MaterialTheme.colorScheme.primary else ext.mutedText,
                                    )
                                }
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "حذف القاعدة", tint = ext.mutedText)
                                }
                            }
                        }
                        if (idx < rules.lastIndex) HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                    }
                }
            }
        }

        // Triggered Alerts Log
        item {
            KhaznatyCard(modifier = Modifier.widthIn(max = 840.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = ext.goldAccent)
                        Text("سجل التنبيهات الواردة", style = MaterialTheme.typography.titleMedium)
                    }
                    if (triggeredAlerts.isNotEmpty()) {
                        Row {
                            TextButton(onClick = onMarkAllRead) {
                                Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("كمقروء", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = onClearAlerts) {
                                Text("مسح", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                if (triggeredAlerts.isEmpty()) {
                    Text(
                        text = "لم يتم رصد تغيرات سعرية كبيرة تتجاوز قواعد التنبيه حتى الآن.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.mutedText,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    triggeredAlerts.forEachIndexed { idx, alert ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (!alert.read) MaterialTheme.colorScheme.tertiaryContainer else ext.subtleSurface,
                            border = if (!alert.read) BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)) else null,
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(alert.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    LtrMonoText(
                                        text = "${if (alert.changePct >= 0) "+" else ""}${alert.changePct}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (alert.changePct >= 0) ext.positive else ext.negative,
                                    )
                                }
                                Text(alert.message, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = PortfolioMath.formatArabicDateTime(alert.triggeredAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.mutedText,
                                )
                            }
                        }
                        if (idx < triggeredAlerts.lastIndex) Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
