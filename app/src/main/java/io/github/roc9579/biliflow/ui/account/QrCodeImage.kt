package io.github.roc9579.biliflow.ui.account

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 把扫码登录接口下发的 URL 编码成本地二维码。
 *
 * 纯本地位图编码，不联网、不上传内容、不缓存到磁盘；白底保证手机扫码识别的对比度。
 */
@Composable
fun QrCodeImage(content: String, modifier: Modifier = Modifier, sizePx: Int = 512) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, content, sizePx) {
        value = withContext(Dispatchers.Default) { encodeQr(content, sizePx) }
    }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = "扫码登录二维码",
            modifier = modifier
                .background(Color.White)
                .padding(8.dp)
        )
    }
}

private fun encodeQr(content: String, size: Int): ImageBitmap? = try {
    val matrix = QRCodeWriter().encode(
        content,
        BarcodeFormat.QR_CODE,
        size,
        size,
        mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
    )
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        val offset = y * size
        for (x in 0 until size) {
            pixels[offset + x] = if (matrix[x, y]) 0xFF101522.toInt() else 0xFFFFFFFF.toInt()
        }
    }
    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        .apply { setPixels(pixels, 0, size, 0, 0, size, size) }
        .asImageBitmap()
} catch (e: Exception) {
    null
}
