@file:OptIn(ExperimentalLayoutApi::class)

package com.example.expensetracker.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.expensetracker.data.VaultEntity
import com.example.expensetracker.util.Fmt
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max

// ---------------------------------------------------------------- stats

/** Today tab: how much is left, today's limit and the total in main. */
@Composable
fun TodaySummary(state: UiState, modifier: Modifier = Modifier) {
    val p = state.plan
    val over = p.remainingToday < 0
    val x = LocalExtra.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(if (over) x.heroOver else x.hero, MaterialTheme.shapes.medium)
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(
                if (over) "Today over by" else "Today left",
                style = MaterialTheme.typography.labelLarge,
                color = x.onHero
            )
            FitText(
                Fmt.money(abs(p.remainingToday)),
                MaterialTheme.typography.displaySmall,
                Modifier.fillMaxWidth(),
                x.onHero,
                minSize = 22f
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .border(1.dp, x.line, MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
        ) {
            LedgerRow("Today limit", Fmt.money(p.todayLimit), p.todayLimit < state.limit)
            HorizontalDivider(color = x.line)
            LedgerRow("Total in main", Fmt.money(p.balance), p.balance < 0)
        }
        if (p.daysUsedUp) Text(
            "Planned days used up.",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error
        )
    }
}

/** Deep dive tab: every number behind the plan. */
@Composable
fun DeepDive(state: UiState, modifier: Modifier = Modifier) {
    val p = state.plan
    val x = LocalExtra.current
    val over = p.remainingToday < 0
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Panel(title = "Today", spacing = 0, padded = false) {
            LedgerRow(if (over) "Today over by" else "Today left", Fmt.money(abs(p.remainingToday)), over)
            HorizontalDivider(color = x.line)
            LedgerRow("Spent today", Fmt.money(p.spentToday), false)
            HorizontalDivider(color = x.line)
            LedgerRow("Today limit", Fmt.money(p.todayLimit), p.todayLimit < state.limit)
            HorizontalDivider(color = x.line)
            LedgerRow(
                "From tomorrow",
                p.fromTomorrow?.let { Fmt.money(it) + "/day" } ?: "n/a",
                p.fromTomorrow != null && p.fromTomorrow < state.limit
            )
        }
        Panel(title = "Days", spacing = 0, padded = false) {
            LedgerRow("Days left", Fmt.days(max(p.daysLeft, 0.0)), false)
            HorizontalDivider(color = x.line)
            LedgerRow("After today", Fmt.days(max(p.daysLeft - 1, 0.0)), false)
            HorizontalDivider(color = x.line)
            LedgerRow("Days planned", Fmt.days(p.totalDays), false)
            HorizontalDivider(color = x.line)
            LedgerRow("Days passed", p.elapsedDays.toString(), false)
        }
        Panel(title = "Money", spacing = 0, padded = false) {
            LedgerRow("Main balance", Fmt.money(p.balance), p.balance < 0)
            HorizontalDivider(color = x.line)
            LedgerRow("Start of today", Fmt.money(p.startOfDay), false)
            HorizontalDivider(color = x.line)
            LedgerRow("Base daily limit", Fmt.money(state.limit), false)
            HorizontalDivider(color = x.line)
            LedgerRow("Above daily pace", Fmt.money(p.surplus), false)
            HorizontalDivider(color = x.line)
            LedgerRow("All-time spent", Fmt.money(state.totalSpent), false)
        }
        Text(
            "Today limit = ${Fmt.money(p.startOfDay)} / ${Fmt.days(max(p.daysLeft, 1.0))} days. " +
                "Spending moves the limit, not the days.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (p.daysUsedUp) Text(
            "Planned days used up.",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error
        )
    }
}

/** Label on the left, value on the right. The label wraps and the value shrinks, so nothing is cut. */
@Composable
private fun LedgerRow(label: String, value: String, bad: Boolean) {
    LabelValue(
        label, value,
        modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        valueColor = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    )
}

// ---------------------------------------------------------------- menu

@Composable
fun <T> ChoiceMenu(label: String, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { onSelect(value); open = false }
                )
            }
        }
    }
}

// ---------------------------------------------------------------- vault

