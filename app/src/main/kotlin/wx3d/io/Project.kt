package wx3d.io

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import wx3d.core.Mesh

/** Format .wx3d (biner): versi, jumlah objek, lalu per objek xf[6] + pos + nrm + idx. */
object Project {
    private const val VERSION = 1
    private const val MAX = 1_000_000

    fun write(file: File, items: List<Pair<Mesh, FloatArray>>) {
        val tmp = File(file.path + ".tmp") // tulis ke temp lalu rename: gagal di tengah tidak merusak file lama
        DataOutputStream(tmp.outputStream().buffered()).use { o ->
            o.writeInt(VERSION)
            o.writeInt(items.size)
            for ((m, xf) in items) {
                require(xf.size == 6)
                xf.forEach { o.writeFloat(it) }
                o.writeInt(m.pos.size)
                m.pos.forEach { o.writeFloat(it) }
                m.nrm.forEach { o.writeFloat(it) }
                o.writeInt(m.idx.size)
                m.idx.forEach { o.writeShort(it.toInt()) }
            }
        }
        check(tmp.renameTo(file)) { "rename gagal" }
    }

    private fun DataInputStream.count() = readInt().also { check(it in 0..MAX) }

    /** File = input tak tepercaya: ukuran dan indeks divalidasi sebelum jadi Mesh (indeks liar = crash native di GL). */
    fun read(file: File): List<Pair<Mesh, FloatArray>> =
        DataInputStream(file.inputStream().buffered()).use { i ->
            check(i.readInt() == VERSION) { "versi tidak dikenal" }
            List(i.count()) {
                val xf = FloatArray(6) { i.readFloat() }
                val pos = FloatArray(i.count()) { i.readFloat() }
                val nrm = FloatArray(pos.size) { i.readFloat() }
                val idx = ShortArray(i.count()) { i.readShort() }
                check(pos.size % 3 == 0 && idx.size % 3 == 0 && idx.all { (it.toInt() and 0xFFFF) < pos.size / 3 }) {
                    "mesh tidak valid"
                }
                Mesh(pos, nrm, idx) to xf
            }
        }
}
