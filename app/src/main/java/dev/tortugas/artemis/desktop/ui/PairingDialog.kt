package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import com.limelight.nvstream.http.PairingManager
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddHostDialog(
    busy: Boolean,
    error: DesktopError?,
    onAddHost: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var address by remember { mutableStateOf("") }
    ModalScrim(onDismiss = onDismiss) {
        ModalCard(460.dp) {
            ModalHeader("Add Vibepollo / Apollo Host", onDismiss)
            Text(
                "Enter your gaming PC's LAN IP, Tailscale IP, or hostname.",
                style = MaterialTheme.typography.bodyMedium,
                color = NocturneColors.TextSecondary
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Host Address") },
                placeholder = { Text("192.168.1.50") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            error?.let {
                Text(it.userMessage, style = MaterialTheme.typography.bodySmall, color = NocturneColors.Danger)
            }
            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ModalButton("Cancel", NocturneColors.TextSecondary, onClick = onDismiss)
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

@OptIn(ExperimentalLayoutApi::class)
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

    ModalScrim(onDismiss = onDismiss) {
        ModalCard(460.dp) {
            ModalHeader("Pair with ${host.name}", onDismiss)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    singleLine = true,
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

            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ModalButton("Cancel", NocturneColors.TextSecondary, onClick = onDismiss)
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
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = if (selected) NocturneColors.AccentDesktop else NocturneColors.TextSecondary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NocturneColors.AccentDesktop.copy(alpha = 0.16f) else NocturneColors.CardSurface)
            .border(1.dp, if (selected) NocturneColors.AccentDesktop else NocturneColors.HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = accent)
    }
}
