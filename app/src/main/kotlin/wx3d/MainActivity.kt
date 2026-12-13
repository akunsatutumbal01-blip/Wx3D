package wx3d

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import wx3d.core.Primitives
import wx3d.render.Viewport

class MainActivity : ComponentActivity() {
    private val viewport by lazy { Viewport(this) }
    private val sceneFile by lazy { File(filesDir, "scene.wx3d") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewport.load(sceneFile)
        setContent {
            MaterialTheme {
                var tool by remember { mutableIntStateOf(0) }
                Column(Modifier.fillMaxSize().systemBarsPadding()) {
                    AndroidView({ viewport }, Modifier.weight(1f).fillMaxWidth())
                    BtnRow {
                        for ((i, name) in listOf("Orbit", "Move", "Rotate", "Scale").withIndex()) {
                            Btn(name, tool == i) {
                                tool = i
                                viewport.setTool(i)
                            }
                        }
                    }
                    BtnRow {
                        for ((name, make) in listOf(
                            "Cube" to Primitives::cube,
                            "Plane" to Primitives::plane,
                            "Sphere" to Primitives::sphere,
                            "Cylinder" to Primitives::cylinder,
                        )) {
                            Btn(name, true) { viewport.add(make()) }
                        }
                    }
                    BtnRow {
                        Btn("Undo") { viewport.undo() }
                        Btn("Redo") { viewport.redo() }
                        Btn("Delete") { viewport.delete() }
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
        try {
            viewport.save(sceneFile)
        } catch (e: Exception) {
            Log.e("Wx3D", "gagal simpan scene", e)
            Toast.makeText(this, "Gagal menyimpan scene", Toast.LENGTH_LONG).show()
        }
        super.onPause()
    }
}

@Composable
private fun BtnRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun RowScope.Btn(text: String, filled: Boolean = false, onClick: () -> Unit) =
    Button(
        onClick,
        Modifier.weight(1f),
        colors = if (filled) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
        contentPadding = PaddingValues(0.dp),
    ) { Text(text, maxLines = 1) }
