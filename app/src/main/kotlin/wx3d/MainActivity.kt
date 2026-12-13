package wx3d

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import wx3d.core.Primitives
import wx3d.render.Viewport

class MainActivity : ComponentActivity() {
    private val viewport by lazy { Viewport(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().systemBarsPadding()) {
                    AndroidView({ viewport }, Modifier.weight(1f).fillMaxWidth())
                    Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(8.dp)) {
                        for ((name, make) in listOf(
                            "Cube" to Primitives::cube,
                            "Plane" to Primitives::plane,
                            "Sphere" to Primitives::sphere,
                            "Cylinder" to Primitives::cylinder,
                        )) {
                            Button({ viewport.add(make()) }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                                Text(name, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewport.onResume()
    }

    override fun onPause() {
        viewport.onPause()
        super.onPause()
    }
}
