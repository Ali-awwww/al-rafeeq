package com.aistudio.rafeeq.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aistudio.rafeeq.app.prayer.NotificationHealthChecker
import com.aistudio.rafeeq.app.quiz.QuizViewModel
import com.aistudio.rafeeq.app.theme.RafeeqColors
import com.aistudio.rafeeq.app.theme.RafeeqTheme
import com.aistudio.rafeeq.app.ui.home.HomeScreen
import com.aistudio.rafeeq.app.ui.khatma.KhatmaScreen
import com.aistudio.rafeeq.app.ui.mishkat.MishkatScreen
import com.aistudio.rafeeq.app.ui.mushaf.MushafScreen
import com.aistudio.rafeeq.app.ui.onboarding.OnboardingScreen
import com.aistudio.rafeeq.app.ui.prayer.PrayerScreen
import com.aistudio.rafeeq.app.ui.quiz.QuizScreen
import com.aistudio.rafeeq.app.ui.scan.ScanScreen
import com.aistudio.rafeeq.app.ui.settings.SettingsScreen

/**
 * Single activity. Bottom bar has MAX 3 tabs — يومك / المصحف / المسابقة
 * (a documented build decision; the cap is never broken). Every other
 * section (prayer details, settings, Mishkat, khatma, onboarding,
 * photo-table scan) is reached from يومك or from its own screen.
 * The app is Arabic-first: layout direction is forced RTL.
 */
class MainActivity : ComponentActivity() {

    override fun onResume() {
        super.onResume()
        // A grant made in system settings shows the moment the user
        // comes back (fix round 2 — the health state is live, not
        // cached at launch).
        (application as RafeeqApp).refreshNotificationHealth()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as RafeeqApp
        setContent {
            RafeeqTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val navController = rememberNavController()
                    val settings by app.settingsStore.settings.collectAsState(initial = null)
                    val context = LocalContext.current
                    val notificationPermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission(),
                    ) {
                        NotificationHealthChecker.markNotificationPermissionAsked(context)
                        app.refreshNotificationHealth()
                    }
                    // First-launch auto-request (fix round 2 — QA N1):
                    // on Android 13+ notifications are OFF by default on
                    // a fresh install. Users who already finished
                    // onboarding never see the onboarding card, so the
                    // app asks once here; users still in onboarding get
                    // the explained request from the onboarding card
                    // instead (no double prompt — the asked flag is
                    // shared with the card).
                    LaunchedEffect(settings?.onboardingDone) {
                        if (settings?.onboardingDone == true &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ) {
                            val health = NotificationHealthChecker.check(context)
                            if (!health.notificationsGranted &&
                                !NotificationHealthChecker.wasNotificationPermissionAsked(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }
                    val startDestination = if (settings?.onboardingDone == true) "home" else "onboarding"
                    // Wait for settings to load before choosing the start route.
                    if (settings == null) return@CompositionLocalProvider
                    val quizViewModel: QuizViewModel = viewModel(factory = remember {
                        object : ViewModelProvider.Factory {
                            @Suppress("UNCHECKED_CAST")
                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                return QuizViewModel(
                                    app.quizRepository,
                                    app.database.campaignDao(),
                                    app.database.dailyChallengeDao(),
                                ) as T
                            }
                        }
                    })
                    val backStack by navController.currentBackStackEntryAsState()
                    val route = backStack?.destination?.route
                    val showBottomBar = route in listOf("home", "mushaf", "quiz")
                    Scaffold(
                        bottomBar = {
                            if (showBottomBar) {
                                BottomBar(
                                    currentRoute = route ?: "home",
                                    onTab = { tab ->
                                        navController.navigate(tab) {
                                            popUpTo("home") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }
                        },
                    ) { padding ->
                        NavHost(
                            navController = navController,
                            startDestination = startDestination,
                            modifier = Modifier.padding(padding),
                        ) {
                            composable("onboarding") {
                                OnboardingScreen(
                                    app = app,
                                    onDone = {
                                        navController.navigate("home") {
                                            popUpTo("onboarding") { inclusive = true }
                                        }
                                    },
                                )
                            }
                            composable("home") {
                                HomeScreen(
                                    app = app,
                                    onNavigate = { navController.navigate(it) },
                                )
                            }
                            composable("mushaf") {
                                MushafScreen(app = app, onNavigate = { navController.navigate(it) })
                            }
                            composable("quiz") {
                                QuizScreen(viewModel = quizViewModel, app = app)
                            }
                            composable("prayer") {
                                PrayerScreen(app = app, onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
                            }
                            composable("settings") {
                                SettingsScreen(app = app, onBack = { navController.popBackStack() })
                            }
                            composable("mishkat") {
                                MishkatScreen(app = app, onBack = { navController.popBackStack() })
                            }
                            composable("khatma") {
                                KhatmaScreen(app = app, onBack = { navController.popBackStack() })
                            }
                            composable("scan") {
                                ScanScreen(app = app, onBack = { navController.popBackStack() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomBar(currentRoute: String, onTab: (String) -> Unit) {
    val items = listOf(
        Triple("home", "يومك", Icons.Filled.Home),
        Triple("mushaf", "المصحف", Icons.Filled.Book),
        Triple("quiz", "المسابقة", Icons.Filled.SportsEsports),
    )
    NavigationBar(containerColor = RafeeqColors.Surface) {
        for ((route, label, icon) in items) {
            NavigationBarItem(
                selected = currentRoute == route,
                onClick = { onTab(route) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = RafeeqColors.Teal,
                    selectedTextColor = RafeeqColors.Teal,
                    unselectedIconColor = RafeeqColors.TextSecondary,
                    unselectedTextColor = RafeeqColors.TextSecondary,
                    indicatorColor = RafeeqColors.SurfaceSecondary,
                ),
            )
        }
    }
}
