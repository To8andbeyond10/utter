package com.clarifi.mobile

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

private val Mint = Color(0xFF91E9D6)
private val Night = Color(0xFF090815)
private val Surface = Color(0xFF161329)
private val Lavender = Color(0xFFBCA8FF)
private val Muted = Color(0xFFAAA6BE)
private val Plum = Color(0xFF8259EF)
private val Light = Color(0xFFF5F0FF)

class MainActivity : ComponentActivity() {
    private var hasPermission by mutableStateOf(false)
    private val bubbleEnabled get() = OverlayService.attached && hasPermission
    private var pendingStart = false
    private val pickImage = registerForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) OnDeviceReader.readSelection(applicationContext, uri)
    }

    private val notificationPrompt = registerForActivityResult(ActivityResultContracts.RequestPermission()) { startBubble() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Lavender, surface = Surface)) {
                ClariFiHome(
                    onPick = { pickImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo)) },
                    permissionGranted = hasPermission,
                    running = bubbleEnabled,
                    onToggle = { if (bubbleEnabled) stopBubble() else requestBubble() },
                    onVisibility = { BubbleSettings.setVisibility(this, it); updateBubble() },
                    visibility = BubbleSettings.visibility(this)
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        hasPermission = Settings.canDrawOverlays(this)
        if (!hasPermission && OverlayService.attached) stopBubble()
        if (pendingStart) {
            pendingStart = false
            if (hasPermission) askNotificationThenStart()
        }
    }

    private fun handleShare(incoming: Intent) {
        if (incoming.action != Intent.ACTION_SEND || incoming.type != "text/plain") return
        val text = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT) ?: ""
        AnalysisSession.submit(EvidenceEngine.analyze(text.take(EvidenceEngine.MAX_CHARS + 1).toString()))
        // Don't replay an old share on rotation or after the user clears it.
        setIntent(Intent(this, MainActivity::class.java))
    }

    private fun requestBubble() {
        if (Settings.canDrawOverlays(this)) { askNotificationThenStart(); return }
        pendingStart = true
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")))
    }
    private fun askNotificationThenStart() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notificationPrompt.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startBubble()
    }
    private fun startBubble() {
        if (!Settings.canDrawOverlays(this)) return
        BubbleSettings.setEnabled(this, true)
        try {
            ContextCompat.startForegroundService(this, Intent(this, OverlayService::class.java).setAction(OverlayService.START))
        } catch (_: IllegalStateException) {
            BubbleSettings.setEnabled(this, false)
            android.widget.Toast.makeText(this, "Open ClariFi and try enabling the button again.", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    private fun stopBubble() {
        BubbleSettings.setEnabled(this, false)
        stopService(Intent(this, OverlayService::class.java))
    }
    private fun updateBubble() {
        if (bubbleEnabled) startService(Intent(this, OverlayService::class.java).setAction(OverlayService.REFRESH))
    }
}

@Composable
private fun ClariFiHome(
    onPick: () -> Unit,
    permissionGranted: Boolean,
    running: Boolean,
    onToggle: () -> Unit,
    onVisibility: (Int) -> Unit,
    visibility: Int
) {
    val check = AnalysisSession.current
    val scroll = rememberScrollState()
    val focus = LocalFocusManager.current
    var manualInput by remember { mutableStateOf("") }
    var level by remember { mutableIntStateOf(visibility) }
    LaunchedEffect(check?.id) {
        if (check != null) {
            focus.clearFocus()
            manualInput = ""
            scroll.scrollTo(0)
        }
    }

    Box(Modifier.fillMaxSize().background(Night)) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width * .92f, size.height * .08f)
            drawCircle(brush = Brush.radialGradient(listOf(Color(0x804A2BA1), Color.Transparent),
                center = center, radius = size.width), radius = size.width, center = center)
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Monocle(54, check != null && check.result == null)
                Spacer(Modifier.width(10.dp))
                Text("ClariFi", color = Light, fontWeight = FontWeight.Bold, fontSize = 23.sp, letterSpacing = (-.7).sp)
                Spacer(Modifier.weight(1f))
                if (check == null) {
                    Text("On device", color = Mint, fontSize = 12.sp, modifier = Modifier
                        .clip(RoundedCornerShape(24.dp)).background(Mint.copy(alpha = .09f))
                        .padding(horizontal = 12.dp, vertical = 7.dp))
                } else {
                    TextButton(onClick = {
                        manualInput = ""
                        AnalysisSession.clear()
                    }) { Text("Clear", color = Lavender) }
                }
            }
            Spacer(Modifier.height(18.dp))
            if (check != null) {
                if (check.result == null) {
                    GlassPanel {
                        Text("Inspecting on this device…", color = Light, fontSize = 16.sp,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Spacer(Modifier.height(16.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Lavender)
                    }
                } else {
                    key(check.id) {
                        check.result.media?.let { media ->
                            MediaCard(media, check.result.origin)
                            Spacer(Modifier.height(14.dp))
                        }
                        ResultCard(check.result)
                    }
                }
                Spacer(Modifier.height(16.dp))
            } else {
                Text("Check a post", fontSize = 36.sp, lineHeight = 42.sp,
                    letterSpacing = (-1).sp, fontWeight = FontWeight.Bold, color = Light)
                Spacer(Modifier.height(6.dp))
                Text("See what the file, the pixels and the caption each tell you.",
                    color = Muted, fontSize = 15.sp, lineHeight = 22.sp)
                Spacer(Modifier.height(20.dp))
            }
            GlassPanel {
                Button(
                    onClick = onPick,
                    enabled = check == null || check.result != null,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = Night),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Canvas(Modifier.size(21.dp)) {
                        val arm = size.width * .3f
                        val stroke = 2.dp.toPx()
                        for (x in listOf(0f, size.width)) for (y in listOf(0f, size.height)) {
                            val corner = Offset(x, y)
                            drawLine(Night, corner, Offset(if (x == 0f) arm else x - arm, y), stroke)
                            drawLine(Night, corner, Offset(x, if (y == 0f) arm else y - arm), stroke)
                        }
                        drawLine(Night, Offset(arm / 2, center.y), Offset(size.width - arm / 2, center.y), stroke)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("Choose image or video", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                Text("Choose the original file for signed history. Screenshots show only what’s visible. Videos use three samples.",
                    color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = manualInput,
                    onValueChange = { manualInput = it.take(EvidenceEngine.MAX_CHARS) },
                    label = { Text("Or paste a caption") },
                    textStyle = TextStyle(color = Light, fontSize = 15.sp, lineHeight = 21.sp),
                    minLines = 2, maxLines = 5, shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (manualInput.length == EvidenceEngine.MAX_CHARS) {
                    Text("Check limited to 12,000 characters.", color = Lavender, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        enabled = manualInput.isNotBlank(),
                        onClick = { AnalysisSession.submit(EvidenceEngine.analyze(manualInput, "Pasted text")) }
                    ) { Text("Check text", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(16.dp))
            GlassPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Floating button", color = Light, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Switch(checked = running, onCheckedChange = { onToggle() },
                        modifier = Modifier.semantics { contentDescription = "Floating button" })
                }
                Text(if (running) "Tap the monocle to approve a single screen check. Drag to move it or drop it on ✕ to hide it."
                    else if (!permissionGranted) "Turn on Display over other apps to use the monocle while scrolling. Android asks before each screen check."
                    else "Inspect one frame while scrolling. You approve each screen capture.",
                    color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
                if (running) {
                    Spacer(Modifier.height(15.dp))
                    Text("Visibility  ·  ${level * 10}%", color = Lavender, fontSize = 14.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Slider(value = level.toFloat(),
                            onValueChange = {
                                val next = it.roundToInt()
                                if (next != level) { level = next; onVisibility(next) }
                            },
                            valueRange = BubbleSettings.MIN_LEVEL.toFloat()..BubbleSettings.MAX_LEVEL.toFloat(),
                            steps = BubbleSettings.MAX_LEVEL - BubbleSettings.MIN_LEVEL - 1,
                            modifier = Modifier.weight(1f).semantics {
                                contentDescription = "Button visibility"
                                stateDescription = "${level * 10} percent"
                            },
                            colors = SliderDefaults.colors(thumbColor = Lavender, activeTrackColor = Plum))
                        Spacer(Modifier.width(12.dp))
                        MascotImage(level, "Button preview", Modifier.size(40.dp))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("On-device checks  ·  No upload or scan history", color = Muted,
                fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            val context = LocalContext.current
            Text("Privacy policy", color = Lavender, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)
                    .clickable(role = Role.Button, onClickLabel = "Open privacy policy") {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://getclarifi.vercel.app/privacy")))
                        } catch (_: Exception) {
                            android.widget.Toast.makeText(context,
                                "Open https://getclarifi.vercel.app/privacy in a browser.",
                                android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                    .semantics { contentDescription = "Privacy policy" })
        }
    }
}

@Composable
private fun GlassPanel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().animateContentSize().clip(shape)
        .background(Brush.linearGradient(listOf(Color(0xEE23203B), Color(0xE617152C))))
        .border(1.dp, Brush.linearGradient(listOf(Color(0x885D4F83), Color(0x22564E74))), shape)
        .padding(19.dp), content = content)
}

@Composable
private fun ResultCard(result: EvidenceEngine.Result) {
    val accent = when {
        result.status == EvidenceEngine.Status.ERROR -> Color(0xFFFFB0B0)
        result.status == EvidenceEngine.Status.NO_TEXT -> Muted
        result.rung.priority >= EvidenceEngine.Rung.STRONG.priority -> Color(0xFFFFD68C)
        result.rung == EvidenceEngine.Rung.NONE -> Light
        else -> Lavender
    }
    GlassPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (result.media == null) result.origin else "Text clues", fontSize = 14.sp, color = Lavender, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
            if (result.status == EvidenceEngine.Status.OK) {
                Text(result.rung.label.uppercase(), color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(accent.copy(alpha = .16f))
                        .border(1.dp, accent.copy(alpha = .45f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(if (result.status == EvidenceEngine.Status.ERROR && result.media != null) "Text unavailable" else result.headline, modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, color = accent, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 28.sp)
        Spacer(Modifier.height(6.dp))
        Text(result.meaning, color = Light, fontSize = 13.sp, lineHeight = 19.sp)
        if (result.evidence.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Muted.copy(alpha = .3f))
            result.evidence.forEach { item ->
                Spacer(Modifier.height(9.dp))
                val strong = item.rung.priority >= EvidenceEngine.Rung.STRONG.priority
                Text("${item.kind.uppercase()}  ·  ${item.rung.label.uppercase()}", fontSize = 10.sp,
                    color = if (strong) Color(0xFFFFD68C) else Lavender, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
                Text(item.description, color = Light, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(result.summary, color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun MascotImage(level: Int, description: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(level) { BubbleSettings.loadMascot(ctx, level) }
    if (bmp != null) Image(bitmap = bmp.asImageBitmap(), contentDescription = description, modifier = modifier)
    else Box(modifier)
}

@Composable
private fun Monocle(size: Int, reading: Boolean = false) {
    val angle = if (reading && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        val turn = rememberInfiniteTransition(label = "Inspect")
        val rotation by turn.animateFloat(0f, 360f,
            infiniteRepeatable(tween(2300, easing = LinearEasing)), label = "Lens sweep")
        rotation
    } else 230f
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(Plum.copy(alpha = .5f), Color.Transparent)))
            drawCircle(Lavender.copy(alpha = .26f), r - 2.dp.toPx(), style = Stroke(1.dp.toPx()))
            val inset = 2.dp.toPx()
            drawArc(Brush.sweepGradient(listOf(Lavender, Mint, Plum, Lavender)), angle, 114f, false,
                Offset(inset, inset), androidx.compose.ui.geometry.Size(2*(r-inset), 2*(r-inset)),
                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        MascotImage(10, "ClariFi monocle", Modifier.fillMaxSize(.78f))
    }
}

@Composable
private fun FindingRow(name: String, finding: Finding, color: Color, samples: List<Sample> = emptyList()) {
    var open by remember(finding, samples) { mutableStateOf(true) }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClickLabel = if (open) "Collapse" else "Expand") { open = !open }
            .heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(finding.title, color = Light, fontSize = 20.sp, lineHeight = 25.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-.4).sp)
            }
            Text(if (open) "−" else "+", color = color, fontSize = 22.sp, modifier = Modifier.padding(start = 8.dp))
        }
        if (open) {
            Text(finding.detail, color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
            if (samples.size > 1) {
                Spacer(Modifier.height(10.dp))
                samples.forEach { sample ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(sample.position, fontSize = 13.sp, color = Lavender, modifier = Modifier.weight(1f))
                        Text(sample.signal.label, fontSize = 13.sp, color = if (sample.signal == Sample.Signal.HIGH)
                            Color(0xFFFFD68C) else Light, textAlign = TextAlign.End, modifier = Modifier.weight(2f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaCard(media: MediaEvidence, origin: String) {
    GlassPanel {
        Text("Evidence  /  $origin", color = Lavender, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite })
        Spacer(Modifier.height(10.dp))
        FindingRow("Content Credentials", media.credentials, Mint)
        HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Lavender.copy(alpha = .2f))
        FindingRow("Visual analysis  ·  Experimental", media.pixels, Lavender, media.samples)
    }
}
