package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.WideAlertDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.*
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.localization.DateFormat
import io.github.stephenjoy98.medicrx.localization.Dates
import io.github.stephenjoy98.medicrx.sharing.SharedSettings
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The date in the examples: its day can't be taken for a month. */
private val EXAMPLE = LocalDate.of(2028, 1, 31)

/** "Dates as 2028-01-31", for the Settings page. */
@Composable
fun localizationSummary() = "Dates as ${Dates.show(EXAMPLE)}"

/** Settings › Localization: how dates are written, and whether my other apps on this phone do the same. Languages and units belong here too, once there are any. */
@Composable
fun LocalizationScreen(onBack: () -> Unit) = SettingsPage("Localization", onBack) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val tried by Prefs.dateFormatTried.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val same by SharedSettings.on.collectAsStateWithLifecycle()
    val others by SharedSettings.neighbours.collectAsStateWithLifecycle()
    val sameTried by Prefs.shareTried.collectAsStateWithLifecycle()
    SettingsGroup(null) {
        tile(highlight = !tried) { SettingRow(R.drawable.ic_event, "Date format", Dates.show(EXAMPLE), onClick = { Prefs.setDateFormatTried(); choosing = true }, new = !tried) }
        tile(highlight = !sameTried) {
            SettingRow(
                R.drawable.ic_sync, "Same in all my apps", SharedSettings.summary("MedicRx", same, others), checked = same, new = !sameTried,
                onChecked = { Prefs.setShareTried(); scope.launch { SharedSettings.setOn(context, it) } },
            )
        }
    }
    if (choosing) WideAlertDialog(
        { choosing = false }, "Date format",
        text = {
            Column(Modifier.selectableGroup()) {
                for (f in DateFormat.entries) Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .selectable(Dates.format == f, role = Role.RadioButton, onClick = tapped(Haptic.SELECT) { Prefs.setDateFormat(f); choosing = false }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(Dates.format == f, onClick = null)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(f.show(EXAMPLE), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        if (f == DateFormat.ISO) Text("Year, month, day. The usual one", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirm = { TextButton(onClick = tapped { choosing = false }) { Text("Cancel") } },
    )
}
