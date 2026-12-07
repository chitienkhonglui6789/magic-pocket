package com.magicpocket.app

import android.content.Context
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.app.platform.shortcut.ShortcutUpdater
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
class ShortcutConfigTest {
    @Test
    fun `main and debug shortcuts xml declare exact two v2 static shortcuts and matching targetPackage`() {
        val repoRoot = findRepoRoot(File(System.getProperty("user.dir") ?: "."))
        val mainShortcuts = File(repoRoot, "app/src/main/res/xml/shortcuts.xml")
        val debugShortcuts = File(repoRoot, "app/src/debug/res/xml/shortcuts.xml")

        assertStaticShortcuts(mainShortcuts, "com.magicpocket.app")
        assertStaticShortcuts(debugShortcuts, "com.magicpocket.app.debug")

        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Thêm chi", context.getString(R.string.shortcut_add_expense_short))
        assertEquals("Thêm thu", context.getString(R.string.shortcut_add_income_short))
    }

    @Test
    fun `shortcutUpdater clears all legacy dynamic shortcuts`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val updater = ShortcutUpdater(context)
            updater.refreshDynamicShortcuts()
            assertTrue(ShortcutManagerCompat.getDynamicShortcuts(context).isEmpty())
        }

    private fun assertStaticShortcuts(
        xmlFile: File,
        expectedPackage: String,
    ) {
        assertTrue("Expected shortcuts file at ${xmlFile.absolutePath}", xmlFile.isFile)
        val document =
            DocumentBuilderFactory
                .newInstance()
                .newDocumentBuilder()
                .parse(xmlFile)
        val shortcuts = document.getElementsByTagName("shortcut")
        assertEquals("Expected exactly 2 static shortcuts in ${xmlFile.path}", 2, shortcuts.length)

        val expenseShortcut = shortcuts.item(0) as Element
        assertEquals("static_add_expense", expenseShortcut.getAttribute("android:shortcutId"))
        assertEquals(
            "@string/shortcut_add_expense_short",
            expenseShortcut.getAttribute("android:shortcutShortLabel"),
        )
        val expenseIntent = expenseShortcut.getElementsByTagName("intent").item(0) as Element
        assertEquals("magicpocket://add?type=expense", expenseIntent.getAttribute("android:data"))
        assertEquals(expectedPackage, expenseIntent.getAttribute("android:targetPackage"))

        val incomeShortcut = shortcuts.item(1) as Element
        assertEquals("static_add_income", incomeShortcut.getAttribute("android:shortcutId"))
        assertEquals(
            "@string/shortcut_add_income_short",
            incomeShortcut.getAttribute("android:shortcutShortLabel"),
        )
        val incomeIntent = incomeShortcut.getElementsByTagName("intent").item(0) as Element
        assertEquals("magicpocket://add?type=income", incomeIntent.getAttribute("android:data"))
        assertEquals(expectedPackage, incomeIntent.getAttribute("android:targetPackage"))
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
