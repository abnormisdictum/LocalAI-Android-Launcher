package launcher.contacts

import launcher.contracts.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MatchingTest {
    private val people = listOf("Sam Okafor", "Sam Reyes", "Samira Lind", "Lucía Marín", "Dad", "Kathryn Hill", "Stephen").map { Person(it, "1") }

    private fun names(said: String) = matching(said, people).map(Person::name)

    @Test fun `prefers the exact name, then a part of it`() {
        assertEquals(listOf("Dad"), names("dad"))
        assertEquals(listOf("Sam Okafor", "Sam Reyes"), names("Sam"))
        assertEquals(listOf("Sam Reyes"), names("Sam Reyes"))
        assertEquals(listOf("Samira Lind"), names("Sami"))
    }

    @Test fun `ignores accents`() = assertEquals(listOf("Lucía Marín"), names("lucia"))

    @Test fun `finds names that sound the same`() {
        assertEquals(listOf("Kathryn Hill"), names("Catherine"))
        assertEquals(listOf("Stephen"), names("Stefan"))
        assertNotEquals(sound("sam"), sound("tom"))
    }

    @Test fun `finds nobody rather than anybody`() = assertEquals(emptyList<String>(), names("Boris") + names(""))
}
