package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass

@Composable
fun RemoveHostDialog(host: HostSummary, onRemove: () -> Unit, onDismiss: () -> Unit) {
    ModalScrim(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.width(460.dp).nocturneGlass(RoundedCornerShape(18.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ModalHeader("Remove ${host.name}?", onDismiss)
            Text(
                "This forgets the PC, its pairing and its saved app choices on this device. To use it again, add it and pair again. " +
                    "If the PC is on this network it may show up again by itself as a new, unpaired PC.",
                style = MaterialTheme.typography.bodyMedium, color = NocturneColors.TextSecondary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                ModalButton("Cancel", NocturneColors.TextSecondary, onClick = onDismiss)
                Spacer(modifier = Modifier.width(10.dp))
                ModalButton("Remove", NocturneColors.Danger, onClick = onRemove)
            }
        }
    }
}
