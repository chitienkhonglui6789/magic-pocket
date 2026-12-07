package com.magicpocket.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CaptureAndHistoryBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun captureAndNavigateHistoryFrames() {
        benchmarkRule.measureRepeated(
            packageName = TARGET_PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            iterations = 5,
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.Partial(),
        ) {
            startActivityAndWait()
            checkNotNull(device.wait(Until.findObject(By.text("−")), FIND_TIMEOUT_MS)).click()
            checkNotNull(device.wait(Until.findObject(By.text("2")), FIND_TIMEOUT_MS)).click()
            checkNotNull(device.wait(Until.findObject(By.text("5")), FIND_TIMEOUT_MS)).click()
            checkNotNull(device.wait(Until.findObject(By.text("Lưu")), FIND_TIMEOUT_MS)).click()
            device.waitForIdle()

            checkNotNull(device.wait(Until.findObject(By.text("Túi tiền")), FIND_TIMEOUT_MS)).click()
            device.waitForIdle()
            checkNotNull(device.wait(Until.findObject(By.text("Tiền mặt")), FIND_TIMEOUT_MS)).click()
            device.waitForIdle()
        }
    }

    @Test
    fun scrollHistory5000TransactionsFrames() {
        var seeded = false
        benchmarkRule.measureRepeated(
            packageName = TARGET_PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            iterations = 5,
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.Partial(),
            setupBlock = {
                if (!seeded) {
                    val output =
                        device.executeShellCommand(
                            "am broadcast -f 0x00000020 -n $TARGET_PACKAGE/$SEED_RECEIVER",
                        )
                    check(output.contains("result=-1")) {
                        "BenchmarkSeedReceiver failed: $output"
                    }
                    seeded = true
                }
                pressHome()
            },
        ) {
            startActivityAndWait()
            checkNotNull(device.wait(Until.findObject(By.text("Túi tiền")), FIND_TIMEOUT_MS)).click()
            device.waitForIdle()
            checkNotNull(device.wait(Until.findObject(By.text("Tiền mặt")), FIND_TIMEOUT_MS)).click()
            device.waitForIdle()

            repeat(2) {
                val list = checkNotNull(device.wait(Until.findObject(By.scrollable(true)), FIND_TIMEOUT_MS))
                list.setGestureMargin(device.displayWidth / 5)
                var loadMoreButton = device.findObject(By.text("Tải thêm"))
                var attempts = 0
                while (loadMoreButton == null && attempts < 20) {
                    list.fling(Direction.DOWN)
                    device.waitForIdle()
                    loadMoreButton = device.findObject(By.text("Tải thêm"))
                    attempts++
                }
                checkNotNull(loadMoreButton) {
                    "Expected 'Tải thêm' button in PocketDetail list after seeding 5,020 transactions"
                }.click()
                device.waitForIdle()
            }

            repeat(3) {
                val list = checkNotNull(device.wait(Until.findObject(By.scrollable(true)), FIND_TIMEOUT_MS))
                list.setGestureMargin(device.displayWidth / 5)
                list.fling(Direction.UP)
                device.waitForIdle()
            }
            repeat(3) {
                val list = checkNotNull(device.wait(Until.findObject(By.scrollable(true)), FIND_TIMEOUT_MS))
                list.setGestureMargin(device.displayWidth / 5)
                list.fling(Direction.DOWN)
                device.waitForIdle()
            }
        }
    }

    companion object {
        private const val TARGET_PACKAGE = "com.magicpocket.app"
        private const val SEED_RECEIVER = "com.magicpocket.app.benchmark.BenchmarkSeedReceiver"
        private const val FIND_TIMEOUT_MS = 3_000L
    }
}
