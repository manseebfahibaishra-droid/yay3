@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.expensetracker.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.expensetracker.data.EntryEntity
import com.example.expensetracker.data.localDate
import com.example.expensetracker.planner.Planner
import com.example.expensetracker.planner.dayEffect
import com.example.expensetracker.planner.signedMinor
import com.example.expensetracker.util.Fmt
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private enum class AppTab(val title: String, val icon: ImageVector) {
    TODAY("Today", Icons.Default.Home),
    DEEP("Deep dive", Icons.Default.Info),
    VAULT("Vault", Icons.Default.Lock),
    HISTORY("History", Icons.Default.DateRange),
    SETTINGS("Settings", Icons.Default.Settings)
}

@Composable
fun ExpenseApp(vm: ExpenseViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tab = AppTab.entries[tabIndex]
    val listStates = AppTab.entries.map { rememberLazyListState() }

    var editing by remember { mutableStateOf<EntryEntity?>(null) }
    var monthToDelete by remember { mutableStateOf<MonthGroup?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var dayToMove by remember { mutableStateOf<LocalDate?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is UiEvent.Deleted -> {
                    val result = snackbar.showSnackbar(
                        message = "Entry deleted",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) vm.undoDelete(event.entry)
                }
                is UiEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }

    // The menu hides while the keyboard is open, so it never sits on top of what you are typing.
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Scaffold(
        topBar = { AppBar(tab, state.today) },
        bottomBar = { if (!keyboardOpen) BottomBar(tabIndex) { tabIndex = it } },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { inner ->
        Box(
            modifier = Modifier
                .padding(inner)
                .consumeWindowInsets(inner)
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listStates[tabIndex],
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                when (tab) {
                    AppTab.TODAY -> {
                        item(key = "today-summary") { TodaySummary(state, Modifier.reveal(0)) }
                        item(key = "today-input") {
                            InputCard(
                                modifier = Modifier.reveal(1),
                                state = state,
                                onChoice = vm::onChoice,
                                onAmount = vm::onAmountChange,
                                onNote = vm::onNoteChange,
                                onDate = vm::onDateSelected,
                                onAdd = vm::addEntry
                            )
                        }
                        item(key = "today-day") {
                            DayCard(
                                modifier = Modifier.reveal(2),
                                state = state,
                                onToday = vm::goToToday,
                                onEdit = { editing = it },
                                onDelete = vm::deleteEntry
                            )
                        }
                    }
                    AppTab.DEEP -> item(key = "deep") { DeepDive(state) }
                    AppTab.VAULT -> item(key = "vault") {
                        VaultCard(
                            state = state,
                            onAddItem = vm::addVaultItem,
                            onMove = vm::moveToVault,
                            onRelease = vm::release,
                            onMarkSpent = vm::markSpent
                        )
                    }
                    AppTab.HISTORY -> {
                        item(key = "history-head") {
                            HistoryHead(state, onExportAll = vm::exportAll)
                        }
                        items(state.months, key = { it.month.toString() }) { month ->
                            MonthCard(
                                month = month,
                                limit = state.limit,
                                today = state.today,
                                expandedMonth = month.month in state.expandedMonths,
                                expandedDays = state.expandedDays,
                                exporting = state.busy,
                                onToggleMonth = { vm.toggleMonth(month.month) },
                                onToggleDay = vm::toggleDay,
                                onMoveDay = { dayToMove = it },
                                onEdit = { editing = it },
                                onDelete = vm::deleteEntry,
                                onExport = { vm.exportMonth(month.month) },
                                onDeleteMonth = { monthToDelete = month }
                            )
                        }
                    }
                    AppTab.SETTINGS -> item(key = "settings") {
                        SettingsCard(
                            limit = state.limit,
                            hasData = state.entries.isNotEmpty() || state.vault.isNotEmpty(),
                            onLimit = vm::setLimit,
                            onExport = vm::exportBackup,
                            onImport = vm::importBackup,
                            onDeleteAll = { confirmDeleteAll = true }
                        )
                    }
                }
                item(key = "footer") { Footer() }
            }
        }
    }

    editing?.let { expense ->
        EditDialog(
            expense = expense,
            onDismiss = { editing = null },
            onSave = { vm.updateEntry(it); editing = null }
        )
    }

    dayToMove?.let { from ->
        DatePickerHost(
            initial = state.today,
            onPick = { vm.moveDay(from, it) },
            onDismiss = { dayToMove = null },
            confirmLabel = "Move day"
        )
    }

    monthToDelete?.let { month ->
        AlertDialog(
            onDismissRequest = { monthToDelete = null },
            title = { Text("Delete ${month.month.format(Fmt.monthYear)}?", style = MaterialTheme.typography.titleMedium) },
            text = {
                val remaining = state.entries.filter { YearMonth.from(it.localDate()) != month.month }
                val after = Planner.calculate(remaining, state.limit, state.today.toEpochDay()).balance
                Text(
                    "This permanently deletes ${month.items.size} entries. Main balance changes from " +
                        "${Fmt.money(state.plan.balance)} to ${Fmt.money(after)}. The vault stays as it is. " +
                        "Export a backup first if you want a copy."
                )
            },
            confirmButton = {
                QuietButton(
                    onClick = { vm.deleteMonth(month.month); monthToDelete = null },
                    danger = true
                ) { Text("Delete") }
            },
            dismissButton = { QuietButton(onClick = { monthToDelete = null }) { Text("Cancel") } }
        )
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Delete everything?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    "This permanently deletes all ${state.entries.size} entries and ${state.vault.size} vault " +
                        "item(s), and resets the base limit. Export a backup first if you want a copy."
                )
            },
            confirmButton = {
                QuietButton(
                    onClick = { vm.reset(); confirmDeleteAll = false },
                    danger = true
                ) { Text("Delete everything") }
            },
            dismissButton = { QuietButton(onClick = { confirmDeleteAll = false }) { Text("Cancel") } }
        )
    }

    state.savedPdf?.let { uri ->
        AlertDialog(
            onDismissRequest = vm::dismissSavedPdf,
            title = { Text("PDF saved", style = MaterialTheme.typography.titleMedium) },
            text = { Text("The report was saved to your Downloads folder.") },
            confirmButton = {
                QuietButton(onClick = { openPdf(context, uri); vm.dismissSavedPdf() }) { Text("Open") }
            },
            dismissButton = {
                QuietButton(onClick = { sharePdf(context, uri); vm.dismissSavedPdf() }) { Text("Share") }
            }
        )
    }
}

