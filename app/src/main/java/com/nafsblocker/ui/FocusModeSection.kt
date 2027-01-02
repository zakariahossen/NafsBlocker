package com.nafsblocker.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.*
import com.nafsblocker.ui.theme.*

private val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private fun time(m: Int, use24: Boolean): String {
    if (use24) return "%02d:%02d".format(m / 60, m % 60)
    val hour = (m / 60 % 12).let { if (it == 0) 12 else it }
    return "%02d:%02d %s".format(hour, m % 60, if (m < 720) "AM" else "PM")
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun FocusModeSection(vm: MainViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val use24 = settings.use24HourClock
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    val now by rememberNow()
    var editing by remember { mutableStateOf<FocusModeSchedule?>(null) }
    var gate by remember { mutableStateOf<String?>(null) }

    NafsCard {
        CardHeader(Icons.Default.Lock, "Focus Mode") {
            Text("${schedules.size}/$MAX_SCHEDULES schedules used", style = MaterialTheme.typography.labelMedium, color = Muted)
        }
        ClockWarning("Clock change detected. Focus Mode stays protected.")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false to "12h (AM/PM)", true to "24h").forEachIndexed { i, (value, label) ->
                SegmentedButton(
                    selected = use24 == value,
                    onClick = { vm.setUse24HourClock(value) },
                    shape = SegmentedButtonDefaults.itemShape(i, 2)
                ) { Text(label) }
            }
        }
        schedules.find { now > 0 && ClockIntegrityManager.isFocusActive(it) }?.let {
            Surface(color = Mint, shape = MaterialTheme.shapes.large) {
                Text("● ${it.name} is active now", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = Emerald)
            }
        }
        schedules.forEach { s ->
            val days = dayNames.filterIndexed { i, _ -> s.daysOfWeekMask and (1 shl i) != 0 }.joinToString()
            PillItem(
                headlineContent = { Text(s.name) },
                supportingContent = {
                    Column {
                        Text("$days\n${time(s.startMinutes, use24)} – ${time(s.endMinutes, use24)} · ${s.whitelistedPackages.size} whitelisted")
                        Row {
                            TextButton(onClick = { editing = s }) { Text("Edit") }
                            TextButton(onClick = { gate = FOCUS_DELETE_PREFIX + s.id }) { Text("Delete") }
                        }
                    }
                },
                trailingContent = {
                    Switch(checked = s.enabled, onCheckedChange = { on ->
                        if (on) vm.saveSchedule(s.copy(enabled = true)) else gate = FOCUS_PREFIX + s.id
                    })
                }
            )
        }
        if (schedules.size < MAX_SCHEDULES) Button(onClick = {
            editing = FocusModeSchedule(name = "Study", daysOfWeekMask = 31, startMinutes = 540, endMinutes = 720)
        }) { Text("Add Focus Mode") }
    }
    gate?.let { key -> GateDialog(vm, key, "Turn off or delete Focus Mode") { gate = null } }
    editing?.let { ScheduleDialog(vm, it) { editing = null } }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ScheduleDialog(vm: MainViewModel, original: FocusModeSchedule, onClose: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(original) }
    var picking by remember { mutableStateOf(false) }
    var delayHours by remember { mutableStateOf<Int?>(null) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val use24 = settings.use24HourClock
    val requests by vm.requests.collectAsStateWithLifecycle()
    val now by rememberNow()
    val key = FOCUS_PREFIX + original.id
    val request = requests.find { it.featureKey == key }
    val unlocked = now > 0 && TimeDelayManager.isUnlocked(request)
    val looser = remember(draft) { original.id != 0L && original.enabled && loosens(original, draft) }
    val valid = draft.name.isNotBlank() && draft.daysOfWeekMask != 0 && draft.startMinutes != draft.endMinutes

    fun pickTime(current: Int, set: (Int) -> Unit) =
        TimePickerDialog(context, { _, h, m -> set(h * 60 + m) }, current / 60, current % 60, use24).show()

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Focus Mode") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(draft.name, { draft = draft.copy(name = it) }, label = { Text("Name") }, singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                    dayNames.forEachIndexed { i, d ->
                        FilterChip(
                            selected = draft.daysOfWeekMask and (1 shl i) != 0,
                            onClick = { draft = draft.copy(daysOfWeekMask = draft.daysOfWeekMask xor (1 shl i)) },
                            label = { Text(d) }
                        )
                    }
                }
                OutlinedButton(onClick = { pickTime(draft.startMinutes) { draft = draft.copy(startMinutes = it) } }) {
                    Text("Start ${time(draft.startMinutes, use24)}")
                }
                OutlinedButton(onClick = { pickTime(draft.endMinutes) { draft = draft.copy(endMinutes = it) } }) {
                    Text("End ${time(draft.endMinutes, use24)}")
                }
                OutlinedButton(onClick = { picking = true }) { Text("Whitelist apps (${draft.whitelistedPackages.size})") }
                Text("Phone, clock and WhatsApp are always allowed. Add SMS, maps or banking apps if you need them.",
                    style = MaterialTheme.typography.bodySmall)
                WaitTimeSection(
                    vm, if (original.id == 0L) FOCUS_PREFIX + "new" else key,
                    original.id != 0L && original.enabled, delayHours
                ) { delayHours = it }
                if (looser && !unlocked) Text(
                    if (request == null) "This change blocks less, so it has to wait."
                    else "Locked: ${clock(request.remainingMs)} remaining"
                )
            }
        },
        confirmButton = {
            // While a loosening edit is still waiting, Save can store the wait time only.
            val waiting = looser && request != null && !unlocked
            TextButton(enabled = valid && (!waiting || delayHours != null), onClick = {
                if (waiting) vm.setDelayHours(key, delayHours!!) else vm.saveSchedule(draft, delayHours)
                onClose()
            }) { Text(if (looser && request == null) "Start wait" else "Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
    if (picking) AppPicker(
        vm, emptyList(), {},
        onPick = { pkg ->
            val list = draft.whitelistedPackages
            draft = draft.copy(whitelistedPackages = if (pkg in list) list - pkg else list + pkg)
        },
        selected = draft.whitelistedPackages.toSet(),
        pickLabel = "Allow"
    ) { picking = false }
}
