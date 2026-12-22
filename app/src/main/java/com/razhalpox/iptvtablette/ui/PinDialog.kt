package com.razhalpox.iptvtablette.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        title = { Text(title) },
        text = {
            Column {
                Text(message, color = TextDim, fontSize = 14.sp)
                OutlinedTextField(
                    modifier = Modifier.okShowsKeyboard(),
                    value = pin,
                    onValueChange = { v ->
                        pin = v.filter { it.isDigit() }.take(4)
                        wrong = false
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = (KeyboardOptions(keyboardType = KeyboardType.NumberPassword)).tvKeyboard(),
                    isError = wrong,
                    label = { Text("Code") },
                )
                if (wrong) Text("Code incorrect.", color = LiveRed, fontSize = 14.sp)
            }
        },
        confirmButton = {
            TextButton(modifier = Modifier.focusRing(100.dp), enabled = pin.length == 4, onClick = { if (!onPin(pin)) { wrong = true; pin = "" } }) { Text("Valider") }
        },
        dismissButton = { TextButton(modifier = Modifier.focusRing(100.dp), onClick = onDismiss) { Text("Annuler") } },
    )
}
