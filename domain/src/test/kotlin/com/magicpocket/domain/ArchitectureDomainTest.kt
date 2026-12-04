package com.magicpocket.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArchitectureDomainTest {
    @Test
    fun `domain main sources contain zero android or androidx imports`() {
        val repoRoot = findRepoRoot(File(System.getProperty("user.dir")))
        val domainMainDir = File(repoRoot, "domain/src/main/kotlin")
        assertTrue("Expected domain/src/main/kotlin at ${domainMainDir.absolutePath}", domainMainDir.isDirectory)

        val ktFiles =
            domainMainDir
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .toList()
        assertTrue("Expected at least one Kotlin source file in :domain", ktFiles.isNotEmpty())

        val violations = mutableListOf<String>()
        for (file in ktFiles) {
            file.readLines().forEachIndexed { index, line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("import android.") || trimmed.startsWith("import androidx.")) {
                    violations += "${file.relativeTo(repoRoot)}:${index + 1}: $trimmed"
                }
            }
        }

        assertTrue(
            "Found forbidden Android imports in :domain:\n${violations.joinToString("\n")}",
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
