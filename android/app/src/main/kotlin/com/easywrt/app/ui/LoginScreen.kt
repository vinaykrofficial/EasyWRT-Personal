package com.easywrt.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.RouterConfig
import com.easywrt.app.ui.theme.LocalEasyWRTColors

@Composable
fun LoginScreen(
    initial: RouterConfig,
    savedProfiles: List<RouterConfig> = emptyList(),
    isConnecting: Boolean,
    error: String?,
    onShowIntro: (() -> Unit)? = null,
    onToggleTheme: (() -> Unit)? = null,
    onConnect: (RouterConfig) -> Unit
) {
    val c = LocalEasyWRTColors.current
    var host by remember(initial.host) { mutableStateOf(initial.host) }
    var remoteHost by remember(initial.remoteHost) { mutableStateOf(initial.remoteHost) }
    var username by remember(initial.username) { mutableStateOf(initial.username) }
    var password by remember(initial.password) { mutableStateOf(initial.password) }
    var showPassword by remember { mutableStateOf(false) }
    var useHttps by remember(initial.useHttps) { mutableStateOf(initial.useHttps) }
    var trustSelf by remember(initial.trustSelfSigned) { mutableStateOf(initial.trustSelfSigned) }

    val submit: () -> Unit = {
        if (!isConnecting && host.isNotBlank() && username.isNotBlank()) {
            onConnect(
                RouterConfig(
                    id = host.trim(),
                    profileName = host.trim(),
                    host = host.trim(),
                    remoteHost = remoteHost.trim(),
                    username = username.trim(),
                    password = password,
                    useHttps = useHttps,
                    trustSelfSigned = trustSelf
                )
            )
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.blue,
        unfocusedBorderColor = c.border,
        focusedLabelColor = c.blue,
        unfocusedLabelColor = c.text2,
        focusedTextColor = c.text1,
        unfocusedTextColor = c.text1,
        cursorColor = c.blue,
        focusedContainerColor = c.bg.copy(alpha = 0.4f),
        unfocusedContainerColor = c.bg.copy(alpha = 0.25f)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Quiet top bar: Intro link + theme toggle
        Row(
            modifier = Modifier.fillMaxWidth().height(40.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onShowIntro != null) {
                Text(
                    text = "Features",
                    color = c.text2,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onShowIntro() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            } else {
                Spacer(Modifier.width(1.dp))
            }
            if (onToggleTheme != null) {
                IconButton(onClick = onToggleTheme) {
                    Icon(
                        if (c.isDark) UnifiIcons.Sun else UnifiIcons.Moon,
                        contentDescription = "Toggle theme",
                        tint = c.text2,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        // UniFi brand emblem
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.blue.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = UnifiIcons.Router,
                contentDescription = null,
                tint = c.blue,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "EasyWRT",
            color = c.text1,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Sign in to your OpenWrt router",
            color = c.text2,
            fontSize = 14.sp
        )

        // Saved router quick-select chips
        if (savedProfiles.size > 1) {
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                savedProfiles.forEach { p ->
                    val selected = p.host == host.trim()
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) c.blue.copy(alpha = 0.12f) else c.surface,
                        border = BorderStroke(1.dp, if (selected) c.blue else c.border),
                        modifier = Modifier.clickable {
                            host = p.host
                            remoteHost = p.remoteHost
                            username = p.username
                            password = p.password
                            useHttps = p.useHttps
                            trustSelf = p.trustSelfSigned
                        }
                    ) {
                        Text(
                            text = p.profileName.ifBlank { p.host },
                            color = if (selected) c.blue else c.text2,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // Single clean UniFi card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Router IP or host (LAN)") },
                    placeholder = { Text("192.168.1.1", color = c.text3) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = remoteHost,
                    onValueChange = { remoteHost = it },
                    label = { Text("Tailscale / Remote host (optional)") },
                    placeholder = { Text("100.x.y.z or router.ts.net", color = c.text3) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailingIcon = {
                        Text(
                            text = if (showPassword) "Hide" else "Show",
                            color = c.blue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showPassword = !showPassword }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Use HTTPS", color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Encrypted router connection", color = c.text3, fontSize = 11.sp)
                    }
                    Switch(
                        checked = useHttps,
                        onCheckedChange = { useHttps = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = c.blue)
                    )
                }

                if (useHttps) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Allow self-signed certificate", color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("Typical for local routers", color = c.text3, fontSize = 11.sp)
                        }
                        Switch(
                            checked = trustSelf,
                            onCheckedChange = { trustSelf = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = c.blue)
                        )
                    }
                }

                if (!error.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.red.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = error,
                            color = c.red,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = submit,
                    enabled = !isConnecting && host.isNotBlank() && username.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Connecting…", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Connect", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Local router connection · Credentials stay on this device",
            color = c.text3,
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
    }
}
