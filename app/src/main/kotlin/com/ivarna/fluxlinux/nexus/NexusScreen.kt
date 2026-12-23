@file:OptIn(ExperimentalFoundationApi::class)

package com.ivarna.fluxlinux.nexus

import android.graphics.BitmapFactory
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val Amber = Color(0xFFFFB866)
private val OnAmber = Color(0xFF1A1206)
private val Card = Color(0xEB101A30)
private val Tile = Color(0xFF24324F)
private val Bar = Color(0xF20C1426)
private val Muted = Color(0xFFC3CCDD)
private val Sky = Color(0xFF8FD3FF)
private val es = Locale("es", "PY")

private val TopBar = 44.dp
private val DockSpace = 84.dp
private val TaskBarSpace = 56.dp

@Composable
fun NexusScreen(m: NexusModel) {
    val density = LocalDensity.current
    val top = if (m.classic || m.fullscreen || !m.tablet) 0.dp else TopBar
    val bottom = when {
        m.classic || m.fullscreen -> 0.dp
        m.tablet -> DockSpace
        else -> TaskBarSpace
    }
    LaunchedEffect(top, bottom) {
        with(density) { m.activity.setNexusInsets(top.roundToPx(), bottom.roundToPx()) }
    }
    if (m.classic) return

    val wallpaper = rememberAsset("nexus/lago.jpg")
    val blurred = rememberAsset("nexus/lago_blur.jpg")
    val showHome = m.tablet && (m.home || !(m.connected || m.ready))

    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(Modifier.fillMaxSize()) {
            if (!m.fullscreen && !showHome) {
                // Behind the bars, the X11 view leaves black bands.
                if (m.tablet) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(DockSpace)
                    .background(Color(0xFF0A1329)).blockTouches())
            }
            if (!m.tablet && !m.connected) {
                Picture(wallpaper, Modifier.fillMaxSize())
            }
            AnimatedVisibility(showHome, enter = fadeIn() + scaleIn(initialScale = 1.04f), exit = fadeOut()) {
                Home(m, wallpaper)
            }
            if (m.tablet && !showHome && !m.fullscreen) SplitHandle(m)
            m.opening?.let { Notice("Abriendo $it…", Modifier.align(Alignment.Center)) }
            if (!m.ready && !showHome) Notice("Iniciando Linux…", Modifier.align(Alignment.Center))

            AnimatedVisibility(m.launcher, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut()) {
                Launcher(m, blurred)
            }
            if (m.panel != Panel.None) {
                Box(Modifier.fillMaxSize().background(Color(0x66000000)).pointerInput(Unit) {
                    detectTapGestures { m.panel = Panel.None }
                })
            }

            if (m.fullscreen) {
                RoundButton(
                    Icons.Rounded.FullscreenExit, "Salir de pantalla completa",
                    Modifier.align(Alignment.TopEnd).padding(8.dp), Card
                ) { m.fullscreen = false }
            } else if (m.tablet) {
                StatusBar(m, showHome, Modifier.align(Alignment.TopCenter))
                Dock(m, showHome, Modifier.align(Alignment.BottomCenter))
            } else {
                TaskBar(m, Modifier.align(Alignment.BottomCenter))
            }

            AnimatedVisibility(
                m.panel == Panel.Quick,
                Modifier.align(if (m.tablet) Alignment.TopEnd else Alignment.BottomEnd)
                    .padding(top = if (m.tablet) TopBar + 8.dp else 0.dp, bottom = if (m.tablet) 0.dp else TaskBarSpace + 8.dp, end = 16.dp),
                enter = fadeIn() + slideInVertically { if (m.tablet) -it / 6 else it / 6 },
                exit = fadeOut() + slideOutVertically { if (m.tablet) -it / 6 else it / 6 }
            ) { QuickPanel(m) }
            if (m.panel == Panel.Windows || m.panel == Panel.SplitPicker) {
                WindowsPanel(m, Modifier.align(Alignment.Center))
            }
        }
    }
}

// ── Pieces ─────────────────────────────────────────────────────────────────

@Composable
private fun rememberAsset(name: String): ImageBitmap? {
    val c = LocalContext.current
    return remember(name) {
        runCatching { c.assets.open(name).use { BitmapFactory.decodeStream(it).asImageBitmap() } }.getOrNull()
    }
}

