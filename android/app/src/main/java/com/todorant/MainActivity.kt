package com.todorant

import android.app.UiModeManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons as MaterialIcons
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.pointer.pointerInput
import com.todorant.ui.windowLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.todorant.data.AppState
import com.todorant.data.ColorMode
import com.todorant.data.Db
import com.todorant.data.Session
import com.todorant.data.Settings
import com.todorant.data.Todo
import com.todorant.logic.Tags
import com.todorant.logic.Todos
import com.todorant.logic.isolateHashtags
import com.todorant.logic.monthAndYear
import com.todorant.logic.day
import com.todorant.sync.Sync
import com.todorant.sync.Rest
import com.todorant.logic.Account
import com.todorant.ui.Colors
import com.todorant.ui.DialogHost
import com.todorant.ui.EffectsLayer
import com.todorant.ui.Fonts
import com.todorant.ui.LocalTagColors
import com.todorant.ui.Nav
import com.todorant.ui.Onboarding
import com.todorant.ui.OnboardingOverlay
import com.todorant.ui.RatingPrompt
import com.todorant.ui.Route
import com.todorant.ui.Target
import com.todorant.ui.TodorantTheme
import com.todorant.ui.Ui
import com.todorant.ui.dbState
import com.todorant.ui.onboardingTarget
import com.todorant.ui.screens.AddEpicScreen
import com.todorant.ui.screens.AddTodoScreen
import com.todorant.ui.screens.ChangeTextScreen
import com.todorant.ui.screens.CurrentScreen
import com.todorant.ui.screens.DataScreen
import com.todorant.ui.screens.DelegationScreen
import com.todorant.ui.screens.DelegationUsersScreen
import com.todorant.ui.screens.HeroScreen
import com.todorant.ui.screens.LoginScreen
import com.todorant.ui.screens.PlanningScreen
import com.todorant.ui.screens.RulesScreen
import com.todorant.ui.screens.SecurityScreen
import com.todorant.ui.screens.SettingsScreen
import com.todorant.ui.screens.SocketsScreen
import com.todorant.ui.screens.TagsScreen
import com.todorant.ui.screens.TelegramLoginScreen
import com.todorant.ui.screens.WebPageScreen
import com.todorant.ui.screens.rememberTodayTitle
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private var pendingIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recreated activities and launches from Recents carry the old intent; handling it again would e.g. add a todo twice
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) pendingIntent = intent
        // The editor lives in Nav, which outlasts a finished activity: a fresh one starts on the tabs like its NavHost
        if (savedInstanceState == null) Nav.closeEditor()
        setContent {
            Settings.systemDark = isSystemInDarkTheme()
            LaunchedEffect(Settings.isDark) {
                val style = if (Settings.isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            // Android 12+ remembers the app's own night mode, so the next launch screen matches the in-app color mode too
            LaunchedEffect(Settings.colorMode) {
                if (Build.VERSION.SDK_INT >= 31) getSystemService(UiModeManager::class.java).setApplicationNightMode(
                    when (Settings.colorMode) {
                        ColorMode.auto -> UiModeManager.MODE_NIGHT_AUTO
                        ColorMode.dark -> UiModeManager.MODE_NIGHT_YES
                        ColorMode.light -> UiModeManager.MODE_NIGHT_NO
                    }
                )
            }
            TodorantTheme { Root(pendingIntent) { pendingIntent = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingIntent = intent
    }

    override fun onResume() {
        super.onResume()
        // AppState change → globalSync in the RN app
        Sync.reconnect()
        Sync.request()
        RatingPrompt.appOpened()
    }
}

private val tabIcons = mapOf(
    Route.CURRENT to (R.drawable.tab_current to R.drawable.tab_current_active),
    Route.PLANNING to (R.drawable.tab_planning to R.drawable.tab_planning_active),
    Route.DELEGATION to (R.drawable.tab_delegation to R.drawable.tab_delegation_active),
    Route.SETTINGS to (R.drawable.tab_settings to R.drawable.tab_settings_active),
)

@Composable
private fun Root(intent: Intent?, onIntentHandled: () -> Unit) {
    val nav = rememberNavController()
    Nav.controller = nav
    val tagColors = dbState(initial = emptyMap()) { Tags.colorMap() }
    val today = rememberTodayTitle()
    val userId = Session.user?.id
    val planningRequired = dbState(userId, today, initial = false) { Todos.oldCount() > 0 } && !Onboarding.active
    val delegatedToMe = dbState(userId, initial = 0) { Todos.delegated(byMe = false).size }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val onlySettings = Session.loggingOut || Session.isInitialSync
    val tabs = when {
        onlySettings -> listOf(Route.SETTINGS)
        planningRequired -> Route.tabs - Route.CURRENT
        else -> Route.tabs
    }
    LaunchedEffect(intent, route) {
        if (intent != null && route != null) {
            onIntentHandled()
            handleIntent(intent)
        }
    }
    // The in-app language can differ from the system one, so the layout direction follows it, not the system
    val direction = if (I18n.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalTagColors provides tagColors, LocalLayoutDirection provides direction) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Colors.background)) {
            val layout = windowLayout(maxWidth, maxHeight, Onboarding.active)
            // A landscape phone's rail has no room below the tabs; Current's header keeps its Feedback button there
            val railFeedback = maxHeight >= 480.dp
            val editor = Nav.editor
            val inline = editor != null && layout.editorColumn > 0.dp
            SideEffect { Nav.editorInline = layout.editorColumn > 0.dp }
            // Switching tabs closes the full-screen editor, so a hidden tab under it waits for it to close
            val editorAbove = editor != null && !inline
            LaunchedEffect(route, tabs, editorAbove) {
                // Checked when it runs: a link opened at launch may already have pushed a screen above the hidden tab
                // and again when it navigates: an editor a link opened in the meantime stays
                if (route in Route.tabs && route !in tabs && !editorAbove) {
                    Nav.go(tabs.first()) { Nav.currentRoute() == route && (Nav.editor == null || Nav.editorInline) }
                }
            }
            val tabBar = route in Route.tabs
            // Under the full-screen editor the tabs are out of reach for TalkBack and keyboard focus too
            val hidden = if (editorAbove) Modifier.clearAndSetSemantics {}.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup() else Modifier
            Row(Modifier.fillMaxSize().padding(end = if (inline) layout.editorColumn else 0.dp).then(hidden)) {
                if (layout.rail && tabBar) {
                    Rail(tabs, route, delegatedToMe > 0, feedback = railFeedback)
                    VerticalDivider(thickness = 0.5.dp, color = Colors.border)
                }
                Column(Modifier.weight(1f)) {
                    // Wide windows keep the screens to a readable column; without the bottom bar the tabs clear the navigation bar
                    val insets = if (layout.rail && tabBar) {
                        // The column covers the end edge when it shows
                        val sides = if (inline) WindowInsetsSides.Bottom else WindowInsetsSides.End + WindowInsetsSides.Bottom
                        Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(sides))
                    } else Modifier
                    Box(Modifier.weight(1f).fillMaxWidth().then(insets), Alignment.TopCenter) {
                        NavHost(nav, Route.CURRENT, Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                            composable(Route.CURRENT) { CurrentScreen() }
                            composable(Route.PLANNING) { PlanningScreen() }
                            composable(Route.DELEGATION) { DelegationScreen() }
                            composable(Route.SETTINGS) { SettingsScreen() }
                            composable(Route.LOGIN, listOf(navArgument("wall") { type = NavType.BoolType; defaultValue = false })) {
                                LoginScreen(it.arguments?.getBoolean("wall") == true)
                            }
                            composable(Route.TERMS) { WebPageScreen(t("termsOfUse"), "https://todorant.com/terms") }
                            composable(Route.PRIVACY) { WebPageScreen(t("privacyPolicy"), "https://todorant.com/privacy") }
                            composable(Route.TELEGRAM) { TelegramLoginScreen() }
                            composable(Route.HERO) { HeroScreen() }
                            composable(Route.RULES) { RulesScreen() }
                            composable(Route.SOCKETS) { SocketsScreen() }
                            composable(Route.DATA) { DataScreen() }
                            composable(Route.TAGS) { TagsScreen() }
                            composable(Route.ADD_EPIC) { AddEpicScreen(it.arguments?.getString("id")!!) }
                            composable(Route.CHANGE_TEXT) { ChangeTextScreen(it.arguments?.getString("id")!!) }
                            composable(Route.SECURITY) { SecurityScreen() }
                            composable(Route.DELEGATORS) { DelegationUsersScreen(delegators = true) }
                            composable(Route.DELEGATES) { DelegationUsersScreen(delegators = false) }
                        }
                    }
                    if (!layout.rail && tabBar) BottomBar(tabs, route, delegatedToMe > 0)
                }
            }
            // One call site whether it's full screen or a column, so folding keeps the forms; a new editor starts fresh
            if (editor != null) key(editor.serial) {
                Row(
                    Modifier.align(Alignment.TopEnd).then(if (inline) Modifier.width(layout.editorColumn).fillMaxHeight() else Modifier.fillMaxSize())
                        // Taps on the editor's empty space don't reach the tabs under it
                        .background(Colors.background).pointerInput(Unit) {},
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (inline) VerticalDivider(thickness = 0.5.dp, color = Colors.border)
                    // Full screen on a wide window (the tutorial, a landscape phone) it keeps to the screens' readable column
                    Box(Modifier.weight(1f, fill = inline).widthIn(max = if (inline) Dp.Infinity else 720.dp).fillMaxHeight()) {
                        AddTodoScreen(editor.mode, editor.id, editor.date, editor.text, backEnabled = !inline || tabBar)
                    }
                }
            }
            EffectsLayer()
            OnboardingOverlay()
            DialogHost()
        }
    }
}

