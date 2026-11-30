package xyz.graphitenerd.tassel

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Finds colour literals and wallpaper colour schemes in UI code. Colours come from the theme
 * (`ui/theme/`), so a literal anywhere else, or a dynamic scheme anywhere, is a violation. Comments
 * are not exempt: a literal in a comment is copied back into code sooner or later.
 */
object ColorGate {
    private val patterns = listOf(
        Regex("""\bColor\.[A-Z]\w*"""),
        Regex("""\bColor\(\s*(0x|\d)"""),
        Regex("""dynamic(Light|Dark)ColorScheme""")
    )

    /** One `path:line: text` entry for each line of [text] that breaks the gate. */
    fun violations(path: String, text: String): List<String> =
        text.lines().mapIndexedNotNull { index, line ->
            val broken = patterns.any { it.containsMatchIn(line) }
            if (broken) "$path:${index + 1}: ${line.trim()}" else null
        }
}

class ColorGateTest {

    @Test
    fun noColourLiteralsOutsideTheTheme() {
        // Local tests run with the module folder as the working directory.
        val sources = File("src/main/java")
        assertTrue("app sources not found at ${sources.absolutePath}", sources.isDirectory)

        val hits = sources.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") }
            .filterNot { "/ui/theme/" in it.invariantSeparatorsPath }
            .flatMap { ColorGate.violations(it.invariantSeparatorsPath, it.readText()) }
            .toList()

        assertTrue(
            "Colour literals outside ui/theme/ (use a role of tasselColors()):\n" +
                hits.joinToString("\n"),
            hits.isEmpty()
        )
    }

    @Test
    fun aSeededViolationFails() {
        val seeded = "val c = Color.Red\nval d = Color(0xFF00FF00)\n" +
            // Split so a plain-text search of the sources finds no dynamic scheme here.
            "val s = dynamic" + "DarkColorScheme(context)"
        assertEquals(3, ColorGate.violations("Seeded.kt", seeded).size)
        assertEquals(0, ColorGate.violations("Clean.kt", "val c = tasselColors().text").size)
    }
}
