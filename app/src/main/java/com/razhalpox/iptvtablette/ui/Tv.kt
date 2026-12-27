package com.razhalpox.iptvtablette.ui

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// ======================= Mode TV (boîtier + télécommande) =======================

/** Vrai sur un boîtier TV (Formuler…) : navigation à la télécommande, pas d'écran tactile. */
val LocalIsTv = staticCompositionLocalOf { false }

fun isTvDevice(context: Context): Boolean {
    val pm = context.packageManager
    val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
}

/** Largeur « logique » de l'interface : la même que sur la tablette, pour garder les proportions sur la télé. */
private const val TV_WIDTH_DP = 1280f

/**
 * Sur un boîtier TV : met l'interface à l'échelle de la télé et remplace l'effet d'appui par un contour
 * cyan bien visible autour de l'élément sélectionné à la télécommande. Sur la tablette : ne change rien.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
fun TvAdaptation(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val isTv = remember { isTvDevice(context) }
    if (!isTv) {
        content()
        return
    }
    val cfg = LocalConfiguration.current
    val d = LocalDensity.current
    val widthPx = cfg.screenWidthDp * d.density
    val tvDensity = Density(density = widthPx / TV_WIDTH_DP, fontScale = d.fontScale)
    CompositionLocalProvider(
        LocalIsTv provides true,
        LocalDensity provides tvDensity,
        LocalIndication provides TvFocusIndication,
        // Boutons Material : le contour lumineux (focusRing) montre la sélection ; le voile reste léger
        // pour que le texte du bouton reste lisible (un voile fort rendait « Installer » illisible)
        androidx.compose.material3.LocalRippleConfiguration provides androidx.compose.material3.RippleConfiguration(
            color = Color.White,
            rippleAlpha = androidx.compose.material.ripple.RippleAlpha(
                draggedAlpha = 0.16f, focusedAlpha = 0.06f, hoveredAlpha = 0.12f, pressedAlpha = 0.26f,
            ),
        ),
    ) {
        androidx.compose.ui.platform.InterceptPlatformTextInput(KeyboardOnOk, content)
    }
}

/** Effet visuel des éléments cliquables en mode TV : voile clair + contour cyan quand ils ont le focus. */
object TvFocusIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = TvFocusNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0x7f0c05
}

private class TvFocusNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private var focused = 0
    private var pressed = 0

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { i ->
                when (i) {
                    is FocusInteraction.Focus -> focused++
                    is FocusInteraction.Unfocus -> focused = (focused - 1).coerceAtLeast(0)
                    is PressInteraction.Press -> pressed++
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = (pressed - 1).coerceAtLeast(0)
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (focused > 0) drawFocusRing(this, 12.dp)
        if (pressed > 0) drawRect(Color.White.copy(alpha = 0.14f))
    }
}