@Composable
private fun BottomBar(tabs: List<String>, route: String?, delegatedToMe: Boolean) {
    HorizontalDivider(thickness = 0.5.dp, color = Colors.border)
    Row(Modifier.fillMaxWidth().background(Colors.background).windowInsetsPadding(WindowInsets.navigationBars)) {
        for (tab in tabs) TabItem(tab, route, delegatedToMe, Modifier.weight(1f).padding(top = 6.dp, bottom = 4.dp))
    }
}

/** The tabs on wide windows: a navigation rail down the start side */
@Composable
private fun Rail(tabs: List<String>, route: String?, delegatedToMe: Boolean, feedback: Boolean) {
    Column(
        Modifier.fillMaxHeight().width(80.dp).background(Colors.background)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (tab in tabs) TabItem(tab, route, delegatedToMe, Modifier.fillMaxWidth().padding(vertical = 6.dp))
        // *Send feedback…* at the rail's foot, as the phone layout has it in the Current screen's header
        if (feedback) {
            Spacer(Modifier.weight(1f))
            RailFeedback()
        }
    }
}

@Composable
private fun RailFeedback() {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = Ui::sendFeedback).padding(top = 6.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(MaterialIcons.Outlined.Feedback, null, Modifier.size(28.dp), tint = Color.Gray)
        Text(
            t("feedback"), fontSize = 10.sp, fontFamily = Fonts.textRegular, color = Color.Gray, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun TabItem(tab: String, route: String?, delegatedToMe: Boolean, modifier: Modifier) {
    val focused = tab == route
    val title = when (tab) {
        Route.CURRENT -> t("current"); Route.PLANNING -> t("planning"); Route.DELEGATION -> t("delegate.title"); else -> t("settings")
    }
    val angle = if (tab == Route.SETTINGS && Sync.isSyncing) {
        rememberInfiniteTransition("sync").animateFloat(0f, 360f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart), "spin").value
    } else 0f
    Column(
        Modifier.clickable(enabled = !Onboarding.active) { Nav.go(tab) }.then(modifier)
            .let { m -> when (tab) { Route.PLANNING -> m.onboardingTarget(Target.TAB_PLANNING); Route.SETTINGS -> m.onboardingTarget(Target.TAB_SETTINGS); else -> m } },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            val (icon, active) = tabIcons.getValue(tab)
            Icon(painterResource(if (focused) active else icon), title, Modifier.size(28.dp).rotate(angle), tint = Color.Unspecified)
            val badge = (tab == Route.SETTINGS && Session.user == null) || (tab == Route.DELEGATION && delegatedToMe)
            if (badge) Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp).size(6.dp).background(Color.Red, CircleShape))
        }
        Text(title, fontSize = 10.sp, fontFamily = Fonts.textRegular, color = if (focused) Colors.primary else Color.Gray, maxLines = 1)
    }
}

