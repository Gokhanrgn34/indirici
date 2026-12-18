package com.gokhanergun.indirici

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp),
    )
    Panel { content() }
}

@Composable
private fun SwitchRow(title: String, sub: String? = null, key: String) {
    val p = App.prefs
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = p.b(key), onCheckedChange = { p.set(key, it) })
    }
}

@Composable
private fun PickRow(title: String, key: String, options: List<Pair<String, String>>) {
    val p = App.prefs
    Pick(title, p.s(key), options, { p.set(key, it) }, Modifier.fillMaxWidth())
}

@Composable
private fun IntSlider(title: String, key: String, min: Int, max: Int, unit: String = "") {
    val p = App.prefs
    Column {
        Text("$title: ${p.i(key)}$unit")
        Slider(
            value = p.i(key).toFloat().coerceIn(min.toFloat(), max.toFloat()),
            onValueChange = { p.set(key, it.roundToInt().toString()) },
            valueRange = min.toFloat()..max.toFloat(),
            steps = (max - min - 1).coerceAtLeast(0),
        )
    }
}

@Composable
private fun TextRow(title: String, key: String, hint: String? = null) {
    val p = App.prefs
    OutlinedTextField(
        value = p.s(key),
        onValueChange = { p.set(key, it) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(title) },
        placeholder = if (hint != null) ({ Text(hint) }) else null,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
    )
}

@Composable
private fun ThemeTile(
    t: AppTheme?, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val border = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.35f)
    Box(
        modifier
            .height(76.dp)
            .clip(shape)
            .border(if (selected) 3.dp else 1.dp, border, shape)
            .clickable(onClick = onClick),
    ) {
        if (t == null) {
            Row(Modifier.fillMaxWidth().height(76.dp)) {
                Box(Modifier.weight(1f).height(76.dp).background(Color(0xFFF4F6FB)))
                Box(Modifier.weight(1f).height(76.dp).background(Color(0xFF121316)))
            }
        } else {
            Box(Modifier.fillMaxWidth().height(76.dp).background(Color(t.bg)))
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(20.dp).clip(CircleShape)
                    .background(if (t == null) Color(0xFF7C4DFF) else Color(t.primary)),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (t == null) Color(0xFF777777) else if (t.dark) Color.White else Color.Black,
            )
        }
    }
}

