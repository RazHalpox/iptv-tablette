@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.razhalpox.iptvtablette.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.razhalpox.iptvtablette.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razhalpox.iptvtablette.data.PlaylistConfig

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SetupScreen(vm: AppViewModel, editIndex: Int = -1) {
    val existing = vm.playlists.getOrNull(editIndex)
    var xtream by rememberSaveable(editIndex) { mutableStateOf(existing?.isXtream ?: true) }
    var name by rememberSaveable(editIndex) { mutableStateOf(existing?.name ?: "") }
    var server by rememberSaveable(editIndex) { mutableStateOf(existing?.server ?: "") }
    var user by rememberSaveable(editIndex) { mutableStateOf(existing?.user ?: "") }
    var pass by rememberSaveable(editIndex) { mutableStateOf(existing?.pass ?: "") }
    var m3u by rememberSaveable(editIndex) { mutableStateOf(existing?.m3uUrl ?: "") }
    var epg by rememberSaveable(editIndex) { mutableStateOf(existing?.epgUrl ?: "") }
    var ua by rememberSaveable(editIndex) { mutableStateOf(existing?.userAgent ?: "") }
    var showPass by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }

    val busy = vm.loadingMessage != null
    val isTv = LocalIsTv.current
    val canConnect = !busy && if (xtream) server.isNotBlank() && user.isNotBlank() && pass.isNotBlank() else m3u.isNotBlank()

    // Boîtier TV : place libre sous le formulaire, pour que le dernier champ puisse remonter au-dessus du clavier
    val bottomRoom = if (LocalIsTv.current) 360.dp else 32.dp
    // Boîtier TV : on arrive sur le choix du type de playlist, puis on descend de champ en champ
    val typeFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (LocalIsTv.current) androidx.compose.runtime.LaunchedEffect(Unit) { typeFocus.requestWhenReady() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun submit() {
        if (!canConnect) return
        keyboard?.hide()
        vm.connect(
            PlaylistConfig(
                type = if (xtream) "xtream" else "m3u",
                name = name.trim(),
                server = server, user = user, pass = pass, m3uUrl = m3u,
                epgUrl = epg.trim(), userAgent = ua.trim(),
            ),
            editIndex,
        )
    }
    // Touche « OK » du clavier sur le dernier champ : se connecte directement
    val connectOnDone = androidx.compose.foundation.text.KeyboardActions(onDone = { if (canConnect) submit() else keyboard?.hide() })
    // Message d'erreur (en bas du formulaire) : l'écran défile jusqu'à lui
    val errorSpot = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    androidx.compose.runtime.LaunchedEffect(vm.error) {
        if (vm.error != null) { kotlinx.coroutines.delay(150); errorSpot.bringIntoView() }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 32.dp, end = 32.dp, top = 32.dp, bottom = bottomRoom),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.logo_lunar),
                contentDescription = "Lunar TV",
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(340.dp)
                    .align(Alignment.CenterHorizontally),
            )
            Text(
                when {
                    existing != null -> "Modifier la playlist"
                    vm.playlists.isNotEmpty() -> "Ajouter une playlist"
                    else -> "Ajouter ma playlist"
                },
                fontSize = 30.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                "Entre les informations données par ton fournisseur IPTV.",
                color = TextDim, fontSize = 15.sp,
            )
            if (vm.playlists.isEmpty()) {
                var receiving by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { receiving = true }, modifier = Modifier.focusRing(26.dp)) { Text("Tout récupérer depuis un autre appareil", fontSize = 15.sp) }
                Text("Lunar TV est déjà réglée sur ta tablette ou ton téléphone ? Rien à taper ici, un code suffit.", color = TextDim, fontSize = 13.sp, lineHeight = 18.sp)
                if (receiving) ReceiveDialog { receiving = false }
            }
            Spacer(Modifier.height(4.dp))

            ChoiceBar(listOf("Xtream Codes", "Lien M3U"), if (xtream) 0 else 1, { xtream = it == 0 }, focus = typeFocus)

            OutlinedTextField(
                keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, imeAction = ImeAction.Next).tvKeyboard(),
                value = name, onValueChange = { name = it },
                label = { Text("Nom de la playlist (facultatif)") },
                placeholder = { Text("ex. Mon abonnement") },
                singleLine = true,
                modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
            )

            if (xtream) {
                OutlinedTextField(
                    value = server, onValueChange = { server = it },
                    label = { Text("Adresse du serveur") },
                    placeholder = { Text("http://exemple.com:8080") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Next).tvKeyboard(),
                    modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
                )
                OutlinedTextField(
                    // Sans correcteur automatique : il « corrigeait » l'identifiant en un vrai mot
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false, imeAction = ImeAction.Next).tvKeyboard(),
                    value = user, onValueChange = { user = it },
                    label = { Text("Nom d'utilisateur") }, singleLine = true,
                    modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it },
                    label = { Text("Mot de passe") }, singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done).tvKeyboard(),
                    keyboardActions = connectOnDone,
                    // Tactile : l'œil dans le champ. Télécommande : bouton à part (les flèches ne sortent pas d'un champ)
                    trailingIcon = if (isTv) null else {
                        {
                            IconButton(modifier = Modifier.focusRing(100.dp), onClick = { showPass = !showPass }) {
                                Icon(
                                    if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Afficher le mot de passe",
                                )
                            }
                        }
                    },
                    modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
                )
                if (isTv) {
                    TextButton(onClick = { showPass = !showPass }, modifier = Modifier.focusRing(20.dp)) {
                        Icon(if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (showPass) "Masquer le mot de passe" else "Afficher le mot de passe")
                    }
                }
            } else {
                OutlinedTextField(
                    // Lien long affiché sur plusieurs lignes, mais sans retour à la ligne dedans
                    value = m3u, onValueChange = { m3u = it.replace("\n", "").replace("\r", "") }, maxLines = 4,
                    label = { Text("Lien de la playlist M3U") },
                    placeholder = { Text("http://…/get.php?username=…&password=…&type=m3u_plus") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Done).tvKeyboard(),
                    keyboardActions = connectOnDone,
                    modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
                )
                Text(
                    "Astuce : si ton lien contient « get.php?username=…&password=… », l'appli le convertit " +
                        "automatiquement en compte Xtream pour avoir aussi les films, les séries et le guide TV.",
                    color = TextDim, fontSize = 13.sp,
                )
            }

            TextButton(onClick = { advanced = !advanced }, modifier = Modifier.focusRing(20.dp)) {
                Text(if (advanced) "Masquer les options avancées" else "Options avancées")
            }
            if (advanced) {
                OutlinedTextField(
                    value = epg, onValueChange = { epg = it },
                    label = { Text("Lien du guide TV (facultatif)") },
                    placeholder = { Text("Laisse vide pour utiliser celui du fournisseur") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Next).tvKeyboard(),
                    modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
                )
                OutlinedTextField(
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done).tvKeyboard(),
                    value = ua, onValueChange = { ua = it },
                    label = { Text("User-Agent (facultatif)") },
                    placeholder = { Text("À remplir seulement si ton fournisseur l'exige") },
                    singleLine = true,
                    modifier = Modifier.okShowsKeyboard().fillMaxWidth(),
                )
            }

            vm.error?.let {
                Text(
                    it, color = Color.White, fontSize = 15.sp, lineHeight = 21.sp,
                    modifier = Modifier
                        .bringIntoViewRequester(errorSpot)
                        .fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                        .background(LiveRed.copy(alpha = 0.22f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                // Le bouton reste actif pendant la connexion (un bouton grisé perd la sélection, qui sautait
                // alors dans « Nom d'utilisateur ») : un 2e appui pendant le chargement est simplement ignoré
                Button(
                    onClick = { submit() },
                    enabled = canConnect || busy,
                    modifier = Modifier.focusRing(26.dp).height(52.dp),
                ) { Text(if (busy) "Connexion…" else "Se connecter", fontSize = 16.sp) }
                if (vm.stack.size > 1) {
                    OutlinedButton(onClick = { vm.cancelConnect(); vm.error = null; vm.back() }, modifier = Modifier.focusRing(26.dp).height(52.dp)) { Text("Annuler") }
                }
            }
            // Sur sa propre ligne : à côté des boutons, le message était écrasé sur téléphone
            if (busy) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(26.dp), color = Accent)
                    Text(vm.loadingMessage ?: "", color = TextDim, fontSize = 15.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Tes identifiants restent uniquement sur cet appareil.",
                color = Color(0xFF6B7684), fontSize = 12.sp,
            )
        }
    }
}
