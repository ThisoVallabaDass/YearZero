package com.yearzero.app.ui.vault

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.appContainer
import com.yearzero.app.core.permissions.ShipPermission
import com.yearzero.app.core.permissions.ShipPermissions
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.motion.SquashSwitch
import com.yearzero.app.feature.finance.FinancePreferences
import com.yearzero.app.feature.finance.capture.CaptureAttempt
import com.yearzero.app.feature.finance.capture.CaptureHealth
import com.yearzero.app.feature.finance.capture.CaptureHealthSnapshot
import com.yearzero.app.feature.finance.capture.CaptureOutcome
import com.yearzero.app.feature.finance.capture.CaptureRouteStatus
import com.yearzero.app.feature.finance.capture.CaptureSources
import com.yearzero.app.feature.finance.capture.PaymentListener
import com.yearzero.app.feature.finance.capture.PaymentNotifier
import java.text.DateFormat
import java.util.Date

private const val MONEY_OS = "com.moneyos.app"

/** Reads permissions again after a visit to Android settings, and follows every capture switch. */
@Composable
private fun rememberCaptureHealth(prefs: FinancePreferences): CaptureHealthSnapshot {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val connected by PaymentListener.isConnected.collectAsStateWithLifecycle()
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs, lifecycle) {
        val onChange = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (FinancePreferences.isCaptureSwitch(key)) revision++ }
        val onResume = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) revision++ }
        prefs.register(onChange)
        lifecycle.addObserver(onResume)
        onDispose { prefs.unregister(onChange); lifecycle.removeObserver(onResume) }
    }
    return remember(connected, revision) { CaptureHealth.read(context, prefs, connected) }
}

@Composable
fun CaptureStatusCard(onSettings: () -> Unit) {
    val health = rememberCaptureHealth(LocalContext.current.appContainer.financePreferences)
    SectionCard(health.title, subtitle = health.detail) { TextButton(onClick = onSettings) { Text(health.actionLabel) } }
}

@Composable
fun SmsDisclosure(automatic: Boolean, onAccept: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (automatic) "Detect bank SMS automatically?" else "Check recent SMS?") },
    text = {
        Text(
            (if (automatic) "YearZero will look at incoming SMS, even while it is closed, to spot bank payment messages. "
            else "YearZero will read your 10 newest SMS to find bank payment messages. ") +
                "This happens on the phone. Message text, OTPs and PINs are never saved or sent anywhere; only the amount, payee, time and a fingerprint are kept."
        )
    },
    confirmButton = { TextButton(onClick = onAccept) { Text("Continue") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } }
)

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        SquashSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }

@Composable
fun CaptureSettingsScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.appContainer.financePreferences
    val health = rememberCaptureHealth(prefs)
    val sources = remember { CaptureSources.installed(context) }
    var autoSave by remember { mutableStateOf(prefs.autoSave) }
    var account by remember { mutableStateOf(prefs.payingAccount(state.accounts)?.id) }
    var askSms by remember { mutableStateOf(false) }
    var askMail by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val smsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        prefs.automaticSms = granted
        if (granted) prefs.enabled = true else message = "Without SMS access, incoming bank messages cannot be detected."
    }
    fun open(intent: Intent) = try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        message = "Open Android settings and search for \"Notification access\"."
    }

    VaultPage("Payment detection", onBack) {
        Text("Optional. YearZero only listens; it never opens, touches or pays through your payment apps.")
        if (remember { isInstalled(context, MONEY_OS) }) SectionCard("Money OS is still installed", containerColor = MaterialTheme.colorScheme.tertiaryContainer) {
            Text("If detection is on in both apps, each payment is recorded twice: once there, once here. Import your Money OS backup first, then turn detection off in Money OS before you turn it on here.")
        }
        SectionCard(health.title, subtitle = health.detail) {
            SwitchRow("Detect payments", health.input.enabled, enabled = health.input.selectedNotificationCount > 0 || health.input.automaticSms) { prefs.enabled = it }
            Text("Notifications: ${health.notificationDetail}", style = MaterialTheme.typography.bodySmall)
            Text("Bank SMS: ${health.smsDetail}", style = MaterialTheme.typography.bodySmall)
            if (health.notifications == CaptureRouteStatus.WAITING_FOR_CONNECTION) TextButton(onClick = {
                if (!PaymentListener.requestReconnect(context)) message = "Android has not connected yet. Try again in a few seconds."
            }) { Text("Reconnect") }
        }
        SectionCard("Notifications from", subtitle = "Only the apps you switch on are looked at.") {
            sources.forEach { source ->
                SwitchRow(source.label, prefs.isSelected(source.packageName)) { on ->
                    if (on && CaptureSources.isMail(source.packageName)) askMail = source.packageName
                    else prefs.setSelected(source.packageName, on)
                }
            }
            if (!health.input.listenerAccessGranted) OutlinedButton(
                onClick = { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, modifier = Modifier.fillMaxWidth()
            ) { Text("Allow notification access") }
        }
        SectionCard("Bank SMS", subtitle = "Catches payments whose app shows no readable notification.") {
            SwitchRow("Detect new bank SMS", health.input.automaticSms) { if (it) askSms = true else prefs.automaticSms = false }
            if (health.sms == CaptureRouteStatus.PERMISSION_REQUIRED) OutlinedButton(onClick = { open(ShipPermissions.appDetails(context)) }) { Text("Open app permissions") }
        }
        SectionCard("What happens next") {
            SwitchRow("Save known merchants without asking", autoSave) { autoSave = it; prefs.autoSave = it }
            Text("Petrol pumps, Swiggy, Uber and merchants you have categorized before go straight to History. Everything else waits for you.", style = MaterialTheme.typography.bodySmall)
            Text("Paid from")
            Choices(state.accounts, state.accounts.firstOrNull { it.id == account }, { it.name }) { account = it.id; prefs.defaultAccountId = it.id }
        }
        SectionCard("Last checks") {
            val seen = sources.mapNotNull { prefs.attempt(it.packageName) }
            if (seen.isEmpty()) Text("No message has been checked yet.")
            seen.forEach { Text(describe(it)) }
            if (health.notifications == CaptureRouteStatus.READY) TextButton(onClick = { prefs.requestScan() }) { Text("Check notifications showing now") }
            if (PaymentNotifier.canShow(context)) TextButton(onClick = { PaymentNotifier.preview(context) }) { Text("Send a test reminder") }
            else TextButton(onClick = { open(ShipPermissions.settingsIntent(context, ShipPermission.NOTIFICATIONS)) }) { Text("Allow reminders") }
        }
        message?.let { Text(it) }
    }
    if (askSms) SmsDisclosure(automatic = true, onDismiss = { askSms = false }, onAccept = {
        askSms = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED) {
            prefs.automaticSms = true
            prefs.enabled = true
        } else smsPermission.launch(Manifest.permission.RECEIVE_SMS)
    })
    askMail?.let { name ->
        AlertDialog(
            onDismissRequest = { askMail = null },
            title = { Text("Detect bank emails?") },
            text = { Text("YearZero will look at this app's notifications for Axis Bank debit alerts. It never opens your mailbox, and email text is not saved.") },
            confirmButton = { TextButton(onClick = { prefs.setSelected(name, true); askMail = null }) { Text("Turn on") } },
            dismissButton = { TextButton(onClick = { askMail = null }) { Text("Cancel") } }
        )
    }
}

private fun isInstalled(context: Context, packageName: String): Boolean = try {
    context.packageManager.getPackageInfo(packageName, 0)
    true
} catch (_: PackageManager.NameNotFoundException) {
    false
}

private fun describe(attempt: CaptureAttempt): String {
    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(attempt.timestamp))
    val result = when (attempt.outcome) {
        CaptureOutcome.CAPTURED -> "payment detected"
        CaptureOutcome.ALREADY_IN_REVIEW -> "already known"
        CaptureOutcome.ONGOING -> "skipped, still in progress"
        CaptureOutcome.NO_READABLE_TEXT -> "Android showed no readable text"
        CaptureOutcome.NOT_RECOGNIZED -> "not a payment"
        CaptureOutcome.SAVE_FAILED -> "could not be saved"
    }
    return "${CaptureSources.label(attempt.sourcePackage)}, $time: $result"
}