@Composable
fun SettingsScreen() {
    val p = App.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var updStatus by remember { mutableStateOf("") }
    var updBusy by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Ayarlar", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        }

        // ---------------- Görünüm ----------------
        item {
            Section("Görünüm") {
                Text("Tema")
                val tiles: List<Pair<AppTheme?, String>> =
                    listOf<Pair<AppTheme?, String>>(null to "Sistem") + THEMES.map { it to it.name }
                val ids = listOf("system") + THEMES.map { it.id }
                tiles.chunked(3).forEachIndexed { row, chunk ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEachIndexed { col, (t, name) ->
                            val id = ids[row * 3 + col]
                            ThemeTile(t, name, p.s("theme") == id, Modifier.weight(1f)) { p.set("theme", id) }
                        }
                        repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    SwitchRow("Material You renkleri", "Yalnızca “Sistem” temasında, duvar kağıdından renk alır", "dynamic")
                }
                Text("Vurgu rengi")
                val accents: List<Accent?> = listOf<Accent?>(null) + ACCENTS
                accents.chunked(6).forEach { chunk ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        chunk.forEach { a ->
                            val id = a?.id ?: "default"
                            val sel = p.s("accent") == id
                            Box(
                                Modifier.size(40.dp).clip(CircleShape)
                                    .background(a?.let { Color(it.color) } ?: MaterialTheme.colorScheme.surfaceVariant)
                                    .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onSurface else Color.Gray.copy(alpha = 0.4f), CircleShape)
                                    .clickable { p.set("accent", id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (a == null) Text("A", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
                Column {
                    Text("Yazı boyutu: %${(p.f("fontScale") * 100).roundToInt()}")
                    Slider(
                        value = p.f("fontScale").coerceIn(0.85f, 1.3f),
                        onValueChange = { p.set("fontScale", String.format(Locale.US, "%.2f", it)) },
                        valueRange = 0.85f..1.3f,
                    )
                }
            }
        }

        // ---------------- Varsayılanlar ----------------
        item {
            Section("Varsayılan seçimler") {
                PickRow("Mod", "mode", Opt.mode)
                PickRow("Video kalitesi", "vq", Opt.vq)
                PickRow("Video formatı", "vf", Opt.vf)
                PickRow("Ses formatı", "af", Opt.af)
                PickRow("Ses kalitesi", "aq", Opt.aq)
                Text(
                    "İndir ekranı bir sonraki açılışta bu değerlerle başlar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ---------------- İndirme ----------------
        item {
            Section("İndirme") {
                IntSlider("Aynı anda indirme", "maxParallel", 1, 5)
                IntSlider("Parça paralelliği (hız)", "fragments", 1, 16)
                PickRow("Hız sınırı", "limit", Opt.limit)
                PickRow("Dosya adı", "template", Opt.template)
                SwitchRow("Oynatma listesini indir", "Kapalıyken yalnızca tek video indirilir", "playlist")
                SwitchRow("Sadece Wi-Fi ile indir", "Mobil veride indirmeyi engeller", "wifiOnly")
                TextRow("Proxy (isteğe bağlı)", "proxy", "http://adres:port veya socks5://adres:port")
            }
        }

        // ---------------- Gömme / ekstra ----------------
        item {
            Section("Etiket ve ekstralar") {
                SwitchRow("Kapak resmini göm", "Müzik ve videolara albüm/kapak ekler", "thumb")
                SwitchRow("Bilgileri göm", "Başlık, sanatçı, tarih gibi etiketler", "meta")
                SwitchRow("Bölümleri (chapters) göm", null, "chapters")
                SwitchRow("Altyazı indir", "Video modunda", "subs")
                TextRow("Altyazı dilleri", "subLangs", "tr,en")
                SwitchRow("Altyazıyı videoya göm", null, "embedSubs")
                SwitchRow("SponsorBlock", "YouTube’daki sponsor/reklam bölümlerini keser", "sponsor")
                TextRow("Ek yt-dlp seçenekleri (ileri düzey)", "extra", "--geo-bypass --no-check-certificates")
            }
        }

        // ---------------- Genel ----------------
        item {
            Section("Genel") {
                SwitchRow("Bildirimler", "Tamamlanan ve başarısız indirmeler için", "notify")
                SwitchRow("Panodaki bağlantıyı otomatik yapıştır", "Uygulama açılınca", "clipboard")
            }
        }

        // ---------------- yt-dlp ----------------
        item {
            Section("İndirme motoru (yt-dlp)") {
                Text(
                    "Siteler sık değişir; motoru güncel tutmak indirmelerin çalışması için önemlidir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PickRow("Güncelleme kanalı", "channel", Opt.channel)
                SwitchRow("Otomatik güncelle", "Açılışta, günde en fazla 2 kez", "autoUpdate")
                Button(
                    enabled = !updBusy && App.ready.value,
                    onClick = {
                        updBusy = true
                        updStatus = "Güncelleniyor…"
                        scope.launch {
                            updStatus = try {
                                val r = withContext(Dispatchers.IO) { updateYtDlp(ctx) }
                                "Sonuç: $r"
                            } catch (e: Throwable) {
                                "Hata: ${(e.message ?: "bilinmiyor").lines().lastOrNull { it.isNotBlank() }?.take(160)}"
                            }
                            updBusy = false
                        }
                    },
                ) { Text(if (updBusy) "Güncelleniyor…" else "Şimdi güncelle") }
                if (updStatus.isNotEmpty()) Text(updStatus, style = MaterialTheme.typography.bodySmall)
            }
        }

        // ---------------- Hakkında ----------------
        item {
            Section("Hakkında") {
                Text("İndirici 1.0.0", fontWeight = FontWeight.SemiBold)
                Text(
                    "yt-dlp ve FFmpeg tabanlıdır; 1000’den fazla site desteklenir. " +
                        "DRM korumalı (Netflix, Disney+ vb.) içerikler indirilemez. " +
                        "Telif hakkı olan içerikleri yalnızca izniniz olduğunda indirin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { Signature() }
    }
}
