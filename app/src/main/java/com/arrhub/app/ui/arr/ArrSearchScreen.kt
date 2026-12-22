package com.arrhub.app.ui.arr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.arr.ArrKind
import com.arrhub.app.data.arr.LookupResult
import com.arrhub.app.data.arr.QualityProfile
import com.arrhub.app.data.arr.RootFolder
import com.arrhub.app.data.settings.ArrPreferences
import com.arrhub.app.ui.common.AppTopBar
import com.arrhub.app.ui.common.EmptyView
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.common.LoadingView
import com.arrhub.app.ui.common.MessageView
import com.arrhub.app.ui.common.Poster
import com.arrhub.app.ui.common.SearchField
import com.arrhub.app.util.formatBytes

@Composable
fun ArrSearchScreen(kind: ArrKind, viewModel: ArrSearchViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var toAdd by remember { mutableStateOf<LookupResult?>(null) }

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = { AppTopBar(title = kind.addTitle, onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SearchField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                placeholder = kind.searchHint,
                onSearch = { keyboard?.hide(); viewModel.search() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .focusRequester(focus),
            )
            when (val results = state.results) {
                null -> MessageView(Icons.Default.Search, "Escreve um título e carrega em pesquisar")
                Load.Loading -> LoadingView()
                is Load.Failed -> MessageView(Icons.Default.Search, "Erro na pesquisa", body = results.message)
                is Load.Ready -> if (results.data.isEmpty()) EmptyView("Sem resultados") else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(results.data, key = { it.key }) { r ->
                            val added = r.existingId != null || r.key in state.added
                            ListItem(
                                headlineContent = {
                                    Text(if (r.year > 0) "${r.title} (${r.year})" else r.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                },
                                supportingContent = {
                                    r.overview?.let { Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                                },
                                leadingContent = { Poster(r.posterUrl, Modifier.width(56.dp), kind.placeholderIcon) },
                                trailingContent = {
                                    when {
                                        state.adding == r.key -> CircularProgressIndicator(Modifier.size(24.dp))
                                        added -> AssistChip(
                                            onClick = {},
                                            label = { Text("Na biblioteca") },
                                            leadingIcon = { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) },
                                        )
                                        else -> FilledTonalIconButton(onClick = { toAdd = r }) {
                                            Icon(Icons.Default.Add, "Adicionar")
                                        }
                                    }
                                },
                                modifier = Modifier.clickable(enabled = !added) { toAdd = r },
                            )
                        }
                    }
                }
            }
        }
    }

    toAdd?.let { result ->
        AddDialog(
            result = result,
            profiles = state.profiles,
            rootFolders = state.rootFolders,
            preferences = state.preferences,
            searchLabel = if (kind == ArrKind.RADARR) "Pesquisar o filme agora" else "Pesquisar episódios em falta",
            onDismiss = { toAdd = null },
            onConfirm = { profile, root, searchNow, saveAsDefault ->
                toAdd = null
                viewModel.add(result, profile, root, searchNow, saveAsDefault)
            },
        )
    }
}

@Composable
private fun AddDialog(
    result: LookupResult,
    profiles: List<QualityProfile>,
    rootFolders: List<RootFolder>,
    preferences: ArrPreferences,
    searchLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (profileId: Int, rootFolder: String, searchNow: Boolean, saveAsDefault: Boolean) -> Unit,
) {
    // Começa com as predefinições guardadas; se já não existirem no servidor, usa a primeira opção.
    var profile by remember(profiles) {
        mutableStateOf(profiles.firstOrNull { it.id == preferences.defaultQualityProfileId } ?: profiles.firstOrNull())
    }
    var root by remember(rootFolders) {
        mutableStateOf(rootFolders.firstOrNull { it.path == preferences.defaultRootFolder } ?: rootFolders.firstOrNull())
    }
    var searchNow by remember { mutableStateOf(preferences.defaultSearchNow) }
    var saveAsDefault by remember { mutableStateOf(false) }
    val differsFromDefault = profile?.id != preferences.defaultQualityProfileId ||
        root?.path != preferences.defaultRootFolder ||
        searchNow != preferences.defaultSearchNow

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(result.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (profiles.isEmpty() || rootFolders.isEmpty()) {
                    Text("A carregar perfis de qualidade e pastas… (ou não existem no servidor)", color = MaterialTheme.colorScheme.error)
                }
                Picker("Perfil de qualidade", profile?.name, profiles, { it.name }) { profile = it }
                Picker(
                    "Pasta raiz",
                    root?.path,
                    rootFolders,
                    { f -> f.path + (f.freeSpace?.let { " (${formatBytes(it)} livres)" } ?: "") },
                ) { root = it }
                Row(
                    Modifier.fillMaxWidth().clickable { searchNow = !searchNow },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = searchNow, onCheckedChange = { searchNow = it })
                    Text(searchLabel)
                }
                if (differsFromDefault && profile != null && root != null) {
                    Row(
                        Modifier.fillMaxWidth().clickable { saveAsDefault = !saveAsDefault },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = saveAsDefault, onCheckedChange = { saveAsDefault = it })
                        Column {
                            Text("Guardar como predefinição")
                            Text(
                                "Da próxima vez estas opções já vêm escolhidas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = profile != null && root != null,
                onClick = { onConfirm(profile!!.id, root!!.path, searchNow, saveAsDefault && differsFromDefault) },
            ) { Text("Adicionar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
internal fun <T> Picker(
    label: String,
    selected: String?,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Box {
            OutlinedButton(onClick = { open = true }, enabled = options.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(selected ?: "—", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ArrowDropDown, null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(optionLabel(option)) }, onClick = { onSelect(option); open = false })
                }
            }
        }
    }
}
