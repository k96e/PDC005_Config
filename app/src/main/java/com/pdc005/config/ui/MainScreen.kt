package com.pdc005.config.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdc005.config.MainViewModel
import com.pdc005.config.Protocol
import com.pdc005.config.Protocol.fA
import com.pdc005.config.Protocol.fV
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            Column {
                TopAppBar(title = { Text("PDC005 配置工具") }, scrollBehavior = scroll)
                if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                else Spacer(Modifier.height(4.dp))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).imePadding(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                vm.error?.let { msg -> item("err") { ErrorBanner(msg, vm::dismissError) } }
                item("dev") { DeviceCard(vm) }
                item("cfg") { ConfigCard(vm) }
                item("caps") { CapsCard(vm) }
                item("log") { LogCard(vm) }
            }
        }
    }

    vm.confirmText?.let { text ->
        AlertDialog(
            onDismissRequest = vm::cancelWrite,
            icon = { Icon(Icons.Filled.Warning, null) },
            title = { Text("写入设备") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = vm::confirmWrite) { Text("确认写入") } },
            dismissButton = { TextButton(onClick = vm::cancelWrite) { Text("取消") } },
        )
    }
}

@Composable
private fun ErrorBanner(msg: String, onDismiss: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                msg, Modifier.weight(1f).padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, "关闭", tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (!subtitle.isNullOrEmpty()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

// ---------------- 设备 ----------------

@Composable
private fun DeviceCard(vm: MainViewModel) {
    SectionCard("设备") {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Stat("状态", vm.connState)
            Stat("固件", vm.firmware)
            Stat("序列号", vm.serial)
        }
        Spacer(Modifier.height(16.dp))
        if (vm.connected) {
            OutlinedButton(onClick = vm::onConnectClick, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("断开") }
        } else {
            Button(onClick = vm::onConnectClick, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("连接设备") }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

// ---------------- 诱骗设置 ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfigCard(vm: MainViewModel) {
    val n = vm.norm
    val c = n.c
    val dev = vm.devCfg
    val fixed = c.mode >= 2
    val hasCurrent = c.mode and 1 != 0
    val enabled = dev != null && !vm.busy

    SectionCard("诱骗设置") {
        Readout(vm)
        Spacer(Modifier.height(16.dp))

        Text("模式", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        for (row in listOf(0, 2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in row..row + 1) {
                    val sel = c.mode == m
                    FilterChip(
                        selected = sel,
                        onClick = { vm.setMode(m) },
                        enabled = enabled,
                        label = { Text(Protocol.MODES[m], maxLines = 1) },
                        leadingIcon = if (sel) ({ Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (!fixed) {
            OutlinedTextField(
                value = vm.vText,
                onValueChange = vm::onVoltageText,
                label = { Text("电压") },
                suffix = { Text("V") },
                supportingText = { Text("3.3–28 V，20 mV 步进") },
                isError = n.err.startsWith("电压"),
                singleLine = true,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text("档位", style = MaterialTheme.typography.labelLarge)
            Protocol.FIXED.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { v ->
                        FilterChip(
                            selected = c.mV == v,
                            onClick = { vm.setFixed(v) },
                            enabled = enabled,
                            label = { Text("${v / 1000} V", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                            modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        if (hasCurrent) {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = vm.iText,
                onValueChange = vm::onCurrentText,
                label = { Text("电流") },
                suffix = { Text("A") },
                supportingText = { Text("0.05–5 A") },
                isError = n.err.startsWith("电流"),
                singleLine = true,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SwitchRow("E-Mark", c.emark, enabled && !n.lockE, vm::setEmark)
        SwitchRow("EPR", c.epr, enabled && !n.lockP, vm::setEpr)

        val hint = if (dev == null) "" else n.err.ifEmpty { n.notes.joinToString("；") }
        if (hint.isNotEmpty()) {
            Text(
                hint,
                color = if (n.err.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::readCfg, enabled = vm.connected && !vm.busy, modifier = Modifier.weight(1f)) { Text("读取") }
            Button(
                onClick = vm::requestWrite,
                enabled = vm.connected && !vm.busy && dev != null && n.err.isEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                modifier = Modifier.weight(1f),
            ) { Text("写入设备") }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        )
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** 顶部"屏显"：当前将要写入的值与同步状态。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Readout(vm: MainViewModel) {
    val n = vm.norm
    val c = n.c
    val dev = vm.devCfg
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            val big = if (dev == null || n.err.isNotEmpty()) null else fA(c.mV)
            Text(
                buildAnnotatedString {
                    if (big == null) append("—") else {
                        append(big)
                        withStyle(SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold)) { append(" V") }
                    }
                },
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            if (dev != null) {
                Spacer(Modifier.height(6.dp))
                val parts = buildList {
                    add(Protocol.MODES[c.mode])
                    if (c.mode and 1 != 0 && n.err.isEmpty()) add("限流 ${fA(c.mA)} A")
                    add("E-Mark ${if (c.emark) "开" else "关"} · EPR ${if (c.epr) "开" else "关"}")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    parts.forEach {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.8f), maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val same = dev != null && Protocol.encCfg(dev).contentEquals(Protocol.encCfg(c))
            val label = when {
                dev == null -> if (vm.connected) "未读取" else "未连接"
                same -> "与设备一致"
                else -> "未写入"
            }
            val dirty = dev != null && !same
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (dirty) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.15f),
                contentColor = if (dirty) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.inverseOnSurface,
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}

// ---------------- 充电器 PD 能力 ----------------

private class Row5(val name: String, val d: Protocol.Pdo, val k: Int)

@Composable
private fun CapsCard(vm: MainViewModel) {
    val caps = vm.caps
    val n = vm.norm
    val c = n.c
    val tgt = vm.devCfg != null && n.err.isEmpty()
    val ma = if (c.mode and 1 != 0) c.mA else 0

    val rows = caps?.let {
        it.spr.mapIndexed { i, p -> "SPR ${i + 1}" to p } + it.epr.mapIndexed { i, p -> "EPR ${i + 1}" to p }
    }.orEmpty().map { (name, p) ->
        val d = Protocol.pdo(p)
        Row5(name, d, if (tgt) Protocol.covers(d, c.mV, ma) else 0)
    }
    val max = if (rows.any { it.d.hi > 28000 }) 48000 else 28000
    val ticks = if (max > 28000) listOf(5, 9, 15, 20, 28, 36, 48) else listOf(5, 9, 12, 15, 20, 28)

    SectionCard("充电器 PD 能力", vm.capsTime.takeIf { it.isNotEmpty() }?.let { "读取于 $it" }) {
        if (caps == null) {
            Text("未读取", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        } else if (rows.isEmpty()) {
            Text("设备中没有充电器档位记录", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        } else {
            val target = if (tgt) c.mV else null
            Axis(max, ticks, target)
            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onSurface)
            rows.forEach { r ->
                PdoRow(r, max, target)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (caps != null) {
            var v = ""
            if (tgt && rows.isNotEmpty()) {
                val t = "${fV(c.mV)} V" + if (c.mode and 1 != 0) " / ${fA(c.mA)} A" else ""
                val hits = rows.filter { it.k == 2 }.map { "${it.name}（${it.d.type} ${it.d.v}，${it.d.i}）" }
                val weak = rows.filter { it.k == 1 }.map { "${it.name}（${it.d.i}）" }
                v = when {
                    hits.isNotEmpty() -> "$t 可由 ${hits.joinToString("、")}提供。"
                    weak.isNotEmpty() -> "$t：电压在 ${weak.joinToString("、")}范围内，但电流超出上限。"
                    else -> "该充电器没有 ${fV(c.mV)} V 档位。"
                }
            }
            if (!caps.ok) v += (if (v.isNotEmpty()) " " else "") + "设备中的充电器记录校验不通过。"
            if (v.isNotEmpty()) {
                Text(v, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = vm::readCaps, enabled = vm.connected && !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("读取") }
    }
}

/** 电压刻度，红色标签为当前目标电压。 */
@Composable
private fun Axis(max: Int, ticks: List<Int>, target: Int?) {
    val style = MaterialTheme.typography.labelSmall
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp)) {
        if (target != null) {
            AxisLabels(listOf(target / max.toFloat() to "${fV(target)} V"), style.copy(fontWeight = FontWeight.Bold), MaterialTheme.colorScheme.primary)
        }
        AxisLabels(ticks.map { it * 1000f / max to "$it" }, style, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AxisLabels(labels: List<Pair<Float, String>>, style: TextStyle, color: Color) {
    Layout(
        content = { labels.forEach { Text(it.second, style = style, color = color, maxLines = 1) } },
        modifier = Modifier.fillMaxWidth(),
    ) { ms, cs ->
        val w = cs.maxWidth
        val ps = ms.map { it.measure(Constraints()) }
        layout(w, ps.maxOfOrNull { it.height } ?: 0) {
            ps.forEachIndexed { i, p ->
                val x = (labels[i].first * w - p.width / 2f).roundToInt().coerceIn(0, maxOf(0, w - p.width))
                p.place(x, 0)
            }
        }
    }
}

@Composable
private fun PdoRow(r: Row5, max: Int, target: Int?) {
    val hit = r.k == 2
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (hit) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${r.name} ${r.d.type} ${r.d.v} ${r.d.i}" + if (hit) "，满足当前设置" else ""
            },
    ) {
        val fg = if (hit) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
        val sub = if (hit) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hit) {
                Box(Modifier.size(width = 3.dp, height = 18.dp).background(accent))
                Spacer(Modifier.width(6.dp))
            }
            Text(r.name, style = MaterialTheme.typography.titleSmall, color = fg, modifier = Modifier.width(56.dp))
            Text(r.d.type, style = MaterialTheme.typography.bodySmall, color = sub, modifier = Modifier.weight(1f))
            Text(r.d.v, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = fg)
            Spacer(Modifier.width(12.dp))
            Text(r.d.i, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium), color = fg)
        }
        Spacer(Modifier.height(6.dp))
        val ink = fg
        val track = MaterialTheme.colorScheme.outlineVariant
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            val w = size.width
            fun x(mv: Int) = mv / max.toFloat() * w
            drawRect(track, Offset(0f, 8.dp.toPx()), Size(w, 2.dp.toPx()))
            val top = 3.dp.toPx()
            val h = 12.dp.toPx()
            val r2 = CornerRadius(2.dp.toPx())
            if (r.d.lo == r.d.hi) {
                val bw = 6.dp.toPx()
                drawRoundRect(ink, Offset(x(r.d.lo) - bw / 2, top), Size(bw, h), r2)
            } else {
                drawRoundRect(ink, Offset(x(r.d.lo), top), Size(maxOf(x(r.d.hi) - x(r.d.lo), 6.dp.toPx()), h), r2)
            }
            if (target != null) {
                val lw = 2.dp.toPx()
                drawRect(accent, Offset(x(target) - lw / 2, 0f), Size(lw, size.height))
            }
        }
    }
}

// ---------------- 通信日志 ----------------

@Composable
private fun LogCard(vm: MainViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("通信日志", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("${vm.logCount} 帧", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open) "收起" else "展开")
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = vm::copyLog) { Text("复制") }
                    OutlinedButton(onClick = vm::clearLog) { Text("清空") }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onSurface)
                LogList(vm)
            }
        }
    }
}

@Composable
private fun LogList(vm: MainViewModel) {
    val state = rememberLazyListState()
    val last = vm.log.lastOrNull()?.id
    LaunchedEffect(last) {
        val info = state.layoutInfo
        val atEnd = info.visibleItemsInfo.lastOrNull()?.let { it.index >= info.totalItemsCount - 3 } ?: true
        if (atEnd && vm.log.isNotEmpty()) state.scrollToItem(vm.log.size - 1)
    }
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LazyColumn(state = state, modifier = Modifier.fillMaxWidth().height(320.dp)) {
        items(vm.log, key = { it.id }) { e ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Row {
                    Text(e.time, style = mono, color = muted, modifier = Modifier.width(64.dp))
                    Text(if (e.tx) "H→D" else "D→H", style = mono, modifier = Modifier.width(40.dp))
                    Text(
                        e.name, style = mono.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            e.bad -> MaterialTheme.colorScheme.error
                            e.tx -> MaterialTheme.colorScheme.primary
                            else -> Color.Unspecified
                        },
                    )
                }
                Text(e.hexShort, style = mono, color = muted)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
