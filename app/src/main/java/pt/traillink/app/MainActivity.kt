package pt.traillink.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import pt.traillink.app.ui.shell.TrailLinkApp
import pt.traillink.app.ui.theme.TrailLinkTheme

class MainActivity : ComponentActivity() {
    private val destination = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        destination.value = intent?.getStringExtra(EXTRA_DESTINATION)

        val container = (application as TrailLinkApplication).container
        setContent {
            val target by destination.collectAsState()
            TrailLinkTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    TrailLinkApp(
                        container = container,
                        destination = target,
                        onDestinationConsumed = { destination.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        destination.value = intent.getStringExtra(EXTRA_DESTINATION)
    }

    companion object {
        const val EXTRA_DESTINATION = "destination"
        const val DESTINATION_NOTIFICATIONS = "notifications"
        const val DESTINATION_CREATE_TRAIL = "create-trail"
    }
}
