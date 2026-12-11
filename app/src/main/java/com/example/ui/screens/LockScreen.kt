package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.model.SecuritySettings
import com.example.ui.theme.LocalKhaznatyColors
import com.example.util.SecurityUtils

@Composable
fun LockScreen(
    security: SecuritySettings,
    onUnlock: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val ext = LocalKhaznatyColors.current

    val biometricReady = remember(context, security.biometricEnabled) {
        security.biometricEnabled && SecurityUtils.isBiometricAvailable(context)
    }

    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    val triggerBiometric = remember(activity, biometricReady) {
        {
            if (biometricReady && activity != null) {
                SecurityUtils.promptBiometric(
                    activity = activity,
                    title = "فتح خزنتي",
                    subtitle = "تحقق بالبصمة للدخول إلى محفظتك",
                    onSuccess = onUnlock,
                    onError = { msg -> errorMsg = msg },
                )
            }
        }
    }

    LaunchedEffect(biometricReady) {
        if (biometricReady) {
            triggerBiometric()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(60.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "خزنتي مقفلة",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                Text(
                    text = "خزنتي مقفلة",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "أدخل كلمة المرور أو استخدم البصمة للوصول إلى بيانات محفظتك",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = it
                        errorMsg = ""
                    },
                    label = { Text("كلمة المرور / رمز PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (SecurityUtils.verifySecret(pin, security.pinSalt, security.pinHash)) {
                                onUnlock()
                            } else {
                                errorMsg = "كلمة المرور أو رمز PIN غير صحيح"
                            }
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lock_pin_input"),
                )

                if (errorMsg.isNotEmpty()) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Button(
                    onClick = {
                        if (SecurityUtils.verifySecret(pin, security.pinSalt, security.pinHash)) {
                            onUnlock()
                        } else {
                            errorMsg = "كلمة المرور أو رمز PIN غير صحيح"
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("unlock_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("فتح الخزنة")
                }

                if (biometricReady && activity != null) {
                    OutlinedButton(
                        onClick = triggerBiometric,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("biometric_unlock_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("الدخول ببصمة الإصبع")
                    }
                }
            }
        }
    }
}
