package io.github.stephenjoy98.medicrx.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import java.time.LocalDate

/** The date in the examples: its day can't be taken for a month. */
private val EXAMPLE = LocalDate.of(2028, 1, 31)

/** "Dates as 2028-01-31", for the Settings page. */
@Composable
fun localizationSummary() = "Dates as ${Dates.show(EXAMPLE)}"

/** Settings › Localization: how dates are written. Languages and units belong here too, once there are any. */
@Composable
fun LocalizationScreen(onBack: () -> Unit) = SettingsPage("Localization", onBack) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val tried by Prefs.dateFormatTried.collectAsStateWithLifecycle()
    SettingsGroup(null) {
        tile(highlight = !tried) { SettingRow(R.drawable.ic_event, "Date format", Dates.show(EXAMPLE), onClick = { Prefs.setDateFormatTried(); choosing = true }, new = !tried) }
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
