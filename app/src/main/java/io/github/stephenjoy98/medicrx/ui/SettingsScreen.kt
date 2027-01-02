package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.WideAlertDialog
import io.github.stephenjoy98.common.ui.PageScaffold
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.localization.LocalizationTiles
import io.github.stephenjoy98.common.settings.*
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.common.ui.LocalDockInset
import io.github.stephenjoy98.medicrx.BuildConfig
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.data.ThemeMode
import io.github.stephenjoy98.medicrx.remind.Reminders
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.cloud.Account
import io.github.stephenjoy98.medicrx.cloud.FirebaseGate
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Settings: a short list of sections, each with a page of its own. app-common's [SettingsTree] decides their order. */
@Composable
fun SettingsScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val resumes = rememberResumeTick()
    val permissions = remember(resumes) { permissionSummary(needsOk(context, {}, {}).map { PermissionMemory.note(context, it.key, it.allowed) }) }
    val count = Meds.packages.collectAsStateWithLifecycle().value.orEmpty().size
    val soon by Prefs.remindSoon.collectAsStateWithLifecycle()
    val days by Prefs.soonDays.collectAsStateWithLifecycle()
    val low by Prefs.remindLow.collectAsStateWithLifecycle()
    val lookUp by Prefs.lookUp.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val user by Account.user.collectAsStateWithLifecycle()
    PageScaffold("Settings", onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SettingsTree(
                "MedicRx", BuildConfig.VERSION_NAME, updateStatus(), updateWaiting(),
                onLook = { open(Page.Look) }, onUpdates = { open(Page.Updates) }, onAbout = { open(Page.About) }, onLocalization = { open(Page.Localization) },
                account = {
                    val u = user
                    if (u != null) SignedInRow(u.displayName, u.email, u.photoUrl?.toString(), "Username and backup") { open(Page.Account) }
                    else MedicRxSignIn(snackbar) { open(Page.Account) }
                },
            ) {
                group {
                    val parts = listOfNotNull("expiry $days days before".takeIf { soon }, "low stock".takeIf { low })
                    section(R.drawable.ic_notifications, "Reminders", parts.joinToString(", ").replaceFirstChar(Char::uppercase).ifEmpty { "Off" }) { open(Page.Reminders) }
                    section(R.drawable.ic_qr_code_scanner, "Scanning and lookup", if (lookUp) "Barcodes, Health Canada, what's sent" else "Looking up is off") { open(Page.Lookup) }
                }
                group {
                    section(R.drawable.ic_lock, "Permissions", permissions) { open(Page.Permissions) }
                    section(R.drawable.ic_storage, "Your data", if (user != null) "${packages(count)} on this phone" else "${packages(count)}, only on this phone") { open(Page.Data) }
                }
            }
            Spacer(Modifier.height(24.dp + LocalDockInset.current))
        }
    }
}

/** A page inside Settings: a title, a back arrow and tiles that scroll. */
@Composable
fun SettingsPage(title: String, onBack: () -> Unit, snackbar: SnackbarHostState? = null, content: @Composable ColumnScope.() -> Unit) =
    PageScaffold(title, onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp), content = content)
    }

@Composable
private fun Footnote(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp))

/** Look and feel: app-common's tiles, the same in every app. */
@Composable
fun LookScreen(onBack: () -> Unit) = SettingsPage("Look and feel", onBack) {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val wallpaper by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()
    SettingsGroup(null) {
        lookTiles(
            ThemeOption.valueOf(theme.name), { Prefs.setTheme(ThemeMode.valueOf(it.name)) },
            wallpaper, Prefs::setDynamicColor, expressive, Prefs::setExpressive,
        )
    }
}

/** Localization: app-common's tiles, the same in every app. Units and languages belong here too, once there are any. */
@Composable
fun LocalizationScreen(onBack: () -> Unit) = SettingsPage("Localization", onBack) { LocalizationTiles("MedicRx") }

