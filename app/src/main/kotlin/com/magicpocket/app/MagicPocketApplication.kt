package com.magicpocket.app

import android.app.Application
import com.magicpocket.app.di.AppContainer

class MagicPocketApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
