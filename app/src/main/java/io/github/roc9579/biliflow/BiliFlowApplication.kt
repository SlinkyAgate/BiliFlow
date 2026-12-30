package io.github.roc9579.biliflow

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import io.github.roc9579.biliflow.data.remote.BiliApiClient
import io.github.roc9579.biliflow.data.remote.BiliEndpoints
import io.github.roc9579.biliflow.di.appModule
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class BiliFlowApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@BiliFlowApplication)
            modules(appModule)
        }
    }

    /** Coil 3 需显式接入网络 fetcher；封面 CDN 与 API 共用同一套 UA / Referer 策略。 */
    override fun newImageLoader(context: Context): ImageLoader {
        val callFactory = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", BiliEndpoints.UA)
                    .apply {
                        if (BiliApiClient.usesBiliHeaders(chain.request().url.host)) {
                            header("Referer", BiliEndpoints.REFERER)
                        }
                    }
                    .build()
                chain.proceed(request)
            }
            .build()
        return ImageLoader.Builder(context)
            // 限制图片内存缓存占堆上限 10%，为双槽高清视频播放与预载保留充足 Java 堆空间
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.10)
                    .build()
            }
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { callFactory })) }
            .build()
    }
}