/** [expand] : distance entre l'élément et son contour (champs de texte : pour ne pas barrer leur étiquette). */
private fun drawFocusRing(scope: ContentDrawScope, corner: Dp, fill: Boolean = true, expand: Dp = 0.dp) = with(scope) {
    val w = 3.5.dp.toPx()
    val x = expand.toPx()
    val size = Size(size.width + 2 * x, size.height + 2 * x)
    // jamais plus arrondi que la forme elle-même (une pastille = demi-hauteur)
    val c = minOf(corner.toPx(), size.height / 2f, size.width / 2f)
    if (fill) drawRoundRect(Color.White.copy(alpha = 0.14f), cornerRadius = CornerRadius(c, c))
    // halo autour du contour : on repère la sélection d'un coup d'œil, même de loin
    for (i in 1..3) {
        val g = w + i * 2.5.dp.toPx()
        drawRoundRect(
            color = AccentBright.copy(alpha = 0.22f / i),
            topLeft = Offset(-x - g / 2 + w / 2, -x - g / 2 + w / 2),
            size = Size(size.width + g - w, size.height + g - w),
            cornerRadius = CornerRadius(c + g / 2, c + g / 2),
            style = Stroke(2.5.dp.toPx()),
        )
    }
    drawRoundRect(
        color = AccentBright,
        topLeft = Offset(-x + w / 2, -x + w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(c, c),
        style = Stroke(w),
    )
}

/**
 * Contour de focus pour les composants Material (boutons, icônes) qui n'utilisent pas l'effet ci-dessus.
 * À placer avant le composant : il s'allume quand le composant (ou un enfant) a le focus.
 */
fun Modifier.focusRing(corner: Dp = 24.dp): Modifier = composed {
    if (!LocalIsTv.current) return@composed this // tablette : pas de contour (on touche l'écran)
    var has by remember { mutableStateOf(false) }
    this
        .onFocusEvent { has = it.hasFocus }
        .drawWithContent {
            // Voile derrière le bouton (visible seulement s'il est transparent) : son texte garde tout son contraste
            if (has) {
                val c = minOf(corner.toPx(), size.height / 2f, size.width / 2f)
                drawRoundRect(Color.White.copy(alpha = 0.16f), cornerRadius = CornerRadius(c, c))
            }
            drawContent()
            if (has) drawFocusRing(this, corner, fill = false)
        }
}

// ---------- Zones de texte : clavier seulement sur OK ----------

private val OK_KEYS = setOf(
    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
    android.view.KeyEvent.KEYCODE_ENTER,
    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
)

private val ARROWS = mapOf(
    android.view.KeyEvent.KEYCODE_DPAD_UP to androidx.compose.ui.focus.FocusDirection.Up,
    android.view.KeyEvent.KEYCODE_DPAD_DOWN to androidx.compose.ui.focus.FocusDirection.Down,
    android.view.KeyEvent.KEYCODE_DPAD_LEFT to androidx.compose.ui.focus.FocusDirection.Left,
    android.view.KeyEvent.KEYCODE_DPAD_RIGHT to androidx.compose.ui.focus.FocusDirection.Right,
)

/**
 * Fenêtre ouverte par un appui long sur OK : la touche est encore enfoncée quand la fenêtre s'affiche, et la télécommande
 * continue d'envoyer des « OK ». Sans ceci, la fin de cet appui choisissait la première ligne : chaîne ajoutée aux
 * favoris, reprise oubliée… OK ne compte donc qu'à partir d'un nouvel appui.
 */
fun Modifier.ignoreHeldOk(): Modifier = composed {
    if (!LocalIsTv.current) return@composed this
    val fresh = remember { booleanArrayOf(false) }
    onPreviewKeyEvent { e ->
        val k = e.nativeKeyEvent
        if (fresh[0] || k.keyCode !in OK_KEYS) return@onPreviewKeyEvent false
        fresh[0] = k.action == android.view.KeyEvent.ACTION_DOWN && k.repeatCount == 0
        !fresh[0]
    }
}

/** Appui en cours sur OK. */
private class OkPress {
    var timer: kotlinx.coroutines.Job? = null
    var long = false
}

/**
 * Élément avec un menu sur appui long, à la télécommande (à placer juste avant [combinedClickable][androidx.compose.foundation.combinedClickable],
 * qui garde le toucher). Le relâchement de la touche arrive au menu qui vient de s'ouvrir, pas à l'élément : Compose
 * croyait alors la touche toujours enfoncée, et l'appui suivant ne faisait rien.
 */
fun Modifier.okPress(onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier = composed {
    if (!LocalIsTv.current || onLongClick == null) return@composed this
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val delayMs = androidx.compose.ui.platform.LocalViewConfiguration.current.longPressTimeoutMillis
    val click by androidx.compose.runtime.rememberUpdatedState(onClick)
    val longClick by androidx.compose.runtime.rememberUpdatedState(onLongClick)
    val press = remember { OkPress() }
    var held by remember { mutableStateOf(false) }
    fun release() { press.timer?.cancel(); press.timer = null; held = false }
    this
        .onFocusChanged { if (!it.hasFocus) release() }
        .drawWithContent {
            drawContent()
            if (held) drawRect(Color.White.copy(alpha = 0.14f)) // le même voile que les autres éléments pendant l'appui
        }
        .onPreviewKeyEvent { e ->
            val k = e.nativeKeyEvent
            if (k.keyCode !in OK_KEYS) return@onPreviewKeyEvent false
            if (k.action == android.view.KeyEvent.ACTION_DOWN) {
                // (certaines télécommandes répètent l'appui sans le numéroter : on ne repart pas de zéro à chaque fois)
                if (k.repeatCount == 0 && (press.timer == null || press.long)) {
                    release()
                    press.long = false
                    held = true
                    press.timer = scope.launch {
                        kotlinx.coroutines.delay(delayMs)
                        press.long = true
                        held = false
                        longClick()
                    }
                }
            } else {
                // Relâché sans avoir été enfoncé ici : c'est la fin d'un appui commencé sur un autre écran
                val here = press.timer != null
                release()
                if (here && !press.long) click()
            }
            true
        }
}

/** Vrai quand on a appuyé sur OK dans un champ de texte : on est en train d'y écrire. */
private val typing = mutableStateOf(false)

/**
 * Boîtier TV : Android ouvre le clavier dès qu'un champ de texte est sélectionné. Il s'ouvrait donc rien qu'en passant
 * dessus, et le OK suivant tapait une lettre. Ici, le champ attend qu'on appuie sur OK.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private val KeyboardOnOk = androidx.compose.ui.platform.PlatformTextInputInterceptor { request, next ->
    kotlinx.coroutines.delay(50) // le temps que le champ qu'on quitte rende la main
    androidx.compose.runtime.snapshotFlow { typing.value }.first { it }
    next.startInputMethod(request)
}

/** Sur boîtier TV : la touche « Suivant » du clavier passe au champ suivant (adresse → identifiant → mot de passe…). */
@Composable
fun androidx.compose.foundation.text.KeyboardOptions.tvKeyboard(): androidx.compose.foundation.text.KeyboardOptions =
    if (LocalIsTv.current && imeAction == androidx.compose.ui.text.input.ImeAction.Default) copy(imeAction = androidx.compose.ui.text.input.ImeAction.Next) else this

/**
 * Zone de texte : quand le clavier s'ouvre, l'écran défile pour garder le champ bien visible au-dessus du clavier.
 * Sur boîtier TV, en plus : le champ peut être survolé à la télécommande sans ouvrir le clavier ;
 * le clavier s'ouvre quand on appuie sur OK. [openNow] : on vient d'appuyer sur une loupe, il s'ouvre dès la première sélection.
 * [onDown] : où mène ▼ (par défaut, sur ce qui est juste en dessous).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.okShowsKeyboard(openNow: Boolean = false, onDown: (() -> Unit)? = null): Modifier = composed {
    val isTv = LocalIsTv.current
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val density = LocalDensity.current
    val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var focused by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) } // OK a été appuyé dans ce champ
    var okDown by remember { mutableStateOf(false) }
    val opening = remember { booleanArrayOf(openNow && isTv) }
    // Fenêtre fermée pendant la saisie : le prochain champ attendra lui aussi un OK
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (armed) typing.value = false } }
    val imeVisible = WindowInsets.isImeVisible
    // Lu dans la gestion des touches : le clavier est-il ouvert en ce moment ?
    val keyboardOpen by androidx.compose.runtime.rememberUpdatedState(imeVisible)
    // Fenêtre (code parental, nom de groupe…) : Android la place lui-même au-dessus du clavier. Demander encore de la
    // place sous le champ décalait son contenu, et le haut de la fenêtre était coupé.
    val inDialog = androidx.compose.ui.platform.LocalView.current.parent is androidx.compose.ui.window.DialogWindowProvider
    androidx.compose.runtime.LaunchedEffect(focused, imeVisible, armed) {
        if (!inDialog && focused && (imeVisible || armed)) {
            kotlinx.coroutines.delay(250) // le temps que le clavier finisse de s'ouvrir
            // On demande à voir le champ ET la place en dessous : il remonte ainsi au-dessus du clavier
            val below = with(density) { (if (isTv) 340.dp else 140.dp).toPx() }
            try {
                requester.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, size.width.toFloat(), size.height + below))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
    val base = this
        .bringIntoViewRequester(requester)
        .onSizeChanged { size = it }
        .onFocusChanged { s ->
            focused = s.hasFocus || s.isFocused
            if (focused && opening[0]) {
                opening[0] = false
                armed = true
                typing.value = true
            }
            if (!focused) {
                if (armed) { armed = false; typing.value = false }
                okDown = false
            }
        }
    if (!isTv) return@composed base
    base
        // survol à la télécommande : contour bien visible autour du champ (sans le remplir, pour garder le texte lisible)
        .drawWithContent {
            drawContent()
            if (focused) drawFocusRing(this, 10.dp, fill = false, expand = 5.dp)
        }
        .onPreviewKeyEvent { e ->
        val code = e.nativeKeyEvent.keyCode
        when {
            // Au relâchement de OK (dès l'appui, le clavier recevrait la fin de ce même appui)
            code in OK_KEYS -> {
                if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) {
                    okDown = true
                } else if (okDown) {
                    okDown = false
                    if (armed) kb?.show() // refermé avec Retour : on le rouvre
                    armed = true
                    typing.value = true
                }
                true
            }
            // Flèches : on change de champ nous-mêmes. Certaines télécommandes (Xiaomi, Bluetooth) se
            // déclarent comme un clavier : la zone de texte prenait alors ces flèches pour déplacer le
            // curseur, et on restait bloqué dans le champ. Gauche / droite ne servent au curseur que
            // pendant la saisie (clavier ouvert).
            code in ARROWS -> {
                val sideways = code == android.view.KeyEvent.KEYCODE_DPAD_LEFT || code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                if (sideways && armed && keyboardOpen) return@onPreviewKeyEvent false
                if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) {
                    if (code == android.view.KeyEvent.KEYCODE_DPAD_DOWN && onDown != null) onDown() else focusManager.moveFocus(ARROWS.getValue(code))
                }
                true
            }
            else -> false
        }
    }
}

// ---------- Où va la sélection de la télécommande ----------

/** Demande la sélection, en réessayant un court instant si l'élément n'est pas encore à l'écran (liste, fenêtre…). */
suspend fun androidx.compose.ui.focus.FocusRequester.requestWhenReady(tries: Int = 14): Boolean {
    repeat(tries) {
        kotlinx.coroutines.delay(70)
        try {
            requestFocus()
            return true
        } catch (_: IllegalStateException) {
            // pas encore affiché : nouvel essai
        }
    }
    return false
}

/** Demande la sélection tout de suite. Faux si l'élément n'est pas affiché. */
fun androidx.compose.ui.focus.FocusRequester.tryFocus(): Boolean = try { requestFocus() } catch (_: IllegalStateException) { false }

/**
 * Télécommande : la flèche [keyCode] mène à [target] s'il est affiché, et non à l'élément que Compose juge le plus proche
 * (◀ sur le premier tri partait sur l'affiche du dessous, pas sur les catégories).
 */
fun Modifier.arrowTo(keyCode: Int, target: androidx.compose.ui.focus.FocusRequester): Modifier = onPreviewKeyEvent { e ->
    e.nativeKeyEvent.keyCode == keyCode && e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN && target.tryFocus()
}

/**
 * Panneau posé par-dessus l'écran (épisodes, liste des chaînes) : les flèches y restent. Sans ça, ▲ en haut du
 * panneau partait sur un bouton caché derrière. On le quitte avec Retour.
 */
fun Modifier.keepFocus(): Modifier = this
    .focusProperties { onExit = { cancelFocusChange() } }
    .focusGroup()

/** Sur boîtier TV : cet élément reçoit la sélection dès qu'il apparaît (bouton principal d'une fenêtre, première affiche…). */
fun Modifier.initialFocus(enabled: Boolean = true): Modifier = composed {
    if (!LocalIsTv.current || !enabled) return@composed this
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { requester.requestWhenReady() }
    this.focusRequester(requester)
}

/**
 * Sur boîtier TV : au retour d'une fiche ou du lecteur, la sélection revient sur l'élément qu'on avait ouvert
 * ([id], donné à [AppViewModel.navigate]) au lieu de repartir du menu de gauche.
 */
fun Modifier.returnFocus(vm: AppViewModel, id: String): Modifier = composed {
    if (!LocalIsTv.current || vm.returnTo != id) return@composed this
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        requester.requestWhenReady()
        vm.returnTo = null
    }
    this.focusRequester(requester)
}

/**
 * Sur boîtier TV : sélection de départ d'une fiche, sur son bouton principal ([main]) dès que la page est prête.
 * En revenant d'une page ouverte depuis cette fiche, c'est l'élément ouvert qui reprend la sélection
 * ([returnFocus]) ; le bouton principal prend le relais s'il n'est plus là.
 */
@Composable
fun ScreenFocus(vm: AppViewModel, main: androidx.compose.ui.focus.FocusRequester, ready: Boolean = true) {
    if (!LocalIsTv.current) return
    androidx.compose.runtime.LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        if (vm.returnTo != null) {
            kotlinx.coroutines.delay(1500)
            if (vm.returnTo == null) return@LaunchedEffect // retrouvé
            vm.returnTo = null
        }
        main.requestWhenReady()
    }
}

