package uz.lexsim.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import uz.lexsim.app.AppViewModel
import uz.lexsim.app.LexSimApplication
import uz.lexsim.app.R
import uz.lexsim.app.chat.AnswerText
import uz.lexsim.app.data.LocalProgress
import uz.lexsim.app.data.Topic
import uz.lexsim.app.settings.UserSettings
import uz.lexsim.app.ui.components.VoicePanel
import uz.lexsim.app.ui.screens.ActScreen
import uz.lexsim.app.ui.screens.ArticleScreen
import uz.lexsim.app.ui.screens.CasesScreen
import uz.lexsim.app.ui.screens.ChatScreen
import uz.lexsim.app.ui.screens.CourseScreen
import uz.lexsim.app.ui.screens.DocumentsScreen
import uz.lexsim.app.ui.screens.FavoritesScreen
import uz.lexsim.app.ui.screens.HistoryScreen
import uz.lexsim.app.ui.screens.HomeScreen
import uz.lexsim.app.ui.screens.LawsScreen
import uz.lexsim.app.ui.screens.LearnScreen
import uz.lexsim.app.ui.screens.LessonScreen
import uz.lexsim.app.ui.screens.NotificationsScreen
import uz.lexsim.app.ui.screens.OnboardingScreen
import uz.lexsim.app.ui.screens.LoginScreen
import uz.lexsim.app.ui.screens.ProfileScreen
import uz.lexsim.app.ui.screens.SettingsScreen
import uz.lexsim.app.ui.screens.ProgressScreen
import uz.lexsim.app.ui.screens.SubscriptionScreen
import uz.lexsim.app.ui.screens.TopicScreen
import uz.lexsim.app.ui.theme.LexColors
import uz.lexsim.app.ui.theme.LexSimTheme
import uz.lexsim.app.voice.VoiceController
import uz.lexsim.app.voice.VoicePhase

typealias UpdateSettings = ((UserSettings) -> UserSettings) -> Unit

/** Короткое сообщение внизу экрана. */
val LocalNotice = staticCompositionLocalOf<(String) -> Unit> { {} }

/** Ширина окна, от которой меню переезжает влево. */
private const val RAIL_WIDTH_DP = 600

/** Ширина окна, от которой список и содержимое видны одновременно. */
private const val TWO_PANE_WIDTH_DP = 720

@Composable
fun isTwoPane(): Boolean = LocalConfiguration.current.screenWidthDp >= TWO_PANE_WIDTH_DP