// ---------------------------------------------------------------- bars

@Composable
private fun AppBar(tab: AppTab, today: LocalDate) {
    val line = LocalExtra.current.line
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(tab.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            if (tab == AppTab.TODAY) {
                Text(
                    today.format(Fmt.longDay),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = line)
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val label = MaterialTheme.typography.labelSmall.copy(fontSize = fixedSp(12))
    Column(Modifier.background(MaterialTheme.colorScheme.background)) {
        HorizontalDivider(color = LocalExtra.current.line)
        NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
            AppTab.entries.forEachIndexed { i, t ->
                NavigationBarItem(
                    selected = i == selected,
                    onClick = { onSelect(i) },
                    icon = { Icon(t.icon, contentDescription = null) },
                    label = { Text(t.title, style = label, maxLines = 1, softWrap = false) },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

// ---------------------------------------------------------------- input

@Composable
private fun InputCard(
    modifier: Modifier = Modifier,
    state: UiState,
    onChoice: (EntryChoice) -> Unit,
    onAmount: (String) -> Unit,
    onNote: (String) -> Unit,
    onDate: (LocalDate) -> Unit,
    onAdd: () -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }

    // The fields keep their own text while you type. Reading it back from the saved state a moment
    // later is what made the first letter of a note jump to the end. The saved state only clears them.
    var amount by rememberSaveable { mutableStateOf(state.amountText) }
    var note by rememberSaveable { mutableStateOf(state.note) }
    LaunchedEffect(state.amountText) { if (state.amountText.isEmpty()) amount = "" }
    LaunchedEffect(state.note) { if (state.note.isEmpty()) note = "" }

    Panel(modifier, title = "Add entry") {
        ChoiceMenu(
            label = "Type: ${state.choice.label}",
            options = EntryChoice.entries.map { it to it.label },
            onSelect = onChoice
        )
        DateMenu(
            selected = state.selectedDate,
            today = state.today,
            onPick = onDate,
            onMore = { showPicker = true }
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AmountField(
                    value = amount,
                    error = state.amountError,
                    onChange = {
                        if (Fmt.isValidAmountInput(it)) {
                            amount = it
                            onAmount(it)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Type an amount or spin the wheel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(Modifier.width(124.dp)) {
                AmountWheel(onPick = { amount = it.toString(); onAmount(it.toString()) })
            }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(100); onNote(it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Note") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() })
        )

        PrimaryButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text("Add entry")
        }
    }

    if (showPicker) {
        DatePickerHost(
            initial = state.selectedDate,
            onPick = onDate,
            onDismiss = { showPicker = false }
        )
    }
}

/** Quick dates for adding an expense to another day, plus a full calendar. */
@Composable
private fun DateMenu(selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onMore: () -> Unit) {
    val ago = ChronoUnit.DAYS.between(selected, today)
    val name = when (ago) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> null
    }
    val shown = selected.format(Fmt.dateField)
    val options = listOf(
        0 to "Today",
        1 to "Yesterday",
        2 to "2 days ago",
        3 to "3 days ago",
        7 to "A week ago",
        -1 to "Pick another date"
    )
    ChoiceMenu(
        label = "Date: " + if (name != null) "$name, $shown" else shown,
        options = options,
        onSelect = { if (it < 0) onMore() else onPick(today.minusDays(it.toLong())) }
    )
}

@Composable
fun AmountField(
    value: String,
    error: String?,
    onChange: (String) -> Unit,
    modifier: Modifier,
    label: String = "Amount"
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        label = { Text(label) },
        prefix = { Text(Fmt.CURRENCY) },
        singleLine = true,
        isError = error != null,
        supportingText = { error?.let { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next)
    )
}

@Composable
private fun DateField(date: LocalDate, onClick: () -> Unit, modifier: Modifier) {
    // Read-only field with a transparent click overlay (text fields swallow plain clicks).
    Box(modifier) {
        OutlinedTextField(
            value = date.format(Fmt.dateField),
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Date") },
            singleLine = true,
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = "Pick date") }
        )
        Box(
            Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClickLabel = "Pick date", onClick = onClick)
        )
    }
}

@Composable
private fun DatePickerHost(
    initial: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = "Set date"
) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial.toUtcMillis())
    val density = LocalDensity.current
    // The system calendar is built for small text, so it gets a compact type scale and can't clip.
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography.compactForPicker(density)
    ) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                QuietButton(onClick = {
                    pickerState.selectedDateMillis?.let { onPick(it.toUtcDate()) }
                    onDismiss()
                }) { Text(confirmLabel) }
            },
            dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

// ---------------------------------------------------------------- edit

@Composable
private fun EditDialog(
    expense: EntryEntity,
    onDismiss: () -> Unit,
    onSave: (EntryEntity) -> Unit
) {
    var amount by remember(expense.id) { mutableStateOf(Fmt.minorToInput(abs(expense.amountMinor))) }
    var note by remember(expense.id) { mutableStateOf(expense.note) }
    var date by remember(expense.id) { mutableStateOf(expense.localDate()) }
    var error by remember(expense.id) { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit: ${expense.type.label}", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (expense.type.movesVault) {
                    Text(
                        "Amount ${Fmt.money(expense.amountMinor)} is tied to the vault. " +
                            "To change it, delete this entry and make the move again."
                    )
                } else {
                    AmountField(
                        value = amount,
                        error = error,
                        onChange = {
                            if (Fmt.isValidAmountInput(it)) {
                                amount = it
                                error = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(100) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note") },
                    singleLine = true
                )
                DateField(date, { showPicker = true }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            QuietButton(onClick = {
                val minor = if (expense.type.movesVault) abs(expense.amountMinor)
                    else Fmt.parseAmountToMinor(amount)
                if (amount.isBlank()) {
                    error = "Enter an amount"
                } else if (minor == null) {
                    error = "Enter a number greater than 0"
                } else {
                    onSave(
                        expense.copy(
                            amountMinor = if (expense.amountMinor < 0) -minor else minor,
                            note = note.trim(),
                            dateEpochDay = date.toEpochDay()
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showPicker) {
        DatePickerHost(initial = date, onPick = { date = it }, onDismiss = { showPicker = false })
    }
}

// ---------------------------------------------------------------- day

@Composable
private fun DayCard(
    modifier: Modifier = Modifier,
    state: UiState,
    onToday: () -> Unit,
    onEdit: (EntryEntity) -> Unit,
    onDelete: (EntryEntity) -> Unit
) {
    val isToday = state.selectedDate == state.today
    val on = MaterialTheme.colorScheme.onPrimaryContainer
    val edge = MaterialTheme.colorScheme.primary
    Panel(
        modifier,
        container = MaterialTheme.colorScheme.primaryContainer,
        border = edge,
        spacing = 8
    ) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(
                    if (isToday) "Today's entries" else "Entries",
                    style = MaterialTheme.typography.titleLarge,
                    color = on
                )
                Text(state.selectedDate.format(Fmt.dateField), style = MaterialTheme.typography.bodyLarge, color = on)
            }
            if (!isToday) QuietButton(onClick = onToday) { Text("Back to today") }
        }
        Column {
            Text("Spent this day", style = MaterialTheme.typography.labelLarge, color = on)
            FitText(
                Fmt.money(state.daySpent),
                MaterialTheme.typography.headlineLarge,
                Modifier.fillMaxWidth(),
                on,
                minSize = 20f
            )
        }
        HorizontalDivider(color = edge)

        if (state.dayEntries.isEmpty()) {
            Text(
                "No entries for this day yet. Add one above.",
                style = MaterialTheme.typography.bodyLarge,
                color = on
            )
        } else {
            state.dayEntries.forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider(color = edge.copy(alpha = 0.35f))
                EntryRow(
                    expense = e,
                    limit = state.limit,
                    onEdit = { onEdit(e) },
                    onDelete = { onDelete(e) }
                )
            }
        }
    }
}

/** Note and amount on top, details under, then labelled actions. Nothing is clipped. */
@Composable
private fun EntryRow(
    expense: EntryEntity,
    limit: Long,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val effect = expense.dayEffect(limit)
    val details = listOfNotNull(
        expense.type.label,
        if (effect != 0.0) (if (effect > 0) "+" else "") + Fmt.days(effect) + " days" else null
    ).joinToString(" \u2022 ")
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        LabelValue(
            label = expense.note.ifBlank { expense.type.label },
            value = Fmt.signed(expense.signedMinor),
            labelColor = MaterialTheme.colorScheme.onSurface,
            labelWeight = FontWeight.Bold,
            valueColor = if (expense.signedMinor < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
        Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            QuietButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Edit")
            }
            QuietButton(onClick = onDelete, danger = true) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Delete")
            }
        }
    }
}

// ---------------------------------------------------------------- history

@Composable
private fun HistoryHead(state: UiState, onExportAll: () -> Unit) {
    Panel(title = "Monthly history", spacing = 10) {
        LabelValue("All-time spent", Fmt.money(state.totalSpent))
        if (state.months.isEmpty()) {
            Text(
                "Nothing yet. Add the money your parents sent first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                "Open a month to see its days, export it as a PDF or delete just that month.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        PrimaryButton(
            onClick = onExportAll,
            enabled = (state.entries.isNotEmpty() || state.vault.isNotEmpty()) && !state.busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.busy) "Preparing PDF" else "Download all as PDF", textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun MonthCard(
    month: MonthGroup,
    limit: Long,
    today: LocalDate,
    expandedMonth: Boolean,
    expandedDays: Set<LocalDate>,
    exporting: Boolean,
    onToggleMonth: () -> Unit,
    onToggleDay: (LocalDate) -> Unit,
    onMoveDay: (LocalDate) -> Unit,
    onEdit: (EntryEntity) -> Unit,
    onDelete: (EntryEntity) -> Unit,
    onExport: () -> Unit,
    onDeleteMonth: () -> Unit
) {
    val line = LocalExtra.current.line
    val enterT = fadeIn(tween(motionMs(180), easing = Ease))
    val exitT = fadeOut(tween(motionMs(100), easing = Ease))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, line)
    ) {
        Column {
            DrillHeader(
                title = month.month.format(Fmt.monthYear),
                subtitle = "${month.days.size} day(s) \u2022 total spent",
                total = month.spent,
                expanded = expandedMonth,
                titleStyle = MaterialTheme.typography.titleMedium,
                background = MaterialTheme.colorScheme.surfaceVariant,
                onClick = onToggleMonth
            )
            AnimatedVisibility(visible = expandedMonth, enter = enterT, exit = exitT) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                    HorizontalDivider(color = line)
                    FlowRow(
                        Modifier.padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryButton(onClick = onExport, enabled = !exporting) { Text("Export PDF") }
                        SecondaryButton(onClick = onDeleteMonth, danger = true) { Text("Delete month") }
                    }
                    month.days.forEach { day ->
                        val dayExpanded = day.date in expandedDays
                        HorizontalDivider(Modifier.padding(top = 8.dp), color = line)
                        DrillHeader(
                            title = day.date.format(Fmt.dayRow) + if (day.date == today) " (today)" else "",
                            subtitle = "${day.items.size} item(s) \u2022 spent",
                            total = day.spent,
                            expanded = dayExpanded,
                            titleStyle = MaterialTheme.typography.titleSmall,
                            onClick = { onToggleDay(day.date) }
                        )
                        AnimatedVisibility(visible = dayExpanded, enter = enterT, exit = exitT) {
                            Column(Modifier.padding(start = 12.dp, bottom = 4.dp)) {
                                QuietButton(onClick = { onMoveDay(day.date) }) { Text("Change date") }
                                day.items.forEach { e ->
                                    EntryRow(
                                        expense = e,
                                        limit = limit,
                                        onEdit = { onEdit(e) },
                                        onDelete = { onDelete(e) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrillHeader(
    title: String,
    subtitle: String,
    total: Long,
    expanded: Boolean,
    titleStyle: TextStyle,
    background: Color = Color.Transparent,
    onClick: () -> Unit
) {
    val angle by animateFloatAsState(
        if (expanded) 180f else 0f,
        animationSpec = tween(motionMs(180), easing = Ease),
        label = "chevron"
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(background)
            .heightIn(min = 56.dp)
            .clickable(onClickLabel = if (expanded) "Collapse" else "Expand", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                LabelValue(
                    label = title,
                    value = Fmt.money(total),
                    labelStyle = titleStyle,
                    labelColor = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                modifier = Modifier.rotate(angle)
            )
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------- intents

private fun openPdf(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/pdf")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No PDF viewer installed. Find the file in Downloads.", Toast.LENGTH_LONG).show()
    }
}

private fun sharePdf(context: Context, uri: Uri) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share expense report"))
}
