package com.pdc005.config

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.io.Closeable
import java.io.IOException

/**
 * 通过 Android USB Host API 直接访问 HID 接口：
 * 输入报告走中断 IN 端点（后台线程轮询），
 * 输出报告优先走中断 OUT 端点，没有 OUT 端点时用 HID SET_REPORT 控制传输。
 * 设备不使用报告 ID，每个报告固定 64 字节。
 */
class UsbHidTransport(
    manager: UsbManager,
    val device: UsbDevice,
    private val onReport: (ByteArray) -> Unit,
) : Closeable {

    private val conn: UsbDeviceConnection
    private val intf: UsbInterface
    private val epIn: UsbEndpoint
    private val epOut: UsbEndpoint?
    private val writeLock = Any()

    @Volatile
    private var running = true
    private val reader: Thread

    init {
        var found: Triple<UsbInterface, UsbEndpoint, UsbEndpoint?>? = null
        for (i in 0 until device.interfaceCount) {
            val f = device.getInterface(i)
            if (f.interfaceClass != UsbConstants.USB_CLASS_HID) continue
            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null
            for (e in 0 until f.endpointCount) {
                val ep = f.getEndpoint(e)
                if (ep.type != UsbConstants.USB_ENDPOINT_XFER_INT) continue
                if (ep.direction == UsbConstants.USB_DIR_IN) inEp = inEp ?: ep else outEp = outEp ?: ep
            }
            if (inEp != null) { found = Triple(f, inEp, outEp); break }
        }
        val (f, inEp, outEp) = found ?: throw IOException("未找到 HID 接口")
        intf = f; epIn = inEp; epOut = outEp

        conn = manager.openDevice(device) ?: throw IOException("openDevice 返回空（权限不足或设备已被占用）")
        if (!conn.claimInterface(intf, true)) {
            conn.close()
            throw IOException("无法占用 HID 接口")
        }

        reader = Thread({ readLoop() }, "pdc005-hid-in").apply { isDaemon = true; start() }
    }

    private fun readLoop() {
        val buf = ByteArray(maxOf(64, epIn.maxPacketSize))
        while (running) {
            val n = conn.bulkTransfer(epIn, buf, buf.size, 200)
            if (!running) break
            if (n > 0) onReport(buf.copyOf(n))
        }
    }

    /** 发送一个 64 字节的输出报告（报告 ID 0）。 */
    fun write(report: ByteArray) {
        if (!running) throw IOException("设备已关闭")
        synchronized(writeLock) {
            val n = if (epOut != null) {
                conn.bulkTransfer(epOut, report, report.size, 1000)
            } else {
                // bmRequestType: Host→Device | Class | Interface；bRequest: SET_REPORT；wValue: Output 报告, ID 0
                conn.controlTransfer(0x21, 0x09, 0x0200, intf.id, report, report.size, 1000)
            }
            if (n < 0) throw IOException("USB 发送失败")
        }
    }

    override fun close() {
        if (!running) return
        running = false
        try { reader.join(500) } catch (_: InterruptedException) {}
        try { conn.releaseInterface(intf) } catch (_: Exception) {}
        conn.close()
    }
}
