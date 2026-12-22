package com.razhalpox.iptvtablette.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.sp

/**
 * Saisie d'un code à 4 chiffres. [onPin] renvoie vrai si le code est accepté
 * (sinon un message d'erreur s'affiche et on peut réessayer).
 */
@Composable
fun PinDialog(
    title: String,
    onDismiss: () -> Unit,
    onPin: (String) -> Boolean,
    message: String = "Entre le code à 4 chiffres.",
) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val field = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { field.requestWhenReady() }
    fun submit() {
        if (pin.length == 4 && !onPin(pin)) {
            wrong = true
            pin = ""
            // Retour dans le champ : « Valider », grisé, ne peut plus garder la sélection de la télécommande
            try { field.requestFocus() } catch (_: IllegalStateException) { }
        }
    }
    NxDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                Text(message, color = TextDim, fontSize = 15.sp, lineHeight = 20.sp)
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth().focusRequester(field).okShowsKeyboard(),
                    value = pin,
                    onValueChange = { v ->
                        pin = v.filter { it.isDigit() }.take(4)
                        wrong = false
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = androidx.compose.ui.text.input.ImeAction.Done).tvKeyboard(),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { submit() }),
                    isError = wrong,
                    label = { Text("Code") },
                )
                if (wrong) Text("Code incorrect.", color = LiveRed, fontSize = 14.sp)
            }
        },
        confirmButton = {
            TextButton(modifier = Modifier.focusRing(100.dp), enabled = pin.length == 4, onClick = { submit() }) { Text("Valider") }
        },
        dismissButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } },
    )
}
