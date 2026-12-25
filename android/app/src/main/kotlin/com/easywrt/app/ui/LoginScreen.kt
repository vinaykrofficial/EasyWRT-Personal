package com.easywrt.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.RouterConfig
import com.easywrt.app.ui.theme.LocalEasyWRTColors

@Composable
fun LoginScreen(
    initial: RouterConfig,
    isConnecting: Boolean,
    error: String?,
    onConnect: (RouterConfig) -> Unit
) {
    val c = LocalEasyWRTColors.current
    var host by remember { mutableStateOf(initial.host) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var useHttps by remember { mutableStateOf(initial.useHttps) }
    var trustSelf by remember { mutableStateOf(initial.trustSelfSigned) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = UnifiIcons.Router,
            contentDescription = null,
            tint = c.blue,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text("EasyWRT", color = c.text1, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("Connect to your OpenWrt router", color = c.text2, fontSize = 13.sp)
        Spacer(Modifier.height(28.dp))

        SectionCard {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("Router IP or host") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Use HTTPS", color = c.text2, fontSize = 13.sp)
                Switch(checked = useHttps, onCheckedChange = { useHttps = it })
            }
            if (useHttps) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Allow self-signed certificate", color = c.text2, fontSize = 13.sp)
                    Switch(checked = trustSelf, onCheckedChange = { trustSelf = it })
                }
            }
            if (!error.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(error, color = c.red, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    onConnect(RouterConfig(id = host.trim(), profileName = host.trim(), host = host.trim(), username = username.trim(), password = password, useHttps = useHttps, trustSelfSigned = trustSelf))
                },
                enabled = !isConnecting && host.isNotBlank() && username.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(
                        color = androidx.compose.ui.graphics.Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text("Sign in", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
