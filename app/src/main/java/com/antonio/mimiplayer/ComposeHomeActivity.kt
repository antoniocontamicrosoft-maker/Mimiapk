package com.antonio.mimiplayer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Identidade editorial do spec 3.0: creme quente, mostarda, verde-azulado.
private val Creme = Color(0xFFF4F0E6)
private val Papel = Color(0xFFFAF8F2)
private val Grafite = Color(0xFF1C1C1A)
private val CinzaQuente = Color(0xFF77746C)
private val Mostarda = Color(0xFFC79543)
private val VerdeAzulado = Color(0xFF557D78)
private val Terracota = Color(0xFFB8735B)

class ComposeHomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("mimi", MODE_PRIVATE)
        val favorites = prefs.getStringSet("favorites", emptySet())?.size ?: 0
        val playlists = prefs.getString("playlistsJson", null)?.let {
            try { org.json.JSONArray(it).length() } catch (e: Exception) { 0 }
        } ?: 0
        val recent = prefs.getString("recentKeys", "")?.split("\n")?.filter { it.isNotBlank() }?.size ?: 0
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Mostarda, secondary = VerdeAzulado,
                background = Creme, surface = Papel, onBackground = Grafite
            )) {
                HomeScreen(favorites, playlists, recent) {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(favorites: Int, playlists: Int, recent: Int, onOpenPlayer: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Creme).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("MIMI", fontSize = 13.sp, letterSpacing = 4.sp, color = Mostarda,
                fontWeight = FontWeight.Bold)
            Text("Sua música,\ncom calma.", fontSize = 40.sp, lineHeight = 44.sp,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = Grafite)
            Text("The Listening Experience · 3.0", color = CinzaQuente, fontSize = 14.sp)
        }
        item { SectionCard("Recentes", "$recent faixas no seu histórico", VerdeAzulado, onOpenPlayer) }
        item { SectionCard("Favoritos", "$favorites músicas guardadas", Terracota, onOpenPlayer) }
        item { SectionCard("Playlists", "$playlists listas suas", Mostarda, onOpenPlayer) }
        item {
            Button(onClick = onOpenPlayer, modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Grafite)) {
                Text("Abrir o player clássico", color = Papel, fontSize = 16.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text("Click Wheel, Cover Flow, letras e capas automáticas seguem no player.",
                color = CinzaQuente, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, accent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Papel).clickable { onClick() }.padding(20.dp)
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(accent))
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, fontSize = 20.sp, fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold, color = Grafite)
            Text(subtitle, color = CinzaQuente, fontSize = 14.sp)
        }
    }
}
