package com.example.livesolver

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Home() } }
    }
}

@Composable
private fun Home() {
    val ctx = LocalContext.current

    val projection = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        val data = r.data
        if (r.resultCode == Activity.RESULT_OK && data != null) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, ScreenCaptureService::class.java)
                    .setAction(ScreenCaptureService.ACTION_START)
                    .putExtra("code", r.resultCode)
                    .putExtra("data", data)
            )
        }
    }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val prefs = remember { ctx.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var key by remember { mutableStateOf(prefs.getString("key", "").orEmpty()) }
    var model by remember { mutableStateOf(prefs.getString("model", "gemini-3.8-flash").orEmpty()) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Live Screen AI Solver", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = key, singleLine = true, modifier = Modifier.fillMaxWidth(),
            onValueChange = { key = it; prefs.edit().putString("key", it).apply() },
            label = { Text("Gemini API key (lấy từ Google AI Studio)") },
            visualTransformation = PasswordVisualTransformation()
        )
        OutlinedTextField(
            value = model, singleLine = true, modifier = Modifier.fillMaxWidth(),
            onValueChange = { model = it; prefs.edit().putString("model", it).apply() },
            label = { Text("Model") }
        )
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (!Settings.canDrawOverlays(ctx)) {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                    )
                    return@Button
                }
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return@Button
                }
                val mpm = ctx.getSystemService(MediaProjectionManager::class.java)
                projection.launch(mpm.createScreenCaptureIntent())
            }
        ) { Text("Bật nhận diện màn hình") }
        Text(
            "Có Gemini API key: câu hỏi OCR sẽ tự gửi tới Gemini và đáp án hiện trong cửa sổ nổi. " +
                "Model mặc định: gemini-3.8-flash. Đổi key hoặc model thì dừng rồi bật lại.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
