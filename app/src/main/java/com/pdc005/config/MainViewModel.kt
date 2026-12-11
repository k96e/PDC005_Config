package com.pdc005.config

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdc005.config.Protocol.Cfg
import com.pdc005.config.Protocol.Packet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

class LogEntry(
    val id: Long,
    val time: String,
    val tx: Boolean,
    val name: String,
    val bad: Boolean,
    val hexShort: String,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val usb = app.getSystemService(Context.USB_SERVICE) as UsbManager
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    // ---------- 连接 ----------
    var connState by mutableStateOf("未连接"); private set
    var connected by mutableStateOf(false); private set
    var firmware by mutableStateOf("—"); private set
    var serial by mutableStateOf("—"); private set

    // ---------- 数据 ----------
    var caps by mutableStateOf<Protocol.Caps?>(null); private set
    var capsTime by mutableStateOf(""); private set
    var devCfg by mutableStateOf<Cfg?>(null); private set
    var form by mutableStateOf(Cfg()); private set
    var vText by mutableStateOf(""); private set
    var iText by mutableStateOf(""); private set

    // ---------- 界面 ----------
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var confirmText by mutableStateOf<String?>(null); private set
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    // ---------- 日志 ----------
    private val t0 = SystemClock.elapsedRealtime()
    private val logText = ArrayDeque<String>()
    val log = mutableStateListOf<LogEntry>()
    var logCount by mutableIntStateOf(0); private set
    private var logSeq = 0L

    private var client: Pdc005Client? = null
    private var device: UsbDevice? = null
    private var job: Job? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val d = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    if (d == null || !isPdc(d)) return
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) open(d)
                    else banner("未获得 USB 访问权限。")
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    if (d != null && device != null && d.deviceName == device?.deviceName) {
                        disconnect("已断开")
                        banner("设备已断开。")
                    }
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        syncInputs()
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(receiver)
        client?.close()
    }

    private fun isPdc(d: UsbDevice) = d.vendorId == Protocol.VID && d.productId == Protocol.PID

    // ---------- 公共状态 ----------

    val norm get() = Protocol.norm(form)

    fun banner(msg: String) { error = msg }
    fun dismissError() { error = null }
    private fun toast(msg: String) { _messages.trySend(msg) }

    /** 执行设备操作：同一时间只允许一个，失败时显示错误横幅。 */
    private fun run(label: String, block: suspend Pdc005Client.() -> Unit) {
        if (busy) return
        val c = client ?: return
        error = null
        busy = true
        job = viewModelScope.launch {
            try {
                c.block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                banner("${label}失败：${e.message}")
            } finally {
                busy = false
            }
        }
    }

    // ---------- 连接 ----------

    fun onConnectClick() {
        if (busy) return
        if (connected) { disconnect("未连接"); return }
        val d = usb.deviceList.values.firstOrNull(::isPdc)
        if (d == null) {
            banner("未找到 PDC005。请确认设备已通过 OTG 接入手机。")
            return
        }
        connect(d)
    }

    /** 系统因插入设备而启动本应用时调用。 */
    fun onDeviceAttached(d: UsbDevice) {
        if (!isPdc(d) || connected || busy) return
        connect(d)
    }

    private fun connect(d: UsbDevice) {
        error = null
        if (usb.hasPermission(d)) { open(d); return }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val app = getApplication<Application>()
        val pi = PendingIntent.getBroadcast(app, 0, Intent(ACTION_USB_PERMISSION).setPackage(app.packageName), flags)
        usb.requestPermission(d, pi)
    }

    private fun open(d: UsbDevice) {
        if (connected) return
        val c = Pdc005Client(::onLog)
        try {
            c.attach(UsbHidTransport(usb, d, c::onReport))
        } catch (e: Exception) {
            banner("无法打开设备：${e.message}")
            return
        }
        client = c; device = d
        connected = true; connState = "已连接"
        run("读取设备") {
            firmware = readFirmware()
            serial = readSerial()
            loadCaps(this)
            loadCfg(this)
        }
    }

    private fun disconnect(state: String) {
        job?.cancel()
        client?.close()
        client = null; device = null
        connected = false; connState = state
        firmware = "—"; serial = "—"
        caps = null; capsTime = ""; devCfg = null
        confirmText = null
        syncInputs()
    }

    // ---------- 读写 ----------

    private suspend fun loadCaps(c: Pdc005Client) {
        caps = c.readCaps()
        capsTime = SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date())
    }

    private suspend fun loadCfg(c: Pdc005Client) {
        val cfg = c.readCfg()
        if (!cfg.ok) banner("设备中的诱骗设置校验不通过，显示的是原始值。")
        devCfg = cfg
        form = cfg.copy(ok = true)
        syncInputs()
    }

    fun readCaps() = run("读取 PD 能力") { loadCaps(this) }
    fun readCfg() = run("读取设置") { loadCfg(this) }

    fun requestWrite() {
        val n = norm
        if (n.err.isNotEmpty() || devCfg == null || busy) return
        val c = n.c
        confirmText = "写入 ${Protocol.MODES[c.mode]} ${Protocol.fV(c.mV)} V" +
            (if (c.mode and 1 != 0) " / ${Protocol.fA(c.mA)} A" else "") +
            "，E-Mark ${if (c.emark) "开" else "关"}，EPR ${if (c.epr) "开" else "关"}？"
    }

    fun cancelWrite() { confirmText = null }

    fun confirmWrite() {
        confirmText = null
        val c = norm.c
        val bytes = Protocol.encCfg(c)
        run("写入") {
            val back = writeCfg(bytes)
            devCfg = Protocol.decCfg(back)
            if (!back.contentEquals(bytes)) throw PdcException("回读与写入不一致")
            form = c
            syncInputs()
            toast("已写入 ${Protocol.fV(c.mV)} V，回读一致。")
        }
    }

    // ---------- 表单 ----------

    private fun syncInputs() {
        vText = Protocol.fA(form.mV)   // 两位小数
        iText = Protocol.fA(if (form.mA != 0) form.mA else 3000)
    }

    private fun parseMilli(s: String): Int {
        val d = s.trim().replace('，', '.').replace(',', '.').toDoubleOrNull() ?: return 0
        if (d.isNaN()) return 0
        return (d * 1000).roundToLong().coerceIn(-1_000_000L, 1_000_000L).toInt()
    }

    fun setMode(m: Int) {
        var f = form.copy(mode = m)
        if (m >= 2) f = f.copy(mV = Protocol.nearest(f.mV))
        if (m and 1 != 0 && f.mA == 0) f = f.copy(mA = 3000)
        form = f
        syncInputs()
    }

    fun setFixed(mv: Int) { form = form.copy(mV = mv) }
    fun onVoltageText(s: String) { vText = s; form = form.copy(mV = parseMilli(s)) }
    fun onCurrentText(s: String) { iText = s; form = form.copy(mA = parseMilli(s)) }
    fun setEmark(b: Boolean) { form = form.copy(emark = b) }
    fun setEpr(b: Boolean) { form = form.copy(epr = b) }

    // ---------- 日志 ----------

    private fun onLog(dir: String, f: ByteArray, p: Packet?) {
        val name = if (p != null) Protocol.cmdName(p.cmd) else "校验失败"
        val t = String.format(Locale.US, "%.3f", (SystemClock.elapsedRealtime() - t0) / 1000.0)
        val d = if (dir == "tx") "H→D" else "D→H"
        val full = "$t\t$d\t$name\t${Protocol.hex(f)}"
        val n = if (p != null) minOf(p.len, 52) else 52
        val short = Protocol.hex(f, 0, minOf(f.size, 10 + n)) + " … " + Protocol.hex(f, minOf(62, f.size), f.size)
        main.post {
            logText.addLast(full)
            if (logText.size > 1000) logText.removeFirst()
            log.add(LogEntry(logSeq++, t, dir == "tx", name, p == null, short))
            if (log.size > 500) log.removeAt(0)
            logCount = logText.size
        }
    }

    fun copyLog() {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("PDC005 通信日志", logText.joinToString("\n")))
        toast("已复制 ${logText.size} 帧。")
    }

    fun clearLog() {
        logText.clear(); log.clear(); logCount = 0
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.pdc005.config.USB_PERMISSION"
    }
}
