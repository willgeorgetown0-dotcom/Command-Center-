package com.example.hardware

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private val streamHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
}

@Composable
fun IpCameraStreamPlayer(
    streamUrl: String,
    streamType: String,
    refreshNonce: Int,
    modifier: Modifier = Modifier,
) {
    var currentFrame by remember(streamUrl, streamType) { mutableStateOf<ImageBitmap?>(null) }
    var errorMessage by remember(streamUrl, streamType, refreshNonce) { mutableStateOf<String?>(null) }
    var connecting by remember(streamUrl, streamType, refreshNonce) { mutableStateOf(true) }

    LaunchedEffect(streamUrl, streamType, refreshNonce) {
        connecting = true
        errorMessage = null
        withContext(Dispatchers.IO) {
            if (streamType == "hls") {
                // Verify HLS playlist reachability for diagnostics
                try {
                    val req = Request.Builder().url(streamUrl).build()
                    streamHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            errorMessage = "HLS HTTP ${resp.code} — Check MediaMTX or camera stream"
                        } else {
                            errorMessage = "HLS playlist reachable (${resp.code}). Use an HLS player or MJPEG stream for frame decoding."
                        }
                    }
                } catch (e: Exception) {
                    errorMessage = "Cannot reach HLS stream: ${e.localizedMessage ?: "Network error"}"
                } finally {
                    connecting = false
                }
                return@withContext
            }

            if (streamType == "image") {
                while (isActive) {
                    try {
                        val separator = if (streamUrl.contains("?")) "&" else "?"
                        val req = Request.Builder().url("$streamUrl${separator}t=${System.currentTimeMillis()}").build()
                        streamHttpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) {
                                errorMessage = "Snapshot HTTP ${resp.code}"
                            } else {
                                val bytes = resp.body?.bytes()
                                val bmp = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                                if (bmp != null) {
                                    currentFrame = bmp.asImageBitmap()
                                    errorMessage = null
                                } else {
                                    errorMessage = "Invalid JPEG snapshot payload"
                                }
                            }
                        }
                    } catch (e: Exception) {
                        errorMessage = "Snapshot unreachable: ${e.localizedMessage ?: "Check WiFi"}"
                    } finally {
                        connecting = false
                    }
                    delay(2000L)
                }
                return@withContext
            }

            // Default: MJPEG multipart stream reader
            try {
                val req = Request.Builder().url(streamUrl).build()
                streamHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        errorMessage = "Stream HTTP ${resp.code} — Check same WiFi & URL"
                        connecting = false
                        return@withContext
                    }
                    val input = resp.body?.byteStream()
                    if (input == null) {
                        errorMessage = "Empty stream body"
                        connecting = false
                        return@withContext
                    }
                    val frameBuffer = ByteArrayOutputStream(65536)
                    val readBuf = ByteArray(8192)
                    var inJpeg = false
                    var prevByte = -1
                    while (isActive) {
                        val read = input.read(readBuf)
                        if (read == -1) break
                        for (i in 0 until read) {
                            val b = readBuf[i].toInt() and 0xFF
                            if (!inJpeg) {
                                if (prevByte == 0xFF && b == 0xD8) {
                                    frameBuffer.reset()
                                    frameBuffer.write(0xFF)
                                    frameBuffer.write(0xD8)
                                    inJpeg = true
                                }
                            } else {
                                frameBuffer.write(b)
                                if (prevByte == 0xFF && b == 0xD9) {
                                    val bytes = frameBuffer.toByteArray()
                                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                    if (bmp != null) {
                                        currentFrame = bmp.asImageBitmap()
                                        errorMessage = null
                                        connecting = false
                                    }
                                    inJpeg = false
                                } else if (frameBuffer.size() > 2_000_000) {
                                    inJpeg = false
                                    frameBuffer.reset()
                                }
                            }
                            prevByte = b
                        }
                    }
                }
            } catch (e: Exception) {
                errorMessage = "Cannot load IP camera: ${e.localizedMessage ?: "Check WiFi & IP"}"
            } finally {
                connecting = false
            }
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val frame = currentFrame
        if (frame != null) {
            Image(
                bitmap = frame,
                contentDescription = "Live IP Camera Feed",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (connecting) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    strokeWidth = 2.5.dp,
                )
                Text(
                    text = "Connecting to camera...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.VideocamOff,
                    contentDescription = "Camera Stream Unavailable",
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = errorMessage ?: "No stream signal",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
