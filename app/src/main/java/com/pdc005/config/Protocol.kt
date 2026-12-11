package com.pdc005.config

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/** PDC005 HID 协议：帧格式、存储结构与 PD 能力解码。 */
object Protocol {
    const val VID = 0x0716
    const val PID = 0x5105

    const val ADDR_VER = 0x08003000
    const val ADDR_SN = 0x080024FA
    const val ADDR_CAPS = 0x0800E800
    const val ADDR_CFG = 0x0800EC00

    const val NAK = 1
    const val ACK = 2
    const val PING = 3
    const val LOCK = 4
    const val UNLOCK = 5
    const val ERASE_PAGE = 8
    const val WRITE_MEM = 9
    const val READ_MEM = 10
    const val READ_BLOCK = 11

    val NAMES = mapOf(
        1 to "NAK", 2 to "ACK", 3 to "PING", 4 to "LOCK", 5 to "UNLOCK",
        8 to "ERASE_PAGE", 9 to "WRITE_MEM", 10 to "READ_MEM", 11 to "READ_BLOCK",
    )

    fun cmdName(cmd: Int) = NAMES[cmd] ?: "0x%02x".format(cmd)

    val FIXED = listOf(5000, 9000, 12000, 15000, 20000, 28000)
    val MODES = listOf("自定义电压", "自定义电压 + 电流", "固定档位", "固定档位 + 电流")

    /** 序列号字符映射表 */
    val SBOX: ByteArray = unhex(
        "28afbdd4788088d3a38dcf386e97a2c077431170a047b99cf43a000ef095eed7ece850fbd5b3f3b1c6391a2ccb182ad99a7bdaa6c10c858e2fabb56707147a16ba73a4db34aa46197ee2e36b6fae25741b894b5153a85e1ffe2b5d138a6acd2922bb40716d864d7fd183b4c459b865c2923e5a3656ca991268b7b60408ad371533ce2021e660bf9426ffe58c05f1326909445cef9df53dea82faa52445dce063fde7d8c8bc4a795b919054be4e9b663b589f4f3f55a701027d4c75e1df1787847262491d488f2e8b31f7ccb0c9d6645727ed0a819306e4de3ca996101cf8c7e99e7c6cac7642415ffc0ff9c361a152b230030d980bddf6c5d22dd0f22335eb1e"
    )

    // ---------- 工具 ----------
    fun hex(a: ByteArray, from: Int = 0, to: Int = a.size): String =
        (from until to).joinToString(" ") { "%02x".format(a[it].toInt() and 0xFF) }

    fun unhex(s: String): ByteArray = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF

    fun sum(a: ByteArray, s: Int, e: Int): Int {
        var t = 0
        for (i in s until e) t += a.u(i)
        return t
    }

    fun le32(v: Int) = byteArrayOf(v.toByte(), (v ushr 8).toByte(), (v ushr 16).toByte(), (v ushr 24).toByte())

    /** 等同 JS 的 Number.prototype.toFixed（按 double 的精确值舍入）。 */
    private fun toFixed(v: Double, digits: Int): String = BigDecimal(v).setScale(digits, RoundingMode.HALF_UP).toPlainString()

    /** 等同 JS 的 String(+v.toFixed(digits))，去掉末尾的 0。 */
    private fun trim(v: Double, digits: Int): String {
        val d = BigDecimal(toFixed(v, digits))
        return if (d.signum() == 0) "0" else d.stripTrailingZeros().toPlainString()
    }

    /** 毫伏 → "15" / "3.3" / "15.02" */
    fun fV(mv: Int) = trim(mv / 1000.0, 2)

    /** 毫安 → "3.00" */
    fun fA(ma: Int) = toFixed(ma / 1000.0, 2)

    /** 毫瓦 → "100" / "27.5" */
    fun fW(mw: Int) = trim(mw / 1000.0, 1)

    // ---------- 帧：FF 55 | 6 字节时间戳 | cmd | len | data[52] | chk1 | chk2 ----------
    private val t0 by lazy { android.os.SystemClock.elapsedRealtime() }

