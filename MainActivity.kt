package de.example.sosalarm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val prefs by lazy { Prefs(this) }
    private var cameraPresses = 0
    private var lastCameraPress = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlarmController.restore(applicationContext)
        handleIntent(intent)
        setContent { SosTheme { SosApp() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ACTION_OPEN_FROM_WIDGET) {
            // Das Widget loest bewusst keinen Alarm aus, es oeffnet nur die App.
            AlarmController.hint("SOS-Taste gedrückt halten, um den Alarm auszulösen.")
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_CAMERA && prefs.cameraKeyEnabled) {
            // Nur echte Tastendruecke zaehlen: Bei gehaltener Taste kommen Wiederholungen
            // (repeatCount > 0), sonst loeste ein einziges langes Druecken den Alarm aus.
            if (event?.repeatCount == 0) {
                val now = System.currentTimeMillis()
                if (now - lastCameraPress > CAMERA_WINDOW_MS) cameraPresses = 0
                lastCameraPress = now
                cameraPresses++
                if (cameraPresses >= CAMERA_PRESSES_REQUIRED) {
                    cameraPresses = 0
                    AlarmController.trigger(applicationContext)
                }
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        const val ACTION_OPEN_FROM_WIDGET = "de.example.sosalarm.ACTION_OPEN_FROM_WIDGET"
        private const val CAMERA_WINDOW_MS = 1800L
        private const val CAMERA_PRESSES_REQUIRED = 3
    }
}

@Composable
private fun SosTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
        content = content
    )
}

@Composable
private fun SosApp() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val state by AlarmController.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) }
    var missing by remember { mutableStateOf(missingPermissionLabels(context)) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        missing = missingPermissionLabels(context)
        QuickAccessNotification.show(context)
    }
    val requestPermissions = { permissionLauncher.launch(requestablePermissions()) }

    LaunchedEffect(Unit) { if (missing.isNotEmpty()) requestPermissions() }
    // Beim Zurueckkehren (z. B. aus den Android-Einstellungen) Berechtigungen neu pruefen und die
    // Schnellzugriff-Benachrichtigung (neu) anzeigen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        missing = missingPermissionLabels(context)
        QuickAccessNotification.show(context)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Text("🚨") }, label = { Text("Alarm") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Text("⚙️") }, label = { Text("Einstellungen") })
            }
        }
    ) { padding ->
        if (tab == 0) {
            AlarmScreen(
                modifier = Modifier.padding(padding),
                holdSeconds = prefs.holdSeconds,
                state = state,
                missingPermissions = missing,
                onRequestPermissions = requestPermissions,
                onOpenAppSettings = { openAppSettings(context) },
                onAlarm = { AlarmController.trigger(context) },
                onCancel = { AlarmController.cancel(context) },
                onEndLocally = { AlarmController.endLocally(context) }
            )
        } else {
            SettingsScreen(Modifier.padding(padding), prefs) {
                scope.launch { snackbar.showSnackbar("Einstellungen gespeichert") }
            }
        }
    }
}

@Composable
private fun AlarmScreen(
    modifier: Modifier,
    holdSeconds: Int,
    state: AlarmUiState,
    missingPermissions: List<String>,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onAlarm: () -> Unit,
    onCancel: () -> Unit,
    onEndLocally: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val progress = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    val sending = state.phase == Phase.SENDING
    val currentOnAlarm by rememberUpdatedState(onAlarm)

    // Haltegeste: Der Ring fuellt sich, solange gedrueckt wird. Beim Loslassen oder Abbruch wird der
    // Effekt beendet und der Ring zurueckgesetzt; erst ein vollstaendiger Lauf loest den Alarm aus.
    LaunchedEffect(pressed, sending, holdSeconds) {
        if (pressed && !sending) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = holdSeconds * 1000, easing = LinearEasing))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnAlarm()
        } else {
            progress.snapTo(0f)
        }
    }

    val red = Color(0xFFB71C1C)
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (missingPermissions.isNotEmpty()) {
            PermissionCard(missingPermissions, onRequestPermissions, onOpenAppSettings)
            Spacer(Modifier.height(16.dp))
        }
        StatusCard(state)
        Spacer(Modifier.height(24.dp))
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { progress.value },
                modifier = Modifier.size(250.dp),
                color = Color(0xFFFFB300),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeWidth = 8.dp
            )
            Box(
                Modifier
                    .size(224.dp)
                    .clip(CircleShape)
                    .background(if (sending) red.copy(alpha = 0.45f) else red)
                    .semantics { contentDescription = "SOS auslösen. Taste $holdSeconds Sekunden gedrückt halten." }
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = !sending,
                        role = Role.Button,
                        onClick = {}
                    ),
                contentAlignment = Alignment.Center
            ) { Text("SOS", color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (state.phase == Phase.ACTIVE) {
                "Zum erneuten Senden (mit aktuellem Standort) $holdSeconds Sekunden halten"
            } else {
                "Zum Auslösen $holdSeconds Sekunden halten"
            },
            textAlign = TextAlign.Center
        )
        if (state.phase == Phase.ACTIVE) {
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
            ) { Text("ENTWARNUNG SENDEN", fontSize = 17.sp) }
            Text(
                "Damit werden alle konfigurierten Empfänger informiert.",
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            TextButton(onClick = onEndLocally) { Text("Alarm ohne Entwarnung beenden") }
        }
    }
}

