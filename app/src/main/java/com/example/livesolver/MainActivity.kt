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
    val prefs = remember { ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE) }
    var url by remember { mutableStateOf(prefs.getString("url", "") ?: "") }
    var token by remember { mutableStateOf(prefs.getString("token", "") ?: "") }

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

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Live Screen AI Solver", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            url, { url = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Backend URL (https://.../solve)") }
        )
        OutlinedTextField(
            token, { token = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Token") }
        )
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                prefs.edit().putString("url", url.trim()).putString("token", token.trim()).apply()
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
            "Lần đầu: cấp quyền hiển thị trên ứng dụng khác và thông báo, rồi bấm lại. " +
                "Android sẽ hỏi xác nhận ghi màn hình mỗi phiên.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
