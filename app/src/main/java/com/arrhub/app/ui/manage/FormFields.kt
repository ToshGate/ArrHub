package com.arrhub.app.ui.manage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arrhub.app.data.manage.ProviderField
import com.arrhub.app.data.manage.SelectOption
import com.arrhub.app.data.manage.asText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * Desenha um campo do schema do Radarr/Sonarr conforme o tipo:
 * checkbox, select (simples/múltiplo), número, texto/URL/caminho, palavra-passe, listas, info.
 * Tipos especiais que só funcionam no browser (OAuth, captcha…) aparecem só para leitura.
 */
@Composable
fun DynamicField(field: ProviderField, error: String?, onChange: (JsonElement) -> Unit) {
    val type = field.type.lowercase()
    val value = field.value
    val primitive = value as? JsonPrimitive
    val isBooleanValue = primitive != null && !primitive.isString && primitive.booleanOrNull != null
    val isNumericValue = primitive != null && !primitive.isString && primitive.contentOrNull?.toDoubleOrNull() != null

    Column(Modifier.fillMaxWidth()) {
        when {
            type == "info" -> InfoBlock(field)
            type == "checkbox" || isBooleanValue -> SwitchRow(
                label = field.displayLabel,
                help = field.helpText,
                checked = primitive?.booleanOrNull == true,
                onCheckedChange = { onChange(JsonPrimitive(it)) },
            )
            field.selectOptions.isNotEmpty() && value is JsonArray -> MultiSelectField(field, onChange)
            field.selectOptions.isNotEmpty() -> SingleSelectField(field, onChange)
            value is JsonArray -> ListField(field, onChange)
            type == "number" || isNumericValue -> NumberField(field, onChange)
            type in UNSUPPORTED_TYPES -> ReadOnlyField(field)
            value == null || value is JsonPrimitive || value is JsonNull -> TextInputField(field, onChange)
            else -> ReadOnlyField(field)
        }
        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 16.dp, top = 2.dp))
        }
        field.helpTextWarning?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(start = 16.dp, top = 2.dp))
        }
    }
}

private val UNSUPPORTED_TYPES = setOf("oauth", "captcha", "device", "keyvaluelist", "playlist")

/** Slot de texto opcional para os campos do Material 3 (null = sem slot). */
fun textSlot(text: String?): (@Composable () -> Unit)? {
    if (text.isNullOrBlank()) return null
    return { Text(text) }
}

