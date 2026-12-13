package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.limelight.nvstream.http.PairingManager
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.components.DesktopIcons
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass

@Composable
fun AddHostDialog(
    busy: Boolean,
    error: DesktopError?,
    onAddHost: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var address by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true, dismissOnBackPress = true)
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .heightIn(max = 560.dp)
                .imePadding()
                .onPreviewKeyEvent {
                    if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { onDismiss(); true } else false
                }
                .nocturneGlass(RoundedCornerShape(18.dp))
                .padding(22.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ModalHeader("Add Vibepollo / Apollo Host", onDismiss)
            Text(
                "Enter your gaming PC's LAN IP, Tailscale IP, or hostname.",
                style = MaterialTheme.typography.bodyMedium,
                color = NocturneColors.TextSecondary
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Host Address (e.g. 192.168.1.50 or 100.x.y.z)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!busy && address.isNotBlank()) onAddHost(address) }),
                modifier = Modifier.fillMaxWidth()
            )
            error?.let {
                Text(it.userMessage, style = MaterialTheme.typography.bodySmall, color = NocturneColors.Danger)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ModalButton("Cancel", NocturneColors.TextSecondary, onClick = onDismiss)
                Spacer(modifier = Modifier.width(10.dp))
                ModalButton(
                    label = if (busy) "Connecting..." else "Add Host",
                    accent = NocturneColors.AccentDesktop,
                    enabled = !busy && address.isNotBlank(),
                    onClick = { onAddHost(address) }
                )
            }
        }
    }
}

@Composable
fun PairingDialog(
    host: HostSummary,
    busy: Boolean,
    error: DesktopError?,
    onPair: (pin: String, passphrase: String?) -> Unit,
    onCancelPairing: () -> Unit,
    onDismiss: () -> Unit
) {
    var useOtpMode by remember(host.uuid) { mutableStateOf(false) }
    var pinAttempt by remember(host.uuid) { mutableStateOf(0) }
    val activePin = remember(host.uuid, pinAttempt) { PairingManager.generatePinString() }
    var otpPin by remember(host.uuid) { mutableStateOf("") }
    var passphrase by remember(host.uuid) { mutableStateOf("") }

    LaunchedEffect(host.uuid, useOtpMode, pinAttempt) {
        if (!useOtpMode) {
            onPair(activePin, null)
        } else {
            onCancelPairing()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true, dismissOnBackPress = true)
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .heightIn(max = 560.dp)
                .imePadding()
                .onPreviewKeyEvent {
                    if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { onDismiss(); true } else false
                }
                .nocturneGlass(RoundedCornerShape(18.dp))
                .padding(22.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ModalHeader("Pair with ${host.name}", onDismiss)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeChip("PIN Pairing", !useOtpMode) { useOtpMode = false }
                ModeChip("Vibepollo / Apollo OTP", useOtpMode) { useOtpMode = true }
            }

            if (!useOtpMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NocturneColors.CardSurface)
                        .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (busy) "Pairing active — enter this PIN in Vibepollo / Apollo now" else "Generate a new PIN to start pairing",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (busy) NocturneColors.StatusOnline else NocturneColors.TextSecondary
                        )
                        Text(activePin, style = MaterialTheme.typography.headlineMedium, color = NocturneColors.AccentDesktop)
                    }
                }
            } else {
                OutlinedTextField(
                    value = otpPin,
                    onValueChange = { otpPin = it },
                    label = { Text("4-Digit OTP") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (!busy && otpPin.isNotBlank() && passphrase.isNotBlank()) onPair(otpPin.trim(), passphrase.trim())
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (!busy && otpPin.isNotBlank() && passphrase.isNotBlank()) onPair(otpPin.trim(), passphrase.trim())
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(NocturneColors.AccentGaming.copy(alpha = 0.1f))
                    .padding(10.dp)
            ) {
                Text(
                    "Tip: After pairing, open Vibepollo/Apollo -> Clients and enable Launch Apps, Mouse, Keyboard, Controller, and Virtual Display permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NocturneColors.AccentGaming
                )
            }

            error?.let {
                Text(it.userMessage, style = MaterialTheme.typography.bodySmall, color = NocturneColors.Danger)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ModalButton("Cancel", NocturneColors.TextSecondary, onClick = onDismiss)
                Spacer(modifier = Modifier.width(10.dp))
                if (!useOtpMode) {
                    ModalButton(
                        label = "Generate New PIN",
                        accent = NocturneColors.AccentDesktop,
                        enabled = true,
                        onClick = { pinAttempt++ }
                    )
                } else {
                    ModalButton(
                        label = if (busy) "Pairing..." else if (error != null) "Retry OTP" else "Pair with OTP",
                        accent = NocturneColors.AccentDesktop,
                        enabled = !busy && otpPin.isNotBlank() && passphrase.isNotBlank(),
                        onClick = { onPair(otpPin.trim(), passphrase.trim()) }
                    )
                }
            }
        }
    }
}

@Composable
fun ModalHeader(title: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = NocturneColors.TextPrimary)
        Icon(
            imageVector = DesktopIcons.Close,
            contentDescription = "Close",
            tint = NocturneColors.TextSecondary,
            modifier = Modifier.size(20.dp).clickable(role = Role.Button, onClick = onDismiss)
        )
    }
}

@Composable
fun ModalButton(label: String, accent: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = if (enabled) 0.2f else 0.08f))
            .border(1.dp, accent.copy(alpha = if (enabled) 0.55f else 0.2f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = if (enabled) accent else NocturneColors.TextMuted)
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = if (selected) NocturneColors.AccentDesktop else NocturneColors.TextSecondary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NocturneColors.AccentDesktop.copy(alpha = 0.16f) else NocturneColors.CardSurface)
            .border(1.dp, if (selected) NocturneColors.AccentDesktop else NocturneColors.HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = accent)
    }
}
