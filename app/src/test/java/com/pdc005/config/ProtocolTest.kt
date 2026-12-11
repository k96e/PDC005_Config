package com.pdc005.config

import com.pdc005.config.Protocol.Cfg
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 用网页版 JS 生成的向量（src/test/resources/vectors.json）逐项比对 Kotlin 实现。 */
class ProtocolTest {
    private val v = JSONObject(javaClass.classLoader!!.getResource("vectors.json")!!.readText())

    private fun JSONArray.objs() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.bytes() = ByteArray(length()) { getInt(it).toByte() }
    private fun JSONObject.cfg() = Cfg(getInt("mode"), getBoolean("emark"), getBoolean("epr"), getInt("mV"), getInt("mA"))
    private fun JSONObject.optIntOrNull(k: String) = if (has(k)) getInt(k) else null

    @Test fun frames() {
        for (o in v.getJSONArray("frames").objs()) {
            val f = Protocol.frame(o.getInt("cmd"), o.getJSONArray("data").bytes(), o.getBoolean("reply"), o.getLong("t"))
            assertEquals(o.toString(), o.getString("hex"), Protocol.hex(f))
            val p = Protocol.parse(f)
            assertNotNull(p)
            assertEquals(o.getInt("cmd"), p!!.cmd)
            f[30] = (f[30] + 1).toByte()
            assertNull(Protocol.parse(f))
        }
    }

    @Test fun cfg() {
        for (o in v.getJSONArray("cfgs").objs()) {
            val c = o.getJSONObject("c").cfg()
            val b = Protocol.encCfg(c)
            assertEquals(o.getString("hex"), Protocol.hex(b))
            assertEquals(c, Protocol.decCfg(b))
        }
    }

    @Test fun pdos() {
        for (o in v.getJSONArray("pdos").objs()) {
            val d = o.getJSONObject("d")
            val k = Protocol.pdo(o.getInt("p"))
            val msg = "p=%08x".format(o.getInt("p"))
            assertEquals(msg, d.getString("type"), k.type)
            assertEquals(msg, d.getInt("lo"), k.lo)
            assertEquals(msg, d.getInt("hi"), k.hi)
            assertEquals(msg, d.getString("v"), k.v)
            assertEquals(msg, d.getString("i"), k.i)
            assertEquals(msg, d.optIntOrNull("ma"), k.ma)
            assertEquals(msg, d.optIntOrNull("mw"), k.mw)
            assertEquals(msg, d.optIntOrNull("i15"), k.i15)
            assertEquals(msg, d.optIntOrNull("i20"), k.i20)
        }
    }

    @Test fun covers() {
        for (o in v.getJSONArray("covers").objs()) {
            assertEquals(o.toString(), o.getInt("k"), Protocol.covers(Protocol.pdo(o.getInt("p")), o.getInt("mv"), o.getInt("ma")))
        }
    }

    @Test fun norm() {
        for (o in v.getJSONArray("norms").objs()) {
            val r = o.getJSONObject("r")
            val n = Protocol.norm(o.getJSONObject("f").cfg())
            val msg = o.toString()
            assertEquals(msg, r.getJSONObject("c").cfg(), n.c)
            assertEquals(msg, r.getString("err"), n.err)
            assertEquals(msg, r.getBoolean("lockE"), n.lockE)
            assertEquals(msg, r.getBoolean("lockP"), n.lockP)
            val notes = r.getJSONArray("notes")
            assertEquals(msg, (0 until notes.length()).map { notes.getString(it) }, n.notes)
        }
    }

    @Test fun format() {
        for (o in v.getJSONArray("fmt").objs()) {
            val x = o.getInt("v")
            assertEquals(o.toString(), o.getString("fV"), Protocol.fV(x))
            assertEquals(o.toString(), o.getString("fA"), Protocol.fA(x))
            assertEquals(o.toString(), o.getString("fW"), Protocol.fW(x))
        }
    }

    @Test fun caps() {
        for (o in v.getJSONArray("caps").objs()) {
            val c = Protocol.decCaps(Protocol.unhex(o.getString("hex").replace(" ", "")))
            val r = o.getJSONObject("r")
            assertEquals(r.getBoolean("ok"), c.ok)
            val spr = r.getJSONArray("spr"); val epr = r.getJSONArray("epr")
            assertEquals((0 until spr.length()).map { spr.getLong(it) }, c.spr.map { it.toLong() and 0xFFFFFFFFL })
            assertEquals((0 until epr.length()).map { epr.getLong(it) }, c.epr.map { it.toLong() and 0xFFFFFFFFL })
        }
    }

    @Test fun sbox() = assertEquals(v.getString("sbox"), Protocol.hex(Protocol.SBOX))
}