    /** [now] 为毫秒时间戳（对应网页版的 performance.now()），只影响帧头中的时间字段。 */
    fun frame(
        cmd: Int,
        data: ByteArray = ByteArray(0),
        reply: Boolean = true,
        now: Long = android.os.SystemClock.elapsedRealtime() - t0,
    ): ByteArray {
        require(data.size <= 52)
        val f = ByteArray(64)
        val t = now and 0xFFFFFFFFL
        f[0] = 0xFF.toByte(); f[1] = 0x55
        f[2] = ((t / 1000) and 255).toByte()
        f[3] = ((t % 1000) and 255).toByte()
        f[4] = (((t / 30) and 0x7F) or (if (reply) 0x80L else 0L)).toByte()
        f[5] = ((t / 100) and 255).toByte()
        f[6] = ((t % 100) and 255).toByte()
        f[7] = ((t / 80) and 255).toByte()
        f[8] = cmd.toByte()
        f[9] = data.size.toByte()
        data.copyInto(f, 10)
        val s = sum(f, 8, 62)
        f[62] = (s and 255).toByte()
        f[63] = ((sum(f, 0, 8) + s) and 255).toByte()
        return f
    }

    class Packet(val cmd: Int, val len: Int, val buf: ByteArray)

    fun parse(f: ByteArray): Packet? {
        if (f.size < 64 || f.u(0) != 0xFF || f.u(1) != 0x55) return null
        val s = sum(f, 8, 62)
        if (f.u(62) != (s and 255) || f.u(63) != ((sum(f, 0, 8) + s) and 255)) return null
        return Packet(f.u(8), f.u(9), f.copyOfRange(10, 62))
    }

    // ---------- 诱骗设置（12 字节） ----------
    data class Cfg(
        val mode: Int = 0,
        val emark: Boolean = false,
        val epr: Boolean = false,
        val mV: Int = 15000,
        val mA: Int = 0,
        val ok: Boolean = true,
    )

    fun encCfg(c: Cfg): ByteArray {
        val b = ByteArray(12)
        b[0] = c.mode.toByte(); b[1] = if (c.emark) 1 else 0; b[2] = if (c.epr) 1 else 0
        b[3] = c.mV.toByte(); b[4] = (c.mV shr 8).toByte()
        b[5] = c.mA.toByte(); b[6] = (c.mA shr 8).toByte()
        b[11] = ((sum(b, 0, 11) + 0xA5) and 255).toByte()
        return b
    }

    fun decCfg(b: ByteArray) = Cfg(
        mode = b.u(0) and 3,
        emark = b.u(1) != 0,
        epr = b.u(2) != 0,
        mV = b.u(3) or (b.u(4) shl 8),
        mA = b.u(5) or (b.u(6) shl 8),
        ok = b.u(11) == ((sum(b, 0, 11) + 0xA5) and 255),
    )

    // ---------- 充电器 PD 能力（51 字节） ----------
    class Caps(val ok: Boolean, val spr: List<Int>, val epr: List<Int>)

    private fun rd32(b: ByteArray, o: Int) = b.u(o) or (b.u(o + 1) shl 8) or (b.u(o + 2) shl 16) or (b.u(o + 3) shl 24)

    fun decCaps(b: ByteArray): Caps {
        val spr = (0 until minOf(b.u(48), 7)).map { rd32(b, 4 + it * 4) }
        val epr = (0 until minOf(b.u(49), 4)).map { rd32(b, 32 + it * 4) }
        val ok = rd32(b, 0) == 0x12345678 && b.u(50) == ((sum(b, 0, 50) + 0xA5) and 255)
        return Caps(ok, spr, epr)
    }

    data class Pdo(
        val type: String,
        val lo: Int,
        val hi: Int,
        val v: String,
        val i: String,
        val ma: Int? = null,
        val mw: Int? = null,
        val i15: Int? = null,
        val i20: Int? = null,
    )

