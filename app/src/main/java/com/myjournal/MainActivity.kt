package com.myjournal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Room
import androidx.lifecycle.lifecycleScope
import com.myjournal.data.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        val db = Room.databaseBuilder(applicationContext, JournalDatabase::class.java, "journal.db")
            .addMigrations(MIGRATION_1_2).build()
        val entries = EntryRepository(db)
        val organization = OrganizationRepository(db)
        val capture = CaptureRepository(applicationContext, entries)
        val ocr = OcrRepository(db, capture)
        lifecycleScope.launch { capture.recover(); setContent { JournalApp(entries, organization, capture, ocr) } }
    }
}

@Composable
fun JournalApp(entries: EntryRepository, organization: OrganizationRepository, capture: CaptureRepository, ocr: OcrRepository) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route.orEmpty()
    JournalTheme {
        Scaffold(
            containerColor = Paper,
            topBar = {
                Surface(color = Paper) {
                    Box {
                    PaperTexture(Modifier.matchParentSize())
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (currentRoute == "capture" || currentRoute.startsWith("entry/") || currentRoute.startsWith("notebook/") || currentRoute in listOf("entry", "more", "rainy-box", "gratitude", "settings")) {
                            TextButton(onClick = { nav.popBackStack() }, contentPadding = PaddingValues(0.dp)) { Text("‹ Back") }
                        }
                        Surface(color = Blush, shape = CircleShape) {
                            Text("DEV · FICTIONAL ONLY", color = Terracotta, style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        if (currentRoute in listOf("home", "calendar", "notebooks")) {
                            TextButton(onClick = { nav.navigate("more") }) { Text("More", color = MutedInk) }
                        }
                    }
                    }
                }
            },
            bottomBar = {
                if (currentRoute != "capture" && !currentRoute.startsWith("entry/")) {
                    Surface(shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), shadowElevation = 3.dp, color = PaperCard) {
                    Box {
                    PaperTexture(Modifier.matchParentSize())
                    NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
                        listOf("home" to "Home", "calendar" to "Calendar", "notebooks" to "Notebooks").forEach { (route, label) ->
                            NavigationBarItem(
                                selected = currentRoute == route || (route == "notebooks" && currentRoute.startsWith("notebook/")),
                                onClick = { nav.navigate(route) { launchSingleTop = true; popUpTo("home") } },
                                icon = { JournalNavIcon(route, currentRoute == route || (route == "notebooks" && currentRoute.startsWith("notebook/"))) },
                                label = { Text(label) }
                            )
                        }
                    }
                    }
                    }
                }
            }
        ) { insets ->
            Box(Modifier.fillMaxSize().padding(insets)) {
            PaperTexture(Modifier.fillMaxSize())
            NavHost(navController = nav, startDestination = "home", modifier = Modifier.fillMaxSize()) {
                composable("home") {
                    HomeScreen(entries, capture, onCapture = { nav.navigate("capture") }, openEntry = { nav.navigate("entry/$it") })
                }
                composable("capture") { CaptureScreen(capture) { id -> nav.navigate("entry/$id") { popUpTo("home") } } }
                composable("entry") { Placeholder("Entry", "Choose an entry on Home or capture paper pages.") }
                composable("entry/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                    val id = backStack.arguments?.getString("id").orEmpty()
                    EntryDetail(id, entries, organization, capture, ocr)
                }
                composable("calendar") { CalendarScreen(entries, capture) { nav.navigate("entry/$it") } }
                composable("notebooks") { NotebooksScreen(organization) { nav.navigate("notebook/$it") } }
                composable("notebook/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                    NotebookScreen(backStack.arguments?.getString("id").orEmpty(), organization, entries, capture) { nav.navigate("entry/$it") }
                }
                composable("more") {
                    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("More to explore", style = MaterialTheme.typography.headlineMedium)
                        listOf("entry" to "Entries", "rainy-box" to "Rainy Box", "gratitude" to "Gratitude", "settings" to "Settings").forEach { (route, label) ->
                            PaperCardSurface(Modifier.fillMaxWidth()) { TextButton(onClick = { nav.navigate(route) }) { Text(label) } }
                        }
                    }
                }
                composable("rainy-box") { Placeholder("Rainy Box", "Reflections arrive in milestone 4.") }
                composable("gratitude") { Placeholder("Gratitude", "Weekly gratitude arrives in milestone 4.") }
                composable("settings") { Placeholder("Settings", "Preferences are stored for later user controls.") }
            }
            }
        }
    }
}

@Composable private fun Placeholder(title: String, detail: String) {
    Column(Modifier.padding(16.dp)) { Text(title, style = MaterialTheme.typography.headlineMedium); Text(detail) }
}
