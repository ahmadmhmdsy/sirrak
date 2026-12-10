package app.sirrak.feature.models

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.PageScaffold
import app.sirrak.core.design.PillTone
import app.sirrak.core.design.StatusPill
import app.sirrak.core.models.FitReasons
import app.sirrak.core.models.FitStatus
import app.sirrak.core.models.FitVerdict
import app.sirrak.core.models.GgufMetadata
import app.sirrak.core.models.GgufProbeCodes
import app.sirrak.core.models.HfCallKind
import app.sirrak.core.models.HfCodes
import app.sirrak.core.models.HfModelSummary
import app.sirrak.core.models.HfRepoFile
import app.sirrak.core.models.HfResourceClassification
import app.sirrak.core.models.HfResourceEvidence
import app.sirrak.core.models.HfResourceKind
import app.sirrak.core.models.HfSearchLanguage
import app.sirrak.core.models.HfSearchSort
import app.sirrak.core.models.HfSearchTask
import app.sirrak.core.models.ModelFitEngine
import app.sirrak.core.runtime.GgufFile
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Debounce for the search field: one keystroke must never become one Hub API call. */
private const val SEARCH_DEBOUNCE_MS = 400L

/**
 * The P3 search page: a debounced query, honest loading/empty/blocked/failure bodies, and rows that
 * open one repository. It renders exactly the [HfSearchSession] state, so going back to the page
 * shows the results it already had instead of spending the anonymous API budget again.
 */
