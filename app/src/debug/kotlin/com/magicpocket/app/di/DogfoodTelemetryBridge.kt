package com.magicpocket.app.di

import android.content.Context
import androidx.compose.runtime.Composable
import com.magicpocket.app.dogfood.DebugDogfoodScreen
import com.magicpocket.app.dogfood.DebugDogfoodTracker
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import kotlinx.coroutines.CoroutineDispatcher

object DogfoodTelemetryBridge {
    fun createHook(
        context: Context,
        transactionRepository: TransactionRepository,
        dayMarkRepository: DayMarkRepository,
        preferencesRepository: PreferencesRepository,
        clock: AppClock,
        ioDispatcher: CoroutineDispatcher,
    ): DogfoodTelemetryHook =
        DebugDogfoodTracker(
            context = context,
            transactionRepository = transactionRepository,
            dayMarkRepository = dayMarkRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
            ioDispatcher = ioDispatcher,
        )

    @Composable
    fun Content(
        container: AppContainer,
        onNavigateBack: () -> Unit,
    ) {
        DebugDogfoodScreen(
            container = container,
            onNavigateBack = onNavigateBack,
        )
    }
}