    fun pdo(p: Int): Pdo {
        val t = p ushr 30
        when (t) {
            0 -> {
                val v = (p ushr 10 and 0x3FF) * 50; val i = (p and 0x3FF) * 10
                return Pdo("固定", v, v, fV(v) + " V", fA(i) + " A", ma = i)
            }
            1 -> {
                val lo = (p ushr 10 and 0x3FF) * 50; val hi = (p ushr 20 and 0x3FF) * 50; val w = (p and 0x3FF) * 250
                return Pdo("电池", lo, hi, "${fV(lo)}–${fV(hi)} V", fW(w) + " W", mw = w)
            }
            2 -> {
                val lo = (p ushr 10 and 0x3FF) * 50; val hi = (p ushr 20 and 0x3FF) * 50; val i = (p and 0x3FF) * 10
                return Pdo("可变", lo, hi, "${fV(lo)}–${fV(hi)} V", fA(i) + " A", ma = i)
            }
        }
        return when (p ushr 28 and 3) {
            0 -> {
                val lo = (p ushr 8 and 0xFF) * 100; val hi = (p ushr 17 and 0xFF) * 100; val i = (p and 0x7F) * 50
                Pdo("PPS", lo, hi, "${fV(lo)}–${fV(hi)} V", fA(i) + " A", ma = i)
            }
            1 -> {
                val lo = (p ushr 8 and 0xFF) * 100; val hi = (p ushr 17 and 0x1FF) * 100; val w = (p and 0xFF) * 1000
                Pdo("EPR AVS", lo, hi, "${fV(lo)}–${fV(hi)} V", fW(w) + " W", mw = w)
            }
            2 -> {
                val a = (p ushr 10 and 0x3FF) * 10; val c = (p and 0x3FF) * 10
                Pdo("SPR AVS", 9000, 20000, "9–20 V", "${fA(a)} / ${fA(c)} A", i15 = a, i20 = c)
            }
            else -> Pdo("未知", 0, 0, "—", "—")
        }
    }

    /** 0 = 不覆盖；1 = 电压覆盖但电流超限；2 = 完全覆盖 */
    fun covers(d: Pdo, mv: Int, ma: Int): Int {
        if (mv < d.lo || mv > d.hi || (d.type == "固定" && mv != d.lo)) return 0
        if (ma == 0) return 2
        val lim = d.ma ?: d.i15?.let { if (mv <= 15000) it else d.i20 }
        if (lim != null) return if (ma <= lim) 2 else 1
        val mw = d.mw ?: return 1
        return if (mv.toLong() * ma / 1000 <= mw) 2 else 1
    }

    // ---------- 表单校验 ----------
    data class Norm(val c: Cfg, val notes: List<String>, val err: String, val lockE: Boolean, val lockP: Boolean)

    fun nearest(mv: Int) = FIXED.reduce { x, y -> if (abs(y - mv) < abs(x - mv)) y else x }

    fun norm(form: Cfg): Norm {
        var c = form
        val notes = mutableListOf<String>()
        var err = ""
        var lockE = false
        var lockP = false
        if (c.mode >= 2) {
            if (c.mV !in FIXED) c = c.copy(mV = nearest(c.mV))
        } else if (c.mV !in 3300..28000) {
            err = "电压需在 3.3–28 V 之间"
        } else if (c.mV % 20 != 0) {
            c = c.copy(mV = c.mV - c.mV % 20)
            notes += "按 20 mV 步进取 ${fV(c.mV)} V"
        }
        if (c.mode and 1 != 0) {
            if (c.mA !in 50..5000) err = err.ifEmpty { "电流需在 0.05–5 A 之间" }
        } else {
            c = c.copy(mA = 0)
        }
        if (c.mV > 20000) {
            c = c.copy(epr = true, emark = true); lockE = true; lockP = true
            notes += "高于 20 V 需开启 EPR 和 E-Mark"
        }
        if (c.mode and 1 != 0 && c.mA > 3000) {
            c = c.copy(emark = true); lockE = true
            notes += "电流高于 3 A 需开启 E-Mark"
        }
        return Norm(c, notes, err, lockE, lockP)
    }
}