@Composable
fun HfSearchPage(
    session: HfSearchSession,
    prefetcher: HfRepoPrefetcher,
    onOpenRepo: (String) -> Unit,
    onBack: () -> Unit,
    onDisableOffline: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val query = session.query
    val filters = session.filters
    // 1.4.0: at most eight repo-info calls per results page, two at a time; leaving cancels the rest.
    // Only the GGUF kind can use a fit hint, so other kinds spend no prefetch budget at all.
    val prefetchIds = if (filters.kind == HfResourceKind.CHAT_GGUF) session.results.map { it.id } else emptyList()
    LaunchedEffect(prefetchIds) {
        if (prefetchIds.isNotEmpty()) prefetcher.prefetch(prefetchIds)
    }
    // A chip tap and a keystroke share one debounce: a burst of clicks spends one API call.
    LaunchedEffect(query, filters) {
        if (query.isNotBlank()) delay(SEARCH_DEBOUNCE_MS)
        session.onDebouncedQuery()
    }
    val retryAfterOffline: () -> Unit = {
        onDisableOffline()
        scope.launch { session.retryAfterOffline() }
    }
    PageScaffold(
        title = stringResource(R.string.hf_search_title),
        onBack = onBack,
        backContentDescription = stringResource(R.string.hf_back),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            OutlinedTextField(
                value = session.query,
                onValueChange = session::onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.hf_search_field_label)) },
                placeholder = { Text(stringResource(R.string.hf_search_field_placeholder)) },
                trailingIcon = {
                    if (session.query.isNotEmpty()) {
                        IconButton(onClick = { session.onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.hf_search_clear),
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.hf_search_debounce_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            HfSearchControls(session = session)
            Spacer(Modifier.height(14.dp))

            when (session.phase) {
                HfSearchPhase.IDLE -> HfStateCard(
                    title = stringResource(R.string.hf_search_field_label),
                    body = stringResource(hfKindInitialRes(filters.kind)),
                )
                HfSearchPhase.LOADING -> HfLoadingRow(stringResource(R.string.hf_search_loading))
                HfSearchPhase.BLOCKED -> {
                    if (session.blockedReason == HfCodes.METERED_DECLINED) {
                        HfFailureCard(
                            code = session.blockedReason,
                            genericRes = R.string.hf_search_failure_generic,
                        )
                    } else {
                        HfStateCard(
                            title = stringResource(R.string.hf_search_offline_title),
                            body = stringResource(R.string.hf_search_offline_body),
                            actionLabel = stringResource(R.string.hf_search_offline_action),
                            onAction = retryAfterOffline,
                        )
                    }
                }
                HfSearchPhase.FAILED -> HfFailureCard(
                    code = session.failure,
                    genericRes = R.string.hf_search_failure_generic,
                    onRetry = { scope.launch { session.retry() } },
                )
                HfSearchPhase.LOADING_MORE -> {
                    SearchResults(
                        session = session,
                        prefetcher = prefetcher,
                        onOpenRepo = onOpenRepo,
                        showGGUFSize = filters.kind == HfResourceKind.CHAT_GGUF,
                    )
                    Spacer(Modifier.height(12.dp))
                    HfLoadingRow(stringResource(R.string.hf_search_more_loading))
                }
                HfSearchPhase.LOADED -> {
                    if (session.results.isEmpty()) {
                        val chipsActive = session.filters.hasActiveChips
                        HfStateCard(
                            title = stringResource(
                                if (chipsActive) {
                                    R.string.hf_search_empty_filters_title
                                } else {
                                    R.string.hf_search_empty_title
                                },
                            ),
                            body = stringResource(R.string.hf_search_empty),
                            actionLabel = if (chipsActive) stringResource(R.string.hf_filters_clear) else null,
                            onAction = if (chipsActive) session::resetChips else null,
                        )
                    } else {
                        HfResultCount(session)
                        Spacer(Modifier.height(10.dp))
                        if (filters.kind != HfResourceKind.CHAT_GGUF) {
                            Text(
                                text = stringResource(R.string.hf_kind_readonly_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
                            )
                        }
                        SearchResults(
                            session = session,
                            prefetcher = prefetcher,
                            onOpenRepo = onOpenRepo,
                            showGGUFSize = filters.kind == HfResourceKind.CHAT_GGUF,
                        )
                        Spacer(Modifier.height(12.dp))
                        session.pagingFailure?.let {
                            Text(
                                text = stringResource(R.string.hf_search_more_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (session.nextCursor != null) {
                            TextButton(
                                onClick = { scope.launch { session.loadMore() } },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.hf_search_more))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (filters.sort == HfSearchSort.DOWNLOADS) {
                                stringResource(R.string.hf_search_source_note)
                            } else {
                                stringResource(
                                    R.string.hf_search_source_note_sorted,
                                    stringResource(hfSortLabelRes(filters.sort)),
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * The resource-kind selector and the chip groups, rendered as one card. Everything it sends is a
 * closed enum member in [app.sirrak.core.models.HfSearchFilters]; the labels are the only strings.
 */
@Composable
private fun HfSearchControls(session: HfSearchSession) {
    val filters = session.filters
    HfKindSelector(kind = filters.kind, onSelect = session::setKind)
    Spacer(Modifier.height(10.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.hf_filters_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (filters.hasActiveChips) {
                    TextButton(onClick = session::resetChips) {
                        Text(stringResource(R.string.hf_filters_clear))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            val tasks = HfSearchTask.forKind(filters.kind)
            HfChipGroup(
                label = stringResource(hfFilterGroupRes(filters.kind)),
                options = tasks.map { task ->
                    HfChipOption(
                        label = stringResource(hfTaskLabelRes(task)),
                        selected = task == filters.effectiveTask,
                    )
                },
                onSelect = { index -> session.setTask(tasks[index]) },
            )
            HfChipGroup(
                label = stringResource(R.string.hf_filter_language),
                options = listOf(
                    HfChipOption(
                        label = stringResource(R.string.hf_filter_all),
                        selected = filters.language == null,
                    ),
                ) + HfSearchLanguage.entries.map { language ->
                    HfChipOption(
                        label = stringResource(hfLanguageLabelRes(language)),
                        selected = filters.language == language,
                    )
                },
                onSelect = { index ->
                    session.setLanguage(
                        if (index == 0) null else HfSearchLanguage.entries[index - 1],
                    )
                },
            )
            HfChipGroup(
                label = stringResource(R.string.hf_filter_sort),
                options = HfSearchSort.entries.map { sort ->
                    HfChipOption(
                        label = stringResource(hfSortLabelRes(sort)),
                        selected = filters.sort == sort,
                    )
                },
                onSelect = { index -> session.setSort(HfSearchSort.entries[index]) },
            )
        }
    }
}

/** One single-choice segment per resource family; the labels stay short enough for three segments. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HfKindSelector(kind: HfResourceKind, onSelect: (HfResourceKind) -> Unit) {
    val kinds = HfResourceKind.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        kinds.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == kind,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = kinds.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    activeBorderColor = MaterialTheme.colorScheme.primary,
                    inactiveContainerColor = Color.Transparent,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    inactiveBorderColor = MaterialTheme.colorScheme.outline,
                ),
            ) {
                Text(
                    text = stringResource(hfKindLabelRes(option)),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One localised chip option; [selected] is the single-choice state of its group. */
private data class HfChipOption(val label: String, val selected: Boolean)

/** A wrapping, single-choice chip row; the same Material 3 chip the settings family already uses. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HfChipGroup(
    label: String,
    options: List<HfChipOption>,
    onSelect: (Int) -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
    FlowRow {
        options.forEachIndexed { index, option ->
            FilterChip(
                selected = option.selected,
                onClick = { onSelect(index) },
                label = {
                    Text(
                        text = option.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                modifier = Modifier.padding(end = 6.dp, bottom = 6.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

/** The honest result count: the loaded rows, plus "more available" only when a cursor exists. */
@Composable
private fun HfResultCount(session: HfSearchSession) {
    val count = session.results.size
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = pluralStringResource(R.plurals.hf_results_count, count, count),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (session.nextCursor != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.hf_results_more),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchResults(
    session: HfSearchSession,
    prefetcher: HfRepoPrefetcher,
    onOpenRepo: (String) -> Unit,
    showGGUFSize: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        session.results.forEach { model ->
            HfModelRow(
                model = model,
                hint = prefetcher.hintOf(model.id),
                showGGUFSize = showGGUFSize,
                onClick = { onOpenRepo(model.id) },
            )
        }
    }
}

/** The smallest runnable file and its quantisation label: facts from the file list, not a verdict. */
@Composable
private fun HfGGUFSizeLine(hint: HfRepoHint) {
    if (hint.state != HfHintState.READY) return
    val bytes = hint.smallestBytes ?: return
    val size = sizeLabel(bytes)
    val text = hint.quantization?.let { quantization ->
        stringResource(R.string.hf_search_row_size_quant, size, quantization)
    } ?: stringResource(R.string.hf_search_row_size, size)
    Spacer(Modifier.height(6.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun HfModelRow(
    model: HfModelSummary,
    hint: HfRepoHint,
    showGGUFSize: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = model.id,
                    style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                EnrichedRowLine(model = model)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.hf_search_row_meta,
                        latinNumber(model.downloads),
                        latinNumber(model.likes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (showGGUFSize) HfGGUFSizeLine(hint = hint)
                if (model.gated) {
                    Spacer(Modifier.height(8.dp))
                    StatusPill(
                        text = stringResource(R.string.hf_search_gated_badge),
                        tone = PillTone.WARN,
                    )
                }
                HfHintLine(hint = hint)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.hf_search_open),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** The task and licence the Hub declared as tags; both are omitted when absent, never guessed. */
@Composable
private fun EnrichedRowLine(model: HfModelSummary) {
    val task = hfTaskKind(model.task)
    val licence = hfLicenceSlug(model.tags)
    if (task == null && licence == null) return
    val line = listOfNotNull(
        task?.let { stringResource(R.string.hf_search_task_label, stringResource(it.labelRes())) },
        licence?.let { stringResource(R.string.hf_search_licence_label, it) },
    ).joinToString(" · ")
    Spacer(Modifier.height(6.dp))
    Text(
        text = line,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * The pre-probe hint is deliberately weaker than a verdict: "estimated not to fit" or "may fit, open
 * the repo". A pending or failed estimate renders nothing — a silent failure must not become noise.
 */
@Composable
private fun HfHintLine(hint: HfRepoHint) {
    if (hint.state == HfHintState.ESTIMATING) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.hf_search_hint_estimating),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    if (hint.state != HfHintState.READY) return
    val (text, tone) = when (hint.hint) {
        HfFitHint.LIKELY_FIT -> stringResource(R.string.hf_search_hint_likely_fit) to PillTone.NEUTRAL
        HfFitHint.NO_FIT -> stringResource(R.string.hf_search_hint_wont_fit) to PillTone.BLOCK
        HfFitHint.UNKNOWN, null -> return
    }
    Spacer(Modifier.height(8.dp))
    StatusPill(text = text, tone = tone)
}

/**
 * The repo page: the declared card, the GGUF files, one capped probe of the selected file, the fit
 * arithmetic, and the download hand-off. Nothing here downloads bytes itself: the button enqueues a
 * synthetic entry in the persisted queue and asks the host to start it.
 */
@Composable
fun HfRepoPage(
    session: HfRepoSession,
    token: StateFlow<String?>,
    meteredPending: StateFlow<HfCallKind?>,
    onMeteredAnswer: (Boolean) -> Unit,
    onSaveToken: (String?) -> Unit,
    onDisableOffline: () -> Unit,
    onBack: () -> Unit,
    downloadsPageAvailable: Boolean,
    onOpenDownloads: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val savedToken by token.collectAsState()
    var tokenDraft by remember { mutableStateOf(savedToken.orEmpty()) }
    var showTightConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(session.repoId) {
        if (session.phase == HfRepoPhase.LOADING && session.files.isEmpty()) session.load()
    }

    PageScaffold(
        // P1-01: the page title is the repository's name, not the raw "owner/name" id: the id wrapped
        // to three display-serif lines and pushed the back control away from the title it belongs to.
        // The full id is still shown verbatim in the repo card below, where it identifies the source.
        title = repoTitle(session.repoId),
        onBack = onBack,
        backContentDescription = stringResource(R.string.hf_back),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            when (session.phase) {
                HfRepoPhase.LOADING -> HfLoadingRow(stringResource(R.string.hf_repo_loading))
                HfRepoPhase.BLOCKED -> HfStateCard(
                    title = stringResource(R.string.hf_repo_offline_title),
                    body = stringResource(R.string.hf_repo_offline_body),
                    actionLabel = stringResource(R.string.hf_search_offline_action),
                    onAction = {
                        onDisableOffline()
                        scope.launch { session.reload() }
                    },
                )
                HfRepoPhase.FAILED -> HfFailureCard(
                    code = session.failure,
                    genericRes = R.string.hf_repo_failure,
                    onRetry = { scope.launch { session.reload() } },
                )
                HfRepoPhase.TOKEN_REQUIRED -> {
                    HfTokenCard(
                        draft = tokenDraft,
                        onDraftChange = { tokenDraft = it },
                        saved = savedToken,
                        onSave = {
                            onSaveToken(tokenDraft.trim())
                            scope.launch { session.reload() }
                        },
                        onClear = {
                            tokenDraft = ""
                            onSaveToken(null)
                            scope.launch { session.reload() }
                        },
                        retry = {
                            onSaveToken(tokenDraft.trim())
                            scope.launch { session.reload() }
                        },
                    )
                }
                HfRepoPhase.LOADED -> HfLoadedRepo(
                    session = session,
                    scope = scope,
                    onDisableOffline = onDisableOffline,
                    downloadsPageAvailable = downloadsPageAvailable,
                    onOpenDownloads = onOpenDownloads,
                    onRequestTightConfirm = { showTightConfirm = true },
                )
            }
            // P1-03: a probe that answered 401/403 used to offer only "retry", which cannot work
            // without a token. The token card is the fixing action, and saving retries the probe
            // immediately so the reader sees the real result rather than a second tap.
            if (session.phase == HfRepoPhase.LOADED && isGatedProbeFailure(session.probeFailure)) {
                Spacer(Modifier.height(16.dp))
                HfTokenCard(
                    draft = tokenDraft,
                    onDraftChange = { tokenDraft = it },
                    saved = savedToken,
                    onSave = {
                        onSaveToken(tokenDraft.trim())
                        scope.launch { session.probeSelected() }
                    },
                    onClear = {
                        tokenDraft = ""
                        onSaveToken(null)
                    },
                    retry = {
                        onSaveToken(tokenDraft.trim())
                        scope.launch { session.probeSelected() }
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    HfMeteredDialog(pending = meteredPending, onAnswer = onMeteredAnswer)

    if (showTightConfirm) {
        AlertDialog(
            onDismissRequest = { showTightConfirm = false },
            title = { Text(stringResource(R.string.hf_fit_tight_title)) },
            text = { Text(stringResource(R.string.hf_fit_tight_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showTightConfirm = false
                    scope.launch { session.downloadNow() }
                }) { Text(stringResource(R.string.hf_fit_tight_accept)) }
            },
            dismissButton = {
                TextButton(onClick = { showTightConfirm = false }) {
                    Text(stringResource(R.string.hf_fit_tight_cancel))
                }
            },
        )
    }
}

@Composable
private fun HfLoadedRepo(
    session: HfRepoSession,
    scope: kotlinx.coroutines.CoroutineScope,
    onDisableOffline: () -> Unit,
    downloadsPageAvailable: Boolean,
    onOpenDownloads: () -> Unit,
    onRequestTightConfirm: () -> Unit,
) {
    session.info?.let { info ->
        HfStateCard(
            title = info.id,
            body = buildString {
                append(stringResource(R.string.hf_repo_licence))
                append(": ")
                append(info.license?.takeIf { it.isNotBlank() } ?: stringResource(R.string.hf_repo_unknown))
                info.contextTokens?.takeIf { it > 0 }?.let {
                    append(" · ")
                    append(stringResource(R.string.hf_repo_hub_context))
                    append(": ")
                    append(it)
                }
                info.architecture?.takeIf { it.isNotBlank() }?.let {
                    append(" · ")
                    append(stringResource(R.string.hf_repo_hub_architecture))
                    append(": ")
                    append(it)
                }
            },
        )
        Spacer(Modifier.height(12.dp))
    }
    HfBrowserEnrichment.cardSummary(session.info)?.let { summary ->
        HfCardSummaryCard(summary = summary)
        Spacer(Modifier.height(12.dp))
    }

    // Speech and LiteRT resources are discovery-only in this build: no probe, no download button.
    val readOnlyKind = session.readOnlyKind
    if (readOnlyKind != null) {
        HfReadOnlyResourceCard(
            kind = readOnlyKind,
            resource = session.resource,
            listedFileCount = session.listedFileCount,
        )
        return
    }

    Text(
        text = stringResource(R.string.hf_repo_files_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
    if (session.files.isEmpty()) {
        HfStateCard(
            title = stringResource(R.string.hf_repo_files_title),
            body = stringResource(R.string.hf_repo_files_empty),
        )
    } else {
        val estimates = session.fileEstimates()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            session.files.forEach { file ->
                HfFileRow(
                    file = file,
                    estimate = estimates[file.path],
                    selected = session.selectedPath == file.path,
                    onClick = { session.select(file) },
                )
            }
        }
        if (estimates.values.any { it.status != FitStatus.UNKNOWN }) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.hf_estimate_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.hf_repo_select_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }

    val selected = session.selectedFile()
    if (selected == null) return
    Spacer(Modifier.height(16.dp))
    ProbeSection(session = session, scope = scope, onDisableOffline = onDisableOffline)
    session.metadata?.let { metadata ->
        Spacer(Modifier.height(12.dp))
        HfMetadataCard(metadata = metadata, bytesRead = session.probeBytesRead, ranged = session.probeRanged)
    }
    session.verdict?.let { verdict ->
        Spacer(Modifier.height(12.dp))
        HfVerdictCard(verdict = verdict)
    }
    Spacer(Modifier.height(16.dp))
    DownloadSection(
        session = session,
        scope = scope,
        downloadsPageAvailable = downloadsPageAvailable,
        onOpenDownloads = onOpenDownloads,
        onRequestTightConfirm = onRequestTightConfirm,
    )
}

/**
 * The honest read-only card for a speech or LiteRT resource. It names the evidence and the
 * verification state instead of implying the model works with this build's engine.
 */
@Composable
private fun HfReadOnlyResourceCard(
    kind: HfResourceKind,
    resource: HfResourceClassification?,
    listedFileCount: Int,
) {
    val titleRes = when (kind) {
        HfResourceKind.SPEECH_RECOGNITION -> R.string.hf_resource_speech_title
        HfResourceKind.EMBEDDINGS -> R.string.hf_resource_litertlm_title
        HfResourceKind.CHAT_GGUF -> return
    }
    val bodyRes = when (kind) {
        HfResourceKind.SPEECH_RECOGNITION -> R.string.hf_resource_speech_body
        HfResourceKind.EMBEDDINGS -> R.string.hf_resource_litertlm_body
        HfResourceKind.CHAT_GGUF -> return
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(
                    text = stringResource(R.string.hf_resource_readonly_badge),
                    tone = PillTone.NEUTRAL,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(bodyRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            HfKeyValue(
                label = stringResource(R.string.hf_resource_evidence_label),
                value = stringResource(hfEvidenceRes(resource?.evidence)),
            )
            HfKeyValue(
                label = stringResource(R.string.hf_resource_verification_label),
                value = stringResource(
                    if (resource?.verified == true) {
                        R.string.hf_resource_verification_verified
                    } else {
                        R.string.hf_resource_verification_unverified
                    },
                ),
            )
            HfKeyValue(
                label = stringResource(R.string.hf_resource_files_label),
                value = pluralStringResource(
                    R.plurals.hf_resource_file_count,
                    listedFileCount,
                    listedFileCount,
                ),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.hf_resource_import_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProbeSection(
    session: HfRepoSession,
    scope: kotlinx.coroutines.CoroutineScope,
    onDisableOffline: () -> Unit,
) {
    Text(
        text = stringResource(R.string.hf_probe_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = { scope.launch { session.probeSelected() } },
        enabled = session.probePhase != HfProbePhase.REQUESTING,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.hf_probe_action))
    }
    when (session.probePhase) {
        HfProbePhase.REQUESTING -> HfLoadingRow(stringResource(R.string.hf_probe_running))
        HfProbePhase.BLOCKED -> {
            if (session.probeBlockedReason == HfCodes.METERED_DECLINED) {
                Text(
                    text = stringResource(R.string.hf_probe_blocked_metered),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            } else {
                Text(
                    text = stringResource(R.string.hf_repo_offline_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
                TextButton(
                    onClick = {
                        onDisableOffline()
                        scope.launch { session.probeSelected() }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.hf_search_offline_action)) }
            }
        }
        HfProbePhase.FAILED -> Column {
            Text(
                text = stringResource(probeFailureRes(session.probeFailure)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            TextButton(
                onClick = { scope.launch { session.probeSelected() } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.hf_retry)) }
        }
        else -> Unit
    }
}

@Composable
private fun HfMetadataCard(metadata: GgufMetadata, bytesRead: Int, ranged: Boolean) {
    val architecture = metadata.architecture
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.hf_meta_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            HfKeyValue(stringResource(R.string.hf_meta_architecture), architecture?.name)
            HfKeyValue(stringResource(R.string.hf_meta_layers), architecture?.layerCount)
            HfKeyValue(stringResource(R.string.hf_meta_heads), architecture?.headCount)
            HfKeyValue(stringResource(R.string.hf_meta_kv_heads), architecture?.uniformKvHeadCount)
            HfKeyValue(stringResource(R.string.hf_meta_embedding), architecture?.embeddingLength)
            HfKeyValue(stringResource(R.string.hf_meta_context), architecture?.contextTokens)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (metadata.complete) {
                    stringResource(R.string.hf_probe_complete)
                } else {
                    stringResource(R.string.hf_probe_partial)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.hf_probe_bytes, sizeLabel(bytesRead.toLong())),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (ranged) {
                    stringResource(R.string.hf_probe_ranged_note)
                } else {
                    stringResource(R.string.hf_probe_full_note)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.hf_meta_hub_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HfVerdictCard(verdict: FitVerdict) {
    val (statusText, tone) = when (verdict.status) {
        FitStatus.RUNS -> stringResource(R.string.hf_fit_status_runs) to PillTone.OK
        FitStatus.TIGHT -> stringResource(R.string.hf_fit_status_tight) to PillTone.WARN
        FitStatus.WONT_RUN -> stringResource(R.string.hf_fit_status_wont_run) to PillTone.BLOCK
        FitStatus.UNKNOWN -> stringResource(R.string.hf_fit_status_unknown) to PillTone.NEUTRAL
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.hf_fit_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(text = statusText, tone = tone)
            }
            Spacer(Modifier.height(10.dp))
            HfKeyValue(stringResource(R.string.hf_fit_weights), sizeLabel(verdict.footprint.fileBytes))
            HfKeyValue(
                label = stringResource(R.string.hf_fit_kv),
                value = optionalSize(verdict.footprint.kvBytes),
            )
            HfKeyValue(
                label = stringResource(R.string.hf_fit_overhead),
                value = sizeLabel(verdict.footprint.overheadBytes) + " · " +
                    stringResource(R.string.hf_fit_estimate),
            )
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            HfKeyValue(
                label = stringResource(R.string.hf_fit_total),
                value = sizeLabel(verdict.footprint.totalBytes) + " · " +
                    stringResource(R.string.hf_fit_estimate),
            )
            HfKeyValue(
                label = stringResource(R.string.hf_fit_usable_ram),
                value = verdict.usableRamMb.toString() + " MB · " +
                    stringResource(R.string.hf_fit_estimate),
            )
            HfKeyValue(stringResource(R.string.hf_fit_free_disk), optionalSize(verdict.freeDiskBytes))
            verdict.suggestedContext?.let {
                HfKeyValue(stringResource(R.string.hf_fit_suggested_context), it.toString())
            }
            HfKeyValue(
                stringResource(R.string.hf_fit_requested_context),
                verdict.requestedContext.toString(),
            )
            verdict.reasons.forEach { reason -> FitReasonLine(reason) }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.hf_fit_math_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FitReasonLine(reason: String) {
    val res = when (reason) {
        FitReasons.LOW_RAM_DEVICE -> R.string.hf_fit_reason_low_ram
        FitReasons.RAM_INSUFFICIENT -> R.string.hf_fit_reason_ram
        FitReasons.RAM_TIGHT -> R.string.hf_fit_reason_tight
        FitReasons.DISK_INSUFFICIENT -> R.string.hf_fit_reason_disk
        FitReasons.ARCHITECTURE_UNSUPPORTED -> R.string.hf_fit_reason_arch_unsupported
        FitReasons.ARCHITECTURE_UNKNOWN -> R.string.hf_fit_reason_arch_unknown
        FitReasons.FILE_UNKNOWN -> R.string.hf_fit_reason_file_unknown
        else -> null
    }
    if (res != null) {
        Text(
            text = stringResource(res),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun DownloadSection(
    session: HfRepoSession,
    scope: kotlinx.coroutines.CoroutineScope,
    downloadsPageAvailable: Boolean,
    onOpenDownloads: () -> Unit,
    onRequestTightConfirm: () -> Unit,
) {
    val decision = session.decision()
    Button(
        onClick = {
            when (decision) {
                HfDownloadDecision.CONFIRM_TIGHT -> onRequestTightConfirm()
                HfDownloadDecision.BLOCKED, HfDownloadDecision.BLOCKED_LICENCE -> Unit
                else -> scope.launch { session.downloadNow() }
            }
        },
        enabled = decision != HfDownloadDecision.BLOCKED &&
            decision != HfDownloadDecision.BLOCKED_LICENCE &&
            decision != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.hf_download_action))
    }
    when (decision) {
        HfDownloadDecision.BLOCKED_LICENCE -> Text(
            text = stringResource(R.string.hf_licence_blocked_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        HfDownloadDecision.BLOCKED -> Text(
            text = stringResource(R.string.hf_fit_blocked_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        HfDownloadDecision.ALLOWED_UNVERIFIED, null -> Text(
            text = stringResource(R.string.hf_fit_unverified_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        else -> Unit
    }
    session.notice?.let { notice ->
        Text(
            text = stringResource(noticeRes(notice)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        if (downloadsPageAvailable &&
            (notice == HfDownloadNotice.QUEUED ||
                notice == HfDownloadNotice.STARTED ||
                notice == HfDownloadNotice.DECLINED_METERED ||
                notice == HfDownloadNotice.WAITING_FOR_OTHER)
        ) {
            TextButton(onClick = onOpenDownloads, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.hf_download_open))
            }
        }
    }
}

@Composable
private fun HfTokenCard(
    draft: String,
    onDraftChange: (String) -> Unit,
    saved: String?,
    onSave: () -> Unit,
    onClear: () -> Unit,
    retry: () -> Unit,
) {
    HfStateCard(
        title = stringResource(R.string.hf_repo_token_title),
        body = stringResource(R.string.hf_repo_token_body),
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = draft,
        onValueChange = onDraftChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.hf_repo_token_label)) },
        visualTransformation = PasswordVisualTransformation(),
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.hf_repo_token_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    Spacer(Modifier.height(8.dp))
    Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.hf_repo_token_save))
    }
    if (saved != null) {
        TextButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.hf_repo_token_clear))
        }
        TextButton(onClick = retry, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.hf_retry))
        }
    }
}

@Composable
private fun HfFileRow(
    file: HfRepoFile,
    estimate: HfFileEstimate?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row {
                Text(
                    text = file.path,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = sizeLabel(file.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (estimate != null && estimate.status != FitStatus.UNKNOWN) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            R.string.hf_file_estimate_line,
                            optionalSize(estimate.totalBytes),
                            stringResource(R.string.hf_fit_estimate),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    val (statusText, tone) = when (estimate.status) {
                        FitStatus.RUNS -> stringResource(R.string.hf_fit_status_runs) to PillTone.OK
                        FitStatus.TIGHT -> stringResource(R.string.hf_fit_status_tight) to PillTone.WARN
                        FitStatus.WONT_RUN -> stringResource(R.string.hf_fit_status_wont_run) to PillTone.BLOCK
                        FitStatus.UNKNOWN -> stringResource(R.string.hf_fit_status_unknown) to PillTone.NEUTRAL
                    }
                    StatusPill(text = statusText, tone = tone)
                }
            }
        }
    }
}

/** One metered-consent dialog for both byte-moving calls; closing it answers "no". */
@Composable
fun HfMeteredDialog(pending: StateFlow<HfCallKind?>, onAnswer: (Boolean) -> Unit) {
    val kind by pending.collectAsState()
    val current = kind
    if (current != null) {
        AlertDialog(
            onDismissRequest = { onAnswer(false) },
            title = {
                Text(
                    stringResource(
                        if (current == HfCallKind.PROBE) {
                            R.string.hf_probe_metered_title
                        } else {
                            R.string.hf_download_metered_title
                        },
                    ),
                )
            },
            text = {
                Text(
                    stringResource(
                        if (current == HfCallKind.PROBE) {
                            R.string.hf_probe_metered_body
                        } else {
                            R.string.hf_download_metered_body
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { onAnswer(true) }) {
                    Text(stringResource(R.string.hf_metered_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAnswer(false) }) {
                    Text(stringResource(R.string.hf_metered_cancel))
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------- shared pieces

@Composable
private fun HfStateCard(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(10.dp))
                Button(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
private fun HfFailureCard(
    code: String?,
    genericRes: Int,
    onRetry: (() -> Unit)? = null,
) {
    val text = when (code) {
        HfCodes.NETWORK -> stringResource(R.string.hf_search_failure_network)
        HfCodes.RATE_LIMITED -> stringResource(R.string.hf_search_failure_rate)
        HfCodes.GATED -> stringResource(R.string.hf_search_failure_gated)
        else -> stringResource(genericRes)
    }
    HfStateCard(
        title = stringResource(R.string.hf_search_failure_generic),
        body = text,
        actionLabel = if (onRetry != null) stringResource(R.string.hf_retry) else null,
        onAction = onRetry,
    )
}

@Composable
private fun HfLoadingRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HfKeyValue(label: String, value: String?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value ?: maybeMissing(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun HfKeyValue(label: String, value: Int?) {
    HfKeyValue(label = label, value = value?.toString())
}

/**
 * The structured model card: only fields the Hub actually declared. Each absent field says so; the
 * note repeats that this is a summary of metadata, not README prose fetched from the card.
 */
@Composable
private fun HfCardSummaryCard(summary: HfCardSummary) {
    val notDeclared = stringResource(R.string.hf_card_not_declared)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.hf_card_summary_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            HfKeyValue(
                label = stringResource(R.string.hf_card_task),
                value = summary.task?.let { stringResource(it.labelRes()) } ?: notDeclared,
            )
            HfKeyValue(
                label = stringResource(R.string.hf_card_licence),
                value = summary.licence ?: notDeclared,
            )
            HfKeyValue(
                label = stringResource(R.string.hf_card_languages),
                value = summary.languages.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: notDeclared,
            )
            HfKeyValue(
                label = stringResource(R.string.hf_card_base_model),
                value = summary.baseModel ?: notDeclared,
            )
            HfKeyValue(
                label = stringResource(R.string.hf_card_updated),
                value = summary.lastUpdated?.substringBefore('T') ?: notDeclared,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.hf_estimate_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The em-dash placeholder, kept one string so "unknown" never reads as a measured zero. */
@Composable
private fun maybeMissing(): String = stringResource(R.string.hf_meta_missing)

@Composable
private fun sizeLabel(bytes: Long): String = if (bytes > 0L) {
    GgufFile.formatSize(bytes)
} else {
    stringResource(R.string.hf_repo_unknown)
}

@Composable
private fun optionalSize(bytes: Long): String = if (bytes > 0L) GgufFile.formatSize(bytes) else maybeMissing()

/** P1-01: the repo name alone fits one page-title line; the full owner/name id stays in the card. */
private fun repoTitle(repoId: String): String =
    repoId.substringAfterLast('/').takeIf { it.isNotBlank() } ?: repoId

/** P1-03: a 401/403 probe and a gated file list mean the same thing - the token is what is missing. */
private fun isGatedProbeFailure(code: String?): Boolean =
    code == HfCodes.GATED ||
        code == GgufProbeCodes.httpStatus(401) ||
        code == GgufProbeCodes.httpStatus(403)

@Composable
private fun probeFailureRes(code: String?): Int = when {
    code == GgufProbeCodes.NETWORK -> R.string.hf_probe_failure_network
    code == GgufProbeCodes.RANGE_UNSUPPORTED -> R.string.hf_probe_failure_range
    code == GgufProbeCodes.MALFORMED -> R.string.hf_probe_failure_malformed
    code == HfCodes.GATED || code?.startsWith("http_40") == true -> R.string.hf_probe_failure_gated
    else -> R.string.hf_probe_failure_generic
}

/** Short segment labels for the three resource families. */
@StringRes
private fun hfKindLabelRes(kind: HfResourceKind): Int = when (kind) {
    HfResourceKind.CHAT_GGUF -> R.string.hf_kind_chat_gguf
    HfResourceKind.SPEECH_RECOGNITION -> R.string.hf_kind_speech
    HfResourceKind.EMBEDDINGS -> R.string.hf_kind_embeddings
}

/** What an empty query means in each family; the kind selector must explain itself. */
@StringRes
private fun hfKindInitialRes(kind: HfResourceKind): Int = when (kind) {
    HfResourceKind.CHAT_GGUF -> R.string.hf_search_initial
    HfResourceKind.SPEECH_RECOGNITION -> R.string.hf_search_initial_speech
    HfResourceKind.EMBEDDINGS -> R.string.hf_search_initial_embeddings
}

/** The task group is named honestly: a task for GGUF, a technology for speech, a format for LiteRT. */
@StringRes
private fun hfFilterGroupRes(kind: HfResourceKind): Int = when (kind) {
    HfResourceKind.CHAT_GGUF -> R.string.hf_filter_task
    HfResourceKind.SPEECH_RECOGNITION -> R.string.hf_filter_technology
    HfResourceKind.EMBEDDINGS -> R.string.hf_filter_format
}

/** One localised chip label per closed task recipe. */
@StringRes
private fun hfTaskLabelRes(task: HfSearchTask): Int = when (task) {
    HfSearchTask.CHAT_ALL, HfSearchTask.SPEECH_ALL -> R.string.hf_filter_all
    HfSearchTask.CHAT_TEXT -> R.string.hf_task_text_generation
    HfSearchTask.CHAT_VISION -> R.string.hf_task_image_text_to_text
    HfSearchTask.SPEECH_WHISPER -> R.string.hf_task_filter_whisper
    HfSearchTask.SPEECH_SHERPA -> R.string.hf_task_filter_sherpa
    HfSearchTask.EMBEDDINGS_LITERTLM -> R.string.hf_task_filter_litertlm
    HfSearchTask.EMBEDDINGS_GENERAL -> R.string.hf_task_filter_embeddings
}

@StringRes
private fun hfLanguageLabelRes(language: HfSearchLanguage): Int = when (language) {
    HfSearchLanguage.ARABIC -> R.string.hf_language_arabic
    HfSearchLanguage.ENGLISH -> R.string.hf_language_english
}

@StringRes
private fun hfSortLabelRes(sort: HfSearchSort): Int = when (sort) {
    HfSearchSort.DOWNLOADS -> R.string.hf_sort_downloads
    HfSearchSort.LIKES -> R.string.hf_sort_likes
    HfSearchSort.LAST_MODIFIED -> R.string.hf_sort_last_modified
}

/** The evidence line names what the family was classified from, never more than that. */
@StringRes
private fun hfEvidenceRes(evidence: HfResourceEvidence?): Int = when (evidence) {
    HfResourceEvidence.FILE_NAME -> R.string.hf_resource_evidence_file
    HfResourceEvidence.PIPELINE_TAG -> R.string.hf_resource_evidence_pipeline
    HfResourceEvidence.REPO_TAG -> R.string.hf_resource_evidence_tag
    HfResourceEvidence.NONE, null -> R.string.hf_resource_evidence_unknown
}

private fun noticeRes(notice: HfDownloadNotice): Int = when (notice) {
    HfDownloadNotice.QUEUED -> R.string.hf_download_notice_queued
    HfDownloadNotice.STARTED -> R.string.hf_download_notice_started
    HfDownloadNotice.DUPLICATE -> R.string.hf_download_notice_duplicate
    HfDownloadNotice.INSTALLED -> R.string.hf_download_notice_installed
    HfDownloadNotice.REJECTED -> R.string.hf_download_notice_rejected
    HfDownloadNotice.DECLINED_METERED -> R.string.hf_download_notice_declined
    HfDownloadNotice.WAITING_FOR_OTHER -> R.string.hf_download_notice_waiting_other
    HfDownloadNotice.OFFLINE -> R.string.hf_download_notice_offline
    HfDownloadNotice.START_FAILED -> R.string.hf_download_notice_start_failed
}

/** Latin digits regardless of the UI locale, per the design rule for technical numbers. */
private fun latinNumber(value: Long): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value)
