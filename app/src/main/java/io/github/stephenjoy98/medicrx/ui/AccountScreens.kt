package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.WideAlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.*
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.cloud.Account
import io.github.stephenjoy98.medicrx.cloud.Backup
import io.github.stephenjoy98.medicrx.cloud.FirebaseGate
import io.github.stephenjoy98.medicrx.cloud.SyncWorker
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.store.Meds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun packages(n: Int) = if (n == 1) "1 package" else "$n packages"

/** Signing in with Google, the same row wherever it's offered. */
@Composable
fun MedicRxSignIn(snackbar: SnackbarHostState, onSignedIn: () -> Unit = {}) {
    val context = LocalContext.current
    SignInRow(remember { FirebaseGate.isConfigured(context) }, "Back up, and add to the shared list", snackbar, { Account.signIn(it) }) {
        SyncWorker.runNow(context, changed = true)
        onSignedIn()
    }
}

/** The account: who's signed in, and all that comes with it. app-common's page, the same in every app. */
@Composable
fun AccountScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val user by Account.user.collectAsStateWithLifecycle()
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    SettingsPage("", onBack, snackbar) {
        AccountPage(
            user != null, user?.displayName, user?.email, user?.photoUrl?.toString(), last, onBackup = { open(Page.Backup) },
            stays = "Your medicines stay on this phone", onSignOut = { scope.launch { Account.signOut(context) } },
            signIn = { MedicRxSignIn(snackbar) },
        )
    }
}

/** Backing up and restoring: app-common's page, the same in every app. */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val snackbar = remember { SnackbarHostState() }
    val work = rememberBackupWork(snackbar)
    val user by Account.user.collectAsStateWithLifecycle()
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    val count by Prefs.backupCount.collectAsStateWithLifecycle()
    val auto by Prefs.autoBackup.collectAsStateWithLifecycle()
    val every by Prefs.backupEveryHours.collectAsStateWithLifecycle()
    val cloud by Prefs.cloudBytes.collectAsStateWithLifecycle()
    val pictures by Prefs.backupPictures.collectAsStateWithLifecycle()
    val wifiOnly by Prefs.backupWifiOnly.collectAsStateWithLifecycle()
    val here by Meds.packages.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf<Backup.Preview?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val phone by produceState<PhoneStorage?>(null, here) {
        value = withContext(Dispatchers.IO) {
            PhoneStorage.measure(context, listOf(StoragePart("Medicines", Meds.databaseBytes()), StoragePart("Pictures", Meds.pictures.listFiles().orEmpty().sumOf { it.length() })))
        }
    }

    SettingsPage("Backup", onBack, snackbar) {
        BackupPage(
            "MedicRx", work, user != null, user?.email, signIn = { MedicRxSignIn(snackbar) },
            last = last, held = packages(count),
            onBackUp = {
                work.start("Backing up…", "Backup failed") {
                    val did = Backup.backUp(context)
                    val what = listOfNotNull(
                        did.packages.takeIf { it > 0 }?.let(::packages),
                        did.pictures.takeIf { it > 0 }?.let { if (it == 1) "1 picture" else "$it pictures" },
                        did.deleted.takeIf { it > 0 }?.let { "$it deleted" },
                    )
                    (if (did.nothing) "Already up to date" else what.joinToString(", ", prefix = "Backed up: ")) + if (did.picturesWait) ". Pictures wait for Wi-Fi." else ""
                }
            },
            onRestore = {
                work.start("Checking your backup…", "Couldn't read your backup") {
                    val found = Backup.preview()
                    if (found.total == 0) "There's nothing in your backup yet" else { haptic(Haptic.WARNING); preview = found; null }
                }
            },
            automatic = auto, onAutomatic = { Prefs.setAutoBackup(it); if (it) SyncWorker.runNow(context, changed = true) },
            everyHours = every, onEveryHours = { Prefs.setBackupEveryHours(it); SyncWorker.schedule(context) },
            phone = phone, cloud = listOf(StoragePart("Backup", cloud)),
            switches = {
                BackupSwitch("Back up pictures", "Pictures of your packages too", pictures, onChange = Prefs::setBackupPictures)
                BackupSwitch("Only on Wi-Fi", "Pictures wait for Wi-Fi", wifiOnly && pictures, enabled = pictures, onChange = Prefs::setBackupWifiOnly)
            },
            below = {
                if (user != null) tile {
                    SettingRow(R.drawable.ic_delete, "Delete the backup…", "Nothing on this phone changes", enabled = work.doing == null, feel = Haptic.WARNING, onClick = { deleting = true })
                }
            },
        )
    }

    preview?.let { p ->
        val n = p.toRestore.size
        WideAlertDialog(
            onDismiss = { preview = null }, title = "Restore from backup?",
            text = {
                Text(
                    "Your backup has ${packages(p.total)}. " + when (n) {
                        0 -> "This phone already has everything in it."
                        1 -> "1 isn't on this phone, or is newer in the backup, and comes back with its history. Packages only on this phone stay as they are."
                        else -> "$n aren't on this phone, or are newer in the backup, and come back with their history. Packages only on this phone stay as they are."
                    },
                )
            },
            confirm = {
                TextButton(enabled = n > 0, onClick = tapped {
                    preview = null
                    work.start("Restoring…", "Restore failed") { "Restored " + packages(Backup.restore(p) { done -> work.doing = "Restoring… $done of $n" }) }
                }) { Text("Restore") }
            },
            dismiss = { TextButton(onClick = tapped { preview = null }) { Text("Cancel") } },
        )
    }
    if (deleting) WideAlertDialog(
        onDismiss = { deleting = false }, title = "Delete the backup?",
        text = {
            Text("Everything in your backup is deleted from your account. This can't be undone. What's on this phone stays, and “Back up automatically” " +
                "is turned off here. Another phone that still backs up puts its own packages back.")
        },
        confirm = {
            TextButton(onClick = tapped { deleting = false; work.start("Deleting the backup…", "Couldn't delete it") { Backup.deleteAll(); "Backup deleted" } }) { Text("Delete") }
        },
        dismiss = { TextButton(onClick = tapped { deleting = false }) { Text("Cancel") } },
    )
}