@Composable
private fun Picture(image: ImageBitmap?, modifier: Modifier) {
    if (image != null) Image(image, null, modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(Color(0xFF0B1A33)))
}

/** Keeps touches on an empty part of a panel from reaching Linux below. */
private fun Modifier.blockTouches() = pointerInput(Unit) { detectTapGestures { } }

@Composable
private fun RoundButton(
    icon: ImageVector, label: String, modifier: Modifier = Modifier,
    color: Color = Color.Transparent, onClick: () -> Unit
) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(color).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, Modifier.size(24.dp)) }
}

@Composable
private fun Notice(text: String, modifier: Modifier) {
    Text(
        text, modifier.clip(RoundedCornerShape(28.dp)).background(Card).padding(horizontal = 24.dp, vertical = 16.dp),
        fontSize = 17.sp, fontWeight = FontWeight.Medium
    )
}

private data class Look(val icon: ImageVector, val back: Color, val front: Color)

private fun lookOf(app: LinuxApp?, role: Role? = null): Look {
    val id = app?.id?.lowercase() ?: ""
    val cat = app?.categories ?: ""
    val dark = Color(0xFF0B1220)
    return when {
        role == Role.Files || "thunar" in id -> Look(Icons.Rounded.Folder, Sky, Color(0xFF06263D))
        role == Role.Web || "firefox" in id || "chrom" in id || "WebBrowser" in cat ->
            Look(Icons.Rounded.Language, Color(0xFFF4F6FB), Color(0xFF1F4FBF))
        role == Role.Terminal || "terminal" in id || "TerminalEmulator" in cat ->
            Look(Icons.Rounded.Terminal, Color(0xFF2C3A56), Color(0xFFA9F0CB))
        role == Role.Office || "writer" in id -> Look(Icons.Rounded.Description, Color(0xFF2F6FED), Color.White)
        "calc" in id && "office" in id || "Spreadsheet" in cat -> Look(Icons.Rounded.GridOn, Color(0xFF1C8F5F), Color.White)
        "impress" in id || "Presentation" in cat -> Look(Icons.Rounded.Slideshow, Color(0xFFC8443C), Color.White)
        role == Role.Notes || "mousepad" in id || "TextEditor" in cat -> Look(Icons.Rounded.EditNote, Amber, Color(0xFF3A2204))
        "Settings" in cat -> Look(Icons.Rounded.Settings, Color(0xFFDFE5F0), Color(0xFF25314A))
        "calculator" in id || "Calculator" in cat -> Look(Icons.Rounded.Calculate, Amber, Color(0xFF3A2204))
        "Development" in cat || "IDE" in cat -> Look(Icons.Rounded.Code, Color(0xFFC9B8FF), Color(0xFF26174F))
        "Game" in cat -> Look(Icons.Rounded.SportsEsports, Color(0xFFC9B8FF), Color(0xFF26174F))
        "gimp" in id || "RasterGraphics" in cat && "Viewer" !in cat -> Look(Icons.Rounded.Brush, Color(0xFFC8443C), Color.White)
        "Graphics" in cat || "Photography" in cat -> Look(Icons.Rounded.Image, Color(0xFF9BE8C0), Color(0xFF07331F))
        "Video" in cat -> Look(Icons.Rounded.Movie, Color(0xFFC8443C), Color.White)
        "Audio" in cat -> Look(Icons.Rounded.MusicNote, Color(0xFFC8443C), Color.White)
        "Archiving" in cat -> Look(Icons.Rounded.FolderZip, Sky, Color(0xFF06263D))
        "Calendar" in cat -> Look(Icons.Rounded.CalendarMonth, Color(0xFFF4F6FB), Color(0xFF1F4FBF))
        "Email" in cat -> Look(Icons.Rounded.Mail, Color(0xFF2F6FED), Color.White)
        "RemoteAccess" in cat -> Look(Icons.Rounded.DesktopWindows, Color(0xFFDFE5F0), Color(0xFF25314A))
        "Network" in cat -> Look(Icons.Rounded.Public, Color(0xFFF4F6FB), Color(0xFF1F4FBF))
        "System" in cat || "Monitor" in cat -> Look(Icons.Rounded.Memory, Color(0xFFDFE5F0), Color(0xFF25314A))
        "Office" in cat -> Look(Icons.Rounded.Description, Color(0xFF2F6FED), Color.White)
        else -> Look(Icons.Rounded.Widgets, Color(0xFFDFE5F0), dark)
    }
}

