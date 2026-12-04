package dev.waypoint.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.rememberHaptics
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme

/** The user's own Claude key, which turns on Share to Waypoint (booking import). */
@Composable
internal fun ClaudeSection(hasKey: Boolean, onSave: (String) -> Unit, onClear: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var key by rememberSaveable { mutableStateOf("") }
    SectionCard(title = "Booking import (Claude)") {
        Text(
            if (hasKey) "Key saved (encrypted). Share a confirmation email, PDF or screenshot to Waypoint to add it to a trip."
            else "Off. Add a Claude API key to import bookings by sharing them to Waypoint.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (hasKey) WaypointTheme.colors.statusOnTime else WaypointTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(Spacing.sm))
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim() },
            label = { Text(if (hasKey) "Replace Claude key" else "Claude API key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Button(onClick = { onSave(key); key = ""; haptics.confirm() }, enabled = key.startsWith("sk-ant-") && key.length > 20) { Text("Save key") }
            if (hasKey) OutlinedButton(onClick = { onClear(); haptics.reject() }) { Text("Remove") }
        }
        TextButton(onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.anthropic.com/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }) { Text("Get a key (Claude Console)") }
        Text(
            "Uses Claude Opus 5.5, about 2–6¢ per import, billed to your Anthropic account. " +
                "Only what you share is sent, straight from this phone to Anthropic; nothing is sent in the background. " +
                "Claude is told to skip passport and card numbers.",
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textTertiary,
        )
    }
}