@Composable
fun SwitchRow(label: String, help: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (!help.isNullOrBlank()) {
                Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TextInputField(field: ProviderField, onChange: (JsonElement) -> Unit) {
    var text by remember(field.name) { mutableStateOf(field.value.asText()) }
    var visible by remember(field.name) { mutableStateOf(false) }
    val secret = field.isSecret
    val multiline = field.type.equals("textarea", true)
    // Tipo explícito: com um if/else "solto" o Kotlin não infere uma lambda @Composable.
    val trailing: (@Composable () -> Unit)? = if (secret) {
        {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (visible) "Ocultar" else "Mostrar")
            }
        }
    } else {
        null
    }
    OutlinedTextField(
        value = text,
        onValueChange = { newText: String -> text = newText; onChange(JsonPrimitive(newText)) },
        label = { Text(field.displayLabel) },
        placeholder = textSlot(field.placeholder),
        supportingText = textSlot(field.helpText),
        suffix = textSlot(field.unit),
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = when {
                secret -> KeyboardType.Password
                field.type.equals("url", true) -> KeyboardType.Uri
                else -> KeyboardType.Text
            },
        ),
        trailingIcon = trailing,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NumberField(field: ProviderField, onChange: (JsonElement) -> Unit) {
    var text by remember(field.name) { mutableStateOf(field.value.asText()) }
    val invalid = text.isNotBlank() && (if (field.isFloat) text.replace(',', '.').toDoubleOrNull() else text.toLongOrNull()) == null
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input
            val t = input.trim().replace(',', '.')
            when {
                t.isEmpty() -> onChange(JsonNull)
                field.isFloat -> t.toDoubleOrNull()?.let { onChange(JsonPrimitive(it)) }
                else -> t.toLongOrNull()?.let { onChange(JsonPrimitive(it)) }
            }
        },
        label = { Text(field.displayLabel) },
        supportingText = textSlot(if (invalid) "Número inválido" else field.helpText),
        isError = invalid,
        suffix = textSlot(field.unit),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (field.isFloat) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Listas sem opções fixas (tags, categorias dinâmicas…): valores separados por vírgulas. */
@Composable
private fun ListField(field: ProviderField, onChange: (JsonElement) -> Unit) {
    val original = field.value as? JsonArray
    val numeric: Boolean = original?.firstOrNull()?.let { (it as? JsonPrimitive)?.isString == false }
        ?: (field.type.equals("number", true) || field.type.equals("select", true))
    var text by remember(field.name) { mutableStateOf(field.value.asText()) }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input
            val parts = input.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            val elements = if (numeric) parts.mapNotNull { p -> p.toLongOrNull()?.let { JsonPrimitive(it) } }
            else parts.map { JsonPrimitive(it) }
            onChange(JsonArray(elements))
        },
        label = { Text(field.displayLabel) },
        supportingText = {
            Text(listOfNotNull(field.helpText?.takeIf { it.isNotBlank() }, "Separa os valores por vírgulas.").joinToString(" "))
        },
        singleLine = false,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SingleSelectField(field: ProviderField, onChange: (JsonElement) -> Unit) {
    val current = field.value.asText()
    val options = field.selectOptions.sortedBy { it.order }
    val selected = options.firstOrNull { it.value.asText() == current }
    SelectBox(
        label = field.displayLabel,
        selectedText = selected?.name ?: current.ifBlank { "—" },
        help = selected?.hint?.takeIf { it.isNotBlank() } ?: field.helpText,
        options = options.map { it.name to it.hint },
        onSelect = { i -> onChange(options[i].value) },
    )
}

@Composable
fun SelectBox(
    label: String,
    selectedText: String,
    help: String?,
    options: List<Pair<String, String?>>,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Box {
            OutlinedButton(onClick = { open = true }, enabled = options.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(selectedText, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ArrowDropDown, null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEachIndexed { i, (name, hint) ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(name)
                                if (!hint.isNullOrBlank()) {
                                    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        },
                        onClick = { open = false; onSelect(i) },
                    )
                }
            }
        }
        if (!help.isNullOrBlank()) {
            Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
        }
    }
}

@Composable
private fun MultiSelectField(field: ProviderField, onChange: (JsonElement) -> Unit) {
    val selected = (field.value as? JsonArray).orEmpty().map { it.asText() }.toSet()
    val options = field.selectOptions.sortedBy { it.order }
    fun toggle(option: SelectOption) {
        val key = option.value.asText()
        val newKeys = if (key in selected) selected - key else selected + key
        onChange(JsonArray(options.filter { it.value.asText() in newKeys }.map { it.value }))
    }
    Column(Modifier.fillMaxWidth()) {
        Text(field.displayLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        OutlinedCard(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(vertical = 4.dp)) {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().clickable { toggle(option) }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = option.value.asText() in selected, onCheckedChange = { toggle(option) })
                        Text(option.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (!field.helpText.isNullOrBlank()) {
            Text(field.helpText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
        }
    }
}

@Composable
private fun InfoBlock(field: ProviderField) {
    val text = listOfNotNull(field.label, field.helpText, field.value.asText().takeIf { it.isNotBlank() })
        .filter { it.isNotBlank() }
        .joinToString("\n")
    if (text.isBlank()) return
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp)) {
            Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun ReadOnlyField(field: ProviderField) {
    OutlinedTextField(
        value = if (field.isSecret) "••••••" else field.value.asText(),
        onValueChange = {},
        readOnly = true,
        enabled = false,
        label = { Text(field.displayLabel) },
        supportingText = { Text("Este campo só pode ser configurado na interface web.") },
        modifier = Modifier.fillMaxWidth(),
    )
}