@Composable
private fun AppIcon(look: Look, size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.31f)).background(look.back),
        contentAlignment = Alignment.Center
    ) { Icon(look.icon, null, Modifier.size(size * 0.54f), tint = look.front) }
}

@Composable
private fun TabletIcon(app: TabletApp, size: Dp) {
    val shape = RoundedCornerShape(size * 0.31f)
    if (app.icon != null) Image(app.icon, null, Modifier.size(size).clip(shape))
    else AppIcon(Look(Icons.Rounded.Android, Color(0xFF9BE8C0), Color(0xFF07331F)), size)
}

@Composable
private fun DockIcon(m: NexusModel, item: DockItem, size: Dp) {
    val open = item.linux?.let { m.windowsOf(it).isNotEmpty() } ?: false
    Column(
        Modifier.combinedClickable(
            onClickLabel = item.name, onClick = { m.open(item) },
            onLongClickLabel = "Quitar del dock", onLongClick = { m.togglePin(item.key) }
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (item.tablet != null) TabletIcon(item.tablet, size) else AppIcon(lookOf(item.linux, item.role), size)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(12.dp, 3.dp).clip(CircleShape).background(if (open) Amber else Color.Transparent))
    }
}

// ── Tablet mode ────────────────────────────────────────────────────────────

@Composable
private fun StatusBar(m: NexusModel, onHome: Boolean, modifier: Modifier) {
    val win = if (onHome || m.launcher) null else m.active
    Row(
        modifier.fillMaxWidth().height(TopBar).background(if (onHome || m.launcher) Color.Transparent else Bar)
            .pointerInput(Unit) {
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDragEnd = {
                        val slop = 40.dp.toPx()
                        if (dy > slop && dy > abs(dx)) m.panel = Panel.Quick
                        else if (abs(dx) > slop * 2 && !m.home) m.nextWindow(if (dx < 0) 1 else -1)
                    }
                ) { change, d -> change.consume(); dx += d.x; dy += d.y }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (win != null) {
            RoundButton(Icons.Rounded.Home, "Inicio") { m.goHome() }
            Text(
                win.title.ifBlank { "Ventana" }, Modifier.weight(1f).padding(horizontal = 8.dp),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (m.split != null) RoundButton(Icons.Rounded.CropSquare, "Usar toda la pantalla") { m.endSplit() }
            else RoundButton(Icons.Rounded.VerticalSplit, "Dividir pantalla") { m.toggle(Panel.SplitPicker) }
            RoundButton(Icons.Rounded.Fullscreen, "Pantalla completa") { m.fullscreen = true }
            RoundButton(Icons.Rounded.Minimize, "Minimizar") { m.minimize(win) }
            RoundButton(Icons.Rounded.Close, "Cerrar ventana") { m.close(win) }
            Spacer(Modifier.width(12.dp))
        } else {
            Text(
                if (m.launcher) "Todas las apps" else "NEXUS", Modifier.weight(1f).padding(horizontal = 12.dp),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold
            )
        }
        Row(
            Modifier.height(TopBar).clip(CircleShape).clickable(onClickLabel = "Panel rápido") { m.toggle(Panel.Quick) }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("${m.system.battery}%", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(clock(m.now, "HH:mm"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Rounded.Tune, "Panel rápido", Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Dock(m: NexusModel, onHome: Boolean, modifier: Modifier) {
    val size = if (onHome) 56.dp else 50.dp
    Row(
        modifier.padding(bottom = if (onHome) 14.dp else 6.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xE61B2742))
            .pointerInput(Unit) {
                var dy = 0f
                detectDragGestures(onDragStart = { dy = 0f }, onDragEnd = {
                    if (dy < -40.dp.toPx()) { if (m.home) m.launcher = true else m.goHome() }
                }) { change, d -> change.consume(); dy += d.y }
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DockAction(Icons.Rounded.Apps, "Todas las apps", size, Color.White, Color(0xFF0B1220)) { m.toggleLauncher() }
        m.dockItems().forEach { DockIcon(m, it, size) }
        Box(Modifier.size(1.dp, 36.dp).background(Color(0xFF52617F)))
        if (m.windows.isNotEmpty()) {
            DockAction(Icons.Rounded.Layers, "Ventanas abiertas", size) { m.toggle(Panel.Windows) }
        }
        DockAction(Icons.Rounded.Keyboard, "Teclado", size) { m.activity.toggleChromeKeyboard() }
        DockAction(Icons.Rounded.DesktopWindows, "Modo PC", size) { m.activity.setNexusTablet(false) }
    }
}

@Composable
private fun DockAction(
    icon: ImageVector, label: String, size: Dp, back: Color = Color(0xFF2B3A5B), front: Color = Color.White,
    onClick: () -> Unit
) {
    Column(Modifier.clickable(onClickLabel = label, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size * 0.31f)).background(back),
            contentAlignment = Alignment.Center
        ) { Icon(icon, label, Modifier.size(size * 0.5f), tint = front) }
        Spacer(Modifier.height(7.dp))
    }
}

@Composable
private fun SplitHandle(m: NexusModel) {
    if (m.split == null) return
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = TopBar, bottom = DockSpace)) {
        val width = with(LocalDensity.current) { maxWidth.toPx() }
        val half = with(LocalDensity.current) { 22.dp.toPx() }
        Box(
            Modifier.align(Alignment.CenterStart)
                .offset { IntOffset((width * m.splitRatio - half).roundToInt(), 0) }
                .size(44.dp, 96.dp)
                .pointerInput(width) {
                    detectDragGestures(onDragEnd = { m.applySplit() }) { change, d ->
                        change.consume()
                        m.splitRatio = (m.splitRatio + d.x / width).coerceIn(0.25f, 0.75f)
                    }
                },
            contentAlignment = Alignment.Center
        ) { Box(Modifier.size(10.dp, 72.dp).clip(CircleShape).background(Amber)) }
    }
}

@Composable
private fun Widget(modifier: Modifier, title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(Card).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (title != null) Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun Home(m: NexusModel, wallpaper: ImageBitmap?) {
    Box(Modifier.fillMaxSize().blockTouches()) {
        Picture(wallpaper, Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = TopBar + 12.dp, bottom = 104.dp, start = 36.dp, end = 36.dp)) {
            if (maxWidth > 760.dp) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(
                        Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        ClockWidget(m)
                        ClaudeWidget(m)
                    }
                    Column(Modifier.weight(0.58f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            SystemWidget(m, Modifier.weight(1f).fillMaxHeight())
                            FoldersWidget(m, Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            OpenWidget(m, Modifier.weight(1f).fillMaxHeight())
                            NoteWidget(m, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ClockWidget(m)
                    ClaudeWidget(m)
                    SystemWidget(m, Modifier.fillMaxWidth().height(230.dp))
                    FoldersWidget(m, Modifier.fillMaxWidth().height(230.dp))
                    OpenWidget(m, Modifier.fillMaxWidth().height(230.dp))
                    NoteWidget(m, Modifier.fillMaxWidth().height(230.dp))
                }
            }
        }
    }
}

@Composable
private fun ClockWidget(m: NexusModel) {
    val hour = remember(m.now / 60000) { Calendar.getInstance().apply { timeInMillis = m.now }.get(Calendar.HOUR_OF_DAY) }
    val hello = when (hour) { in 5..11 -> "Buen día"; in 12..18 -> "Buenas tardes"; else -> "Buenas noches" }
    Column {
        Text(clock(m.now, "HH:mm"), fontSize = 96.sp, lineHeight = 100.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-3).sp)
        Text("$hello · ${clock(m.now, "EEEE d 'de' MMMM")}", fontSize = 19.sp, fontWeight = FontWeight.Medium)
        if (!m.ready) Text("Iniciando Linux…", Modifier.padding(top = 6.dp), fontSize = 16.sp, color = Amber)
    }
}

@Composable
private fun ClaudeWidget(m: NexusModel) {
    var text by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val ask = { m.askClaude(text); text = ""; focus.clearFocus() }
    Widget(Modifier.fillMaxWidth(), "Pedile algo a Claude") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(
                text, { text = it }, "Escribí tu pregunta", Modifier.weight(1f).height(52.dp), single = true,
                action = ImeAction.Send, onAction = ask
            )
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(Amber)
                    .clickable(onClickLabel = "Enviar", onClick = ask),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.ArrowUpward, "Enviar", tint = OnAmber) }
        }
    }
}

