package io.github.roc9579.biliflow

import android.app.Application
import io.github.roc9579.biliflow.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class BiliFlowApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@BiliFlowApplication)
            modules(appModule)
        }
    }
}