@Composable
fun VaultCard(
    state: UiState,
    onAddItem: (String, Long, Boolean) -> Unit,
    onMove: (Long?, Long) -> Unit,
    onRelease: (Long, Long) -> Unit,
    onMarkSpent: (Long) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var deduct by rememberSaveable { mutableStateOf(false) }
    var move by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf<Long?>(null) }
    var releasing by remember { mutableStateOf<VaultEntity?>(null) }
    var spending by remember { mutableStateOf<VaultEntity?>(null) }

    // Like the web planner: the first item is selected unless "New savings item" is chosen (-1).
    val selected = if (target == -1L) null else state.vault.find { it.id == target } ?: state.vault.firstOrNull()
    val x = LocalExtra.current

    Panel(title = "Vault", container = x.vault, spacing = 10) {
        LabelValue(
            "Total in vault", Fmt.money(state.vault.sumOf { it.amountMinor }),
            valueColor = MaterialTheme.colorScheme.primary
        )
        if (state.vault.isEmpty()) {
            Text(
                "Nothing set aside yet. Add an item below for a bigger purchase.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        state.vault.forEach { v ->
            Column {
                HorizontalDivider(color = x.line)
                LabelValue(
                    v.name, Fmt.money(v.amountMinor),
                    modifier = Modifier.padding(top = 8.dp),
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    labelWeight = FontWeight.Bold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuietButton(onClick = { releasing = v }) { Text("Release") }
                    QuietButton(onClick = { spending = v }) { Text("Mark spent") }
                }
            }
        }
        HorizontalDivider(color = x.line)

        Text("Add an item", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Item name") },
            singleLine = true
        )
        AmountField(amount, null, { if (Fmt.isValidAmountInput(it)) amount = it }, Modifier.fillMaxWidth())
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { deduct = !deduct },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = deduct, onCheckedChange = { deduct = it })
            Text("Deduct from main", style = MaterialTheme.typography.bodyLarge)
        }
        Text(
            "Leave unticked if the money is already separate from main.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val newAmount = Fmt.parseAmountToMinor(amount)
        PrimaryButton(
            onClick = {
                if (newAmount != null) {
                    onAddItem(name.trim(), newAmount, deduct)
                    name = ""; amount = ""; deduct = false
                }
            },
            enabled = name.isNotBlank() && newAmount != null,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Add item") }
        HorizontalDivider(color = x.line)

        Text("Move savings", style = MaterialTheme.typography.titleSmall)
        ChoiceMenu<Long>(
            label = "Move into: ${selected?.name ?: "New savings item"}",
            options = state.vault.map { it.id to it.name } + (-1L to "New savings item"),
            onSelect = { target = it }
        )
        AmountField(
            move, null, { if (Fmt.isValidAmountInput(it)) move = it },
            Modifier.fillMaxWidth(), label = "Savings to move"
        )
        val moveAmount = Fmt.parseAmountToMinor(move)
        PrimaryButton(
            onClick = { if (moveAmount != null) { onMove(selected?.id, moveAmount); move = "" } },
            enabled = moveAmount != null,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Move") }
    }

    releasing?.let { item ->
        var text by remember(item.id) { mutableStateOf(Fmt.minorToInput(item.amountMinor)) }
        val value = Fmt.parseAmountToMinor(text)
        val valid = value != null && value <= item.amountMinor
        AlertDialog(
            onDismissRequest = { releasing = null },
            title = { Text("Release from ${item.name}", style = MaterialTheme.typography.titleMedium) },
            text = {
                AmountField(
                    text,
                    if (valid) null else "Enter up to ${Fmt.money(item.amountMinor)}",
                    { if (Fmt.isValidAmountInput(it)) text = it },
                    Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                QuietButton(
                    onClick = { if (value != null) onRelease(item.id, value); releasing = null },
                    enabled = valid
                ) { Text("Release") }
            },
            dismissButton = { QuietButton(onClick = { releasing = null }) { Text("Cancel") } }
        )
    }

    spending?.let { item ->
        AlertDialog(
            onDismissRequest = { spending = null },
            title = { Text("Mark \"${item.name}\" as spent?", style = MaterialTheme.typography.titleMedium) },
            text = { Text("This clears ${Fmt.money(item.amountMinor)} from the vault. It can't be undone.") },
            confirmButton = {
                QuietButton(onClick = { onMarkSpent(item.id); spending = null }) { Text("Mark spent") }
            },
            dismissButton = { QuietButton(onClick = { spending = null }) { Text("Cancel") } }
        )
    }
}

// ---------------------------------------------------------------- settings

@Composable
fun SettingsCard(
    limit: Long,
    hasData: Boolean,
    onLimit: (Long) -> Unit,
    onExport: (Uri) -> Unit,
    onImport: (Uri) -> Unit,
    onDeleteAll: () -> Unit
) {
    var text by remember { mutableStateOf(Fmt.minorToInput(limit)) }
    LaunchedEffect(limit) { text = Fmt.minorToInput(limit) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) onExport(it)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        pendingImport = it
    }
    val value = Fmt.parseAmountToMinor(text)

    Panel(title = "Settings", spacing = 10) {
        AmountField(
            text, if (value == null) "Enter a number greater than 0" else null,
            { if (Fmt.isValidAmountInput(it)) text = it },
            Modifier.fillMaxWidth(), label = "Base daily limit"
        )
        PrimaryButton(
            onClick = { if (value != null) onLimit(value) },
            enabled = value != null && value != limit,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save limit") }
        HorizontalDivider(color = LocalExtra.current.line)
        Text("Backup", style = MaterialTheme.typography.titleSmall)
        SecondaryButton(
            onClick = { exporter.launch("taka-backup-${LocalDate.now()}.json") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Export backup") }
        SecondaryButton(
            onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Import backup") }
        Text(
            "Saved on this phone only. Export a backup now and then.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(color = LocalExtra.current.line)
        SecondaryButton(
            onClick = onDeleteAll,
            enabled = hasData,
            danger = true,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Delete everything") }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all data?", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Importing replaces your current entries, vault and limit with the backup.") },
            confirmButton = {
                QuietButton(onClick = { onImport(uri); pendingImport = null }, danger = true) { Text("Replace data") }
            },
            dismissButton = { QuietButton(onClick = { pendingImport = null }) { Text("Cancel") } }
        )
    }
}
