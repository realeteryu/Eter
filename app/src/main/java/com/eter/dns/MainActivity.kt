package com.eter.dns

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private val EterBackground = Color(0xFF030308)
private val EterSurface = Color(0xFF0A0A12)
private val EterAccent = Color(0xFFFF5277)
private val EterText = Color(0xFFE0E0E0)
private val EterMuted = Color(0xFF777788)
private val EterError = Color(0xFFFF647C)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                EterHomeScreen()
            }
        }
    }
}

@Composable
private fun EterHomeScreen() {
    val context = LocalContext.current
    var dohUrl by remember {
        mutableStateOf(DohSettings.getUrl(context) ?: "")
    }
    var message by remember { mutableStateOf("") }
    var messageIsError by remember { mutableStateOf(false) }
    var isStopping by remember { mutableStateOf(false) }

    val vpnStatus by DnsVpnState.status.collectAsState()

    LaunchedEffect(vpnStatus) {
        if (vpnStatus != "Connected") {
            isStopping = false
        }
    }

    val startVpnService = {
        val intent = Intent(
            context,
            DnsVpnService::class.java
        ).apply {
            action = DnsVpnService.ACTION_START
        }

        ContextCompat.startForegroundService(context, intent)
        message = ""
    }

    val vpnPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                startVpnService()
            } else {
                message = "VPN permission was not granted."
                messageIsError = true
            }
        }

    val isConnected = vpnStatus == "Connected"
    val isStarting = vpnStatus == "Starting..."
    val isBusy = isStarting || isStopping

    val buttonText = when {
        isStarting -> "CONNECTING..."
        isStopping -> "DISCONNECTING..."
        isConnected -> "DISCONNECT"
        else -> "CONNECT"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = EterBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(EterBackground)
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(36.dp))

            GlitchLogo()

            Spacer(Modifier.height(8.dp))

            Text(
                "PRIVATE DNS  ·  ENCRYPTED  ·  MINIMAL",
                color = EterAccent,
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(36.dp))

            StatusCard(status = vpnStatus)

            Spacer(Modifier.height(18.dp))

            Button(
                onClick = {
                    if (isConnected) {
                        isStopping = true
                        message = ""

                        val intent = Intent(
                            context,
                            DnsVpnService::class.java
                        ).apply {
                            action = DnsVpnService.ACTION_STOP
                        }

                        context.startService(intent)
                    } else {
                        if (dohUrl.isBlank()) {
                            message = "Enter and save a DoH address first."
                            messageIsError = true
                        } else if (!DohSettings.saveUrl(context, dohUrl)) {
                            message = "Enter a valid HTTPS DoH address."
                            messageIsError = true
                        } else {
                            val permissionIntent =
                                VpnService.prepare(context)

                            if (permissionIntent != null) {
                                vpnPermissionLauncher.launch(
                                    permissionIntent
                                )
                            } else {
                                startVpnService()
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnected) {
                        EterSurface
                    } else {
                        EterAccent
                    },
                    contentColor = if (isConnected) {
                        EterAccent
                    } else {
                        Color.White
                    },
                    disabledContainerColor = EterSurface,
                    disabledContentColor = EterMuted
                ),
                shape = RoundedCornerShape(10.dp),
                border = if (isConnected) {
                    BorderStroke(1.dp, EterAccent)
                } else {
                    null
                }
            ) {
                Text(
                    buttonText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
            }

            if (message.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))

                Text(
                    message,
                    color = if (messageIsError) {
                        EterError
                    } else {
                        EterAccent
                    },
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(28.dp))

            Column(Modifier.fillMaxWidth()) {
                Text(
                    "DNS OVER HTTPS",
                    color = EterAccent,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = dohUrl,
                    onValueChange = {
                        dohUrl = it
                        message = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("DoH endpoint") },
                    placeholder = {
                        Text("https://example.com/...")
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = EterText,
                        unfocusedTextColor = EterText,
                        focusedBorderColor = EterAccent,
                        unfocusedBorderColor = EterAccent,
                        focusedLabelColor = EterAccent,
                        unfocusedLabelColor = EterMuted,
                        cursorColor = EterAccent
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    "Complete HTTPS DoH endpoint. No fixed path required.",
                    color = EterMuted,
                    fontSize = 10.sp
                )

                Spacer(Modifier.height(14.dp))

                Button(
                    onClick = {
                        if (DohSettings.saveUrl(context, dohUrl)) {
                            dohUrl = dohUrl.trim()
                            message = "DoH address saved."
                            messageIsError = false
                        } else {
                            message = "Enter a valid HTTPS address."
                            messageIsError = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EterSurface,
                        contentColor = EterAccent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        EterAccent.copy(alpha = 0.65f)
                    )
                ) {
                    Text(
                        "SAVE DoH ADDRESS",
                        letterSpacing = 1.5.sp,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            InfoCard(
                label = "NETWORK MODE",
                value = "DNS only",
                description = "Only DNS traffic is routed"
            )

            Spacer(Modifier.weight(1f))

            Text(
                "PRIVACY BY DESIGN",
                color = EterAccent,
                fontSize = 10.sp,
                letterSpacing = 2.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(Modifier.height(8.dp))

            Text(
                "ETER DNS",
                color = EterMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun GlitchLogo() {
    Box(contentAlignment = Alignment.Center) {
        Text(
            "ETER",
            modifier = Modifier.offset(x = 1.5.dp, y = 1.dp),
            color = EterAccent.copy(alpha = 0.75f),
            fontSize = 38.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 5.sp
        )

        Text(
            "ETER",
            modifier = Modifier.offset(x = (-1).dp, y = (-0.5).dp),
            color = Color.White,
            fontSize = 38.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 5.sp
        )
    }
}

@Composable
private fun StatusCard(status: String) {
    val indicatorText = when (status) {
        "Connected" -> "ON"
        "Starting..." -> "CONNECTING"
        "Error" -> "ERROR"
        else -> "OFF"
    }

    val indicatorColor = when (status) {
        "Connected", "Starting..." -> EterAccent
        "Error" -> EterError
        else -> EterMuted
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = EterSurface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "CONNECTION STATUS",
                    color = EterMuted,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    status,
                    color = EterText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(
                            color = indicatorColor,
                            shape = CircleShape
                        )
                )

                Text(
                    indicatorText,
                    color = indicatorColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun InfoCard(
    label: String,
    value: String,
    description: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = EterSurface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Text(
                label,
                color = EterAccent,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(Modifier.height(8.dp))

            Text(
                value,
                color = EterText,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(Modifier.height(4.dp))

            Text(
                description,
                color = EterMuted,
                fontSize = 12.sp
            )
        }
    }
}