@Composable
fun LexSimApp(
    settings: UserSettings,
    updateSettings: UpdateSettings,
    viewModel: AppViewModel,
    voice: VoiceController,
    navController: NavHostController = rememberNavController(),
) {
    LexSimTheme {
        Surface(color = LexColors.Background) {
            if (settings.demoMethod == null) {
                LoginScreen(settings.language, updateSettings)
            } else if (settings.onboardingDone) {
                MainShell(settings, updateSettings, viewModel, voice, navController)
            } else {
                OnboardingScreen(settings, updateSettings)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainShell(
    settings: UserSettings,
    updateSettings: UpdateSettings,
    viewModel: AppViewModel,
    voice: VoiceController,
    navController: NavHostController,
) {
    val entry by navController.currentBackStackEntryAsState()
    val currentTab = Tab.entries.find { it.route == entry?.destination?.route }
    val useRail = LocalConfiguration.current.screenWidthDp >= RAIL_WIDTH_DP
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notice: (String) -> Unit = remember {
        { text ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(text)
            }
        }
    }
    val openTab: (Tab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val ask = rememberVoiceQuestion(viewModel, voice)
    val laws = rememberLaws()
    val progress = (LocalContext.current.applicationContext as LexSimApplication).progress
    LaunchedEffect(settings.language) { voice.use(settings.language) }
    LaunchedEffect(viewModel.chatRequested) {
        if (viewModel.chatRequested) {
            openTab(Tab.CHAT)
            viewModel.chatOpened()
        }
    }
    val context = LocalContext.current
    val toSpeak = viewModel.toSpeak
    LaunchedEffect(toSpeak, laws != null) {
        if (toSpeak == null || laws == null) return@LaunchedEffect
        // Пока человек говорит новый вопрос, перебивать его нельзя.
        if (!voice.phase.isInput) voice.speak(AnswerText(context, toSpeak, laws).forListening(), russian = toSpeak.russian)
        viewModel.spoken()
    }
    VoiceProblems(voice, snackbar)

    val showMenu = !useRail && currentTab != null && !WindowInsets.isImeVisible
    Scaffold(
        containerColor = LexColors.Background,
        contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
        snackbarHost = { SnackbarHost(snackbar, Modifier.imePadding()) },
        bottomBar = {
            Column {
                // Нижнее меню само отступает от системных кнопок, без него отступает панель.
                val free = WindowInsets.navigationBars.union(WindowInsets.ime)
                VoicePanel(voice, if (showMenu) Modifier else Modifier.windowInsetsPadding(free))
                if (showMenu) BottomMenu(currentTab, openTab)
            }
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (useRail) SideMenu(currentTab, openTab)
            Box(Modifier.weight(1f)) {
                CompositionLocalProvider(LocalNotice provides notice, LocalLaws provides laws, LocalProgress provides progress) {
                    Screens(settings, updateSettings, viewModel, voice, ask, navController, openTab)
                }
            }
        }
    }
}

/** Начинает голосовой вопрос, при первом нажатии спрашивает разрешение на микрофон. */
@Composable
private fun rememberVoiceQuestion(viewModel: AppViewModel, voice: VoiceController): (Boolean) -> Unit {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (voice.phase == VoicePhase.PERMISSION) {
            if (granted) voice.listen(viewModel::dictate) else voice.permissionDenied()
        }
    }
    return { newConversation ->
        focus.clearFocus()
        viewModel.startDictation(newConversation)
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            voice.listen(viewModel::dictate)
        } else {
            voice.waitForPermission()
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

@Composable
private fun VoiceProblems(voice: VoiceController, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val problem = voice.problem ?: return
    val text = stringResource(problem)
    // После второго отказа Android больше не показывает окно, разрешение включают только в настройках.
    val settings = if (problem == R.string.voice_no_permission) stringResource(R.string.voice_settings) else null
    LaunchedEffect(problem) {
        snackbar.currentSnackbarData?.dismiss()
        val pressed = snackbar.showSnackbar(text, settings, duration = SnackbarDuration.Long)
        voice.problemShown()
        if (pressed == SnackbarResult.ActionPerformed) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        }
    }
}

@Composable
private fun BottomMenu(current: Tab, onOpen: (Tab) -> Unit) {
    NavigationBar(containerColor = LexColors.Surface) {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == current,
                onClick = { onOpen(tab) },
                icon = { Icon(painterResource(tab.icon), null) },
                label = {
                    // Крупный системный шрифт не должен обрезать названия разделов.
                    Text(
                        stringResource(tab.label),
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 12.sp),
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = LexColors.Primary,
                    selectedTextColor = LexColors.PrimaryDark,
                    indicatorColor = LexColors.PrimarySoft,
                ),
            )
        }
    }
}

@Composable
private fun SideMenu(current: Tab?, onOpen: (Tab) -> Unit) {
    NavigationRail(containerColor = LexColors.Surface, windowInsets = WindowInsets(0)) {
        Tab.entries.forEach { tab ->
            NavigationRailItem(
                selected = tab == current,
                onClick = { onOpen(tab) },
                icon = { Icon(painterResource(tab.icon), null) },
                label = { Text(stringResource(tab.label), maxLines = 1) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = LexColors.Primary,
                    selectedTextColor = LexColors.PrimaryDark,
                    indicatorColor = LexColors.PrimarySoft,
                ),
            )
        }
    }
}

@Composable
private fun Screens(
    settings: UserSettings,
    updateSettings: UpdateSettings,
    viewModel: AppViewModel,
    voice: VoiceController,
    ask: (newConversation: Boolean) -> Unit,
    nav: NavHostController,
    openTab: (Tab) -> Unit,
) {
    val back: () -> Unit = { nav.popBackStack() }
    val open: (String) -> Unit = { route -> nav.navigate(route) { launchSingleTop = true } }
    val openArticle: (String) -> Unit = { open(Routes.article(it)) }

    NavHost(nav, startDestination = Routes.HOME, Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        composable(Routes.HOME) { HomeScreen(settings, updateSettings, voice, { ask(true) }, open, openTab) }
        composable(Routes.LEARN) { LearnScreen(settings, open) }
        composable(Routes.CHAT) { ChatScreen(settings.mode, viewModel, voice, { ask(false) }, open, openArticle) }
        composable(Routes.LAWS) { LawsScreen(open) }
        composable(Routes.PROFILE) {
            ProfileScreen(settings, open) {
                voice.stop()
                nav.popBackStack(Routes.HOME, inclusive = false)
                updateSettings { it.copy(demoMethod = null) }
            }
        }
        composable(Routes.SETTINGS) { SettingsScreen(settings, updateSettings, back) }

        composable(Routes.COURSE) { CourseScreen(it.arguments?.getString("course").orEmpty(), back, open) }
        composable(Routes.LESSON) {
            LessonScreen(
                courseId = it.arguments?.getString("course").orEmpty(),
                lessonId = it.arguments?.getString("lesson").orEmpty(),
                voice = voice,
                onBack = back,
                openArticle = openArticle,
            )
        }
        composable(Routes.TOPIC) {
            val topic = Topic.valueOf(it.arguments?.getString("topic").orEmpty())
            TopicScreen(
                topic = topic,
                onBack = back,
                open = open,
                onAsk = {
                    viewModel.openConversation(null)
                    openTab(Tab.CHAT)
                },
            )
        }
        composable(Routes.CASES) {
            CasesScreen(it.arguments?.getString("case").orEmpty(), settings.mode, back, openArticle)
        }
        composable(Routes.ACT) { ActScreen(it.arguments?.getString("act").orEmpty(), back, openArticle) }
        composable(Routes.ARTICLE) { ArticleScreen(it.arguments?.getString("article").orEmpty(), back) }

        composable(Routes.PROGRESS) { ProgressScreen(settings.mode, back, open) }
        composable(Routes.SUBSCRIPTION) { SubscriptionScreen(back) }
        composable(Routes.FAVORITES) {
            FavoritesScreen(viewModel, back) { id ->
                viewModel.openConversation(id)
                openTab(Tab.CHAT)
            }
        }
        composable(Routes.DOCUMENTS) { DocumentsScreen(back) }
        composable(Routes.NOTIFICATIONS) { NotificationsScreen(back) }
        composable(Routes.HISTORY) {
            HistoryScreen(viewModel, back) { id ->
                viewModel.openConversation(id)
                back()
            }
        }
    }
}