/**
 * Sur boîtier TV : quand on valide une rubrique du menu (OK), la sélection passe dans le contenu de l'écran,
 * sur l'élément tenu par [requester] (rubrique des réglages, catégorie en cours, bouton Lecture…).
 * Une seule fois par validation : en revenant d'une fiche, c'est [returnFocus] qui replace la sélection.
 */
@Composable
fun FocusContentOnOk(vm: AppViewModel, requester: androidx.compose.ui.focus.FocusRequester) {
    val isTv = LocalIsTv.current
    androidx.compose.runtime.LaunchedEffect(vm.focusContent) {
        if (!isTv || vm.focusContent == vm.focusContentDone) return@LaunchedEffect
        vm.focusContentDone = vm.focusContent
        requester.requestWhenReady()
    }
}

/**
 * Texte long dans une fenêtre : il défile au doigt, et à la télécommande avec ▲▼ (arrivé au bout, la sélection
 * passe aux boutons). Avant, la fin du texte restait cachée.
 */
@Composable
fun ScrollText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    lineHeight: androidx.compose.ui.unit.TextUnit = 22.sp,
    color: Color = Color(0xFFDDE3EA),
    maxHeight: Dp = 340.dp,
) {
    val state = androidx.compose.foundation.rememberScrollState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { 110.dp.toPx() }
    // Sélectionnable à la télécommande seulement s'il y a quelque chose à faire défiler
    val scrollable = LocalIsTv.current && state.maxValue in 1 until Int.MAX_VALUE
    androidx.compose.material3.Text(
        text, fontSize = fontSize, lineHeight = lineHeight, color = color,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .then(
                if (!scrollable) Modifier else Modifier
                    .onPreviewKeyEvent { e ->
                        val delta = when (e.nativeKeyEvent.keyCode) {
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> if (state.value < state.maxValue) stepPx else 0f
                            android.view.KeyEvent.KEYCODE_DPAD_UP -> if (state.value > 0) -stepPx else 0f
                            else -> 0f
                        }
                        if (delta == 0f) return@onPreviewKeyEvent false
                        if (e.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) scope.launch { state.scrollBy(delta) }
                        true
                    }
                    .focusRing(8.dp)
                    .focusable()
            )
            .verticalScroll(state),
    )
}

/**
 * Faux au premier affichage d'une rubrique, vrai une image plus tard (et, sur boîtier TV, après le
 * glissement du menu) : la rubrique s'ouvre aussitôt, puis la longue liste (chaînes, affiches) se
 * remplit, au lieu de tout calculer d'un bloc avant que rien ne bouge.
 */
@Composable
fun rememberContentReady(): Boolean {
    val isTv = LocalIsTv.current
    var ready by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        if (isTv) kotlinx.coroutines.delay(170)
        ready = true
    }
    return ready
}
