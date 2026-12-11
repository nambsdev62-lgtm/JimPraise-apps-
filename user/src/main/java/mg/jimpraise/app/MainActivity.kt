package mg.jimpraise.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import mg.jimpraise.core.AppBackdrop
import mg.jimpraise.core.JimTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NewsWorker.schedule(applicationContext)
        setContent { JimTheme { Root() } }
    }
}

fun NavHostController.go(route: String) = navigate(route) { launchSingleTop = true }

@Composable
fun Root(vm: AppVM = viewModel()) {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val s = strings(vm.lang)
    val back by nav.currentBackStackEntryAsState()
    val route = back?.destination?.route ?: ""
    val sel = when {
        route.startsWith("home") -> "home"
        route.startsWith("list") -> back?.arguments?.getString("kind") ?: ""
        route == "share" -> "share"
        route == "baiboly" -> "baiboly"
        route == "photos" -> "photos"
        else -> ""
    }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START) { vm.foreground = true; vm.refreshIfStale() }
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) vm.foreground = false
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    LaunchedEffect(vm.lang) {
        if (vm.lang.isNotBlank()) {
            val need = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= 33) need += Manifest.permission.POST_NOTIFICATIONS
            if (Build.VERSION.SDK_INT <= 28) need += Manifest.permission.WRITE_EXTERNAL_STORAGE
            val miss = need.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
            if (miss.isNotEmpty()) launcher.launch(miss.toTypedArray())
        }
    }
    Box(Modifier.fillMaxSize()) {
        AppBackdrop()
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                if (sel.isNotEmpty()) Column { MiniPlayer(vm, nav); BottomBar(nav, sel, s, extra(vm.lang).baiboly) }
            }
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                NavHost(nav, startDestination = if (vm.lang.isBlank()) "lang" else "home") {
                    composable("lang") { LangScreen(vm, nav) }
                    composable("home") { HomeScreen(vm, nav, s) }
                    composable(
                        "list/{kind}?album={album}",
                        arguments = listOf(
                            navArgument("kind") { type = NavType.StringType },
                            navArgument("album") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { e -> ListScreen(vm, nav, s, e.arguments?.getString("kind") ?: "audio", e.arguments?.getString("album") ?: "") }
                    composable("player") { PlayerScreen(vm, nav, s) }
                    composable("video/{id}") { e -> VideoScreen(vm, nav, s, e.arguments?.getString("id") ?: "") }
                    composable("lyrics/{id}") { e -> LyricsScreen(vm, nav, s, e.arguments?.getString("id") ?: "") }
                    composable("photos") { PhotosScreen(vm, nav, s) }
                    composable("photo/{idx}") { e -> PhotoViewer(vm, nav, s, e.arguments?.getString("idx")?.toIntOrNull() ?: 0) }
                    composable("share") { ShareScreen(vm, nav, s) }
                    composable("baiboly") { BaibolyScreen(vm, nav, s) }
                    composable("submit") { SubmitScreen(vm, nav, s) }
                    composable("favs") { FeedScreen(vm, nav, s, s.favs, favs = true) }
                    composable("news") { FeedScreen(vm, nav, s, s.news, favs = false) }
                }
            }
        }
    }
}