@Composable
private fun Field(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier, single: Boolean,
    action: ImeAction = ImeAction.Default, onAction: () -> Unit = {}
) {
    BasicTextField(
        value, onChange, modifier, singleLine = single,
        textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
        cursorBrush = SolidColor(Amber),
        keyboardOptions = KeyboardOptions(imeAction = action),
        keyboardActions = KeyboardActions(onAny = { onAction() }),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Tile).padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = if (single) Alignment.CenterStart else Alignment.TopStart
            ) {
                if (value.isEmpty()) Text(hint, color = Muted, fontSize = 16.sp)
                inner()
            }
        }
    )
}

@Composable
private fun SystemWidget(m: NexusModel, modifier: Modifier) {
    val s = m.system
    Widget(modifier, "Sistema") {
        Meter("Memoria", String.format(es, "%.1f de %.0f GB", s.ramUsed, s.ramTotal), s.ramUsed / s.ramTotal.coerceAtLeast(0.1f), Amber)
        Meter("Espacio", String.format(es, "%.0f de %.0f GB", s.diskUsed, s.diskTotal), s.diskUsed / s.diskTotal.coerceAtLeast(0.1f), Sky)
        Meter(if (s.charging) "Batería, cargando" else "Batería", "${s.battery}%", s.battery / 100f, Color(0xFF9BE8C0))
    }
}

