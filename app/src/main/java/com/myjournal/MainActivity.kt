package com.myjournal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import com.myjournal.data.*
import java.time.LocalDate
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = Room.databaseBuilder(applicationContext, JournalDatabase::class.java, "journal.db")
            .addMigrations(MIGRATION_1_2).build()
        val entries = EntryRepository(db)
        setContent { JournalApp(entries) }
    }
}

private val sections = listOf("Home", "Entry", "Calendar", "Notebooks", "Rainy Box", "Gratitude", "Settings")
private fun route(label: String) = label.lowercase().replace(' ', '-')

@Composable
fun JournalApp(entries: EntryRepository) {
    val nav = rememberNavController()
    MaterialTheme {
        Column {
            Text("DEVELOPMENT BUILD: SYNTHETIC DATA ONLY", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
            NavHost(navController = nav, startDestination = "home", modifier = Modifier.weight(1f)) {
                composable("home") {
                    val list by entries.observe().collectAsState(initial = emptyList())
                    val scope = rememberCoroutineScope()
                    Column(Modifier.padding(16.dp)) {
                        Text("Home", style = MaterialTheme.typography.headlineMedium)
                        Button(onClick = { scope.launch { val entry = entries.create(LocalDate.now(), "Fictional sample entry"); nav.navigate("entry/${entry.id}") } }) { Text("Create fictional sample entry") }
                        LazyColumn { items(list) { entry -> TextButton(onClick = { nav.navigate("entry/${entry.id}") }) { Text("${entry.journalDate}: ${entry.title.orEmpty()}") } } }
                    }
                }
                composable("entry") { Placeholder("Entry", "Create a fictional sample entry on Home.") }
                composable("entry/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                    val id = backStack.arguments?.getString("id").orEmpty()
                    var entry by remember(id) { mutableStateOf<EntryEntity?>(null) }
                    LaunchedEffect(id) { entry = entries.load(id) }
                    Column(Modifier.padding(16.dp)) {
                        Text("Entry", style = MaterialTheme.typography.headlineMedium)
                        Text(entry?.title ?: "Loading or entry unavailable")
                        Text(entry?.journalDate.orEmpty())
                    }
                }
                composable("calendar") { Placeholder("Calendar", "Date browsing arrives in milestone 2.") }
                composable("notebooks") { Placeholder("Notebooks", "Notebook browsing arrives in milestone 2.") }
                composable("rainy-box") { Placeholder("Rainy Box", "Reflections arrive in milestone 3.") }
                composable("gratitude") { Placeholder("Gratitude", "Weekly gratitude arrives in milestone 3.") }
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
