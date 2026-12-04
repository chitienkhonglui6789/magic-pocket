package com.magicpocket.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HardcodedStringsAuditTest {
    @Test
    fun `feature and shared component composables contain zero hardcoded display strings`() {
        val repoRoot = findRepoRoot(File(System.getProperty("user.dir") ?: "."))
        val scanDirs =
            listOf(
                File(repoRoot, "app/src/main/kotlin/com/magicpocket/app/feature"),
                File(repoRoot, "app/src/main/kotlin/com/magicpocket/app/ui/components"),
            )
        scanDirs.forEach { dir ->
            assertTrue("Expected directory ${dir.absolutePath}", dir.isDirectory)
        }

        val uiTextLiteralRegex =
            Regex("""(?:Text\s*\(|text\s*=|contentDescription\s*=|placeholder\s*=|title\s*=)\s*"([^"]+)"""")
        val interpolationRegex = Regex("""\$\{[^}]+\}|\$[A-Za-z_][A-Za-z0-9_]*""")
        val hasLetterRegex = Regex("""\p{L}{2,}""")
        val violations = mutableListOf<String>()

        for (dir in scanDirs) {
            dir
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { ktFile ->
                    ktFile.readLines().forEachIndexed { index, rawLine ->
                        val line = rawLine.trim()
                        if (line.startsWith("//") || line.startsWith("*")) return@forEachIndexed
                        uiTextLiteralRegex.findAll(line).forEach { match ->
                            val literal = match.groupValues[1]
                            val staticRemainder = interpolationRegex.replace(literal, "")
                            if (hasLetterRegex.containsMatchIn(staticRemainder)) {
                                val rel = ktFile.relativeTo(repoRoot)
                                violations += "$rel:${index + 1}: \"$literal\""
                            }
                        }
                    }
                }
        }

        assertTrue(
            "Found hardcoded display string literals in Compose UI (must use strings.xml):\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    private fun findRepoRoot(startDir: File): File {
        var current: File? = startDir.absoluteFile
        while (current != null) {
            if (File(current, "settings.gradle.kts").isFile) {
                return current
            }
            current = current.parentFile
        }
        error("Could not locate settings.gradle.kts walking upward from ${startDir.absolutePath}")
    }
}
