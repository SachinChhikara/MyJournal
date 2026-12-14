package com.myjournal.data

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadmeScreenshotSeed {
    @Test
    fun populate() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(InstrumentationRegistry.getArguments().getString("seedReadmeScreenshots") == "true")
        check(context.packageName == "com.myjournal.screenshots") {
            "Install the screenshot build with -PreadmeScreenshots before seeding."
        }

        val today = LocalDate.now()
        EncryptedJournalDatabase.open(context).useJournal { db ->
            db.withTransaction {
                check(JournalBackup.isEmpty(context, db.openHelper.writableDatabase)) {
                    "The screenshot journal already contains data. Use an empty screenshot install."
                }
                val entries = EntryRepository(db)
                val organization = OrganizationRepository(db)
                val tags = mapOf(
                    "Slow mornings" to organization.addTag("Slow mornings", description = "A little room before the day begins.", pinned = true),
                    "Outside" to organization.addTag("Outside", description = "Walks, weather, and things growing."),
                    "Making things" to organization.addTag("Making things", description = "Small projects and experiments."),
                    "People" to organization.addTag("People", description = "Time spent in good company.")
                )
                for (sample in journal) {
                    val entry = entries.create(today.minusDays(sample.daysAgo), sample.title, body = sample.body, coverArt = sample.art)
                    organization.setEntryTag(entry.id, tags.getValue(sample.tag).id, selected = true)
                }
                val gratitude = GratitudeRepository(db)
                for ((daysAgo, note) in gratitudeNotes) {
                    gratitude.create(today.minusDays(daysAgo), note)
                }
            }
            DraftRepository(context).saveNew(
                WritingDraft(
                    date = today,
                    title = "The long way home",
                    body = """
                        I took the long way home past the bakery. The windows had fogged up, and someone had drawn a little star in the glass.

                        At the corner I stopped to watch the sky go pink over the roofs. A bus went by, the lights came on in the upstairs windows, and for a minute I forgot I was in a hurry.

                        I want to remember that I can leave a little time for the walk itself.
                    """.trimIndent()
                )
            )
        }
    }

    private data class Sample(
        val daysAgo: Long,
        val title: String,
        val body: String,
        val art: String,
        val tag: String
    )

    private val journal = listOf(
        Sample(0, "First light by the river",
            "I took my coffee down to the river before the streets got busy. A heron stood so still that I mistook it for a branch. By the time I got home, the whole kitchen was full of sun.",
            "river_landscape", "Outside"),
        Sample(1, "Soup for a rainy Sunday",
            "Maya brought bread and I made leek soup. We ate at the kitchen counter with the window cracked open, listening to the rain and talking well past dark.",
            "flowers_vase", "People"),
        Sample(3, "A small thing finished",
            "I finally mended the loose pocket on my green coat. The stitches are uneven, but now my keys stay where I put them. It took one song and half a cup of tea.",
            "fire_pink", "Making things"),
        Sample(5, "Twenty minutes outside",
            "I walked the park loop at lunch. The ground was soft and there were three crows arguing over something astonishingly important in the grass.",
            "renoir_path", "Outside"),
        Sample(6, "Before the kettle clicks",
            "I left my phone in the hall and read a few pages while the water boiled. The apartment was quiet enough to hear the radiator wake up.",
            "pansies", "Slow mornings"),
        Sample(8, "Postcard weather",
            "Found a stack of postcards in the bottom drawer and wrote one to Sam. I told him about the red bicycle that has been tied to the same fence since spring.",
            "landscape_sketch", "People"),
        Sample(10, "The first good loaf",
            "The bread came out with a proper crust this time. I waited almost seven minutes before cutting it. We ate the warm ends standing up.",
            "wheat_cypresses", "Making things"),
        Sample(12, "One more lap around the pond",
            "The path was nearly empty. I went around again just to see whether the ducks had moved. They had, but only by a few feet.",
            "trees_pond", "Outside"),
        Sample(16, "An afternoon at the library",
            "I returned two books and left with four. Someone had tucked a grocery list into the one about gardens. The last item was a lemon.",
            "flower_study", "Slow mornings"),
        Sample(21, "Dinner with the windows open",
            "We pulled the extra chair up to the table when Jo stopped by. There was enough pasta for everyone and exactly one peach to split.",
            "sargent_sunset", "People")
    )

    private val gratitudeNotes = listOf(
        0L to "My neighbour left two clementines on my doorstep. One still had a leaf attached.",
        1L to "The friend who called on her walk home. Hearing the traffic and her footsteps made it feel like I was walking beside her.",
        3L to "Fresh sheets, the small reading lamp, and ten quiet pages before bed.",
        5L to "The barista remembered I like the chipped blue mug when I stay to read.",
        8L to "A clear half hour at lunch, warm gloves, and a bench in the sun."
    )
}
