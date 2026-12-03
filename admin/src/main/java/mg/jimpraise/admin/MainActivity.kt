package mg.jimpraise.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import mg.jimpraise.core.BgBrush
import mg.jimpraise.core.JimTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JimTheme {
                val vm: AdminVM = viewModel()
                Box(Modifier.fillMaxSize().background(BgBrush)) { AdminApp(vm) }
            }
        }
    }
}
