package io.github.roc9579.biliflow.di

import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.SampleFeedRepository
import io.github.roc9579.biliflow.player.PlayerController
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val appModule = module {
    single { OkHttpClient.Builder().build() }
    single { PlayerController(androidContext()) }
    single<FeedRepository> { SampleFeedRepository() }
}
