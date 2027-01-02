package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.common.ui.WideAlertDialog
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.Role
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
import io.github.stephenjoy98.medicrx.cloud.Account
import io.github.stephenjoy98.common.names.ShareAs
import io.github.stephenjoy98.medicrx.cloud.Names
import io.github.stephenjoy98.medicrx.cloud.ShareWorker
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.common.localization.Dates
import io.github.stephenjoy98.medicrx.lookup.Answer
import io.github.stephenjoy98.medicrx.lookup.Fact
import io.github.stephenjoy98.medicrx.lookup.Facts
import io.github.stephenjoy98.medicrx.lookup.HealthCanada
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Ingredient
import io.github.stephenjoy98.medicrx.store.Meds
import kotlinx.coroutines.launch
import java.time.LocalDate


/** "30 September 2028". */
fun showDate(d: LocalDate): String = Dates.show(d)

/** Under an expiry date the person picked for a box with only a month. */
const val NO_DAY = "No day on the box, so it's the last day of the month"

/** Checking a scanned package, typing one in, or editing one: nothing is saved before Save. [onSaved] gets the package's id, or nothing when there were several. */
@Composable
fun FormScreen(onClose: () -> Unit, onSaved: (String) -> Unit, open: (Page) -> Unit) {
    val draft by Drafts.current.collectAsStateWithLifecycle()
    val d = draft
    if (d == null) { LaunchedEffect(Unit) { onClose() }; return }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    var picture by rememberSaveable { mutableStateOf(false) }
    var apart by rememberSaveable { mutableStateOf(false) }
    val needs = d.needs
    val username by Names.api.name.collectAsStateWithLifecycle()
    // Chosen anew for every package, starting with what's set on the username's page.
    var named by rememberSaveable(d.id) { mutableStateOf(Prefs.shareNamed.value) }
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
        if (saving || !d.canSave) return
        saving = true
        scope.launch {
            val packages = d.toPackages()
            packages.forEach { Meds.save(it, d.picture?.takeIf { f -> f != d.editing?.let(Meds::picture) }) }
            // Several are shown together in the list, one on its own page.
            val saved = packages.singleOrNull()?.id.orEmpty()
            // Only what's checked for the first time: later edits are about this package. The carton's number finds it too.
            // The name goes on the product itself, not on its carton too; a correction is a suggestion, and those have no names.
            if (d.editing == null && Prefs.share.value) for (gtin in (listOf(d.upc) + d.codes).distinct()) {
                ShareWorker.send(context, gtin, d.facts, named = if (username == null || gtin != d.upc) null else named && d.corrected.isEmpty())
            }
            if (Build.VERSION.SDK_INT >= 33 && !Prefs.askedNotifications) {
                Prefs.askedNotifications = true
                savedId = saved
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else finish(saved)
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
                title = { Text(if (d.editing != null) "Edit package" else if (d.boxes.size > 1) "${d.boxes.size} new packages" else "New package", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                // Lambdas, not ::close and ::save: Compose takes two references to one function as equal, so the buttons would keep
                // the first one, which only knows the draft as it was when the page opened.
                navigationIcon = { TipIconButton(R.drawable.ic_close, "Close", { close() }) },
                actions = { Button(onClick = tapped { save() }, enabled = !saving && d.canSave, modifier = Modifier.padding(end = 12.dp)) { Text(if (d.boxes.size > 1) "Save all" else "Save") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (d.scanned || needs.isNotEmpty()) {
                val yellow = needs.isNotEmpty()
                Surface(
                    shape = RoundedCornerShape(24.dp), color = if (yellow) Mark.SOON.back else MaterialTheme.colorScheme.surfaceContainer,
                    border = if (yellow) BorderStroke(2.dp, Mark.SOON.color) else null,
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        MaterialIcon(R.drawable.ic_rule, null, tint = if (yellow) Mark.SOON.color else null)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(if (needs.size == 1) "1 box needs a look" else if (yellow) "${needs.size} boxes need a look" else if (d.boxes.size > 1) "Check them against the boxes" else "Check it against the box", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (!yellow) "Nothing is saved until you tap Save${if (d.boxes.size > 1) " all" else ""}" else if (d.scanned) "In yellow. Check the rest against the box too." else "In yellow, below",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val shape = RoundedCornerShape(18.dp)
                // One button with its badge: the badge sticks out, so it's outside the clip.
                Box(Modifier.padding(top = 8.dp).size(79.dp).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Change the picture", role = Role.Button, onClick = tapped { picture = true })) {
                    Box(
                        Modifier.size(74.dp).clip(shape).then(if (d.picture == null) Modifier.background(fieldColor()).border(1.dp, MaterialTheme.colorScheme.outline, shape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (d.picture != null) MedImage(d.picture, Modifier.matchParentSize(), targetPx = 240)
                        else MaterialIcon(R.drawable.ic_add_photo_alternate, "Add a picture", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (d.picture != null) Box(
                        Modifier.align(Alignment.BottomEnd).size(28.dp).background(MaterialTheme.colorScheme.background, CircleShape).padding(3.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { MaterialIcon(R.drawable.ic_edit, "Change the picture", Modifier.size(13.dp), MaterialTheme.colorScheme.onPrimary) }
                }
                Field("Name", d.name, { v -> Drafts.edit(From.NAME) { copy(name = v) } }, Modifier.weight(1f), note = if (Need.NAME in needs) NEEDED else d.from[From.NAME] ?: "You changed this".takeIf { Fact.NAME in d.corrected },
                    attention = Need.NAME in needs, words = true)
            }
            Ingredients(d.ingredients, d.from[From.INGREDIENTS], onEdit = { editIngredient = it }) { i ->
                Drafts.edit(From.INGREDIENTS) { copy(ingredients = ingredients.filterIndexed { n, _ -> n != i }) }
            }
            if (d.boxes.isEmpty()) PressField(
                "Expiry date", d.expiry?.let(::showDate).orEmpty(), Modifier.fillMaxWidth(), R.drawable.ic_event, R.drawable.ic_edit, hint = "Pick the date on the box",
                note = if (d.expiry == null) "Needed to save. It's never filled in with a guess." else d.from[From.EXPIRY], attention = d.expiry == null,
            ) { pickDate = true }
            Pair({ m ->
                Field(if (d.boxes.isEmpty()) "In the package" else "In each box", d.size, { v -> Drafts.edit(From.SIZE) { copy(size = v, left = if (leftTouched) left else v) } }, m, note = if (Need.SIZE in needs) NEEDED else d.from[From.SIZE],
                    hint = "How many", attention = Need.SIZE in needs, number = true)
            }, { m -> UnitField(d.unit, m) { v -> Drafts.edit { copy(unit = v, most = if (v == unit) most else 0.0) } } })
            @Composable
            fun Low(m: Modifier) = Field("Low at", d.lowAt, { v -> Drafts.edit { copy(lowAt = v) } }, m, number = true, note = d.lowValue?.let { if (d.boxes.size > 1) "All of them together: tells you at ${Amounts.show(it)} left" else "Tells you at ${Amounts.show(it)} left" },
                problem = "A number".takeIf { d.lowValue == null })
            if (d.boxes.isNotEmpty()) { EachOfThem(d); Low(Modifier.fillMaxWidth()) } else Pair({ m ->
                Field("Left now", d.left, { v -> Drafts.edit { copy(left = v, leftTouched = true) } }, m, number = true, hint = "Same as above",
                    note = NEEDED.takeIf { Need.LEFT in needs }, attention = Need.LEFT in needs, problem = "More than the package".takeIf { d.tooMany })
            }, { m -> Low(m) })
            Field(
                "DIN", d.din, { v -> dinNote = null; Drafts.edit(From.DIN) { copy(din = v.filter { it in '0'..'9' }.take(8)) } }, Modifier.fillMaxWidth(), icon = R.drawable.ic_tag,
                hint = "8 digits, on the box", number = true, attention = Need.DIN in needs,
                note = if (Need.DIN in needs) "A DIN has 8 digits" else if (asking) "Asking Health Canada…" else dinNote ?: d.from[From.DIN] ?: "Health Canada's number: fills in all the ingredients",
                end = {
                    val on by Prefs.lookUp.collectAsStateWithLifecycle()
                    if (asking) { IndeterminateHaptics(); CircularProgressIndicator(Modifier.padding(end = 14.dp).size(22.dp), strokeWidth = 2.dp) }
                    else if (on) FilledTonalButton(onClick = tapped { lookUpDin() }, enabled = d.din.length == 8, modifier = Modifier.padding(end = 8.dp), contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Look up") }
                },
            )
            if (d.boxes.isNotEmpty()) Field("UPC", d.upc, { v -> Drafts.edit { copy(upc = v.filter { it in '0'..'9' }.take(14)) } }, Modifier.fillMaxWidth(), hint = "Optional", number = true)
            else Pair({ m ->
                Field("UPC", d.upc, { v -> Drafts.edit { copy(upc = v.filter { it in '0'..'9' }.take(14)) } }, m, hint = "Optional", number = true)
            }, { m ->
                val ask = Need.LOT in needs
                Field("Lot", d.lot, { v -> Drafts.edit { copy(lot = v, lotAsk = null) } }, m, hint = "Optional", attention = ask, note = if (ask) "Printed as “${d.lotAsk}”: is it right?" else null,
                    end = if (ask) ({ TipIconButton(R.drawable.ic_check, "The lot is right", { Drafts.edit { copy(lotAsk = null) } }, kind = Haptic.CONFIRM) }) else null)
            })
            if (d.apart > 0 || d.most > 0) PressField(
                "When it's too soon", listOfNotNull(hoursText(d.apart).takeIf { d.apart > 0 }?.let { "At least $it apart" }, "at most ${Amounts.show(d.most, d.unit)} in 24 hours".takeIf { d.most > 0 }).joinToString(", ").replaceFirstChar(Char::titlecase),
                Modifier.fillMaxWidth(), R.drawable.ic_timer, R.drawable.ic_edit, note = if (d.directions.isNotEmpty() && d.apart > 0) "The box says “${d.directions}”" else "MedicRx asks before you note one sooner",
            ) { apart = true }
            Field("Notes", d.notes, { v -> Drafts.edit { copy(notes = v) } }, Modifier.fillMaxWidth(), hint = "Where it's kept, who it's for…", lines = 4)
            val account by Account.user.collectAsStateWithLifecycle()
            if (d.editing == null && account != null && Facts.shareable(d.upc)) {
                val share by Prefs.share.collectAsStateWithLifecycle()
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(24.dp), border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Column {
                        val name = username
                        SettingRow(R.drawable.ic_group, "Help others who scan this", sharing(d.corrected, name != null), checked = share, onChecked = Prefs::setShare)
                        if (name != null && share && d.corrected.isEmpty()) {
                            ShareAs(name, named, { named = it }, Modifier.padding(horizontal = 16.dp))
                            Text(
                                if (named) "MedicRx doesn't show @$name when someone scans it. Whoever runs the usernames service can see every product your name is on." else "Nobody sees that it was you.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (apart) ApartDialog(d.apart, d.most, d.unit, { apart = false }) { h, m -> apart = false; Drafts.edit { copy(apart = h, most = m, directions = if (h == this.apart) directions else "") } }
    if (picture) PictureSheet(d, { picture = false }, open)
    if (pickDate) ExpiryDialog(d.expiry, { pickDate = false }) { v, noDay ->
        pickDate = false
        Drafts.edit(From.EXPIRY) { copy(expiry = v) }
        if (noDay) Drafts.edit { copy(from = from + (From.EXPIRY to NO_DAY)) }
    }
    editIngredient?.let { at ->
        IngredientDialog(d.ingredients.getOrNull(at), { editIngredient = null }) { v ->
            editIngredient = null
            Drafts.edit(From.INGREDIENTS) { copy(ingredients = if (at in ingredients.indices) ingredients.mapIndexed { n, old -> if (n == at) v else old } else ingredients + v) }
        }
    }
    if (confirmClose) WideAlertDialog(
        onDismiss = { confirmClose = false }, title = if (d.boxes.size > 1) "Discard these packages?" else if (d.editing == null) "Discard this package?" else "Discard your changes?",
        confirm = { TextButton(onClick = tapped(Haptic.REJECT) { confirmClose = false; onClose() }) { Text("Discard") } },
        dismiss = { TextButton(onClick = tapped { confirmClose = false }) { Text("Keep editing") } },
    )
}

/** What sharing does with the package; someone with a username is told about names below it instead. */
private fun sharing(changed: List<Fact>, hasName: Boolean): String {
    val words = changed.map { it.words }
    return if (words.isEmpty()) "Shares the name, ingredients, strength, size and DIN. Never the date" + if (hasName) " or the count." else ", the count or who you are."
    else "Your change to the ${if (words.size == 1) words[0] else words.dropLast(1).joinToString(", ") + " and " + words.last()} is suggested to others. The list takes it once a second person agrees." + if (hasName) " Suggestions never show your name." else ""
}

/** The boxes that are added together, each with its own date, lot and count; a tap corrects one. */
@Composable
private fun EachOfThem(d: Draft) {
    var edit by rememberSaveable { mutableStateOf<Int?>(null) }
    val first = d.boxes.mapNotNull { it.expiry }.minOrNull()
    Text("Each box", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        d.boxes.forEachIndexed { i, b ->
            val left = d.leftIn(b)
            val need = b.expiry == null || d.sizeValue != null && left == null
            val shape = tileShape(i, d.boxes.size, if (LocalExpressive.current) 24.dp else 16.dp)
            Surface(onClick = tapped { edit = i }, shape = shape, color = if (need) Mark.SOON.back else MaterialTheme.colorScheme.surfaceContainer, border = if (need) BorderStroke(2.dp, Mark.SOON.color) else null, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    BoxNumber(i + 1, false)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(b.expiry?.let(::showDate) ?: "Pick the date on the box", style = MaterialTheme.typography.bodyLarge)
                            if (b.expiry != null && b.expiry == first && d.boxes.count { it.expiry == first } == 1 && d.boxes.size > 1) SoonerPill()
                        }
                        Text(
                            listOfNotNull(b.lot.ifBlank { null }?.let { "Lot $it" } ?: "No lot", b.printed?.let { "printed as “$it”" }, d.sizeValue?.let { n -> if (left == null) "how many are left?" else "${Amounts.show(left)} of ${Amounts.show(n, d.unit)} left" }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MaterialIcon(R.drawable.ic_edit, "Correct box ${i + 1}", Modifier.size(20.dp))
                }
            }
        }
    }
    edit?.let { i -> d.boxes.getOrNull(i)?.let { b -> BoxDialog(d, i, b) { edit = null } } }
}

/** A box's number, [on] for the one in front of the camera. */
@Composable
internal fun BoxNumber(n: Int, on: Boolean) = Box(Modifier.size(28.dp).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
    Text("$n", style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
}

/** On the box that expires before the others. */
@Composable
internal fun SoonerPill() = Pill("Sooner", Mark.SOON.back, Mark.SOON.color)

/** One box's date, lot and count. */
@Composable
private fun BoxDialog(d: Draft, i: Int, b: EachBox, onDone: () -> Unit) {
    var date by rememberSaveable { mutableStateOf(b.expiry) }
    var lot by rememberSaveable { mutableStateOf(b.lot) }
    var left by rememberSaveable { mutableStateOf(b.left ?: d.size) }
    var pick by rememberSaveable { mutableStateOf(false) }
    val ok = d.sizeValue == null || d.leftIn(b.copy(left = left)) != null
    WideAlertDialog(
        onDone, "Box ${i + 1}",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PressField("Expiry date", date?.let(::showDate).orEmpty(), Modifier.fillMaxWidth(), R.drawable.ic_event, R.drawable.ic_edit, hint = "Pick the date on the box", note = "Needed to save".takeIf { date == null }, attention = date == null) { pick = true }
                Field("Lot", lot, { lot = it }, Modifier.fillMaxWidth(), hint = "Optional")
                Field("Left now", left, { left = it }, Modifier.fillMaxWidth(), number = true, problem = if (ok) null else "0 to ${d.sizeValue?.let(Amounts::show)}")
                if (d.boxes.size > 1) TextButton(onClick = tapped(Haptic.REJECT) { onDone(); Drafts.edit { copy(boxes = boxes.filterIndexed { n, _ -> n != i }) } }) { Text("Leave this box out") }
            }
        },
        confirm = { Button(enabled = ok, onClick = tapped {
            // The printed words belong to the date that was read, not to one that was picked.
            Drafts.edit { copy(boxes = boxes.mapIndexed { n, o -> if (n == i) EachBox(date, lot.trim(), b.printed.takeIf { date == b.expiry }, left.takeIf { it != size }) else o }) }
            onDone()
        }) { Text("OK") } },
        dismiss = { FilledTonalButton(onClick = tapped(onClick = onDone)) { Text("Cancel") } },
    )
    if (pick) ExpiryDialog(date, { pick = false }) { v, _ -> pick = false; date = v }
}

private const val NEEDED = "Needed to save"
private const val CANADA = "Health Canada"

/** What's in it: one, several or none, each with its strength. A tap changes one, the cross takes it off. */
@Composable
internal fun Ingredients(list: List<Ingredient>, from: String?, onEdit: (Int) -> Unit, onRemove: (Int) -> Unit) = Column {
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
internal fun IngredientDialog(old: Ingredient?, onDismiss: () -> Unit, onSave: (Ingredient) -> Unit) {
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
internal fun Pair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }

/** One text field in the form's style; [problem] takes the place of [note] and turns it red, [attention] makes it yellow all over. */
@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier, note: String? = null, problem: String? = null, hint: String? = null,
    @DrawableRes icon: Int? = null, number: Boolean = false, words: Boolean = false, lines: Int = 1, end: (@Composable () -> Unit)? = null,
    container: Color = fieldColor(), attention: Boolean = false,
) = AppTextField(
    value, onChange, modifier, label, hint, note, problem, icon, end, lines, container = if (attention) Mark.SOON.back else container, accent = if (attention) Mark.SOON.color else null,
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
        readOnly = true, accent = if (attention) Mark.SOON.color else null, container = if (attention) Mark.SOON.back else fieldColor(), interactionSource = interaction,
    )
}

@Composable
internal fun UnitField(unit: String, modifier: Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        PressField("Unit", unit, Modifier.fillMaxWidth(), null, R.drawable.ic_expand_more) { open = true }
        DropdownMenu(open, { open = false }) {
            // A unit from an older or newer version stays on offer.
            for (u in (Amounts.UNITS + unit).distinct()) DropdownMenuItem({ Text(u) }, onClick = tapped(Haptic.SELECT) { open = false; onPick(u) })
        }
    }
}
