package app.shiori.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shiori.ui.theme.Literata
import app.shiori.ui.theme.LocalColors
import app.shiori.wifi.DropServer
import kotlinx.coroutines.delay

@Composable
fun WifiScreen(nav: Nav) {
    val c = LocalColors.current
    val context = LocalContext.current
    val view = LocalView.current
    var server by remember { mutableStateOf<DropServer?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    var address by remember { mutableStateOf(DropServer.localAddress()) }
    val received = remember { mutableStateListOf<String>() }

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        try {
            server = DropServer.start(context.applicationContext) { name -> main.post { received.add(0, name) } }
        } catch (e: Exception) {
            failed = e.message ?: "Could not start"
        }
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            server?.stop()
        }
    }
    LaunchedEffect(Unit) {
        while (true) { delay(3000); address = DropServer.localAddress() }
    }

    val s = server
    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 60.dp)) {
            item {
                Row(Modifier.statusBarsPadding().padding(start = 6.dp, top = 8.dp)) { IconButton(Ic.Back, "Back", nav.back) }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        "Add from laptop", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold,
                        fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-0.6).sp,
                    )
                    Text(
                        "Your laptop sends files straight to this phone over Wi-Fi. Nothing goes through the internet.",
                        color = c.muted, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            item {
                when {
                    failed != null -> Hint("Couldn't start the Wi-Fi drop: $failed")
                    address == null -> Column(Modifier.padding(20.dp)) {
                        Text("Connect to Wi-Fi first", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                        Text(
                            "This phone isn't on a Wi-Fi network right now. Join the same Wi-Fi as your laptop, or turn on this phone's hotspot and connect the laptop to it. This screen updates by itself.",
                            color = c.muted, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    s != null -> Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                        Step(1, "Connect your laptop to the same Wi-Fi as this phone.")
                        Step(2, "On the laptop, open a browser and type this address:") {
                            Text(
                                "http://$address:${s.listeningPort}",
                                color = c.ink, fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .fillMaxWidth()
                                    .background(c.field, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                            )
                        }
                        Step(3, "Enter this PIN when the page asks:") {
                            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                s.pin.forEach { d ->
                                    Box(
                                        Modifier.size(52.dp, 62.dp).background(c.field, RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("$d", color = c.ink, fontFamily = Literata, fontWeight = FontWeight.SemiBold, fontSize = 28.sp) }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(8.dp).background(Color(0xFF6B8F4E), CircleShape))
                            Text("Ready. Keep this screen open while files are sending.", color = c.muted, fontSize = 13.sp)
                        }
                    }
                }
            }
            if (received.isNotEmpty()) {
                item { SectionTitle("Received", Modifier.padding(start = 20.dp, end = 20.dp, top = 34.dp, bottom = 6.dp)) }
                items(received) { name ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Ic.Check, c.ink, size = 16.dp, stroke = 2.2f)
                        Text(name, color = c.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    }
                    Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(c.hairline))
                }
            }
            item {
                Text(
                    "The laptop page also has Download everything, which saves your whole library, highlights included, as one .zip file. Use it as a backup.",
                    color = c.faint, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Start,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 34.dp),
                )
            }
        }
    }
}

@Composable
private fun Step(n: Int, text: String, extra: @Composable () -> Unit = {}) {
    val c = LocalColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(26.dp).background(c.ink, CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", color = c.bg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(text, color = c.ink, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 2.dp))
            extra()
        }
    }
}
