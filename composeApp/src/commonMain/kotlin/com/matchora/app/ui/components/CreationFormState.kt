package com.matchora.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matchora.app.data.*
import com.matchora.app.ui.theme.MColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Publication keys and drafts share one account-scoped record, including after a lost reply. */
@Stable
class CreationFormState(
    private val backend: BackendRepository?,
    private val owner: String?,
    private val store: ListingDraftStore,
    private val scope: CoroutineScope,
    private val onToast: ((String, String) -> Unit)? = null
) {
    val restored = store.restore() ?: apiPayload()
    var fields = restored
    var fieldProvider: (() -> JsonObject)? = null
    var initialFields: JsonObject? = null
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var leaveDialog by mutableStateOf(false)
    var completed = false
    val dirty get() = restored.isNotEmpty() || (fieldProvider?.invoke() ?: fields) != initialFields
    val hasAttempt get() = store.hasPublicationAttempt

    fun save(): Boolean = try {
        fields = fieldProvider?.invoke() ?: fields
        store.save(fields)
        true
    } catch (failure: Exception) {
        error = failure.message ?: "Taslak kaydedilemedi."
        false
    }

    fun requestDismiss(onDismiss: () -> Unit) {
        if (busy) return
        if (dirty && !completed) leaveDialog = true else onDismiss()
    }

    fun confirmDismiss(onDismiss: () -> Unit): Boolean {
        if (busy) return false
        if (dirty && !completed) { requestDismiss(onDismiss); return false }
        return true
    }

    fun discard(onDismiss: () -> Unit) {
        try {
            store.clear()
            completed = true
            leaveDialog = false
            onDismiss()
        } catch (failure: Exception) { error = failure.message ?: "Taslak silinemedi." }
    }

    fun submit(operation: String, payload: JsonObject, onPreview: () -> Unit, onPublished: (String) -> Unit, onDismiss: () -> Unit) {
        if (busy || !save()) return
        val key = try { store.publicationKey(payload) }
        catch (failure: Exception) { error = failure.message ?: "İşlem kaydedilemedi."; return }
        busy = true
        error = null
        scope.launch {
            try {
                val result = if (backend != null) backend.command(operation, payload, key, expectedOwner = owner) else null
                store.clear()
                completed = true
                if (result == null) onPreview() else onPublished(result.s("id"))
                onDismiss()
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                val msg = failure.message ?: "Kaydedilemedi. Taslağın korunuyor; tekrar deneyebilirsin."
                error = msg
                onToast?.invoke(msg, "⚠️")
            }
            finally { busy = false }
        }
    }
}

@Composable
fun rememberCreationForm(kind: String): CreationFormState {
    val backend = LocalBackendRepository.current
    val owner = backend?.userId
    val scope = rememberCoroutineScope()
    val toastNotifier = LocalToastNotifier.current
    return remember(kind, owner, backend) {
        CreationFormState(backend, owner, ListingDraftStore("form:$kind:${owner ?: "preview"}"), scope, toastNotifier)
    }
}

@Composable
fun CreationDraftEffect(form: CreationFormState, readFields: () -> JsonObject) {
    val fields = readFields()
    form.fieldProvider = readFields
    if (form.initialFields == null) form.initialFields = fields
    form.fields = fields
    LaunchedEffect(form, fields) {
        if (form.dirty && !form.completed) { delay(250); form.save() }
    }
    DisposableEffect(form) {
        onDispose { if (form.dirty && !form.completed) form.save() }
    }
}

@Composable
fun CreationFormBody(form: CreationFormState, content: @Composable () -> Unit) {
    Box {
        content()
        if (form.busy) {
            Box(Modifier.matchParentSize().clickable(
                indication = null, interactionSource = remember { MutableInteractionSource() }
            ) {})
            LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = MColors.Brand)
        }
    }
}

@Composable
fun CreationFormNotice(form: CreationFormState) {
    form.error?.let { Text(it, color = MColors.Rose, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }
}

@Composable
fun CreationFormDialogs(form: CreationFormState, onDismiss: () -> Unit) {
    if (form.leaveDialog) AlertDialog(
        onDismissRequest = { form.leaveDialog = false },
        title = { Text("Taslağı saklamak ister misin?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bilgilerine daha sonra kaldığın yerden devam edebilirsin.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                MButton("Taslağı sakla", { if (form.save()) { form.leaveDialog = false; onDismiss() } }, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Check)
                MButton("Düzenlemeye devam et", { form.leaveDialog = false }, isPrimary = false, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { form.discard(onDismiss) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Vazgeç ve sil", color = MColors.Rose, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {},
        dismissButton = null
    )
}

internal inline fun <reified T : Enum<T>> JsonObject.formEnum(key: String, default: T): T =
    runCatching { enumValueOf<T>(s(key)) }.getOrDefault(default)

/** Cost row shown above a submit button: what the action costs and what the user can spend. */
@Composable
fun TokenCostNotice(cost: Int, balance: Int, detail: String, modifier: Modifier = Modifier) {
    val short = balance < cost
    val tone = if (short) MColors.Rose else MColors.BrandDeep
    Surface(
        shape = RoundedCornerShape(14.dp), color = tone.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tone.copy(alpha = 0.28f)), modifier = modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.Toll, null, tint = tone, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("$cost TKN", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MColors.Ink800)
                Text(detail, fontSize = 11.sp, color = MColors.Ink500)
            }
            if (balance != Int.MAX_VALUE) Text(if (short) "Bakiye: $balance TKN" else "Bakiyen: $balance TKN", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tone)
        }
    }
}
