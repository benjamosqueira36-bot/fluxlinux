package com.ivarna.fluxlinux.nexus

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.StatFs
import android.system.Os
import android.system.OsConstants
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.termux.x11.MainActivity
import com.termux.x11.NexusMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LinuxApp(val id: String, val name: String, val categories: String)

data class TabletApp(val name: String, val pkg: String, val cls: String, val icon: ImageBitmap?)

data class LinuxWindow(val id: String, val cls: String, val active: Boolean, val title: String)

data class SystemInfo(
    val ramUsed: Float = 0f, val ramTotal: Float = 0f,
    val diskUsed: Float = 0f, val diskTotal: Float = 0f,
    val battery: Int = 0, val charging: Boolean = false
)

/** A dock entry: a role resolved to an installed Linux app, a Linux app, or a tablet app. */
data class DockItem(val key: String, val name: String, val linux: LinuxApp?, val tablet: TabletApp?, val role: Role?)

enum class Role(val label: String, val matches: List<String>, val extra: String? = null) {
    Files("Archivos", listOf("thunar.desktop")),
    Web("Navegador", listOf("firefox-esr.desktop", "firefox.desktop", "chromium.desktop"), "firefox"),
    Terminal("Terminal", listOf("xfce4-terminal.desktop")),
    Notes("Editor", listOf("org.xfce.mousepad.desktop", "mousepad.desktop")),
    Office("Documentos", listOf("libreoffice-writer.desktop"), "office")
}

enum class Panel { None, Quick, Windows, SplitPicker }

/** State and actions of the interface. Files shared with Linux are described in nexus_moded.sh. */
class NexusModel(val activity: MainActivity, private val scope: CoroutineScope) {
    private val tmp = File(activity.filesDir, "usr/tmp")
    private val prefs = activity.getSharedPreferences("nexus", Context.MODE_PRIVATE)

    var tablet by mutableStateOf(NexusMode.isTablet(activity))
    var smooth by mutableStateOf(NexusMode.isSmooth(activity))
    var classic by mutableStateOf(NexusMode.isClassic(activity))
    var connected by mutableStateOf(false)
    var ready by mutableStateOf(false)

    var home by mutableStateOf(true)
    var launcher by mutableStateOf(false)
    var panel by mutableStateOf(Panel.None)
    var fullscreen by mutableStateOf(false)

    var apps by mutableStateOf(listOf<LinuxApp>())
    var tabletApps by mutableStateOf(listOf<TabletApp>())
    var windows by mutableStateOf(listOf<LinuxWindow>())
    var system by mutableStateOf(SystemInfo())
    var now by mutableLongStateOf(System.currentTimeMillis())
    var opening by mutableStateOf<String?>(null)

    /** Left and right window of the split screen. */
    var split by mutableStateOf<Pair<String, String>?>(null)
    var splitRatio by mutableFloatStateOf(0.5f)

    var pinned by mutableStateOf(
        prefs.getString("dock", null)?.split('\n')?.filter { it.isNotBlank() }
            ?: Role.entries.map { "role:${it.name}" }
    )
    var note by mutableStateOf(prefs.getString("note", "") ?: "")

    val active: LinuxWindow? get() = windows.firstOrNull { it.active }

    fun start() {
        scope.launch { watchFiles() }
        scope.launch {
            while (isActive) {
                now = System.currentTimeMillis()
                delay(1000)
            }
        }
        scope.launch {
            while (isActive) {
                system = withContext(Dispatchers.IO) { readSystem() }
                delay(5000)
            }
        }
        scope.launch { tabletApps = withContext(Dispatchers.IO) { readTabletApps() } }
    }

    private suspend fun watchFiles() {
        var appsStamp = -1L
        var winStamp = -1L
        while (scope.isActive) {
            val appsFile = File(tmp, "nexus-apps.tsv")
            val winFile = File(tmp, "nexus-windows.tsv")
            val a = appsFile.lastModified() + appsFile.length()
            if (a != appsStamp) {
                appsStamp = a
                apps = withContext(Dispatchers.IO) { readApps(appsFile) }
            }
            val w = winFile.lastModified() + winFile.length()
            if (w != winStamp) {
                winStamp = w
                onWindows(withContext(Dispatchers.IO) { readWindows(winFile) })
            }
            ready = File(tmp, "nexus-cmd").exists() && winFile.exists()
            delay(350)
        }
    }

