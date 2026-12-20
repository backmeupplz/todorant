package com.todorant.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.todorant.App
import com.todorant.BuildConfig
import com.todorant.Feedback
import com.todorant.R
import com.todorant.data.Settings
import com.todorant.t
import com.todorant.ui.screens.AddMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import kotlin.random.Random

/** One alert or action sheet. Buttons run after the dialog closes. */
class DialogSpec(
    val title: String?,
    val message: String?,
    val buttons: List<Pair<String, () -> Unit>>,
    val destructive: Set<Int> = emptySet(),
    /** RN's Android alerts can't be dismissed without a button; action sheets can */
    val cancelable: Boolean = false,
    /** native-base ActionSheet: a bottom sheet with a list of options */
    val sheet: Boolean = false,
)

suspend fun <T> io(block: () -> T) = withContext(Dispatchers.IO) { block() }

/** Alerts, action sheets and toasts — Alert.alert / ActionSheet / Toast from the RN app */
object Ui {
    /** Native (time picker) dialogs follow the in-app color mode, not the activity theme that follows the system */
    val dialogTheme get() = if (Settings.isDark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert

    val dialogs = mutableStateListOf<DialogSpec>()

    fun launch(block: suspend CoroutineScope.() -> Unit) = App.scope.launch(Dispatchers.Main, block = block)

    private fun show(spec: DialogSpec) = App.scope.launch(Dispatchers.Main) { dialogs.add(spec) }

    fun alert(title: String?, message: String?, buttons: List<Pair<String, () -> Unit>> = listOf(t("ok") to {})) =
        show(DialogSpec(title, message, buttons))

    fun message(title: String, message: String, ok: () -> Unit = {}) = alert(title, message, listOf(t("ok") to ok))

    fun error(e: Throwable) = error(e.message ?: "$e")

    /** Launches [block] on the main thread; a failure shows up as an error alert */
    fun attempt(finally: () -> Unit = {}, block: suspend CoroutineScope.() -> Unit) =
        launch { try { block() } catch (e: Exception) { error(e) } finally { finally() } }

    fun error(error: String, confirmText: String? = null, confirm: (() -> Unit)? = null) = alert(
        t("error"), error,
        if (confirmText != null && confirm != null) listOf(confirmText to confirm, t("ok") to {}) else listOf(t("ok") to {})
    ).also { RatingPrompt.errored = true }

    fun confirm(message: String, confirmText: String, title: String? = null, destructive: Boolean = false, onConfirm: () -> Unit) =
        show(DialogSpec(title ?: t("pleaseConfirm"), message, listOf(t("cancel") to {}, confirmText to onConfirm), if (destructive) setOf(1) else emptySet()))

    /** Options plus a cancel button; [onPick] gets the option index */
    fun actionSheet(title: String?, options: List<String>, destructive: Set<Int> = emptySet(), onPick: (Int) -> Unit) = show(
        DialogSpec(
            title?.ifEmpty { null }, null,
            options.mapIndexed { i, o -> o to { onPick(i) } } + (t("cancel") to {}), destructive, cancelable = true, sheet = true
        )
    )

    fun toast(text: String, long: Boolean = false) = App.scope.launch(Dispatchers.Main) {
        Toast.makeText(App.context, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    fun support() = alert(
        t("supportLabel"), t("supportText"),
        listOf(
            t("cancel") to {},
            Feedback.ADDRESS to { sendFeedback() },
            "@borodutch" to { openUrl("https://t.me/borodutch") },
        )
    )

    /** The mail app with the feedback email filled in; with none, the address and details go on the clipboard and a toast says so */
    fun sendFeedback() {
        val mail = Feedback.mail(
            "Android", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toString(), "Android ${android.os.Build.VERSION.RELEASE}",
            // The model, never the name the person gave the device
            "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}", com.todorant.I18n.current(),
        )
        val send = android.content.Intent(android.content.Intent.ACTION_SENDTO, Uri.parse(mail.url))
            .putExtra(android.content.Intent.EXTRA_SUBJECT, mail.subject)
            .putExtra(android.content.Intent.EXTRA_TEXT, mail.body)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            App.context.startActivity(send)
        } catch (_: android.content.ActivityNotFoundException) {
            copy(mail.text, t("feedbackCopied"), long = true)
        }
    }

    fun info(message: String) = alert(t("infoTitle"), t(message), listOf(t("supportLabel") to { support() }, t("ok") to {}))

    fun openUrl(url: String) = runCatching {
        App.context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copy(text: String, toast: String = "\"$text\" ${t("copied")}", long: Boolean = false) {
        val clipboard = App.context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
        toast(toast, long)
    }

    fun paste(): String {
        val clipboard = App.context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        return clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(App.context)?.toString() ?: ""
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogHost() {
    val spec = Ui.dialogs.firstOrNull() ?: return
    fun close(action: () -> Unit) { Ui.dialogs.remove(spec); action() }
    // Dialogs and sheets are windows of their own, which reset LocalDensity: bring Settings → Text size along
    val density = LocalDensity.current
    @Composable fun scaled(content: @Composable () -> Unit) = CompositionLocalProvider(LocalDensity provides density, content = content)
    if (spec.sheet) {
        ModalBottomSheet(
            onDismissRequest = { Ui.dialogs.remove(spec) }, containerColor = Colors.cardBackground,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) { scaled {
            // Scrolls: the language list is taller than small phones
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
                spec.title?.let { Text(it, color = Colors.placeholder, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
                spec.buttons.forEachIndexed { i, (label, action) ->
                    Text(
                        label, color = if (i in spec.destructive) Colors.destruct else Colors.text, fontSize = 17.sp,
                        modifier = Modifier.fillMaxWidth().clickable { close(action) }.padding(horizontal = 24.dp, vertical = 14.dp),
                    )
                }
            }
        } }
        return
    }
    AlertDialog(
        onDismissRequest = { if (spec.cancelable) Ui.dialogs.remove(spec) },
        containerColor = Colors.cardBackground,
        title = spec.title?.let { { scaled { Text(it, color = Colors.text) } } },
        text = spec.message?.let { { scaled { Text(it, color = Colors.text, modifier = Modifier.verticalScroll(rememberScrollState())) } } },
        confirmButton = {
            val buttons = @Composable {
                spec.buttons.forEachIndexed { i, (label, action) ->
                    TextButton(onClick = { close(action) }) {
                        Text(label, color = if (i in spec.destructive) Colors.destruct else Colors.primary)
                    }
                }
            }
            scaled {
                if (spec.buttons.size <= 2) buttons()
                else {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        buttons()
                    }
                }
            }
        },
    )
}

/** All app routes. Tabs: current, planning, delegation, settings. */
object Route {
    const val CURRENT = "current"
    const val PLANNING = "planning"
    const val DELEGATION = "delegation"
    const val SETTINGS = "settings"
    val tabs = listOf(CURRENT, PLANNING, DELEGATION, SETTINGS)

    const val ADD = "add?date={date}&text={text}"
    const val EDIT = "edit/{id}"
    const val BREAKDOWN = "breakdown/{id}"
    const val LOGIN = "login?wall={wall}"
    const val TERMS = "terms"
    const val PRIVACY = "privacy"
    const val TELEGRAM = "telegram"
    const val HERO = "hero"
    const val RULES = "rules"
    const val SOCKETS = "sockets"
    const val DATA = "data"
    const val TAGS = "tags"
    const val ADD_EPIC = "addEpic/{id}"
    const val CHANGE_TEXT = "changeText/{id}"
    const val SECURITY = "security"
    const val DELEGATORS = "delegators"
    const val DELEGATES = "delegates"

    private fun enc(s: String?) = Uri.encode(s ?: "")
    fun add(date: String? = null, text: String? = null) = "add?date=${enc(date)}&text=${enc(text)}"
    fun edit(id: String) = "edit/$id"
    fun breakdown(id: String) = "breakdown/$id"
    fun login(wall: Boolean = false) = "login?wall=$wall"
    fun addEpic(id: String) = "addEpic/$id"
    fun changeText(id: String) = "changeText/$id"
}

/** The add, edit or breakdown screen: [Nav] keeps it outside the NavHost, so its forms survive moving between full screen
 * and the side column when a foldable folds or a window is resized. Equal ones are the same screen; [serial] tells reopened
 * ones apart. */
data class Editor(val mode: AddMode, val id: String? = null, val date: String? = null, val text: String? = null) {
    val serial = next++

    private companion object { var next = 0 }
}

/** The editor a route string ([Route.add], [Route.edit], [Route.breakdown]) opens, or null for any other route */
fun editorFor(route: String): Editor? {
    val path = route.substringBefore('?')
    val args = route.substringAfter('?', "").split('&').filter { '=' in it }
        .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8").ifEmpty { null } }
    return when {
        path == "add" -> Editor(AddMode.add, date = args["date"], text = args["text"])
        path.startsWith("edit/") -> Editor(AddMode.edit, path.removePrefix("edit/"))
        path.startsWith("breakdown/") -> Editor(AddMode.breakdown, path.removePrefix("breakdown/"))
        else -> null
    }
}

object Nav {
    var controller: NavHostController? = null

    /** The open editor, shown above the tabs or, on a wide window, as a column next to them ([editorInline]) */
    var editor by mutableStateOf<Editor?>(null)
        private set
    var editorInline = false

    /** Set by the open editor: closes it like its back button (asking about unsaved changes), then opens the next one */
    var requestClose: ((next: Editor) -> Unit)? = null

    /** Closes the editor, opening [next] in its place */
    fun closeEditor(next: Editor? = null) {
        editor = next
    }

    /** [onlyIf] is evaluated right before navigating */
    fun go(route: String, onlyIf: () -> Boolean = { true }) = App.scope.launch(Dispatchers.Main) {
        val c = controller ?: return@launch
        if (!onlyIf()) return@launch
        val next = editorFor(route)
        if (next != null) {
            val open = editor
            // One editor at a time: another one replaces it once it's closed like its back button would
            if (open == null) editor = next else if (open != next) requestClose?.invoke(next) ?: closeEditor(next)
            return@launch
        }
        if (route in Route.tabs) {
            // Next to the tabs the editor isn't above them, so it stays; the tutorial runs without one
            if (!editorInline || Onboarding.active) editor = null
            // Pushed screens (add, settings pages…) sit above the tabs like RN's root stack: close them first,
            // otherwise they'd be saved into the tab's state and come back with it
            while (c.currentBackStackEntry?.destination?.route !in Route.tabs && c.previousBackStackEntry != null) c.popBackStack()
            c.navigate(route) {
                popUpTo(c.graph.startDestinationId) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else c.navigate(route)
    }

    fun back() = App.scope.launch(Dispatchers.Main) { controller?.popBackStack() }

    fun currentRoute() = controller?.currentBackStackEntry?.destination?.route
}

/** How the root lays out a window: the tabs as a rail on the side instead of the bottom bar, and the editor as a column
 * of [editorColumn] next to them (zero: above them, full screen) */
data class WindowLayout(val rail: Boolean, val editorColumn: Dp)

/** Medium width and up (600 dp, an unfolded foldable, a tablet, a landscape phone) gets the rail. The editor's column also
 * needs a window that isn't short (a landscape phone's), and stays off during the tutorial, written for the full-screen one.
 * It takes half the window up to 440 dp, so on a book-style foldable held open (Pixel Fold) it starts at the hinge, as long
 * as the list keeps 320 dp: from a portrait 10" tablet up, not a 7" one or a foldable held upright. */
fun windowLayout(width: Dp, height: Dp, onboarding: Boolean): WindowLayout {
    val rail = width >= 600.dp
    val column = minOf(width / 2, 440.dp)
    // The list keeps a small phone's width next to the rail, or a todo's action buttons get squeezed
    val fits = width - 80.dp - column >= 320.dp
    return WindowLayout(rail, if (rail && fits && height >= 480.dp && !onboarding) column else 0.dp)
}

/** Confetti and the "mission passed" overlay */
object Effects {
    var confettiKey by mutableIntStateOf(0)
    var dayCompleteKey by mutableIntStateOf(0)

    /** Shows confetti one time in five, or always with [force] */
    private var confettiStarted = 0L

    fun confetti(force: Boolean = false) {
        if (!force && Random.nextInt(5) != 0) return
        // Ignored while the previous burst is still falling, like RN
        val now = System.currentTimeMillis()
        if (!force && now - confettiStarted < 2000) return
        confettiStarted = now
        App.scope.launch(Dispatchers.Main) { confettiKey++ }
    }

    fun dayComplete() = App.scope.launch(Dispatchers.Main) { dayCompleteKey++ }
}

object Sounds {
    private lateinit var pool: SoundPool
    private val ids = HashMap<Int, Int>()

    fun init(context: Context) {
        pool = SoundPool.Builder().setMaxStreams(2)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build()
        for (res in listOf(R.raw.level_up, R.raw.nice, R.raw.task_done, R.raw.day_complete)) ids[res] = pool.load(context, res, 1)
    }

    private fun play(res: Int) {
        if (!Settings.soundOn && !Settings.endOfDaySoundOn) return
        ids[res]?.let { pool.play(it, 1f, 1f, 1, 0, 1f) }
    }

    fun frogComplete() = play(if (Random.nextInt(10) == 0) R.raw.nice else R.raw.level_up)
    fun taskComplete() = play(R.raw.task_done)
    fun dayComplete() = play(R.raw.day_complete)
}
