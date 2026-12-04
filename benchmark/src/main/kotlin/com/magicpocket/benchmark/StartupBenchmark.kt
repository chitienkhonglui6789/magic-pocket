package com.magicpocket.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun startupColdCompilationNone() =
        startup(
            startupMode = StartupMode.COLD,
            compilationMode = CompilationMode.None(),
        )

    @Test
    fun startupColdBaselineProfile() =
        startup(
            startupMode = StartupMode.COLD,
            compilationMode = CompilationMode.Partial(),
        )

    @Test
    fun startupWarmBaselineProfile() =
        startup(
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.Partial(),
        )

    @Test
    fun startupHotBaselineProfile() =
        startup(
            startupMode = StartupMode.HOT,
            compilationMode = CompilationMode.Partial(),
        )

    private fun startup(
        startupMode: StartupMode,
        compilationMode: CompilationMode,
    ) {
        benchmarkRule.measureRepeated(
            packageName = TARGET_PACKAGE,
            metrics = listOf(StartupTimingMetric()),
            iterations = 5,
            startupMode = startupMode,
            compilationMode = compilationMode,
        ) {
            pressHome()
            startActivityAndWait()
        }
    }

    companion object {
        private const val TARGET_PACKAGE = "com.magicpocket.app"
    }
}
