package com.pdc005.config

import com.pdc005.config.Protocol.Packet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class PdcException(message: String) : Exception(message)

/**
 * PDC005 设备操作，命令顺序与官方上位机抓包一致。
 * [onLog] 在收发线程上调用：dir 为 "tx" / "rx"，packet 为 null 表示校验失败。
 */
class Pdc005Client(private val onLog: (dir: String, frame: ByteArray, packet: Packet?) -> Unit) {

    private var transport: UsbHidTransport? = null

    private class Waiter(val cmds: Set<Int>, val deferred: CompletableDeferred<Packet>)

    private val lock = Any()
    private val inbox = ArrayDeque<Packet>()
    private var waiter: Waiter? = null

    fun attach(t: UsbHidTransport) { transport = t }

    fun close() {
        val t = transport
        transport = null
        synchronized(lock) {
            waiter?.deferred?.completeExceptionally(PdcException("设备已断开"))
            waiter = null
            inbox.clear()
        }
        t?.close()
    }

    /** 由 USB 读线程调用。 */
    fun onReport(raw: ByteArray) {
        val f = if (raw.size == 65 && raw[0].toInt() == 0) raw.copyOfRange(1, 65) else raw
        val p = Protocol.parse(f)
        onLog("rx", f, p)
        if (p == null) return
        synchronized(lock) {
            val w = waiter
            if (w != null && p.cmd in w.cmds) {
                waiter = null
                w.deferred.complete(p)
                return
            }
            inbox.addLast(p)
            if (inbox.size > 64) inbox.removeFirst()
        }
    }

    private fun clearInbox() = synchronized(lock) { inbox.clear() }

    private suspend fun waitFor(cmds: Set<Int>, ms: Long = 1000): Packet {
        val d = synchronized(lock) {
            val i = inbox.indexOfFirst { it.cmd in cmds }
            if (i >= 0) return inbox.removeAt(i)
            CompletableDeferred<Packet>().also { waiter = Waiter(cmds, it) }
        }
        try {
            return withTimeout(ms) { d.await() }
        } catch (e: TimeoutCancellationException) {
            synchronized(lock) { if (waiter?.deferred === d) waiter = null }
            throw PdcException("设备无应答（" + cmds.joinToString("/") { Protocol.cmdName(it) } + "）")
        } finally {
            synchronized(lock) { if (waiter?.deferred === d) waiter = null }
        }
    }

    suspend fun send(cmd: Int, data: ByteArray = ByteArray(0), reply: Boolean = true) {
        val t = transport ?: throw PdcException("未连接设备")
        val f = Protocol.frame(cmd, data, reply)
        onLog("tx", f, Packet(cmd, data.size, f.copyOfRange(10, 62)))
        withContext(Dispatchers.IO) { t.write(f) }
    }

    suspend fun ack(cmd: Int, data: ByteArray = ByteArray(0), ms: Long = 1000) {
        clearInbox()
        send(cmd, data, true)
        val p = waitFor(setOf(Protocol.ACK, Protocol.NAK), ms)
        if (p.cmd != Protocol.ACK) throw PdcException(Protocol.cmdName(cmd) + " 被设备拒绝（NAK）")
    }

    suspend fun readMem(addr: Int, n: Int): ByteArray {
        clearInbox()
        send(Protocol.READ_MEM, Protocol.le32(addr) + byteArrayOf(n.toByte()))
        return waitFor(setOf(Protocol.READ_MEM)).buf.copyOfRange(0, n)
    }

    suspend fun readBlock(addr: Int, n: Int): ByteArray {
        clearInbox()
        send(Protocol.READ_BLOCK, Protocol.le32(addr) + byteArrayOf((n and 255).toByte(), (n shr 8 and 255).toByte()))
        val out = ByteArray(n)
        var got = 0
        while (got < n) {
            val p = waitFor(setOf(Protocol.READ_BLOCK))
            val k = minOf(40, n - got)
            p.buf.copyInto(out, got, 0, k)
            got += k
        }
        return out
    }

    // ---------- 高层操作 ----------

    suspend fun readFirmware(): String {
        val v = readMem(Protocol.ADDR_VER, 1)[0].toInt() and 0xFF
        return "V${v shr 4}.${v and 15}"
    }

    suspend fun readSerial(): String {
        val r = readMem(Protocol.ADDR_SN, 6)
        return r.reversed().joinToString("") { (Protocol.SBOX[it.toInt() and 0xFF].toInt() and 0xFF).toChar().toString() }
    }

    suspend fun readCaps(): Protocol.Caps {
        ack(Protocol.PING)
        return Protocol.decCaps(readBlock(Protocol.ADDR_CAPS, 51))
    }

    suspend fun readCfg(): Protocol.Cfg {
        ack(Protocol.PING)
        return Protocol.decCfg(readBlock(Protocol.ADDR_CFG, 12))
    }

    /** 擦除并写入配置页，返回回读的 12 字节。 */
    suspend fun writeCfg(bytes: ByteArray): ByteArray {
        ack(Protocol.PING)
        ack(Protocol.UNLOCK)
        try {
            send(Protocol.ERASE_PAGE, Protocol.le32(Protocol.ADDR_CFG), false)
            send(Protocol.WRITE_MEM, Protocol.le32(Protocol.ADDR_CFG) + byteArrayOf(12) + bytes, false)
        } finally {
            ack(Protocol.LOCK, ms = 2000)
        }
        ack(Protocol.PING)
        return readBlock(Protocol.ADDR_CFG, 12)
    }
}
