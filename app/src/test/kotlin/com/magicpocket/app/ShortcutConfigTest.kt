package com.magicpocket.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ShortcutConfigTest {
    @Test
    fun `main and debug shortcuts xml declare matching targetPackage`() {
        val repoRoot = findRepoRoot(File(System.getProperty("user.dir") ?: "."))
        val mainShortcuts = File(repoRoot, "app/src/main/res/xml/shortcuts.xml")
        val debugShortcuts = File(repoRoot, "app/src/debug/res/xml/shortcuts.xml")

        assertShortcutTargetPackages(mainShortcuts, "com.magicpocket.app")
        assertShortcutTargetPackages(debugShortcuts, "com.magicpocket.app.debug")
    }

    private fun assertShortcutTargetPackages(
        xmlFile: File,
        expectedPackage: String,
    ) {
        assertTrue("Expected shortcuts file at ${xmlFile.absolutePath}", xmlFile.isFile)
        val document =
            DocumentBuilderFactory
                .newInstance()
                .newDocumentBuilder()
                .parse(xmlFile)
        val intents = document.getElementsByTagName("intent")
        assertTrue("Expected at least one <intent> in ${xmlFile.path}", intents.length > 0)

        for (index in 0 until intents.length) {
            val intentElement = intents.item(index) as Element
            assertEquals(
                "Unexpected android:targetPackage in ${xmlFile.path}",
                expectedPackage,
                intentElement.getAttribute("android:targetPackage"),
            )
        }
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