@Composable
private fun Meter(name: String, value: String, part: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(value, fontSize = 15.sp, color = Muted)
        }
        Box(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(Color(0xFF26344F))) {
            Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(9.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun FoldersWidget(m: NexusModel, modifier: Modifier) {
    val folders = listOf(
        Triple("Descargas", "/sdcard/Download", Icons.Rounded.Download),
        Triple("Documentos", "/sdcard/Documents", Icons.Rounded.Description),
        Triple("Fotos", "/sdcard/DCIM", Icons.Rounded.Image),
        Triple("Tablet", "/sdcard", Icons.Rounded.TabletAndroid)
    )
    Widget(modifier, "Carpetas") {
        folders.chunked(2).forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (name, path, icon) ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Tile)
                            .clickable { m.openFolder(name, path) }.padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(icon, null, Modifier.size(24.dp), tint = Sky)
                        Text(name, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenWidget(m: NexusModel, modifier: Modifier) {
    Widget(modifier, "Abierto ahora") {
        if (m.windows.isEmpty()) {
            Text("No hay programas abiertos. Tocá uno del dock para empezar.", color = Muted, fontSize = 15.sp, lineHeight = 21.sp)
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                m.windows.forEach { WindowRow(m, it) { m.focus(it) } }
            }
        }
    }
}

@Composable
private fun WindowRow(m: NexusModel, w: LinuxWindow, onClick: () -> Unit) {
    val app = m.appOf(w)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppIcon(lookOf(app ?: LinuxApp(w.cls, w.cls, "")), 40.dp)
        Text(w.title.ifBlank { app?.name ?: "Ventana" }, Modifier.weight(1f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RoundButton(Icons.Rounded.Close, "Cerrar") { m.close(w) }
    }
}

@Composable
private fun NoteWidget(m: NexusModel, modifier: Modifier) {
    Widget(modifier, "Notas") {
        Field(m.note, m::saveNote, "Anotá algo para no olvidarte", Modifier.fillMaxWidth().weight(1f), single = false)
    }
}

// ── Launcher ───────────────────────────────────────────────────────────────

private enum class Group(val label: String) { All("Todas"), Linux("Linux"), Tablet("De la tablet"), Settings("Ajustes"), More("Instalar más") }

private data class Extra(val id: String, val name: String, val about: String, val look: Look, val installed: String?)

@Composable
private fun Launcher(m: NexusModel, blurred: ImageBitmap?) {
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf(Group.All) }
    Box(Modifier.fillMaxSize().blockTouches()) {
        Picture(blurred, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color(0xB3060C1A)))
        Column(
            Modifier.fillMaxSize().padding(
                start = 40.dp, end = 40.dp, top = if (m.tablet) TopBar + 8.dp else 28.dp,
                bottom = if (m.tablet) 100.dp else TaskBarSpace + 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Field(query, { query = it }, "Buscar apps", Modifier.fillMaxWidth().height(54.dp), single = true, action = ImeAction.Search)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Group.entries.forEach { g ->
                    val on = g == group
                    Text(
                        g.label,
                        Modifier.clip(CircleShape).background(if (on) Color.White else Tile).clickable { group = g }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        color = if (on) Color(0xFF0B1220) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (group == Group.More) Extras(m) else {
                val match = { name: String -> name.contains(query.trim(), ignoreCase = true) }
                fun setting(a: LinuxApp) = "Settings" in a.categories
                val linux = m.apps.filter { match(it.name) }.filter {
                    when (group) {
                        Group.Linux -> !setting(it)
                        Group.Settings -> setting(it)
                        Group.Tablet -> false
                        else -> query.isNotBlank() || !setting(it)
                    }
                }
                val android = if (group == Group.All || group == Group.Tablet) m.tabletApps.filter { match(it.name) } else emptyList()
                LazyVerticalGrid(
                    GridCells.Adaptive(124.dp), Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (linux.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) { Heading(if (group == Group.Settings) "Ajustes de Linux" else "Linux") }
                        items(linux, key = { "l" + it.id }) { a ->
                            GridApp(a.name, { m.open(a) }, { m.togglePin(m.keyOf(a)) }) { AppIcon(lookOf(a), 72.dp) }
                        }
                    }
                    if (android.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) { Heading("De la tablet") }
                        items(android, key = { "t" + it.pkg + it.cls }) { a ->
                            GridApp(a.name, { m.open(a) }, { m.togglePin(m.keyOf(a)) }) { TabletIcon(a, 72.dp) }
                        }
                    }
                    if (linux.isEmpty() && android.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(if (m.apps.isEmpty()) "Linux todavía está iniciando." else "No hay apps con ese nombre.", color = Muted, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(top = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun GridApp(name: String, onClick: () -> Unit, onLong: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(20.dp)).combinedClickable(
            onClick = onClick, onLongClickLabel = "Fijar en el dock o quitar", onLongClick = onLong
        ).padding(vertical = 8.dp, horizontal = 4.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        icon()
        Text(name, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Extras(m: NexusModel) {
    val extras = listOf(
        Extra("firefox", "Firefox", "Navegador de escritorio", lookOf(null, Role.Web), "firefox-esr.desktop"),
        Extra("office", "LibreOffice", "Documentos, planillas y presentaciones", lookOf(null, Role.Office), "libreoffice-writer.desktop"),
        Extra("gimp", "GIMP", "Edición de imágenes", Look(Icons.Rounded.Brush, Color(0xFFC8443C), Color.White), "gimp.desktop"),
        Extra("claude", "Claude Code", "Claude en la terminal. Necesita un plan pago", lookOf(null, Role.Terminal), null)
    )
    Column(Modifier.widthIn(max = 720.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        extras.forEach { e ->
            val done = e.installed != null && m.apps.any { it.id == e.installed }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AppIcon(e.look, 56.dp)
                Column(Modifier.weight(1f)) {
                    Text(e.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(e.about, fontSize = 15.sp, color = Muted)
                }
                if (done) Text("Instalado", color = Muted, fontSize = 15.sp)
                else Text(
                    "Instalar",
                    Modifier.clip(CircleShape).background(Amber).clickable { m.install(e.id) }.padding(horizontal = 20.dp, vertical = 13.dp),
                    color = OnAmber, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

// ── Panels ─────────────────────────────────────────────────────────────────

@Composable
private fun WindowsPanel(m: NexusModel, modifier: Modifier) {
    val picking = m.panel == Panel.SplitPicker
    val list = if (picking) m.windows.filter { !it.active } else m.windows
    Column(
        modifier.padding(24.dp).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xFF131D33))
            .blockTouches().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(if (picking) "¿Qué ponemos al lado?" else "Ventanas abiertas", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        if (list.isEmpty()) {
            Text(
                if (picking) "Abrí otro programa y volvé a tocar Dividir pantalla." else "No hay programas abiertos.",
                color = Muted, fontSize = 16.sp
            )
        }
        list.forEach { w -> WindowRow(m, w) { if (picking) m.splitWith(w) else m.focus(w) } }
    }
}

@Composable
private fun QuickPanel(m: NexusModel) {
    val a = m.activity
    val audio = remember { a.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / maxVol.toFloat()) }
    var light by remember {
        val own = a.window.attributes.screenBrightness
        mutableFloatStateOf(
            if (own >= 0f) own else Settings.System.getInt(a.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
        )
    }
    Column(
        Modifier.width(380.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF131D33)).blockTouches()
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Toggle("Wi-Fi", "Ajustes", Icons.Rounded.Wifi, false) { m.settings(Settings.ACTION_WIFI_SETTINGS) }
            Toggle("Bluetooth", "Ajustes", Icons.Rounded.Bluetooth, false) { m.settings(Settings.ACTION_BLUETOOTH_SETTINGS) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Toggle("Modo", if (m.tablet) "Tablet" else "PC", if (m.tablet) Icons.Rounded.TabletAndroid else Icons.Rounded.DesktopWindows, true) {
                m.panel = Panel.None
                a.setNexusTablet(!m.tablet)
            }
            Toggle("Imagen", if (m.smooth) "Más fluida" else "Más nítida", Icons.Rounded.Speed, m.smooth) { a.setNexusSmooth(!m.smooth) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Toggle("Teclado", "Mostrar", Icons.Rounded.Keyboard, false) { m.panel = Panel.None; a.toggleChromeKeyboard() }
            Toggle("Interfaz", "Usar la clásica", Icons.Rounded.ViewAgenda, false) { m.panel = Panel.None; a.setNexusClassic(true) }
        }
        Level("Brillo", Icons.Rounded.LightMode, light) {
            light = it
            a.window.attributes = a.window.attributes.apply { screenBrightness = it.coerceIn(0.02f, 1f) }
        }
        Level("Volumen", Icons.Rounded.VolumeUp, volume) {
            volume = it
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * maxVol).roundToInt(), 0)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Toggle("Dibujo", if (m.legacyDraw) "Compatible" else "Acelerado", Icons.Rounded.Bolt, !m.legacyDraw) { m.toggleLegacyDraw() }
            Toggle("Volver", "Panel de control", Icons.Rounded.Logout, false) { a.goToNativeCodeHome() }
        }
    }
}

@Composable
private fun RowScope.Toggle(
    name: String, state: String, icon: ImageVector, on: Boolean, onClick: () -> Unit
) {
    Row(
        Modifier.weight(1f).height(66.dp).clip(RoundedCornerShape(20.dp)).background(if (on) Amber else Tile)
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val c = if (on) OnAmber else Color.White
        Icon(icon, null, Modifier.size(24.dp), tint = c)
        Column {
            Text(name, color = c, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(state, color = c, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun Level(name: String, icon: ImageVector, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, name, Modifier.size(24.dp))
        Slider(
            value, onChange, Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber, inactiveTrackColor = Tile)
        )
    }
}

// ── PC mode ────────────────────────────────────────────────────────────────

@Composable
private fun TaskBar(m: NexusModel, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(TaskBarSpace).background(Bar).blockTouches().padding(horizontal = 16.dp)) {
        Row(
            Modifier.align(Alignment.CenterStart).height(42.dp).clip(CircleShape).background(Tile)
                .clickable { m.toggleLauncher() }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(20.dp))
            Text("Buscar", fontSize = 15.sp, color = Muted)
        }
        Row(
            Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DockAction(Icons.Rounded.Apps, "Todas las apps", 40.dp, Color.White, Color(0xFF0B1220)) { m.toggleLauncher() }
            val dock = m.dockItems()
            dock.forEach { DockIcon(m, it, 40.dp) }
            val shown = dock.mapNotNull { it.linux }.flatMap { m.windowsOf(it) }.toSet()
            m.windows.filter { it !in shown }.take(5).forEach { w ->
                Column(Modifier.clickable(onClickLabel = w.title) { m.focus(w) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIcon(lookOf(m.appOf(w) ?: LinuxApp(w.cls, w.cls, "")), 40.dp)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.size(12.dp, 3.dp).clip(CircleShape).background(Amber))
                }
            }
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.Layers, "Ventanas abiertas") { m.toggle(Panel.Windows) }
            RoundButton(Icons.Rounded.TabletAndroid, "Modo tablet") { m.activity.setNexusTablet(true) }
            Row(
                Modifier.height(44.dp).clip(CircleShape).clickable(onClickLabel = "Panel rápido") { m.toggle(Panel.Quick) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${m.system.battery}%", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(clock(m.now, "HH:mm"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun clock(ms: Long, pattern: String): String = SimpleDateFormat(pattern, es).format(Date(ms))
