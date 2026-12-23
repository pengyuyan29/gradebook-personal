package cn.gradebook.personal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.gradebook.personal.ui.GradeApp
import cn.gradebook.personal.ui.GradeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val model: GradeViewModel = viewModel()
            GradeTheme(
                mode = model.theme,
                reduceTransparency = model.reduceTransparency,
                reduceMotion = model.reduceMotion,
                glassOpacity = model.glassOpacity,
                glassBlur = model.glassBlur,
            ) {
                val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
                GradeApp(model)
            }
        }
    }
}
