package com.magicpocket.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArchitectureFeatureBoundaryTest {
    @Test
    fun `app has exact 3 v2 feature packages and they never cross-import one another`() {
        val repoRoot = findRepoRoot(File(System.getProperty("user.dir") ?: "."))
        val featureRoot = File(repoRoot, "app/src/main/kotlin/com/magicpocket/app/feature")
        assertTrue("Expected feature root at ${featureRoot.absolutePath}", featureRoot.isDirectory)

        val featureDirs = featureRoot.listFiles { file -> file.isDirectory }.orEmpty()
        assertEquals(
            "Expected exact 3 feature packages: entry, pockets, settings",
            setOf("entry", "pockets", "settings"),
            featureDirs.map { it.name }.toSet(),
        )

        val importRegex = Regex("""^import\s+com\.magicpocket\.app\.feature\.([a-zA-Z0-9_]+)\.""")
        val violations = mutableListOf<String>()

        for (featureDir in featureDirs) {
            val ownFeature = featureDir.name
            featureDir
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { ktFile ->
                    ktFile.readLines().forEachIndexed { index, line ->
                        val match = importRegex.find(line.trim())
                        if (match != null) {
                            val importedFeature = match.groupValues[1]
                            if (importedFeature != ownFeature) {
                                val rel = ktFile.relativeTo(repoRoot)
                                violations += "$rel:${index + 1}: feature '$ownFeature' imports '$importedFeature'"
                            }
                        }
                    }
                }
        }

        assertTrue(
            "Found forbidden cross-feature imports:\n${violations.joinToString("\n")}",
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