/** Sharing, todorant:// links, invite links and the widget's "add" button */
private fun handleIntent(intent: Intent) {
    when {
        intent.action == Intent.ACTION_SEND -> {
            val text = listOfNotNull(intent.getStringExtra(Intent.EXTRA_TEXT)).joinToString(", ")
            if (text.isNotEmpty()) Nav.go(Route.add(text = text))
        }
        intent.getBooleanExtra("widget", false) -> Nav.go(Route.add())
        // QA: adb shell am start -n com.todorant.debug/com.todorant.MainActivity --es route tags
        (BuildConfig.DEBUG || BuildConfig.QA) && intent.getStringExtra("route") != null -> Nav.go(intent.getStringExtra("route")!!)
        // QA: --es login <token> logs in without typing it
        (BuildConfig.DEBUG || BuildConfig.QA) && intent.getStringExtra("login") != null -> Ui.launch {
            runCatching { Account.login(Rest.loginToken(intent.getStringExtra("login")!!)) }.onFailure(Ui::error)
        }
        // QA: --es reminder 09:30 schedules it and posts the notification right away
        BuildConfig.DEBUG && intent.getStringExtra("reminder") != null -> {
            Settings.planningReminderTime = intent.getStringExtra("reminder")
            Reminders.restore()
            Reminders.notify(App.context)
        }
        intent.action == Intent.ACTION_VIEW -> intent.data?.let(::handleUrl)
    }
}

