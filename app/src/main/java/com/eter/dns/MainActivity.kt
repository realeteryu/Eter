package com.eter.dns

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val EterBackground = Color(0xFF030308)
private val EterSurface = Color(0xFF0A0A12)
private val EterPurple = Color(0xFF6D4AFF)
private val EterCyan = Color(0xFF00F0FF)
private val EterText = Color(0xFFE0E0E0)
private val EterMuted = Color(0xFF777788)

private const val PREFS_NAME = "eter_settings"
private const val PREF_DOH_URL = "doh_url"

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                EterHomeScreen(context = this)
            }
        }
    }
}

@Composable
private fun EterHomeScreen(context: Context) {

    val preferences = remember(context) {
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    var dohUrl by remember {
        mutableStateOf(
            preferences.getString(PREF_DOH_URL, "") ?: ""
        )
    }

    var message by remember {
        mutableStateOf("")
    }

    var messageIsError by remember {
        mutableStateOf(false)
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
            Spacer(modifier = Modifier.height(36.dp))

            Text(
                text = "ETER",
                color = Color.White,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 5.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "PRIVATE DNS  ·  ENCRYPTED  ·  MINIMAL",
                color = EterCyan,
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(36.dp))

            StatusCard()

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "DNS OVER HTTPS",
                    color = EterPurple,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = dohUrl,
                    onValueChange = {
                        dohUrl = it
                        message = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = {
                        Text("DoH endpoint")
                    },
                    placeholder = {
                        Text("https://example.com/...")
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = EterText,
                        unfocusedTextColor = EterText,
                        focusedBorderColor = EterCyan,
                        unfocusedBorderColor = EterPurple,
                        focusedLabelColor = EterCyan,
                        unfocusedLabelColor = EterMuted,
                        cursorColor = EterCyan
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Enter your complete HTTPS DoH address. No fixed path is required.",
                    color = EterMuted,
                    fontSize = 11.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        val address = dohUrl.trim()
                        val uri = Uri.parse(address)

                        val valid =
                            uri.scheme.equals("https", ignoreCase = true) &&
                            !uri.host.isNullOrBlank()

                        if (!valid) {
                            message = "Enter a valid HTTPS address."
                            messageIsError = true
                        } else {
                            preferences.edit()
                                .putString(PREF_DOH_URL, address)
                                .apply()

                            dohUrl = address
                            message = "DoH address saved."
                            messageIsError = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EterPurple,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "SAVE DoH ADDRESS",
                        letterSpacing = 1.sp
                    )
                }

                if (message.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = message,
                        color = if (messageIsError) {
                            Color(0xFFFF647C)
                        } else {
                            EterCyan
                        },
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            InfoCard(
                label = "NETWORK MODE",
                value = "DNS only",
                description = "No general traffic routing"
            )

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "PRIVACY BY DESIGN",
                color = EterPurple,
                fontSize = 10.sp,
                letterSpacing = 2.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "ETER DNS",
                color = EterMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun StatusCard() {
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
                    text = "CONNECTION STATUS",
                    color = EterMuted,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Disconnected",
                    color = EterText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "OFF",
                color = EterPurple,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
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
                text = label,
                color = EterPurple,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = value,
                color = EterText,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = description,
                color = EterMuted,
                fontSize = 12.sp
            )
        }
    }
}
