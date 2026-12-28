package io.github.stephenjoy98.medicrx.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.ui.AppTextField
import io.github.stephenjoy98.common.ui.fieldColor
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.theme.LocalExpressive
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.lookup.Answer
import io.github.stephenjoy98.medicrx.lookup.HealthCanada
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Ingredient
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.store.Pictures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val FULL_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy")

/** "30 September 2028". */
fun showDate(d: LocalDate): String = d.format(FULL_DATE)

/** Checking a scanned package, typing one in, or editing one: nothing is saved before Save. */
@Composable
fun FormScreen(onClose: () -> Unit, onSaved: (String) -> Unit) {
    val draft by Drafts.current.collectAsStateWithLifecycle()
    val d = draft
    if (d == null) { LaunchedEffect(Unit) { onClose() }; return }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }
    // The place of the ingredient in the dialog; one past the last is a new one.
    var editIngredient by rememberSaveable { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var dinNote by remember(d.id) { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }

    fun finish(id: String) { saving = false; Haptics.play(context, Haptic.CONFIRM); onSaved(id) }
    // The first package saved is the moment reminders start to make sense, so that's when Android asks.
    var savedId by rememberSaveable { mutableStateOf<String?>(null) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { savedId?.let(::finish) }
    fun save() {
        if (saving) return
        if (!d.canSave) { tried = true; Haptics.play(context, Haptic.REJECT); return }
        saving = true
        scope.launch {
            val p = d.toPackage()
            Meds.save(p, d.picture?.takeIf { it != d.editing?.let(Meds::picture) })
            if (Build.VERSION.SDK_INT >= 33 && !Prefs.askedNotifications) {
                Prefs.askedNotifications = true
                savedId = p.id
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else finish(p.id)
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val f = File(File(context.cacheDir, "drafts").apply { mkdirs() }, "picked-${System.nanoTime()}.jpg")
            val ok = withContext(Dispatchers.IO) { runCatching { Pictures.saveJpeg({ context.contentResolver.openInputStream(uri) }, f, maxSide = 800) }.getOrDefault(false) }
            if (ok) Drafts.edit { copy(picture = f) }
        }
    }
    /** Asks Health Canada about the DIN. [byItself], after a scan, it leaves ingredients that were typed meanwhile alone. */
    fun lookUpDin(byItself: Boolean = false) {
        asking = true
        dinNote = null
        val din = d.din
        scope.launch {
            when (val a = HealthCanada.byDin(din)) {
                is Answer.Found -> {
                    // The DIN may have been corrected while this was on its way.
                    if (Drafts.current.value?.din != din) { asking = false; return@launch }
                    Drafts.edit {
                        if (byItself && ingredients.isNotEmpty()) this else copy(
                            // A name that's already typed is the person's own.
                            name = name.ifBlank { a.value.brand }, ingredients = a.value.ingredients.ifEmpty { ingredients },
                            from = from + (if (a.value.ingredients.isEmpty()) emptyMap() else mapOf(From.INGREDIENTS to CANADA)) + (if (name.isBlank()) mapOf(From.NAME to CANADA) else emptyMap()),
                        )
                    }
                    dinNote = "${a.value.brand}, says Health Canada"
                    Haptics.play(context, Haptic.CONFIRM)
                }
                Answer.Unknown -> { dinNote = "Health Canada doesn't know this DIN"; Haptics.play(context, Haptic.REJECT) }
                is Answer.Failed -> { dinNote = "Health Canada: ${a.why.replaceFirstChar(Char::lowercase)}"; Haptics.play(context, Haptic.REJECT) }
            }
            Drafts.edit { copy(askDin = false) }
            asking = false
        }
    }
    // Cleared only once there's an answer, so turning the phone meanwhile asks again.
    LaunchedEffect(d.id) { if (d.askDin && d.din.length == 8) lookUpDin(byItself = true) }

    fun close() { if (d.changed || d.scanned) confirmClose = true else onClose() }
    BackHandler(d.changed || d.scanned) { confirmClose = true }

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = { Text(if (d.editing != null) "Edit package" else "New package", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                // Lambdas, not ::close and ::save: Compose takes two references to one function as equal, so the buttons would keep
                // the first one, which only knows the draft as it was when the page opened.
                navigationIcon = { TipIconButton(R.drawable.ic_close, "Close", { close() }) },
                actions = { Button(onClick = tapped { save() }, enabled = !saving, modifier = Modifier.padding(end = 12.dp)) { Text("Save") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (d.scanned) Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    MaterialIcon(R.drawable.ic_rule, null)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Check it against the box", style = MaterialTheme.typography.bodyLarge)
                        Text("Nothing is saved until you tap Save", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val shape = RoundedCornerShape(18.dp)
                Box(
                    Modifier.padding(top = 8.dp).size(74.dp).clip(shape)
                        .then(if (d.picture == null) Modifier.background(fieldColor()).border(1.dp, MaterialTheme.colorScheme.outline, shape) else Modifier)
                        .clickable(onClickLabel = "Pick a picture", onClick = tapped { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }),
                    contentAlignment = Alignment.Center,
                ) {
                    if (d.picture != null) MedImage(d.picture, Modifier.matchParentSize(), targetPx = 240)
                    else MaterialIcon(R.drawable.ic_add_photo_alternate, "Add a picture", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Field("Name", d.name, { v -> Drafts.edit(From.NAME) { copy(name = v) } }, Modifier.weight(1f), note = d.from[From.NAME],
                    problem = "Needed".takeIf { tried && d.name.isBlank() }, words = true)
            }
            Ingredients(d.ingredients, d.from[From.INGREDIENTS], onEdit = { editIngredient = it }) { i ->
                Drafts.edit(From.INGREDIENTS) { copy(ingredients = ingredients.filterIndexed { n, _ -> n != i }) }
            }
            PressField(
                "Expiry date", d.expiry?.let(::showDate).orEmpty(), Modifier.fillMaxWidth(), R.drawable.ic_event, R.drawable.ic_edit, hint = "Pick the date on the box",
                note = d.from[From.EXPIRY] ?: if (d.expiry == null) "Needed to save. It's never filled in with a guess." else null,
                problem = "Pick the date on the box to save".takeIf { tried && d.expiry == null }, attention = d.expiry == null,
            ) { pickDate = true }
            Pair({ m ->
                Field("In the package", d.size, { v -> Drafts.edit(From.SIZE) { copy(size = v, left = if (leftTouched) left else v) } }, m, note = d.from[From.SIZE],
                    problem = "How many?".takeIf { tried && d.sizeValue == null }, number = true)
            }, { m -> UnitField(d.unit, m) { v -> Drafts.edit { copy(unit = v) } } })
            Pair({ m ->
                Field("Left now", d.left, { v -> Drafts.edit { copy(left = v, leftTouched = true) } }, m, number = true,
                    problem = if (d.tooMany) "More than the package" else "How many?".takeIf { tried && d.leftValue == null })
            }, { m ->
                Field("Low at", d.lowAt, { v -> Drafts.edit { copy(lowAt = v) } }, m, number = true, note = d.lowValue?.let { "Tells you at ${Amounts.show(it)} left" },
                    problem = "A number".takeIf { d.lowValue == null })
            })
            Field(
                "DIN", d.din, { v -> dinNote = null; Drafts.edit { copy(din = v.filter { it in '0'..'9' }.take(8)) } }, Modifier.fillMaxWidth(), icon = R.drawable.ic_tag,
                hint = "8 digits, on the box", number = true, note = if (asking) "Asking Health Canada…" else dinNote ?: "Health Canada's number: fills in all the ingredients",
                problem = "A DIN has 8 digits".takeIf { tried && !d.dinOk },
                end = {
                    val on by Prefs.lookUp.collectAsStateWithLifecycle()
                    if (asking) { IndeterminateHaptics(); CircularProgressIndicator(Modifier.padding(end = 14.dp).size(22.dp), strokeWidth = 2.dp) }
                    else if (on) FilledTonalButton(onClick = tapped { lookUpDin() }, enabled = d.din.length == 8, modifier = Modifier.padding(end = 8.dp), contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Look up") }
                },
            )
            Pair({ m ->
                Field("UPC", d.upc, { v -> Drafts.edit { copy(upc = v.filter { it in '0'..'9' }.take(14)) } }, m, hint = "Optional", number = true)
            }, { m -> Field("Lot", d.lot, { v -> Drafts.edit { copy(lot = v) } }, m, hint = "Optional") })
            Field("Notes", d.notes, { v -> Drafts.edit { copy(notes = v) } }, Modifier.fillMaxWidth(), hint = "Where it's kept, who it's for…", lines = 4)
        }
    }

    if (pickDate) ExpiryDialog(d.expiry, { pickDate = false }) { v -> pickDate = false; Drafts.edit(From.EXPIRY) { copy(expiry = v) } }
    editIngredient?.let { at ->
        IngredientDialog(d.ingredients.getOrNull(at), { editIngredient = null }) { v ->
            editIngredient = null
            Drafts.edit(From.INGREDIENTS) { copy(ingredients = if (at in ingredients.indices) ingredients.mapIndexed { n, old -> if (n == at) v else old } else ingredients + v) }
        }
    }
    if (confirmClose) WideAlertDialog(
        onDismiss = { confirmClose = false }, title = if (d.editing == null) "Discard this package?" else "Discard your changes?",
        confirm = { TextButton(onClick = tapped(Haptic.REJECT) { confirmClose = false; onClose() }) { Text("Discard") } },
        dismiss = { TextButton(onClick = tapped { confirmClose = false }) { Text("Keep editing") } },
    )
}

private const val CANADA = "Health Canada"

/** What's in it: one, several or none, each with its strength. A tap changes one, the cross takes it off. */
@Composable
private fun Ingredients(list: List<Ingredient>, from: String?, onEdit: (Int) -> Unit, onRemove: (Int) -> Unit) = Column {
    Text(
        if (list.isEmpty()) "Ingredients" else "Ingredients · ${list.size}", style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
    )
    val outer = if (LocalExpressive.current) 24.dp else 16.dp
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        list.forEachIndexed { i, x ->
            Surface(shape = tileShape(i, list.size + 1, outer), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SettingRow(R.drawable.ic_science, x.name, from, onClick = { onEdit(i) }) }
                    if (x.strength.isNotEmpty()) Text(x.strength, style = MaterialTheme.typography.titleMedium, modifier = Modifier.widthIn(max = 120.dp))
                    TipIconButton(R.drawable.ic_close, "Remove ${x.name}", { onRemove(i) })
                }
            }
        }
        Surface(shape = tileShape(list.size, list.size + 1, outer), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            SettingRow(R.drawable.ic_add, "Add an ingredient", if (list.isEmpty()) "None for things like needles or test strips" else null, onClick = { onEdit(list.size) })
        }
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun IngredientDialog(old: Ingredient?, onDismiss: () -> Unit, onSave: (Ingredient) -> Unit) {
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var strength by rememberSaveable { mutableStateOf(old?.strength.orEmpty()) }
    WideAlertDialog(
        onDismiss, if (old == null) "Add an ingredient" else "Change the ingredient",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Ingredient", name, { name = it }, Modifier.fillMaxWidth(), words = true)
                Field("Strength", strength, { strength = it }, Modifier.fillMaxWidth(), hint = "Such as 20 mg")
            }
        },
        confirm = { TextButton(enabled = name.isNotBlank(), onClick = tapped { onSave(Ingredient(name.trim(), strength.trim())) }) { Text(if (old == null) "Add" else "Change") } },
        dismiss = { TextButton(onClick = tapped(onClick = onDismiss)) { Text("Cancel") } },
    )
}

/** Two fields side by side. */
@Composable
private fun Pair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }

/** One text field in the form's style; [problem] takes the place of [note] and turns it red. */
@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier, note: String? = null, problem: String? = null, hint: String? = null,
    @DrawableRes icon: Int? = null, number: Boolean = false, words: Boolean = false, lines: Int = 1, end: (@Composable () -> Unit)? = null,
    container: Color = fieldColor(),
) = AppTextField(
    value, onChange, modifier, label, hint, note, problem, icon, end, lines, container = container,
    keyboardOptions = KeyboardOptions(
        keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
        capitalization = if (words) KeyboardCapitalization.Words else if (lines > 1) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
    ),
)

/** A field that opens something when it's tapped, instead of a keyboard. */
@Composable
fun PressField(
    label: String, value: String, modifier: Modifier, @DrawableRes icon: Int?, @DrawableRes end: Int, hint: String? = null, note: String? = null,
    problem: String? = null, attention: Boolean = false, onPress: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val press by rememberUpdatedState(tapped(onClick = onPress))
    // On letting go, not on touching: a scroll that starts on the field mustn't open it.
    LaunchedEffect(interaction) { interaction.interactions.collect { if (it is PressInteraction.Release) press() } }
    AppTextField(
        value, {}, modifier, label, hint, note, problem, icon, end = { MaterialIcon(end, null, Modifier.size(20.dp)) },
        readOnly = true, accent = if (attention) Mark.SOON.color else null, interactionSource = interaction,
    )
}

@Composable
private fun UnitField(unit: String, modifier: Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        PressField("Unit", unit, Modifier.fillMaxWidth(), null, R.drawable.ic_expand_more) { open = true }
        DropdownMenu(open, { open = false }) {
            // A unit from an older or newer version stays on offer.
            for (u in (Amounts.UNITS + unit).distinct()) DropdownMenuItem({ Text(u) }, onClick = tapped(Haptic.SELECT) { open = false; onPick(u) })
        }
    }
}

/** Picks the date. With none yet it opens on this month with nothing chosen, so OK can't save a date nobody picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpiryDialog(date: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val now = LocalDate.now()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        yearRange = minOf(now.year - 10, date?.year ?: now.year)..maxOf(now.year + 15, date?.year ?: now.year),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = state.selectedDateMillis != null, onClick = tapped {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = tapped(onClick = onDismiss)) { Text("Cancel") } },
    ) { DatePicker(state, title = { Text("Expiry date. Only a month on the box? Pick its last day.", Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp)) }) }
}
