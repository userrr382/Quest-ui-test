package com.example.questui

import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.questui.ui.CardboardInput
import com.example.questui.ui.QuestHome
import com.example.questui.ui.QuestTheme

class MainActivity : ComponentActivity() {
    // В режиме Cardboard любое касание экрана это кнопка шлема
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean =
        if (CardboardInput.handle(ev)) true else super.dispatchTouchEvent(ev)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Полноэкранный режим без системных панелей, как в шлеме
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            QuestTheme { QuestHome() }
        }
    }
}