/** What there are reminders about, and when they come. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(onBack: () -> Unit) = SettingsPage("Reminders", onBack) {
    val context = LocalContext.current
    val resumes = rememberResumeTick()
    val soon by Prefs.remindSoon.collectAsStateWithLifecycle()
    val days by Prefs.soonDays.collectAsStateWithLifecycle()
    val expired by Prefs.remindExpired.collectAsStateWithLifecycle()
    val low by Prefs.remindLow.collectAsStateWithLifecycle()
    val usual by Prefs.usualLow.collectAsStateWithLifecycle()
    val time by Prefs.reminderTime.collectAsStateWithLifecycle()
    val hide by Prefs.hideOnLock.collectAsStateWithLifecycle()
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var pickLow by rememberSaveable { mutableStateOf(false) }
    val allowed = remember(resumes) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    if (!allowed) SettingsGroup(null) {
        tile(highlight = true) { SettingRow(R.drawable.ic_error, "Notifications are off", "Android doesn't let MedicRx remind you. Tap to change it.", onClick = { notificationSettings(context) }) }
    }
    SettingsGroup("Expiry") {
        tile { SettingRow(R.drawable.ic_event_busy, "Before it expires", null, checked = soon, onChecked = Prefs::setRemindSoon) }
        tile {
            Column(Modifier.padding(16.dp)) {
                Text("How long before", style = MaterialTheme.typography.bodyLarge)
                Text("Also when it's marked Soon in the list", style = MaterialTheme.typography.bodyMedium, color = tileSubtitleColor(), modifier = Modifier.padding(bottom = 12.dp))
                ConnectedButtonGroup(Prefs.SOON_CHOICES.map { "$it days" }, Prefs.SOON_CHOICES.indexOf(days), { Prefs.setSoonDays(Prefs.SOON_CHOICES[it]) }, showCheck = false)
            }
        }
        tile { SettingRow(R.drawable.ic_error, "Once it has expired", null, checked = expired, onChecked = Prefs::setRemindExpired) }
    }
    SettingsGroup("Refill") {
        tile { SettingRow(R.drawable.ic_inventory_2, "When it's running low", "At the level you set on each package", checked = low, onChecked = Prefs::setRemindLow) }
        tile { SettingRow(R.drawable.ic_tune, "Usual low level: $usual", "For new packages", onClick = { pickLow = true }) }
    }
    SettingsGroup("When") {
        tile { SettingRow(R.drawable.ic_schedule, "Time of day: $time", "Low stock is told as soon as you save", onClick = { pickTime = true }) }
        tile { SettingRow(R.drawable.ic_notifications, "Sound and pop-ups", "Android's notification settings", onClick = { notificationSettings(context) }) }
        tile { SettingRow(R.drawable.ic_lock, "Hide names on the lock screen", "Says only “1 medicine needs a look”", checked = hide, onChecked = Prefs::setHideOnLock) }
    }
    if (pickLow) {
        var text by rememberSaveable { mutableStateOf(usual) }
        WideAlertDialog(
            { pickLow = false }, "Usual low level", text = { Field("Low at", text, { text = it }, Modifier.fillMaxWidth(), note = "Packages you have already keep theirs", number = true) },
            confirm = { TextButton(enabled = Amounts.read(text) != null, onClick = tapped { Prefs.setUsualLow(Amounts.show(Amounts.read(text)!!)); pickLow = false }) { Text("Save") } },
            dismiss = { TextButton(onClick = tapped { pickLow = false }) { Text("Cancel") } },
        )
    }
    if (pickTime) {
        val start = LocalTime.parse(time)
        val state = rememberTimePickerState(start.hour, start.minute)
        WideAlertDialog(
            { pickTime = false }, "Time of day",
            // The dialog is wider than the clock, which would sit on the left.
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) } },
            confirm = { TextButton(onClick = tapped { Prefs.setReminderTime(LocalTime.of(state.hour, state.minute).toString()); Reminders.schedule(context); pickTime = false }) { Text("Save") } },
            dismiss = { TextButton(onClick = tapped { pickTime = false }) { Text("Cancel") } },
        )
    }
}

/** What's asked of whom when something is scanned. */
@Composable
fun LookupScreen(onBack: () -> Unit) = SettingsPage("Scanning and lookup", onBack) {
    val context = LocalContext.current
    val on by Prefs.lookUp.collectAsStateWithLifecycle()
    val share by Prefs.share.collectAsStateWithLifecycle()
    val signedIn = Account.user.collectAsStateWithLifecycle().value != null
    val list = remember { FirebaseGate.isConfigured(context) }
    SettingsGroup(null) {
        tile { SettingRow(R.drawable.ic_travel_explore, "Look up what's scanned", "When it's off, nothing is looked up unless you open Google Images yourself", checked = on, onChecked = Prefs::setLookUp) }
    }
    if (list) SettingsGroup("Shared product list") {
        tile {
            SettingRow(
                R.drawable.ic_group, "Help others who scan the same",
                if (signedIn) "When you save, the product details you checked go to the MedicRx list. Pictures only when you suggest one." else "Needs you to be signed in, under Account. Then the product details you check go to the MedicRx list when you save.",
                checked = share && signedIn, onChecked = Prefs::setShare, enabled = signedIn,
            )
        }
        tile { SettingRow(R.drawable.ic_lock, "What the list never has", "Expiry dates, lots, counts, notes, pharmacy labels, or who added a product, unless you put your username on it") }
    }
    if (on) SettingsGroup("Asked in this order") {
        tile { SettingRow(R.drawable.ic_medication, "1. Your own packages", "Without the internet") }
        if (list) tile { SettingRow(R.drawable.ic_storage, "2. The MedicRx list", "What others checked against their box") }
        tile { SettingRow(R.drawable.ic_qr_code_scanner, "${if (list) 3 else 2}. UPCitemdb", if (list) "Only when the list doesn't have it" else "Name, size and picture") }
        tile { SettingRow(R.drawable.ic_health_and_safety, "Health Canada, by DIN", "Ingredient and strength") }
    }
    SettingsGroup("What's sent") {
        tile { SettingRow(R.drawable.ic_qr_code_scanner, "A product's barcode number", (if (list) "To the MedicRx list, also when you open a package, to see if its name or picture changed. If that doesn't have it: " else "") + "To UPCitemdb, for its name, size and picture. The picture comes from a shop's site.") }
        if (list) tile { SettingRow(R.drawable.ic_alternate_email, "Your username", "Only when you choose it: the product's barcode number, to the usernames service of my apps") }
        tile { SettingRow(R.drawable.ic_health_and_safety, "A DIN", "To Health Canada, for the ingredients and strengths") }
        tile { SettingRow(R.drawable.ic_image_search, "A product's name and size", "To Google, only when you open Find on Google Images to choose a picture") }
        tile { SettingRow(R.drawable.ic_lock, "Never sent to them", "Pharmacy labels, your own pictures, lots, expiry dates, counts and notes") }
    }
    Footnote("While scanning, the camera's pictures are read on your phone and not kept. A barcode you already have is filled in from your own packages, without asking anyone." +
        (if (list) " So each person counts once, the list keeps a scrambled mark for each account and product. Nobody using the app can read those marks." else ""))
}

