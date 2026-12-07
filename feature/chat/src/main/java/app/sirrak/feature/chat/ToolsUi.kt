package app.sirrak.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.SettingsChoiceRow
import app.sirrak.core.design.SettingsDivider
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.tools.CalendarKind
import app.sirrak.core.tools.Rejection
import app.sirrak.core.tools.ToolFlag
import app.sirrak.core.tools.ToolOutcome
import app.sirrak.core.tools.ToolRequest
import app.sirrak.core.tools.Units

/**
 * The 1.8 composer action: a calculator glyph that opens the deterministic tool panel. It is hidden
 * entirely while tools are OFF — no dead button — and it never appears next to an answer, because a
 * tool is the reader's explicit action, not an answer upgrade.
 */
@Composable
fun ToolsComposerButton(
    controller: ToolsPanelController,
    settings: ToolsSettings,
    modifier: Modifier = Modifier,
) {
    val flag by settings.flag.collectAsStateWithLifecycle()
    if (flag == ToolFlag.OFF) return
    val open by controller.open.collectAsStateWithLifecycle()
    IconButton(onClick = { controller.toggle() }, modifier = modifier.size(48.dp)) {
        Icon(
            imageVector = if (open) Icons.Outlined.Close else Icons.Outlined.Calculate,
            contentDescription = stringResource(
                if (open) R.string.tools_close else R.string.tools_open,
            ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * The tool panel above the composer: three tabs, one explicit action button each, and a result card
 * that can be inserted into the message. Every result comes from [ToolsPanelController.run], so the
 * OFF flag, the allowlist and the model-loop lock are enforced by the host executor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsPanel(
    controller: ToolsPanelController,
    settings: ToolsSettings,
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val flag by settings.flag.collectAsStateWithLifecycle()
    val open by controller.open.collectAsStateWithLifecycle()
    if (flag == ToolFlag.OFF || !open) return
    val tab by controller.tab.collectAsStateWithLifecycle()
    val lastRun by controller.lastRun.collectAsStateWithLifecycle()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.tools_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { controller.close() }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.tools_close),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ToolTab.entries.forEach { entry ->
                    FilterChip(
                        selected = tab == entry,
                        onClick = { controller.selectTab(entry) },
                        label = { Text(tabLabel(entry)) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            when (tab) {
                ToolTab.CALCULATOR -> CalculatorForm(controller)
                ToolTab.DATE -> DateForm(controller)
                ToolTab.UNITS -> UnitsForm(controller)
            }
            lastRun?.let { run ->
                ToolResult(
                    run = run,
                    // Inserting is the end of one tool interaction: the value is in the draft and the
                    // panel closes, so the reader sees the message they are about to send.
                    onInsert = { value ->
                        onInsert(value)
                        controller.close()
                    },
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.tools_local_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun tabLabel(tab: ToolTab): String = stringResource(
    when (tab) {
        ToolTab.CALCULATOR -> R.string.tools_tab_calculator
        ToolTab.DATE -> R.string.tools_tab_date
        ToolTab.UNITS -> R.string.tools_tab_units
    },
)

@Composable
private fun CalculatorForm(controller: ToolsPanelController) {
    var expression by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = expression,
        onValueChange = { expression = it },
        label = { Text(stringResource(R.string.tools_calculator_expression)) },
        placeholder = { Text(stringResource(R.string.tools_calculator_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = { controller.run(ToolRequest.Calculator(expression)) },
        enabled = expression.isNotBlank(),
    ) {
        Text(stringResource(R.string.tools_calculator_run))
    }
}

@Composable
private fun DateForm(controller: ToolsPanelController) {
    var from by rememberSaveable { mutableStateOf(CalendarKind.GREGORIAN) }
    var date by rememberSaveable { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
            selected = from == CalendarKind.GREGORIAN,
            onClick = { from = CalendarKind.GREGORIAN },
            label = { Text(stringResource(R.string.tools_date_gregorian_to_hijri)) },
        )
        FilterChip(
            selected = from == CalendarKind.HIJRI,
            onClick = { from = CalendarKind.HIJRI },
            label = { Text(stringResource(R.string.tools_date_hijri_to_gregorian)) },
        )
    }
    OutlinedTextField(
        value = date,
        onValueChange = { date = it },
        label = { Text(stringResource(R.string.tools_date_input)) },
        placeholder = { Text("2026-12-07") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = { controller.run(ToolRequest.DateConversion(from, date)) },
        enabled = date.isNotBlank(),
    ) {
        Text(stringResource(R.string.tools_date_run))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitsForm(controller: ToolsPanelController) {
    var value by rememberSaveable { mutableStateOf("") }
    var fromUnit by rememberSaveable { mutableStateOf("km") }
    var toUnit by rememberSaveable { mutableStateOf("mi") }
    OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        label = { Text(stringResource(R.string.tools_units_value)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        UnitPicker(label = stringResource(R.string.tools_units_from), selected = fromUnit, onSelect = { fromUnit = it })
        Spacer(Modifier.width(8.dp))
        Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        UnitPicker(label = stringResource(R.string.tools_units_to), selected = toUnit, onSelect = { toUnit = it })
    }
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = { controller.run(ToolRequest.UnitConversion(value, fromUnit, toUnit)) },
        enabled = value.isNotBlank(),
    ) {
        Text(stringResource(R.string.tools_units_run))
    }
}

@Composable
private fun UnitPicker(label: String, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(label)
            Spacer(Modifier.width(6.dp))
            Text(selected, style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Units.ids().forEach { id ->
                DropdownMenuItem(
                    text = { Text(id) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ToolResult(run: ToolRun, onInsert: (String) -> Unit) {
    when (val outcome = run.outcome) {
        is ToolOutcome.Success -> Column(Modifier.padding(top = 8.dp)) {
            Text(
                text = stringResource(R.string.tools_result, outcome.value),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = { onInsert(outcome.value) }) {
                Text(stringResource(R.string.tools_insert))
            }
        }
        is ToolOutcome.Rejected -> Text(
            text = toolErrorText(outcome.reason),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun toolErrorText(reason: Rejection): String = stringResource(
    when (reason) {
        Rejection.DISABLED -> R.string.tools_error_disabled
        Rejection.NOT_ALLOWED -> R.string.tools_error_not_allowed
        Rejection.MODEL_REQUIRES_LOOP, Rejection.LOOP_NOT_PERMITTED -> R.string.tools_error_loop
        Rejection.NETWORK_REFUSED -> R.string.tools_error_network
        Rejection.UNKNOWN_TOOL -> R.string.tools_error_unknown
        Rejection.INVALID_ARGUMENTS -> R.string.tools_error_invalid
    },
)

/**
 * Settings > Tools: the OFF/buttons switch and what each button can do. The LOOP state is not
 * offered here at all: docs/58 Part 3 keeps model-chosen tools behind the T5 measurement, so showing
 * a third option would be a promise this build cannot keep.
 */
@Composable
fun ToolsSettingsSection(settings: ToolsSettings, modifier: Modifier = Modifier) {
    val flag by settings.flag.collectAsStateWithLifecycle()
    Column(modifier.padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 20.dp)) {
        SettingsSection(title = stringResource(R.string.tools_settings_availability)) {
            SettingsChoiceRow(
                label = stringResource(R.string.tools_title),
                options = listOf(
                    stringResource(R.string.tools_settings_off),
                    stringResource(R.string.tools_settings_buttons),
                ),
                selectedIndex = if (flag == ToolFlag.OFF) 0 else 1,
                onSelect = { index ->
                    settings.setFlag(if (index == 0) ToolFlag.OFF else ToolFlag.BUTTONS)
                },
            )
            SettingsNote(stringResource(R.string.tools_settings_note_buttons))
            SettingsNote(stringResource(R.string.tools_settings_note_offline))
        }
        Spacer(Modifier.height(20.dp))
        SettingsSection(title = stringResource(R.string.tools_settings_list)) {
            ToolRow(
                name = stringResource(R.string.tools_tab_calculator),
                description = stringResource(R.string.tools_desc_calculator),
            )
            SettingsDivider()
            ToolRow(
                name = stringResource(R.string.tools_tab_date),
                description = stringResource(R.string.tools_desc_date),
            )
            SettingsDivider()
            ToolRow(
                name = stringResource(R.string.tools_tab_units),
                description = stringResource(R.string.tools_desc_units),
            )
        }
    }
}

@Composable
private fun ToolRow(name: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(text = name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