private fun handleUrl(uri: Uri) {
    val url = uri.toString()
    when {
        uri.scheme == "todorant" && uri.host == "create-todo" -> {
            val text = uri.getQueryParameter("articleBody")
            if (text.isNullOrEmpty()) Nav.go(Route.add()) else addTodoFromLink(text)
        }
        uri.scheme == "todorant" && uri.host == "search" -> uri.getQueryParameter("query")?.let { query ->
            Nav.go(Route.PLANNING)
            AppState.searchEnabled = true
            AppState.searchQuery = query
        }
        Regex("https://todorant.com/invite/.+").matches(url) -> Ui.confirm(t("delegate.inviteConfirm"), t("ok")) {
            val token = uri.pathSegments.getOrNull(1) ?: return@confirm
            if (Session.user?.token == null) {
                Ui.error(t("pleaseLogin"))
                return@confirm
            }
            Sync.acceptInvite(token)
        }
    }
}

/** todorant://create-todo?articleBody= (Google Assistant): adds right away when new todos default to today */
private fun addTodoFromLink(text: String) {
    if (Settings.showTodayOnAddTodo != true) {
        Nav.go(Route.add(text = text))
        return
    }
    val today = LocalDate.now()
    val todo = Todo(text = text, monthAndYear = today.monthAndYear(), date = today.day(), encrypted = Session.encryptionKey != null)
    Db.saveTodos(listOf(todo))
    Ui.launch {
        val newFirst = Settings.newTodosGoFirst == true
        Todos.fixOrder(listOf(todo.title), if (newFirst) listOf(todo) else emptyList(), if (newFirst) emptyList() else listOf(todo))
        Ui.toast("${t("addedTask")}: ${isolateHashtags(text)}")
    }
}