/** What's kept, and a way to delete all of it. */
@Composable
fun DataScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val count = Meds.packages.collectAsStateWithLifecycle().value.orEmpty().size
    val signedIn = Account.user.collectAsStateWithLifecycle().value != null
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    val kept = remember { Meds.dao.everything() }.collectAsStateWithLifecycle(emptyList()).value.count { it.gone > 0 }
    var asking by rememberSaveable { mutableStateOf(false) }
    var forgetting by rememberSaveable { mutableStateOf(false) }
    SettingsPage("Your data", onBack, snackbar) {
        SettingsGroup(null) {
            tile { SettingRow(R.drawable.ic_smartphone, "On this phone", "${packages(count)}, with their pictures and history") }
            tile { SettingRow(R.drawable.ic_backup, "Backup", if (signedIn) backupStatus(context, last) else "Off: without this phone, your packages are gone", onClick = { open(Page.Backup) }) }
            if (kept > 0) tile { SettingRow(R.drawable.ic_insights, "Delete the history of discarded ones…", "${packages(kept)} that you no longer have, kept for My stats", onClick = { forgetting = true }) }
            if (count + kept > 0) tile { SettingRow(R.drawable.ic_delete, "Delete everything…", "All packages, pictures and history on this phone", onClick = { asking = true }) }
        }
    }
    if (forgetting) {
        LaunchedEffect(Unit) { Haptics.play(context, Haptic.WARNING) }
        WideAlertDialog(
            { forgetting = false }, "Delete this history?",
            text = { Text("What you used of ${packages(kept)} you discarded goes from My stats${if (signedIn) ", and from your backup with the next one" else ""}. This can't be undone. What you have now stays, with its history.", style = MaterialTheme.typography.bodyLarge) },
            confirm = { Button(colors = discardColours(), onClick = tapped { forgetting = false; scope.launch { Meds.forgetDiscarded(); Haptics.play(context, Haptic.REJECT); snackbar.showSnackbar("That history is deleted") } }) { Text("Delete") } },
            dismiss = { FilledTonalButton(onClick = tapped { forgetting = false }) { Text("Cancel") } },
        )
    }
    if (asking) {
        LaunchedEffect(Unit) { Haptics.play(context, Haptic.WARNING) }
        WideAlertDialog(
            { asking = false }, "Delete everything?", text = { Text((if (count == 1) "Your package, with its picture and history." else if (count == 0) "The history of what you discarded." else "All $count packages, with their pictures and history.") +
                (if (signedIn) " Your backup keeps what it has: delete that on the Backup page." else " This can't be undone."), style = MaterialTheme.typography.bodyLarge) },
            confirm = { TextButton(onClick = tapped { asking = false; scope.launch { Meds.deleteAll(); Haptics.play(context, Haptic.REJECT); snackbar.showSnackbar("Everything is deleted") } }) { Text("Delete") } },
            dismiss = { TextButton(onClick = tapped { asking = false }) { Text("Cancel") } },
        )
    }
}

