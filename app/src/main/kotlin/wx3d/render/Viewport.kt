package wx3d.render

import android.content.Context
import android.opengl.GLES20 as G
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import wx3d.core.Mesh

private const val VS = """
uniform mat4 uMvp;
attribute vec3 aPos;
attribute vec3 aNrm;
varying vec3 vNrm;
void main() { vNrm = aNrm; gl_Position = uMvp * vec4(aPos, 1.0); }
"""

private const val FS = """
precision mediump float;
varying vec3 vNrm;
void main() {
    float l = max(dot(normalize(vNrm), normalize(vec3(0.4, 0.8, 0.5))), 0.0);
    gl_FragColor = vec4(vec3(0.8, 0.8, 0.85) * (0.25 + 0.75 * l), 1.0);
}
"""

private fun shader(type: Int, src: String): Int {
    val s = G.glCreateShader(type)
    G.glShaderSource(s, src)
    G.glCompileShader(s)
    val ok = IntArray(1)
    G.glGetShaderiv(s, G.GL_COMPILE_STATUS, ok, 0)
    check(ok[0] != 0) { G.glGetShaderInfoLog(s) }
    return s
}

private fun fb(a: FloatArray) =
    ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }

private fun sb(a: ShortArray) =
    ByteBuffer.allocateDirect(a.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply { put(a); position(0) }

internal class Obj(val mesh: Mesh, val x: Float) {
    val pos = fb(mesh.pos)
    val nrm = fb(mesh.nrm)
    val idx = sb(mesh.idx)
}

internal class Gl : GLSurfaceView.Renderer {
    val objects = ArrayList<Obj>()
    var yaw = 30f
    var pitch = 25f
    var dist = 9f
    private val target = floatArrayOf(0f, 0f, 0f)
    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private var uMvp = 0
    private var aPos = 0
    private var aNrm = 0

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        val prog = G.glCreateProgram()
        G.glAttachShader(prog, shader(G.GL_VERTEX_SHADER, VS))
        G.glAttachShader(prog, shader(G.GL_FRAGMENT_SHADER, FS))
        G.glLinkProgram(prog)
        G.glUseProgram(prog)
        uMvp = G.glGetUniformLocation(prog, "uMvp")
        aPos = G.glGetAttribLocation(prog, "aPos")
        aNrm = G.glGetAttribLocation(prog, "aNrm")
        G.glEnableVertexAttribArray(aPos)
        G.glEnableVertexAttribArray(aNrm)
        G.glEnable(G.GL_DEPTH_TEST)
        G.glClearColor(0.16f, 0.16f, 0.18f, 1f)
    }

    override fun onSurfaceChanged(unused: GL10?, w: Int, h: Int) {
        G.glViewport(0, 0, w, h)
        Matrix.perspectiveM(proj, 0, 45f, w.toFloat() / h, 0.1f, 200f)
    }

    override fun onDrawFrame(unused: GL10?) {
        G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        val y = Math.toRadians(yaw.toDouble())
        val p = Math.toRadians(pitch.toDouble())
        Matrix.setLookAtM(
            view, 0,
            target[0] + (dist * cos(p) * sin(y)).toFloat(),
            target[1] + (dist * sin(p)).toFloat(),
            target[2] + (dist * cos(p) * cos(y)).toFloat(),
            target[0], target[1], target[2],
            0f, 1f, 0f,
        )
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        for (o in objects) {
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, o.x, 0f, 0f)
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
            G.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
            G.glVertexAttribPointer(aPos, 3, G.GL_FLOAT, false, 0, o.pos)
            G.glVertexAttribPointer(aNrm, 3, G.GL_FLOAT, false, 0, o.nrm)
            G.glDrawElements(G.GL_TRIANGLES, o.mesh.idx.size, G.GL_UNSIGNED_SHORT, o.idx)
        }
    }

    fun orbit(dx: Float, dy: Float) {
        yaw -= dx * 0.4f
        pitch = (pitch + dy * 0.4f).coerceIn(-89f, 89f)
    }

    fun zoom(ratio: Float) {
        dist = (dist / ratio).coerceIn(1.5f, 60f)
    }

    fun pan(dx: Float, dy: Float) {
        val y = Math.toRadians(yaw.toDouble())
        val p = Math.toRadians(pitch.toDouble())
        val k = dist * 0.002f
        val r = floatArrayOf(cos(y).toFloat(), 0f, -sin(y).toFloat())
        val u = floatArrayOf((-sin(y) * sin(p)).toFloat(), cos(p).toFloat(), (-cos(y) * sin(p)).toFloat())
        for (i in 0..2) target[i] += (-r[i] * dx + u[i] * dy) * k
    }
}

/** 1 jari = orbit, 2 jari = pan + pinch zoom. */
class Viewport(context: Context) : GLSurfaceView(context) {
    private val gl = Gl()
    private var px = 0f
    private var py = 0f
    private var span = 0f
    private var count = 0

    init {
        setEGLContextClientVersion(2)
        setRenderer(gl)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun add(mesh: Mesh) {
        queueEvent { gl.objects.add(Obj(mesh, gl.objects.size * 3f)) }
        requestRender()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val c = e.pointerCount
        val cx = (0 until c).sumOf { e.getX(it).toDouble() }.toFloat() / c
        val cy = (0 until c).sumOf { e.getY(it).toDouble() }.toFloat() / c
        val sp = if (c > 1) hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)) else 0f
        val move = e.actionMasked == MotionEvent.ACTION_MOVE
        if (move && c == count) {
            val dx = cx - px
            val dy = cy - py
            val ratio = if (c > 1 && span > 0f) sp / span else 1f
            queueEvent { if (c == 1) gl.orbit(dx, dy) else { gl.pan(dx, dy); gl.zoom(ratio) } }
            requestRender()
        }
        px = cx
        py = cy
        span = sp
        count = if (move) c else 0 // event non-move = baseline ulang, hindari lompatan saat jari naik/turun
        return true
    }
}
