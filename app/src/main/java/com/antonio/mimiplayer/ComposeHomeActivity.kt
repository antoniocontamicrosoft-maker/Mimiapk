package com.antonio.mimiplayer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Palette(
    val bg: Color, val surface: Color, val text: Color, val muted: Color,
    val accent: Color, val accent2: Color, val accent3: Color
)
private val Light = Palette(Color(0xFFF4F0E6), Color(0xFFFAF8F2), Color(0xFF1C1C1A),
    Color(0xFF77746C), Color(0xFFC79543), Color(0xFF557D78), Color(0xFFB8735B))
private val Dark = Palette(Color(0xFF111312), Color(0xFF1C201E), Color(0xFFF1EEE5),
    Color(0xFF9A968C), Color(0xFFC79543), Color(0xFF7FA8A2), Color(0xFFC98A6B))

class ComposeHomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("mimi", MODE_PRIVATE)
        val favorites = prefs.getStringSet("favorites", emptySet())?.size ?: 0
        val playlists = prefs.getString("playlistsJson", null)?.let {
            try { org.json.JSONArray(it).length() } catch (e: Exception) { 0 }
        } ?: 0
        val recent = prefs.getString("recentKeys", "")
            ?.split("\n")?.filter { it.isNotBlank() }?.size ?: 0
        val mostPlayed = prefs.getString("playCounts", "")
            ?.split("\n")?.filter { it.isNotBlank() }?.size ?: 0
        setContent {
            var dark by remember { mutableStateOf(prefs.getBoolean("homeDark", false)) }
            val pal = if (dark) Dark else Light
            MaterialTheme(colorScheme = if (dark)
                darkColorScheme(primary = pal.accent, background = pal.bg, surface = pal.surface)
            else
                lightColorScheme(primary = pal.accent, background = pal.bg, surface = pal.surface)
            ) {
                HomeScreen(pal, dark, favorites, playlists, recent, mostPlayed,
                    onToggleDark = {
                        dark = !dark
                        prefs.edit().putBoolean("homeDark", dark).apply()
                    },
                    onOpen = { page ->
                        startActivity(Intent(this, MainActivity::class.java)
                            .putExtra("page", page))
                    })
            }
        }
    }
}

@Composable
private fun HomeScreen(pal: Palette, dark: Boolean, favorites: Int, playlists: Int,
    recent: Int, mostPlayed: Int, onToggleDark: () -> Unit, onOpen: (Int) -> Unit) {
    Scaffold(containerColor = pal.bg, bottomBar = {
        NavigationBar(containerColor = pal.surface) {
            NavigationBarItem(selected = true, onClick = {},
                icon = { Text("⌂", fontSize = 20.sp, color = pal.accent) },
                label = { Text("Início", color = pal.text) })
            NavigationBarItem(selected = false, onClick = { onOpen(1) },
                icon = { Text("♫", fontSize = 20.sp, color = pal.muted) },
                label = { Text("Biblioteca", color = pal.muted) })
            NavigationBarItem(selected = false, onClick = { onOpen(0) },
                icon = { Text("▶", fontSize = 18.sp, color = pal.muted) },
                label = { Text("Tocando", color = pal.muted) })
        }
    }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().background(pal.bg)
            .padding(padding).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("MIMI PLAYER", fontSize = 12.sp, letterSpacing = 4.sp,
                            color = pal.accent, fontWeight = FontWeight.Bold)
                        Text("Sua música,\ncom calma.", fontSize = 42.sp, lineHeight = 46.sp,
                            fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                            color = pal.text)
                    }
                    Box(Modifier.size(48.dp).clip(CircleShape).background(pal.surface)
                        .clickable { onToggleDark() }, contentAlignment = Alignment.Center) {
                        Text(if (dark) "☀" else "☾", fontSize = 22.sp, color = pal.accent)
                    }
                }
                Text("The Listening Experience ★", color = pal.muted, fontSize = 14.sp)
            }
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(pal.surface).clickable { onOpen(1) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("⌕", fontSize = 22.sp, color = pal.muted)
                    Spacer(Modifier.width(12.dp))
                    Text("Buscar na biblioteca", color = pal.muted, fontSize = 16.sp)
                }
            }
            item {
                val hour = java.util.Calendar.getInstance()
                    .get(java.util.Calendar.HOUR_OF_DAY)
                val phrase = when {
                    favorites == 0 && recent == 0 ->
                        "Oi, bê. Bota uma música pra gente estrear isso aqui ♪"
                    hour < 6 -> "Madrugada, bê? Baixa o volume e fica comigo."
                    hour < 12 -> "Bom dia. Café com leite, pão com ovo e uma música boa?"
                    hour < 18 -> "Tarde boa pra revisitar um álbum inteiro, sem pular faixa."
                    hour < 22 -> "Noite chegando. Que tal aquela que você sempre repete?"
                    else -> "Quase hora de dormir. Uma última, eu deixo."
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(pal.accent.copy(alpha = 0.16f)).padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(pal.accent),
                        contentAlignment = Alignment.Center) {
                        Text("M", fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold, color = Color.White, fontSize = 22.sp)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("bilhete da Mimi", fontSize = 11.sp, letterSpacing = 2.sp,
                            color = pal.accent, fontWeight = FontWeight.Bold)
                        Text(phrase, color = pal.text, fontSize = 16.sp,
                            fontFamily = FontFamily.Serif)
                    }
                }
            }
            item { SectionCard(pal, "Recentes", "$recent faixas no histórico", pal.accent2) { onOpen(1) } }
            item { SectionCard(pal, "Mais tocadas", "$mostPlayed músicas em rotação", pal.accent) { onOpen(1) } }
            item { SectionCard(pal, "Favoritos", "$favorites músicas guardadas", pal.accent3) { onOpen(1) } }
            item { SectionCard(pal, "Playlists", "$playlists listas suas", pal.accent2) { onOpen(1) } }
            item {
                Button(onClick = { onOpen(0) },
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = pal.text)) {
                    Text("Abrir o player clássico  ▶", color = pal.bg, fontSize = 16.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text("Click Wheel, Cover Flow, letras sincronizadas e capas automáticas.",
                    color = pal.muted, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun SectionCard(pal: Palette, title: String, subtitle: String,
    accent: Color, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(pal.surface).clickable { onClick() }.padding(18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(accent),
            contentAlignment = Alignment.Center) {
            Text("♪", fontSize = 24.sp, color = Color.White)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold, color = pal.text)
            Text(subtitle, color = pal.muted, fontSize = 14.sp)
        }
        Text("›", fontSize = 26.sp, color = pal.muted)
    }
}