    private fun onWindows(list: List<LinuxWindow>) {
        val before = windows.map { it.id }.toSet()
        windows = list
        if (list.any { it.id !in before }) opening = null
        split?.let { (l, r) ->
            val ids = list.map { it.id }
            val front = list.firstOrNull { it.active }?.id
            if (l !in ids || r !in ids || (front != null && front != l && front != r)) split = null
        }
        // Closing the last window goes back to the home screen.
        if (tablet && list.isEmpty() && before.isNotEmpty()) home = true
    }

    private fun readLines(f: File): List<String> = runCatching { f.readLines() }.getOrDefault(emptyList())

    private fun readApps(f: File) = readLines(f).mapNotNull { line ->
        val p = line.split('\t')
        if (p.size < 3) null else LinuxApp(p[0], p[1], p[2])
    }.distinctBy { it.id }.sortedBy { it.name.lowercase() }

    private fun readWindows(f: File) = readLines(f).mapNotNull { line ->
        val p = line.split('\t', limit = 4)
        if (p.size < 4) null else LinuxWindow(p[0], p[1], p[2] == "1", p[3])
    }

    private fun readTabletApps(): List<TabletApp> {
        val pm = activity.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != activity.packageName }
            .map {
                TabletApp(
                    it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name,
                    runCatching { it.loadIcon(pm).toBitmap(128, 128).asImageBitmap() }.getOrNull()
                )
            }.sortedBy { it.name.lowercase() }
    }

    private fun readSystem(): SystemInfo {
        val gb = 1024f * 1024f * 1024f
        val mem = ActivityManager.MemoryInfo()
        (activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mem)
        val disk = StatFs(activity.filesDir.path)
        val bat = activity.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return SystemInfo(
            (mem.totalMem - mem.availMem) / gb, mem.totalMem / gb,
            (disk.totalBytes - disk.availableBytes) / gb, disk.totalBytes / gb,
            bat.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY), bat.isCharging
        )
    }

    // ── Commands to Linux ──────────────────────────────────────────────────

    fun send(command: String, onFail: () -> Unit = {}) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    // Without a reader, opening the FIFO this way fails instead of blocking.
                    val fd = Os.open(
                        File(tmp, "nexus-cmd").path, OsConstants.O_WRONLY or OsConstants.O_NONBLOCK, 0
                    )
                    try {
                        val bytes = (command + "\n").toByteArray()
                        Os.write(fd, bytes, 0, bytes.size)
                    } finally {
                        Os.close(fd)
                    }
                }.recoverCatching { e ->
                    // Some systems refuse FIFOs: queue in a plain file, which Linux polls.
                    Log.w("Nexus", "FIFO: ${e.message}")
                    check(ready) { "Linux is not running" }
                    File(tmp, "nexus-queue").appendText(command + "\n")
                }.onFailure { Log.w("Nexus", "send $command", it) }.isSuccess
            }
            if (!ok) {
                opening = null
                toast("Linux todavía está iniciando")
                onFail()
            }
        }
    }

    private fun showDesktopArea() {
        launcher = false
        home = false
        panel = Panel.None
    }

    private fun expectWindow(name: String) {
        opening = name
        scope.launch {
            delay(20000)
            if (opening == name) {
                opening = null
                if (tablet && windows.isEmpty()) home = true
                toast("$name está tardando en abrir")
            }
        }
    }

    fun open(app: LinuxApp) {
        showDesktopArea()
        split = null
        expectWindow(app.name)
        send("launch ${app.id}") { if (tablet) home = true }
    }

    fun openFolder(name: String, path: String) {
        showDesktopArea()
        split = null
        expectWindow(name)
        send("open $path") { if (tablet) home = true }
    }

    fun install(extra: String) {
        showDesktopArea()
        expectWindow("el instalador")
        send("install $extra") { if (tablet) home = true }
    }

    fun open(app: TabletApp) {
        launcher = false
        runCatching {
            activity.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName(app.pkg, app.cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { toast("No se pudo abrir ${app.name}") }
    }

    fun open(item: DockItem) {
        when {
            item.linux != null -> {
                val win = windowsOf(item.linux).firstOrNull()
                if (win != null) focus(win) else open(item.linux)
            }
            item.tablet != null -> open(item.tablet)
            item.role?.extra != null -> install(item.role.extra)
            else -> toast("Linux todavía está iniciando")
        }
    }

    fun focus(w: LinuxWindow) {
        showDesktopArea()
        val pair = split
        if (pair == null || (w.id != pair.first && w.id != pair.second)) {
            split = null
            if (tablet) {
                send("max ${w.id}")
                return
            }
        }
        send("focus ${w.id}")
    }

    fun close(w: LinuxWindow) = send("close ${w.id}")

    fun minimize(w: LinuxWindow) {
        split = null
        send("min ${w.id}")
        if (tablet) home = true
    }

    fun splitWith(other: LinuxWindow) {
        val first = active ?: return
        showDesktopArea()
        splitRatio = 0.5f
        split = first.id to other.id
        applySplit()
    }

    fun applySplit() {
        val (l, r) = split ?: return
        send("split $l $r ${(splitRatio * 100).toInt()}")
    }

    fun endSplit() {
        val w = active ?: return
        split = null
        send("max ${w.id}")
    }

    fun nextWindow(step: Int) {
        if (windows.size < 2) return
        val i = windows.indexOfFirst { it.active }.coerceAtLeast(0)
        focus(windows[(i + step + windows.size) % windows.size])
    }

    fun goHome() {
        launcher = false
        panel = Panel.None
        if (tablet) home = true else send("desktop")
    }

    fun toggleLauncher() {
        panel = Panel.None
        launcher = !launcher
    }

    fun toggle(p: Panel) {
        panel = if (panel == p) Panel.None else p
    }

    // ── Dock ───────────────────────────────────────────────────────────────

    fun windowsOf(app: LinuxApp): List<LinuxWindow> {
        val stem = app.id.removeSuffix(".desktop").substringAfterLast('.').lowercase()
        return windows.filter { w ->
            val cls = w.cls.lowercase()
            cls.split('.').any { it.isNotEmpty() && (it == stem || stem.startsWith(it) || it.startsWith(stem)) }
        }
    }

    fun appOf(w: LinuxWindow): LinuxApp? = apps.firstOrNull { w in windowsOf(it) }

    fun dockItems(): List<DockItem> = pinned.mapNotNull { key ->
        val value = key.substringAfter(':')
        when (key.substringBefore(':')) {
            "role" -> Role.entries.firstOrNull { it.name == value }?.let { r ->
                val app = r.matches.firstNotNullOfOrNull { id -> apps.firstOrNull { it.id == id } }
                DockItem(key, r.label, app, null, r)
            }
            "linux" -> apps.firstOrNull { it.id == value }?.let { DockItem(key, it.name, it, null, null) }
            "tablet" -> tabletApps.firstOrNull { "${it.pkg}/${it.cls}" == value }
                ?.let { DockItem(key, it.name, null, it, null) }
            else -> null
        }
    }

    fun keyOf(app: LinuxApp): String =
        Role.entries.firstOrNull { app.id in it.matches }?.let { "role:${it.name}" } ?: "linux:${app.id}"

    fun keyOf(app: TabletApp) = "tablet:${app.pkg}/${app.cls}"

    fun togglePin(key: String) {
        val remove = key in pinned
        if (!remove && pinned.size >= 9) {
            toast("El dock está lleno. Quitá una app primero.")
            return
        }
        pinned = if (remove) pinned - key else pinned + key
        prefs.edit().putString("dock", pinned.joinToString("\n")).apply()
        toast(if (remove) "Quitada del dock" else "Fijada en el dock")
    }

    fun saveNote(text: String) {
        note = text
        prefs.edit().putString("note", text).apply()
    }

    // ── Tablet ─────────────────────────────────────────────────────────────

    fun askClaude(text: String) {
        val q = text.trim()
        if (q.isEmpty()) return
        val app = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, q)
            .setPackage("com.anthropic.claude")
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://claude.ai/new?q=" + Uri.encode(q)))
        runCatching { activity.startActivity(app) }.recoverCatching { activity.startActivity(web) }
            .onFailure { toast("No se pudo abrir Claude") }
    }

    /** start_gui.sh reads this file; without it the X server draws straight to GPU buffers. */
    private val legacyFile = File(activity.filesDir, "home/.nexus-legacy-drawing")
    var legacyDraw by mutableStateOf(legacyFile.exists())

    fun toggleLegacyDraw() {
        runCatching { if (legacyDraw) legacyFile.delete() else legacyFile.createNewFile() }
        legacyDraw = legacyFile.exists()
        toast("Se aplica al detener y volver a iniciar el escritorio")
    }

    fun settings(action: String) {
        runCatching { activity.startActivity(Intent(action)) }.onFailure { toast("No disponible en esta tablet") }
    }

    fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
}