@Composable
private fun StatusCard(state: AlarmUiState) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (state.isError) colors.errorContainer else colors.secondaryContainer,
            contentColor = if (state.isError) colors.onErrorContainer else colors.onSecondaryContainer
        )
    ) {
        // liveRegion: TalkBack liest Statusaenderungen (z. B. "Alarm versendet") automatisch vor.
        Text(
            state.status,
            modifier = Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            fontSize = 16.sp
        )
    }
}

@Composable
private fun PermissionCard(missing: List<String>, onRequest: () -> Unit, onSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = colors.errorContainer,
            contentColor = colors.onErrorContainer
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Fehlende Berechtigungen: ${missing.joinToString(", ")}", fontWeight = FontWeight.Bold)
            Text(
                "Ohne SMS- und Standortberechtigung kann kein vollständiger Alarm gesendet werden.",
                fontSize = 13.sp
            )
            Row {
                TextButton(onClick = onRequest) { Text("Erlauben") }
                TextButton(onClick = onSettings) { Text("Android-Einstellungen") }
            }
        }
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier, prefs: Prefs, onSaved: () -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(prefs.name) }
    var phones by rememberSaveable { mutableStateOf(prefs.phoneNumbers) }
    var emails by rememberSaveable { mutableStateOf(prefs.emailRecipients) }
    var ntfyEnabled by rememberSaveable { mutableStateOf(prefs.ntfyEnabled) }
    var ntfyServer by rememberSaveable { mutableStateOf(prefs.ntfyServer) }
    var topic by rememberSaveable { mutableStateOf(prefs.ntfyTopic) }
    var camera by rememberSaveable { mutableStateOf(prefs.cameraKeyEnabled) }
    var hold by rememberSaveable { mutableStateOf(prefs.holdSeconds.toFloat()) }

    val badPhones = Recipients.invalidPhoneEntries(phones)
    val badEmails = Recipients.invalidEmailEntries(emails)
    val tooManyEmails = Recipients.emails(emails).size > Ntfy.MAX_EMAIL_RECIPIENTS
    val badServer = ntfyEnabled && !Ntfy.isValidServer(ntfyServer)
    val valid = badPhones.isEmpty() && badEmails.isEmpty() && !badServer

    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Einstellungen", fontSize = 24.sp)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name der alarmierenden Person") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = phones,
            onValueChange = { phones = it },
            label = { Text("SMS-Empfänger (+49…, durch Komma getrennt)") },
            modifier = Modifier.fillMaxWidth(),
            isError = badPhones.isNotEmpty(),
            supportingText = { if (badPhones.isNotEmpty()) Text("Ungültig: ${badPhones.joinToString(", ")}") }
        )

        Text("Zusätzlich: Push und E-Mail (kostenlos, ohne Konto)", fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth().toggleable(value = ntfyEnabled, role = Role.Switch, onValueChange = { ntfyEnabled = it }),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Über ntfy.sh senden", Modifier.weight(1f))
            Switch(checked = ntfyEnabled, onCheckedChange = null)
        }
        if (ntfyEnabled) {
            OutlinedTextField(
                value = topic,
                onValueChange = {},
                readOnly = true,
                label = { Text("Dein geheimes Thema") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { shareTopic(context, ntfyServer, topic) }) { Text("Thema teilen") }
                OutlinedButton(onClick = { topic = prefs.regenerateNtfyTopic() }) { Text("Neues Thema") }
            }
            Text(
                "Empfänger installieren die kostenlose App „ntfy“ und tragen dieses Thema ein (in der App auf + tippen). Wer das Thema kennt, bekommt alle Alarme samt Standort: nur an Vertraute weitergeben. Mit „Neues Thema“ werden alle bisherigen Empfänger ausgesperrt.",
                fontSize = 13.sp
            )
            OutlinedTextField(
                value = emails,
                onValueChange = { emails = it },
                label = { Text("E-Mail-Empfänger (optional, höchstens ${Ntfy.MAX_EMAIL_RECIPIENTS})") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                isError = badEmails.isNotEmpty(),
                supportingText = {
                    when {
                        badEmails.isNotEmpty() -> Text("Ungültig: ${badEmails.joinToString(", ")}")
                        tooManyEmails -> Text("Nur die ersten ${Ntfy.MAX_EMAIL_RECIPIENTS} Adressen werden genutzt.")
                        else -> Unit
                    }
                }
            )
            OutlinedTextField(
                value = ntfyServer,
                onValueChange = { ntfyServer = it },
                label = { Text("ntfy-Server (Standard: https://ntfy.sh)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                isError = badServer,
                supportingText = { if (badServer) Text("Die URL muss mit https:// beginnen.") }
            )
        }

        Row(
            Modifier.fillMaxWidth().toggleable(value = camera, role = Role.Checkbox, onValueChange = { camera = it }),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = camera, onCheckedChange = null)
            Text(
                "Kamerataste: 3-mal drücken (nur wenn App geöffnet/vorne ist)",
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        Text("Haltedauer: ${hold.toInt()} Sekunden")
        Slider(
            value = hold,
            onValueChange = { hold = it },
            valueRange = Prefs.MIN_HOLD_SECONDS.toFloat()..Prefs.MAX_HOLD_SECONDS.toFloat(),
            steps = Prefs.MAX_HOLD_SECONDS - Prefs.MIN_HOLD_SECONDS - 1
        )
        Button(
            onClick = {
                prefs.name = name.trim()
                prefs.phoneNumbers = phones
                prefs.emailRecipients = emails
                prefs.ntfyEnabled = ntfyEnabled
                prefs.ntfyServer = ntfyServer
                prefs.holdSeconds = hold.toInt()
                prefs.cameraKeyEnabled = camera
                onSaved()
            },
            enabled = valid,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Einstellungen speichern") }
        Text(
            "SMS funktioniert sofort und ohne Internet, braucht aber Mobilfunk (normale SMS-Kosten laut Tarif). Push und E-Mail laufen über den kostenlosen öffentlichen Dienst ntfy.sh ohne Konto und Schlüssel; dort gelten Mengenlimits, und Nachrichten verlassen das SMS-Netz. Standardmäßig ist dieser Weg aus.",
            fontSize = 13.sp
        )
        Text(
            "Die Kamerataste funktioniert nur auf Geräten mit einer echten CAMERA-Taste und solange diese App im Vordergrund ist. Android erlaubt keinen allgemeinen Zugriff auf Hardwaretasten im Hintergrund. Das Startbildschirm-Widget öffnet die App; ausgelöst wird der Alarm erst durch Gedrückthalten der SOS-Taste.",
            fontSize = 13.sp
        )
    }
}

private fun shareTopic(context: Context, server: String, topic: String) {
    val text = "SOS-Alarm: So bekommst du meine Notrufe aufs Handy (kostenlos, ohne Konto):\n" +
        "1. App „ntfy“ installieren (Android/iOS)\n" +
        "2. In der App auf + tippen und dieses Thema eintragen:\n$topic\n" +
        "Oder im Browser ansehen: ${Ntfy.subscribeUrl(server, topic)}\n" +
        "Bitte nicht weitergeben."
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Thema teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Standort muss als FINE und COARSE gemeinsam angefragt werden, sonst ignoriert Android 12+ die Anfrage. */
private fun requestablePermissions(): Array<String> = buildList {
    add(Manifest.permission.SEND_SMS)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun missingPermissionLabels(context: Context): List<String> {
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    return buildList {
        if (!granted(Manifest.permission.SEND_SMS)) add("SMS")
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION) && !granted(Manifest.permission.ACCESS_COARSE_LOCATION)) add("Standort")
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) add("Benachrichtigungen")
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}
