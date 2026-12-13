package wx3d.render

import android.content.Context
import android.opengl.GLES20 as G
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import wx3d.core.Mesh
import wx3d.io.Project

private const val VS = """
uniform mat4 uMvp;
uniform mat4 uRot;
attribute vec3 aPos;
attribute vec3 aNrm;
varying vec3 vNrm;
void main() { vNrm = (uRot * vec4(aNrm, 0.0)).xyz; gl_Position = uMvp * vec4(aPos, 1.0); }
"""

private const val FS = """
precision mediump float;
uniform vec3 uColor;
varying vec3 vNrm;
void main() {
    float l = max(dot(normalize(vNrm), normalize(vec3(0.4, 0.8, 0.5))), 0.0);
    gl_FragColor = vec4(uColor * (0.25 + 0.75 * l), 1.0);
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

/** xf = [x, y, z, rotX, rotY, skala]. Buffer dipakai bersama antar salinan (snapshot undo). */
internal class Obj private constructor(
    val mesh: Mesh,
    val pos: FloatBuffer,
    val nrm: FloatBuffer,
    val idx: ShortBuffer,
    val xf: FloatArray,
) {
    constructor(mesh: Mesh, xf: FloatArray) :
        this(mesh, fb(mesh.pos), fb(mesh.nrm), sb(mesh.idx), xf)

    fun dup() = Obj(mesh, pos, nrm, idx, xf.copyOf())
}

internal class Gl : GLSurfaceView.Renderer {
    val objects = ArrayList<Obj>()
    var sel = -1
    var tool = 0 // 0 orbit, 1 move, 2 rotate, 3 scale
    var fresh = false // gesture baru: snapshot undo diambil sebelum edit pertama
    private var yaw = 30f
    private var pitch = 25f
    private var dist = 9f
    private var w = 1
    private var h = 1
    private val target = floatArrayOf(0f, 0f, 0f)
    private val past = ArrayList<List<Obj>>()
    private val future = ArrayList<List<Obj>>()
    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val model = FloatArray(16)
    private val rot = FloatArray(16)
    private val tmp = FloatArray(16)
    private val mvp = FloatArray(16)
    private var uMvp = 0
    private var uRot = 0
    private var uColor = 0
    private var aPos = 0
    private var aNrm = 0

    // Vertex 0-1 = sumbu X, 2-3 = sumbu Z, 4-83 = garis grid. y sedikit di bawah 0 supaya plane di y=0 menutupinya tanpa z-fighting.
    private val grid = fb(
        FloatArray(84 * 3).also { a ->
            var n = 0
            fun v(x: Float, z: Float) {
                a[n++] = x
                a[n++] = -0.002f
                a[n++] = z
            }
            v(-10f, 0f); v(10f, 0f); v(0f, -10f); v(0f, 10f)
            for (i in -10..10) if (i != 0) {
                v(-10f, i.toFloat()); v(10f, i.toFloat())
                v(i.toFloat(), -10f); v(i.toFloat(), 10f)
            }
        },
    )

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        val prog = G.glCreateProgram()
        G.glAttachShader(prog, shader(G.GL_VERTEX_SHADER, VS))
        G.glAttachShader(prog, shader(G.GL_FRAGMENT_SHADER, FS))
        G.glLinkProgram(prog)
        G.glUseProgram(prog)
        uMvp = G.glGetUniformLocation(prog, "uMvp")
        uRot = G.glGetUniformLocation(prog, "uRot")
        uColor = G.glGetUniformLocation(prog, "uColor")
        aPos = G.glGetAttribLocation(prog, "aPos")
        aNrm = G.glGetAttribLocation(prog, "aNrm")
        G.glEnableVertexAttribArray(aPos)
        G.glEnableVertexAttribArray(aNrm)
        G.glEnable(G.GL_DEPTH_TEST)
        G.glClearColor(0.16f, 0.16f, 0.18f, 1f)
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        w = width
        h = height
        G.glViewport(0, 0, width, height)
        Matrix.perspectiveM(proj, 0, 45f, width.toFloat() / height, 0.1f, 200f)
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
        drawGrid()
        objects.forEachIndexed { i, o ->
            Matrix.setIdentityM(rot, 0)
            Matrix.rotateM(rot, 0, o.xf[4], 0f, 1f, 0f)
            Matrix.rotateM(rot, 0, o.xf[3], 1f, 0f, 0f)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, o.xf[0], o.xf[1], o.xf[2])
            Matrix.multiplyMM(tmp, 0, model, 0, rot, 0)
            Matrix.scaleM(tmp, 0, o.xf[5], o.xf[5], o.xf[5])
            Matrix.multiplyMM(mvp, 0, vp, 0, tmp, 0)
            G.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
            G.glUniformMatrix4fv(uRot, 1, false, rot, 0)
            if (i == sel) G.glUniform3f(uColor, 1f, 0.6f, 0.2f) else G.glUniform3f(uColor, 0.8f, 0.8f, 0.85f)
            G.glVertexAttribPointer(aPos, 3, G.GL_FLOAT, false, 0, o.pos)
            G.glVertexAttribPointer(aNrm, 3, G.GL_FLOAT, false, 0, o.nrm)
            G.glDrawElements(G.GL_TRIANGLES, o.mesh.idx.size, G.GL_UNSIGNED_SHORT, o.idx)
        }
    }

    private fun drawGrid() {
        Matrix.setIdentityM(rot, 0)
        G.glUniformMatrix4fv(uMvp, 1, false, vp, 0)
        G.glUniformMatrix4fv(uRot, 1, false, rot, 0)
        // Normal konstan searah cahaya di FS -> kecerahan penuh (tanpa shading); array normal harus mati agar tidak membaca buffer objek.
        G.glDisableVertexAttribArray(aNrm)
        G.glVertexAttrib3f(aNrm, 0.4f, 0.8f, 0.5f)
        G.glVertexAttribPointer(aPos, 3, G.GL_FLOAT, false, 0, grid)
        G.glUniform3f(uColor, 0.32f, 0.32f, 0.36f)
        G.glDrawArrays(G.GL_LINES, 4, 80)
        G.glUniform3f(uColor, 0.8f, 0.2f, 0.2f)
        G.glDrawArrays(G.GL_LINES, 0, 2)
        G.glUniform3f(uColor, 0.25f, 0.45f, 0.9f)
        G.glDrawArrays(G.GL_LINES, 2, 2)
        G.glEnableVertexAttribArray(aNrm)
    }

    // --- kamera ---

    fun orbit(dx: Float, dy: Float) {
        yaw -= dx * 0.4f
        pitch = (pitch + dy * 0.4f).coerceIn(-89f, 89f)
    }

    fun zoom(ratio: Float) {
        dist = (dist / ratio).coerceIn(1.5f, 60f)
    }

    /** Gerakan jari (px) -> vektor dunia di bidang layar, kira-kira 1:1 di jarak target. */
    private fun world(dx: Float, dy: Float): FloatArray {
        val y = Math.toRadians(yaw.toDouble())
        val p = Math.toRadians(pitch.toDouble())
        val r = floatArrayOf(cos(y).toFloat(), 0f, -sin(y).toFloat())
        val u = floatArrayOf((-sin(y) * sin(p)).toFloat(), cos(p).toFloat(), (-cos(y) * sin(p)).toFloat())
        val k = 0.83f * dist / h
        return FloatArray(3) { (r[it] * dx - u[it] * dy) * k }
    }

    fun pan(dx: Float, dy: Float) {
        val v = world(dx, dy)
        for (i in 0..2) target[i] -= v[i]
    }

    // --- undo/redo ---

    private fun copy() = objects.map { it.dup() }

    fun snap() {
        past.add(copy())
        future.clear()
    }

    private fun restore(state: List<Obj>) {
        objects.clear()
        objects.addAll(state)
        sel = sel.coerceAtMost(objects.lastIndex)
    }

    fun undo() {
        if (past.isEmpty()) return
        future.add(copy())
        restore(past.removeAt(past.lastIndex))
    }

    fun redo() {
        if (future.isEmpty()) return
        past.add(copy())
        restore(future.removeAt(future.lastIndex))
    }

    // --- seleksi + edit objek ---

    /** shortcut: bola pembatas, bukan segitiga; ganti raycast segitiga di Fase 3 (edit mode). */
    fun pick(x: Float, y: Float) {
        val inv = FloatArray(16)
        Matrix.invertM(inv, 0, vp, 0)
        val nx = 2f * x / w - 1f
        val ny = 1f - 2f * y / h
        val a = unproject(inv, nx, ny, -1f)
        val b = unproject(inv, nx, ny, 1f)
        val d = FloatArray(3) { b[it] - a[it] }
        val len = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
        for (i in 0..2) d[i] /= len
        var best = -1
        var bestT = Float.MAX_VALUE
        objects.forEachIndexed { i, o ->
            val r = o.mesh.radius * o.xf[5]
            val oc = FloatArray(3) { a[it] - o.xf[it] }
            val bq = oc[0] * d[0] + oc[1] * d[1] + oc[2] * d[2]
            val disc = bq * bq - (oc[0] * oc[0] + oc[1] * oc[1] + oc[2] * oc[2] - r * r)
            if (disc >= 0f) {
                val t = -bq - sqrt(disc)
                if (t >= 0f && t < bestT) {
                    bestT = t
                    best = i
                }
            }
        }
        sel = best
    }

    private fun unproject(inv: FloatArray, nx: Float, ny: Float, nz: Float): FloatArray {
        val out = FloatArray(4)
        Matrix.multiplyMV(out, 0, inv, 0, floatArrayOf(nx, ny, nz, 1f), 0)
        return FloatArray(3) { out[it] / out[3] }
    }

    fun edit(dx: Float, dy: Float) {
        val o = objects.getOrNull(sel) ?: return
        if (fresh) {
            snap()
            fresh = false
        }
        when (tool) {
            1 -> {
                val v = world(dx, dy)
                for (i in 0..2) o.xf[i] += v[i]
            }
            2 -> {
                o.xf[4] += dx * 0.5f
                o.xf[3] += dy * 0.5f
            }
            3 -> o.xf[5] = (o.xf[5] * (1f - dy * 0.005f)).coerceIn(0.05f, 50f)
        }
    }

    fun delete() {
        if (sel !in objects.indices) return
        snap()
        objects.removeAt(sel)
        sel = -1
    }
}

/** Orbit/pan/zoom/tap-select/edit objek. 1 jari: orbit (mode Orbit) atau edit objek terpilih; 2 jari: pan + pinch. */
class Viewport(context: Context) : GLSurfaceView(context) {
    private val gl = Gl()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var px = 0f
    private var py = 0f
    private var span = 0f
    private var count = 0
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    init {
        setEGLContextClientVersion(2)
        setRenderer(gl)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun add(mesh: Mesh) {
        queueEvent {
            gl.snap()
            gl.objects.add(Obj(mesh, floatArrayOf(gl.objects.size * 3f, 0f, 0f, 0f, 0f, 1f)))
            gl.sel = gl.objects.lastIndex
        }
        requestRender()
    }

    fun setTool(t: Int) {
        queueEvent { gl.tool = t }
    }

    fun undo() {
        queueEvent { gl.undo() }
        requestRender()
    }

    fun redo() {
        queueEvent { gl.redo() }
        requestRender()
    }

    fun delete() {
        queueEvent { gl.delete() }
        requestRender()
    }

    /** Panggil setelah onPause(): thread GL sudah berhenti, jadi aman membaca objek dari thread UI. */
    fun save(file: File) = Project.write(file, gl.objects.map { it.mesh to it.xf })

    fun load(file: File) {
        if (!file.exists()) return
        val items = try {
            Project.read(file)
        } catch (e: Exception) {
            Log.e("Wx3D", "scene rusak, disimpan sebagai .bak", e)
            file.renameTo(File(file.path + ".bak"))
            return
        }
        queueEvent { gl.objects.addAll(items.map { Obj(it.first, it.second) }) }
        requestRender()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val c = e.pointerCount
        val cx = (0 until c).sumOf { e.getX(it).toDouble() }.toFloat() / c
        val cy = (0 until c).sumOf { e.getY(it).toDouble() }.toFloat() / c
        val sp = if (c > 1) hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)) else 0f
        val move = e.actionMasked == MotionEvent.ACTION_MOVE
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                moved = false
                queueEvent { gl.fresh = true }
            }
            MotionEvent.ACTION_POINTER_DOWN -> moved = true
            MotionEvent.ACTION_MOVE -> if (hypot(e.x - downX, e.y - downY) > slop) moved = true
            MotionEvent.ACTION_UP -> if (!moved && e.eventTime - e.downTime < 300) {
                val x = e.x
                val y = e.y
                queueEvent { gl.pick(x, y) }
                requestRender()
            }
        }
        if (move && c == count) {
            val dx = cx - px
            val dy = cy - py
            val ratio = if (c > 1 && span > 0f) sp / span else 1f
            queueEvent {
                when {
                    c > 1 -> { gl.pan(dx, dy); gl.zoom(ratio) }
                    gl.tool == 0 -> gl.orbit(dx, dy)
                    else -> gl.edit(dx, dy)
                }
            }
            requestRender()
        }
        px = cx
        py = cy
        span = sp
        count = if (move) c else 0 // event non-move = baseline ulang, hindari lompatan saat jari naik/turun
        return true
    }
}
