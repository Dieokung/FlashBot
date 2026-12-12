package com.autotext.assistant

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.autotext.assistant.engine.Engine
import com.autotext.assistant.service.CaptureService
import com.autotext.assistant.service.TapService
import com.autotext.assistant.ui.AppRoot

class MainActivity : ComponentActivity() {
    private val projLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, CaptureService::class.java).putExtra("code", r.resultCode).putExtra("data", data))
        } else Engine.log("ผู้ใช้ไม่อนุญาตการจับภาพหน้าจอ")
    }
    private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Engine.loadHistory()
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            AppRoot(
                onStart = ::requestStart,
                onStop = { CaptureService.emergencyStop(this) },
                onOpenA11y = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            )
        }
    }

    private fun requestStart() {
        if (TapService.instance == null) {
            Toast.makeText(this, "กรุณาเปิด Accessibility Service ของแอปนี้ก่อน", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        projLauncher.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    }
}