private fun notificationSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { openAppSettings(context) }
}

/** The permissions that need the person's OK. The two callbacks run Android's own questions. */
private fun needsOk(context: Context, askCamera: () -> Unit, askNotifications: () -> Unit): List<PermissionItem> {
    val camera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
    return listOf(
        PermissionItem("camera", "Camera", "Reads barcodes and expiry dates", camera) { if (camera) openAppSettings(context) else askCamera() },
        PermissionItem("notifications", "Notifications", "Expiry, refills and updates", notifications) {
            if (!notifications && Build.VERSION.SDK_INT >= 33) askNotifications() else notificationSettings(context)
        },
        PermissionItem("install_apps", "Install apps", "Installs updates and My apps", context.packageManager.canRequestPackageInstalls()) {
            openSettingsScreen(context, Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, withPackage = true)
        },
    )
}

/** Settings › Permissions: app-common's layout, filled with MedicRx's. */
@Composable
fun PermissionsScreen(onBack: () -> Unit) = SettingsPage("Permissions", onBack) {
    val context = LocalContext.current
    val resumes = rememberResumeTick()
    var asked by remember { mutableIntStateOf(0) }
    // Android stops showing its questions after two refusals; then only its settings can change it.
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> asked++; if (!ok) openAppSettings(context) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> asked++; if (!ok) notificationSettings(context) }
    val items = remember(resumes, asked) {
        needsOk(context, { camera.launch(Manifest.permission.CAMERA) }) { if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
    PermissionsGroup("Permissions", items)
    PermissionsGroup("Given when installed", listOf(
        PermissionItem("internet", "Internet", "Looking up products, updates, apps list", true) { openAppSettings(context) },
        PermissionItem("vibration", "Vibration", "A different buzz for each action", true) { openAppSettings(context) },
    ), Modifier.padding(top = 8.dp))
    Footnote("Turned off: allowed once, then taken back. Tap a permission to allow it or change it in Android's settings.")
}
