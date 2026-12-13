package wx3d.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class Mesh(val pos: FloatArray, val nrm: FloatArray, val idx: ShortArray) {
    /** Radius bola pembatas (mesh berpusat di origin), dipakai picking. */
    val radius = (pos.indices step 3).maxOf { sqrt(pos[it] * pos[it] + pos[it + 1] * pos[it + 1] + pos[it + 2] * pos[it + 2]) }
}

private class Builder {
    val p = ArrayList<Float>()
    val n = ArrayList<Float>()
    val i = ArrayList<Int>()

    fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Int {
        p.addAll(listOf(x, y, z))
        n.addAll(listOf(nx, ny, nz))
        return p.size / 3 - 1
    }

    fun tri(a: Int, b: Int, c: Int) {
        i.addAll(listOf(a, b, c))
    }

    fun build(): Mesh {
        check(i.all { it in 0 until p.size / 3 })
        return Mesh(p.toFloatArray(), n.toFloatArray(), ShortArray(i.size) { i[it].toShort() })
    }
}

object Primitives {
    // Per sisi: normal, u, v (u x v = normal). Ukuran default Blender: cube 2x2x2, sphere r=1.
    private val faces = arrayOf(
        floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f),
        floatArrayOf(-1f, 0f, 0f, 0f, 0f, 1f, 0f, 1f, 0f),
        floatArrayOf(0f, 1f, 0f, 0f, 0f, 1f, 1f, 0f, 0f),
        floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f),
        floatArrayOf(0f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f),
        floatArrayOf(0f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 0f),
    )

    fun cube(): Mesh = Builder().apply {
        for (f in faces) {
            val q = IntArray(4) { k ->
                val su = if (k == 1 || k == 2) 1f else -1f
                val sv = if (k >= 2) 1f else -1f
                v(
                    f[0] + su * f[3] + sv * f[6],
                    f[1] + su * f[4] + sv * f[7],
                    f[2] + su * f[5] + sv * f[8],
                    f[0], f[1], f[2],
                )
            }
            tri(q[0], q[1], q[2])
            tri(q[0], q[2], q[3])
        }
    }.build()

    fun plane(): Mesh = Builder().apply {
        val a = v(-1f, 0f, 1f, 0f, 1f, 0f)
        val b = v(1f, 0f, 1f, 0f, 1f, 0f)
        val c = v(1f, 0f, -1f, 0f, 1f, 0f)
        val d = v(-1f, 0f, -1f, 0f, 1f, 0f)
        tri(a, b, c)
        tri(a, c, d)
    }.build()

    fun sphere(): Mesh = Builder().apply {
        val rings = 16
        val segs = 24
        for (r in 0..rings) for (s in 0..segs) {
            val ph = PI * r / rings
            val th = 2 * PI * s / segs
            val x = (sin(ph) * cos(th)).toFloat()
            val y = cos(ph).toFloat()
            val z = (sin(ph) * sin(th)).toFloat()
            v(x, y, z, x, y, z)
        }
        for (r in 0 until rings) for (s in 0 until segs) {
            val a = r * (segs + 1) + s
            val b = a + segs + 1
            tri(a, b, a + 1)
            tri(a + 1, b, b + 1)
        }
    }.build()

    fun cylinder(): Mesh = Builder().apply {
        val segs = 24
        for (j in 0..segs) {
            val cs = cos(2 * PI * j / segs).toFloat()
            val sn = sin(2 * PI * j / segs).toFloat()
            v(cs, -1f, sn, cs, 0f, sn)
            v(cs, 1f, sn, cs, 0f, sn)
        }
        for (j in 0 until segs) {
            val a = 2 * j
            tri(a, a + 1, a + 2)
            tri(a + 1, a + 3, a + 2)
        }
        for (y in floatArrayOf(-1f, 1f)) {
            val mid = v(0f, y, 0f, 0f, y, 0f)
            val ring = IntArray(segs + 1) { j ->
                v(cos(2 * PI * j / segs).toFloat(), y, sin(2 * PI * j / segs).toFloat(), 0f, y, 0f)
            }
            for (j in 0 until segs) tri(mid, ring[j], ring[j + 1])
        }
    }.build()
}
