package io.github.roc9579.biliflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import io.github.roc9579.biliflow.data.SampleFeedRepository
import io.github.roc9579.biliflow.ui.feed.FeedScreen
import io.github.roc9579.biliflow.ui.theme.BiliFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            BiliFlowTheme {
                FeedScreen(repository = SampleFeedRepository())
            }
        }
    }
}
