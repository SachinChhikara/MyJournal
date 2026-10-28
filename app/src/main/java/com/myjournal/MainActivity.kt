package com.myjournal

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Room
import androidx.lifecycle.lifecycleScope
import com.myjournal.data.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val db = Room.databaseBuilder(applicationContext, JournalDatabase::class.java, "journal.db")
            .addMigrations(MIGRATION_1_2).build()
        val entries = EntryRepository(db)
        val organization = OrganizationRepository(db)
        val capture = CaptureRepository(applicationContext, entries)
        val ocr = OcrRepository(db, capture)
        lifecycleScope.launch { capture.recover(); setContent { JournalApp(entries, organization, capture, ocr) } }
    }
}

private val sections = listOf("Home", "Entry", "Calendar", "Notebooks", "Rainy Box", "Gratitude", "Settings")
private fun route(label: String) = label.lowercase().replace(' ', '-')

@Composable
fun JournalApp(entries: EntryRepository, organization: OrganizationRepository, capture: CaptureRepository, ocr: OcrRepository) {
    val nav = rememberNavController()
    MaterialTheme {
        Column {
            Text("DEVELOPMENT BUILD: SYNTHETIC DATA ONLY", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
            NavHost(navController = nav, startDestination = "home", modifier = Modifier.weight(1f)) {
                composable("home") {
                    val list by entries.observe().collectAsState(initial = emptyList())
                    Column(Modifier.padding(16.dp)) {
                        Text("Journal entries", style = MaterialTheme.typography.headlineMedium)
                        Button(onClick = { nav.navigate("capture") }) { Text("Photograph or import pages") }
                        LazyColumn { items(list) { entry -> TextButton(onClick = { nav.navigate("entry/${entry.id}") }) { Text("${entry.journalDate}: ${entry.title.orEmpty()}") } } }
                    }
                }
                composable("capture") { CaptureScreen(capture) { id -> nav.navigate("entry/$id") { popUpTo("home") } } }
                composable("entry") { Placeholder("Entry", "Choose an entry on Home or capture paper pages.") }
                composable("entry/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                    val id = backStack.arguments?.getString("id").orEmpty()
                    EntryDetail(id, entries, organization, capture, ocr)
                }
                composable("calendar") { CalendarScreen(entries) { nav.navigate("entry/$it") } }
                composable("notebooks") { NotebooksScreen(organization) { nav.navigate("notebook/$it") } }
                composable("notebook/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                    NotebookScreen(backStack.arguments?.getString("id").orEmpty(), organization) { nav.navigate("entry/$it") }
                }
                composable("rainy-box") { Placeholder("Rainy Box", "Reflections arrive in milestone 4.") }
                composable("gratitude") { Placeholder("Gratitude", "Weekly gratitude arrives in milestone 4.") }
                composable("settings") { Placeholder("Settings", "Preferences are stored for later user controls.") }
            }
            LazyColumn(modifier = Modifier.height(100.dp)) {
                items(sections) { label -> TextButton(onClick = { nav.navigate(route(label)) { launchSingleTop = true } }) { Text(label) } }
            }
        }
    }
}

@Composable private fun Placeholder(title: String, detail: String) {
    Column(Modifier.padding(16.dp)) { Text(title, style = MaterialTheme.typography.headlineMedium); Text(detail) }
}
