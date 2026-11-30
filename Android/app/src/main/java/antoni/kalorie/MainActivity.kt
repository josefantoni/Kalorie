package antoni.kalorie

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import antoni.kalorie.application.KalorieApp
import antoni.kalorie.core.extensions.withDynamicTypeLimit

class MainActivity : ComponentActivity() {

    // MARK: - Functions

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withDynamicTypeLimit())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KalorieApp()
        }
    }

    // The manifest keeps the activity alive across these changes (ADR 0052), so what onCreate and
    // the XML theme resolve only once has to be applied again.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
        window.setBackgroundDrawableResource(R.color.window_background)
    }
}
