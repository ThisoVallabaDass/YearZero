package com.yearzero.app.ui.discipline

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.core.permissions.ShipPermission
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.motion.SquashSwitch
import com.yearzero.app.feature.browse.AdultSites

/** The adult-site shield and Nila's check-ins on browsers, Reddit, X, YouTube and the like. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowsingSection(viewModel: DisciplineViewModel, readiness: Map<ShipPermission, Boolean>, onOpenReadiness: () -> Unit) {
    val context = LocalContext.current
    val config by viewModel.browse.collectAsStateWithLifecycle()
    val running by viewModel.shieldRunning.collectAsStateWithLifecycle()
    val privateDns by viewModel.privateDns.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedThisWeek.collectAsStateWithLifecycle()
    var site by rememberSaveable { mutableStateOf("") }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.setShield(true)
    }
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    SectionCard(title = "Browsing watch", subtitle = "Browsers, Reddit, X, YouTube and similar. Payment apps are never included.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Block adult sites")
                Text(
                    when {
                        !config.shieldOn -> "Off. Opening one brings up the urge reset once this is on."
                        privateDns != null -> "Not working yet: see below."
                        running -> "On. $blocked blocked in the last 7 days."
                        else -> "Not running. Another VPN may be on; switch this off and on again."
                    },
                    style = small, color = if (config.shieldOn && (privateDns != null || !running)) MaterialTheme.colorScheme.tertiary else muted
                )
            }
            SquashSwitch(checked = config.shieldOn, onCheckedChange = { on ->
                // Android asks once before any app may filter lookups.
                val ask = if (on) VpnService.prepare(context) else null
                if (ask != null) consent.launch(ask) else viewModel.setShield(on)
            })
        }
        privateDns?.let { host ->
            Text(
                "Your phone's Private DNS ($host) answers before the shield can. Open Settings, search \"Private DNS\" and choose Automatic. " +
                    "The shield will keep using $host for your browsers; other apps go back to the network's own DNS.",
                style = small, color = MaterialTheme.colorScheme.tertiary
            )
            FilledTonalButton(onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }) { Text("Open network settings") }
        }
        Text(
            "It checks site names on this phone and keeps only a count, never the name. It can't see posts inside Reddit or X, so the check-in below covers those.",
            style = small, color = muted
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = site, onValueChange = { site = it }, singleLine = true, label = { Text("Also block a site") },
                placeholder = { Text("example.com") }, modifier = Modifier.weight(1f)
            )
            val clean = AdultSites.clean(site)
            FilledTonalButton(enabled = clean != null, onClick = { clean?.let(viewModel::addSite); site = "" }) { Text("Add") }
        }
        if (config.extraSites.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            config.extraSites.sorted().forEach { s ->
                InputChip(selected = false, onClick = { viewModel.removeSite(s) }, label = { Text(s) }, trailingIcon = { Icon(Icons.Filled.Close, "Remove $s") })
            }
        }
        HorizontalDivider()
        Text("Nila checks in after", style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 5, 10, 15, 30).forEach { m ->
                FilterChip(selected = config.checkInMinutes == m, onClick = { viewModel.setCheckIn(m) }, label = { Text(if (m == 0) "Off" else "$m min") })
            }
        }
        Text("Counts one session across all of those apps, and drops to 5 minutes after your bedtime.", style = small, color = muted)
        if (readiness[ShipPermission.USAGE_ACCESS] == false || readiness[ShipPermission.OVERLAY] == false) {
            Text("Check-ins need Usage access, and \"Display over other apps\" to appear on top.", style = small, color = MaterialTheme.colorScheme.tertiary)
            FilledTonalButton(onClick = onOpenReadiness) { Text("Review permissions") }
        }
    }
}
