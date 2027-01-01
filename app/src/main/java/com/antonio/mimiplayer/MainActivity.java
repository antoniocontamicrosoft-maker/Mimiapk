package com.antonio.mimiplayer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.media.MediaMetadata;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.audiofx.Equalizer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Random;

/**
 * Mimi Player - music player minimalista e flat, com personalidade.
 * Toca as musicas do aparelho (MediaStore) e vem com 3 demos da Mimi.
 */
public class MainActivity extends Activity {

    // ---------- paleta flat ----------
    // estetica iPod classico: prata escovado, tela LCD branca, azul de selecao
    static final int CREAM = 0xFFD7DADE;
    static final int INK = 0xFF23272E;
    static final int TEAL = 0xFF2F6FCE;
    static final int MUSTARD = 0xFFB9BEC6;
    static final int TERRA = 0xFFD94F70;
    static final int MUTED = 0xFF6E757E;
    static final int PAPER = 0xFFFFFFFF;
    static final int[] PALETTE = {
            0xFF0E7C7B, 0xFFE9B44C, 0xFFD96C47, 0xFF7D5BA6,
            0xFF3E7CB1, 0xFF8FB996, 0xFFC7517C, 0xFF2A9D8F
    };
    static final String[] PHRASES = {
            "essa aqui não se pula",
            "toca de novo, vai",
            "volume no talo, juizo depois",
            "pra ouvir olhando pra janela",
            "essa combina com café com leite",
            "guarda essa pra madrugada",
            "refrão que gruda igual chiclete",
            "feita pra cantar junto, desafinando mesmo"
    };

    static class Song {
        long id;
        long albumId;
        String title;
        String artist;
        String album;
        String format;
        boolean imported;
        long duration;
        Uri uri;        // musica do aparelho
        int rawRes;     // demo embutida (0 = nao e demo)
        boolean isDemo() { return rawRes != 0; }
        int color() { return PALETTE[Math.abs((title + artist).hashCode()) % PALETTE.length]; }
        String phrase() { return PHRASES[Math.abs(title.hashCode()) % PHRASES.length]; }
    }

    private final List<Song> allSongs = new ArrayList<>();
    private final List<Song> shownSongs = new ArrayList<>();
    private List<Song> queue = new ArrayList<>();
    // abas: 0 faixas, 1 playlists, 2 favoritos, 3 albuns
    private int tab = 0;
    private String openPlaylist;
    private String openAlbum;
    private final List<Row> rows = new ArrayList<>();
    private final Set<String> favKeys = new HashSet<>();
    private final LinkedHashMap<String, List<String>> playlists = new LinkedHashMap<>();
    private final TextView[] tabButtons = new TextView[7];
    private String openArtist;
    private int sortMode;
    private final java.util.Map<String, Bitmap> coverThumbCache = new java.util.HashMap<>();
    private final java.util.Set<String> coverFetching = new java.util.HashSet<>();
    private TextView miniPlayBtn;
    private final List<String> recentKeys = new ArrayList<>();
    private final Map<String,Integer> playCounts = new HashMap<>();
    private final List<Song> playQueue = new ArrayList<>();
    private Equalizer equalizer;
    private final int[] eqLevels = new int[5];
    private boolean eqEnabled = true;
    private long sleepEndsAt;
    private TextView sleepBtn;
    private LinearLayout mainLayout;
    private int lyricsOffsetMs;
    private TextView favBtn;
    // paginas: 0 tocando, 1 biblioteca
    private int page = 0;
    private LinearLayout nowPage, libraryPage, miniPlayer;
    private TextView miniTitle, miniArtist, miniPlay;
    private final TextView[] navButtons = new TextView[2];
    // letras (LRCLIB, busca na internet em tempo real)
    private LinearLayout lyricsOverlay;
    private TextView lyricsTitle, lyricsStatus;
    private ScrollView lyricsScroll;
    private LinearLayout lyricsLines;
    private boolean lyricsOpen;
    private String lyricsForKey;
    private final List<Long> lyricTimes = new ArrayList<>();
    private final List<TextView> lyricViews = new ArrayList<>();
    private int currentLyricIndex = -1;
    private final Map<String, String[]> lyricsCache = new HashMap<>();
    // descobrir mais do artista (capas via iTunes, link pro Spotify)
    private LinearLayout discoverOverlay, discoverList;
    private TextView discoverTitle, discoverStatus;
    private boolean discoverOpen;
    private String discoverForArtist;
    private final Map<String, List<DiscoverItem>> discoverCache = new HashMap<>();

    static class DiscoverItem {
        String title;
        String subtitle;
        String artworkUrl;
        String spotifyQuery;
        String section;
    }

    static class Row {
        static final int SONG = 0, PLAYLIST = 1, ALBUM = 2, ACTION = 3, HEADER = 4, ARTIST = 5;
        int type;
        Song song;
        String name;
        String subtitle;
        Row(int type, Song song, String name, String subtitle) {
            this.type = type; this.song = song; this.name = name; this.subtitle = subtitle;
        }
    }
    private Song current;
    private MediaPlayer player;
    private boolean prepared;
    private boolean preparing;
    private boolean wantPlaying;
    private ClickWheelView wheelView;
    // fontes autorais embutidas: Fraunces (display literaria) + Space Grotesk (UI)
    static Typeface DISPLAY, DISPLAY_SEMI, DISPLAY_ITALIC, BODY, BODY_MED, BODY_BOLD, PIXEL;
    private TextView playPauseBtn;
    private BroadcastReceiver batteryReceiver;
    private boolean shuffle;
    private int repeatMode = 1; // 0 off, 1 tudo, 2 uma
    private final Random random = new Random();

    private ArtView artView;
    private TextView titleView, artistView, phraseView, posView, durView, headerPhrase;
    private TextView shuffleBtn, repeatBtn, emptyView;
    private SeekBar seekBar;
    private PlayButton playButton;
    private ListView listView;
    private SongAdapter adapter;
    private EditText searchView;
    private boolean seeking;

    private final Handler handler = new Handler(Looper.getMainLooper());
    static MainActivity instance;
    static final int NOTIF_ID = 7;
    private static final String CHANNEL_ID = "mimi_playback";
    private MediaSession session;
    private NotificationManager notifManager;
    private Bitmap currentArt;
    private boolean serviceStarted;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean resumeAfterFocus;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (player != null && prepared) {
                try {
                    if (!seeking) {
                        int pos = player.getCurrentPosition();
                        int dur = player.getDuration();
                        if (dur > 0) {
                            seekBar.setMax(dur);
                            seekBar.setProgress(pos);
                        }
                        posView.setText(fmtTime(pos));
                        durView.setText(fmtTime(Math.max(dur, 0)));
                        artView.progress = dur > 0 ? (float) pos / dur : 0f;
                        artView.playingNow = isPlaying();
                        tickSleepTimer();
                        if (player != null && prepared) {
                            artView.positionMs = player.getCurrentPosition();
                            artView.durationMs = player.getDuration();
                        }
                        artView.invalidate();
                        if (lyricsOpen) updateLyricsHighlight(pos);
                        if (isPlaying()) {
                            updateSessionState();
                            if (pos % 10000 < 500) savePlaybackPosition();
                        }
                    }
                } catch (IllegalStateException ignored) { }
            }
            handler.postDelayed(this, 500);
        }
    };

    private final Runnable spinner = new Runnable() {
        @Override public void run() {
            boolean playing = isPlaying();
            // disco entra deslizando quando a musica comeca, recolhe ao pausar
            float target = playing ? 1f : 0.25f;
            if (Math.abs(artView.discIn - target) > 0.005f) {
                artView.discIn += (target - artView.discIn) * 0.09f;
                artView.invalidate();
            }
            if (playing) {
                // giro acelera junto com a entrada do disco
                artView.angle = (artView.angle + 0.4f + 1.5f * artView.discIn) % 360f;
                artView.invalidate();
            }
            handler.postDelayed(this, 33);
        }
    };

    @Override
    public void onBackPressed() {
        if (lyricsOpen) {
            closeLyrics();
            return;
        }
        if (discoverOpen) {
            closeDiscover();
            return;
        }
        if (tab == 1 && openPlaylist != null) {
            openPlaylist = null;
            refreshCurrentList();
            return;
        }
        if (tab == 3 && openAlbum != null) {
            openAlbum = null;
            refreshCurrentList();
            return;
        }
        if (page == 1) {
            showPage(getIntent() != null ? getIntent().getIntExtra("page", 0) : 0);
            return;
        }
        super.onBackPressed();
    }

    // ---------- ciclo de vida ----------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        notifManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        setupMediaSession();
        loadFonts();
        buildUi();
        verifyOwnSignature();
        registerBatteryReceiver();
        ArtView.darkScreen = getSharedPreferences("mimi", MODE_PRIVATE)
                .getBoolean("darkScreen", false);
        applyBodyTheme(getSharedPreferences("mimi", MODE_PRIVATE)
                .getString("bodyTheme", "branco"));
        loadDemos();
        SharedPreferences prefs = getSharedPreferences("mimi", MODE_PRIVATE);
        shuffle = prefs.getBoolean("shuffle", false);
        repeatMode = prefs.getInt("repeat", 1);
        loadLibraryData();
        loadStats();
        loadEqSettings();
        updateToggles();
        updateTabs();
        refreshList("");
        restoreLastSong();
        if (hasAudioPermission()) {
            loadDeviceSongs();
        } else {
            requestAudioPermission();
        }
        handler.post(ticker);
        handler.post(spinner);
        handleOpenIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOpenIntent(intent);
    }

    /** Arquivo de audio aberto pelo gerenciador de arquivos toca direto. */
    private void handleOpenIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())
                || intent.getData() == null) return;
        String type = getContentResolver().getType(intent.getData());
        if (type != null && !type.startsWith("audio/")
                && !type.equals("application/ogg")) return;
        Song song = songFromUri(intent.getData());
        if (song == null) return;
        boolean exists = false;
        for (Song existing : allSongs) {
            if (songKey(existing).equals(songKey(song))) { exists = true; song = existing; break; }
        }
        if (!exists) allSongs.add(0, song);
        refreshCurrentList();
        playFrom(song, allSongs);
        showPage(0);
    }

    // SHA-256 do certificado que assina o app (mimi.keystore)
    private static final String EXPECTED_CERT_SHA256 =
            "135c7b99c1362bb1ad0dc6e552620cb17cef5641eca2567d0172074af4d9a6d0";

    /** Anti-adulteracao: se alguem remontar o APK, a assinatura muda e avisamos. */
    private void verifyOwnSignature() {
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(
                    getPackageName(),
                    android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
            android.content.pm.Signature[] signatures =
                    info.signingInfo.getApkContentsSigners();
            if (signatures == null || signatures.length == 0) return;
            java.security.MessageDigest digest =
                    java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(signatures[0].toByteArray());
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) hex.append(String.format(Locale.ROOT, "%02x", b));
            if (!EXPECTED_CERT_SHA256.equals(hex.toString())) {
                Toast.makeText(this,
                        "Atenção: esta cópia do Mimi Player foi alterada e não tem "
                                + "a assinatura original. Baixe de novo da Mimi.",
                        Toast.LENGTH_LONG).show();
            }
            if (android.os.Debug.isDebuggerConnected()) {
                Toast.makeText(this, "Depurador conectado ao Mimi Player.",
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Exception ignored) { }
    }

    /** Bateria da telinha sincronizada com a do celular. */
    private void registerBatteryReceiver() {
        batteryReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL;
                if (level >= 0 && scale > 0 && artView != null) {
                    artView.setBattery(level * 100 / scale, charging);
                }
            }
        };
        Intent sticky = registerReceiver(batteryReceiver,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) batteryReceiver.onReceive(this, sticky);
    }

    @Override
    protected void onDestroy() {
        if (batteryReceiver != null) {
            try { unregisterReceiver(batteryReceiver); } catch (Exception ignored) { }
        }
        handler.removeCallbacksAndMessages(null);
        saveState();
        savePlaybackPosition();
        stopPlaybackService();
        if (session != null) {
            session.setActive(false);
            session.release();
            session = null;
        }
        if (instance == this) instance = null;
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }

    private void saveState() {
        getSharedPreferences("mimi", MODE_PRIVATE).edit()
                .putBoolean("shuffle", shuffle)
                .putInt("repeat", repeatMode)
                .apply();
    }

    // ---------- permissao e biblioteca ----------

    private String audioPermission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasAudioPermission() {
        return checkSelfPermission(audioPermission()) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAudioPermission() {
        requestPermissions(new String[]{audioPermission()}, 42);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 42) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadDeviceSongs();
            } else {
                Toast.makeText(this,
                        "Sem permissão eu só toco as demos. Toca em \"minhas músicas\" pra liberar.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private void loadDemos() {
        allSongs.add(demo(R.raw.demo_neon, "Neon no Vidro", "Mimi (demo synthpop)", 35285));
        allSongs.add(demo(R.raw.demo_carta, "Carta Sem Endereço", "Mimi (demo indie)", 41000));
        allSongs.add(demo(R.raw.demo_madrugada, "Madrugada em Camaçari", "Mimi (demo calma)", 51500));
    }

    private Song demo(int rawRes, String title, String artist, long duration) {
        Song s = new Song();
        s.rawRes = rawRes;
        s.title = title;
        s.artist = artist;
        s.album = "Demos da Mimi";
        s.format = "OGG";
        s.duration = duration;
        return s;
    }

    private void loadDeviceSongs() {
        new Thread(() -> {
            List<Song> found = new ArrayList<>();
            Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
            String[] projection = {
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.ALBUM_ID,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.MIME_TYPE,
                    MediaStore.Audio.Media.IS_MUSIC
            };
            String selection = null; // todos os formatos, filtro abaixo
            try (Cursor cursor = getContentResolver().query(
                    collection, projection, selection, null,
                    MediaStore.Audio.Media.TITLE + " ASC")) {
                if (cursor != null) {
                    int idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                    int titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                    int artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                    int albumColName = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM);
                    int albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID);
                    int durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);
                    int nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME);
                    int mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE);
                    int musicCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_MUSIC);
                    while (cursor.moveToNext()) {
                        long duration = cursor.getLong(durCol);
                        if (duration < 10000) continue; // pula toques e audios curtinhos
                        String displayName = cursor.getString(nameCol);
                        String mime = cursor.getString(mimeCol);
                        String format = formatOf(displayName, mime);
                        boolean isMusic = cursor.getInt(musicCol) != 0;
                        if (!isMusic && !KNOWN_FORMATS.contains(format)) continue;
                        Song s = new Song();
                        s.id = cursor.getLong(idCol);
                        s.albumId = cursor.getLong(albumCol);
                        s.title = cursor.getString(titleCol);
                        s.artist = cursor.getString(artistCol);
                        s.album = cursor.getString(albumColName);
                        if (s.title == null) s.title = "Sem título";
                        if (s.artist == null || s.artist.equals("<unknown>")) s.artist = "Artista desconhecido";
                        if (s.album == null || s.album.equals("<unknown>")) s.album = "Álbum desconhecido";
                        s.duration = duration;
                        s.format = format;
                        s.uri = ContentUris.withAppendedId(collection, s.id);
                        found.add(s);
                    }
                }
            } catch (Exception ignored) { }
            Collections.sort(found, Comparator.comparing(s -> s.title.toLowerCase(Locale.ROOT)));
            runOnUiThread(() -> {
                Song keep = current;
                allSongs.clear();
                allSongs.addAll(found);
                loadImportedSongs();
                restoreQueue();
                loadDemos(); // demos ficam no fim da lista
                refreshList(searchView.getText().toString());
                if (!isPlaying() && (keep == null || keep.isDemo())) {
                    // se a ultima musica era do aparelho, ela so aparece agora
                    if (!restoreLastSong() && keep == null && !allSongs.isEmpty()) {
                        selectSong(allSongs.get(0), false);
                    }
                }
                headerPhrase.setText(found.isEmpty()
                        ? "não achei música no aparelho, só as demos por enquanto"
                        : found.size() + " músicas suas + 3 demos da Mimi");
            });
        }).start();
    }


    // formatos que o player reconhece na biblioteca
    private static final java.util.Set<String> KNOWN_FORMATS = new HashSet<>(
            java.util.Arrays.asList("MP3", "FLAC", "OGG", "OPUS", "M4A", "AAC",
                    "WAV", "MID", "MIDI", "AMR", "3GP", "MP4", "WMA", "AIFF", "APE"));

    private String formatOf(String displayName, String mime) {
        if (displayName != null && displayName.contains(".")) {
            return displayName.substring(displayName.lastIndexOf('.') + 1)
                    .toUpperCase(Locale.ROOT);
        }
        if (mime != null) {
            if (mime.contains("mpeg")) return "MP3";
            if (mime.contains("flac")) return "FLAC";
            if (mime.contains("opus")) return "OPUS";
            if (mime.contains("ogg") || mime.contains("vorbis")) return "OGG";
            if (mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac")) return "M4A";
            if (mime.contains("wav") || mime.contains("wave")) return "WAV";
            if (mime.contains("midi")) return "MIDI";
            if (mime.contains("amr")) return "AMR";
        }
        return "ÁUDIO";
    }

    private void openAudioFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "audio/*", "application/ogg", "audio/x-flac", "audio/x-wav"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, 77);
        } catch (Exception e) {
            Toast.makeText(this, "Nenhum app de arquivos encontrado", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null && data.getData() != null
                && (requestCode == 78 || requestCode == 79)) {
            handleDataFile(requestCode, data.getData());
            return;
        }
        if (requestCode != 77 || resultCode != RESULT_OK || data == null
                || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) { }
        Song song = songFromUri(uri);
        if (song == null) {
            Toast.makeText(this, "Não consegui ler esse arquivo", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean exists = false;
        for (Song existing : allSongs) {
            if (songKey(existing).equals(songKey(song))) { exists = true; song = existing; break; }
        }
        if (!exists) {
            allSongs.add(0, song);
            SharedPreferences prefs = getSharedPreferences("mimi", MODE_PRIVATE);
            Set<String> imported = new HashSet<>(
                    prefs.getStringSet("importedUris", new HashSet<>()));
            imported.add(uri.toString());
            prefs.edit().putStringSet("importedUris", imported).apply();
        }
        refreshCurrentList();
        playFrom(song, allSongs);
        showPage(0);
        Toast.makeText(this, "Tocando " + song.format + " ♪", Toast.LENGTH_SHORT).show();
    }

    private void handleDataFile(int requestCode, Uri uri) {
        new Thread(() -> {
            try {
                if (requestCode == 78) {
                    try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                        out.write(exportJson().getBytes(StandardCharsets.UTF_8));
                    }
                    runOnUiThread(() -> Toast.makeText(this,
                            "Dados exportados ♪", Toast.LENGTH_SHORT).show());
                } else {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                            getContentResolver().openInputStream(uri), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) sb.append(line);
                    }
                    JSONObject root = new JSONObject(sb.toString());
                    runOnUiThread(() -> {
                        try {
                            JSONArray favs = root.optJSONArray("favorites");
                            if (favs != null) {
                                favKeys.clear();
                                for (int i = 0; i < favs.length(); i++) favKeys.add(favs.getString(i));
                            }
                            JSONArray pls = root.optJSONArray("playlists");
                            if (pls != null) {
                                playlists.clear();
                                for (int i = 0; i < pls.length(); i++) {
                                    JSONObject obj = pls.getJSONObject(i);
                                    List<String> keys = new ArrayList<>();
                                    JSONArray songs = obj.optJSONArray("songs");
                                    if (songs != null) {
                                        for (int j = 0; j < songs.length(); j++) keys.add(songs.getString(j));
                                    }
                                    playlists.put(obj.getString("name"), keys);
                                }
                            }
                            saveLibraryData();
                            refreshCurrentList();
                            Toast.makeText(this, "Dados importados ♪", Toast.LENGTH_LONG).show();
                        } catch (Exception e) {
                            Toast.makeText(this, "Arquivo inválido", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Não consegui mexer nesse arquivo", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private Song songFromUri(Uri uri) {
        try {
            String displayName = null;
            try (Cursor cursor = getContentResolver().query(
                    uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) displayName = cursor.getString(0);
            }
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            retriever.setDataSource(this, uri);
            Song song = new Song();
            song.uri = uri;
            song.imported = true;
            song.title = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_TITLE);
            song.artist = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_ARTIST);
            song.album = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_ALBUM);
            String duration = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION);
            song.duration = duration != null ? Long.parseLong(duration) : 0;
            retriever.release();
            if (song.title == null || song.title.isEmpty()) {
                song.title = displayName != null
                        ? displayName.replaceAll("\\.[^.]+$", "") : "Sem título";
            }
            if (song.artist == null || song.artist.isEmpty()) song.artist = "Artista desconhecido";
            if (song.album == null || song.album.isEmpty()) song.album = "Arquivos abertos";
            song.format = formatOf(displayName, getContentResolver().getType(uri));
            return song;
        } catch (Exception e) {
            return null;
        }
    }

    private void loadImportedSongs() {
        Set<String> imported = getSharedPreferences("mimi", MODE_PRIVATE)
                .getStringSet("importedUris", new HashSet<>());
        for (String uriString : imported) {
            Song song = songFromUri(Uri.parse(uriString));
            if (song == null) continue;
            boolean exists = false;
            for (Song existing : allSongs) {
                if (songKey(existing).equals(songKey(song))) { exists = true; break; }
            }
            if (!exists) allSongs.add(song);
        }
    }

    private boolean matches(Song song, String q) {
        return q.isEmpty()
                || song.title.toLowerCase(Locale.ROOT).contains(q)
                || song.artist.toLowerCase(Locale.ROOT).contains(q)
                || (song.album != null && song.album.toLowerCase(Locale.ROOT).contains(q))
                || (song.format != null && song.format.toLowerCase(Locale.ROOT).contains(q));
    }

    private List<Song> songsForKeys(List<String> keys) {
        List<Song> out = new ArrayList<>();
        Map<String, Song> byKey = new HashMap<>();
        for (Song song : allSongs) byKey.put(songKey(song), song);
        for (String key : keys) {
            Song song = byKey.get(key);
            if (song != null) out.add(song);
        }
        return out;
    }

    private List<Song> favoriteSongs() {
        List<Song> out = new ArrayList<>();
        for (Song song : allSongs) if (favKeys.contains(songKey(song))) out.add(song);
        return out;
    }

    private List<String> albumNames() {
        List<String> out = new ArrayList<>();
        for (Song song : allSongs) {
            String album = song.album != null ? song.album : "Álbum desconhecido";
            if (!out.contains(album)) out.add(album);
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private List<Song> albumSongs(String album) {
        List<Song> out = new ArrayList<>();
        for (Song song : allSongs) if (album.equals(song.album)) out.add(song);
        return out;
    }

    private void addSongRows(List<Song> songs, String q) {
        if (tab == 0 && sortMode != 0) {
            songs = new ArrayList<>(songs);
            if (sortMode == 1) Collections.sort(songs,
                    Comparator.comparing(song -> song.artist.toLowerCase(Locale.ROOT)));
            else if (sortMode == 2) Collections.sort(songs,
                    Comparator.comparing(song -> (song.album != null ? song.album : "")
                            .toLowerCase(Locale.ROOT)));
            else if (sortMode == 3) Collections.sort(songs,
                    Comparator.comparingLong(song -> song.duration));
        }
        shownSongs.clear();
        for (Song song : songs) {
            if (matches(song, q)) {
                rows.add(new Row(Row.SONG, song, null, null));
                shownSongs.add(song);
            }
        }
    }


    private List<String> artistNames() {
        List<String> out = new ArrayList<>();
        for (Song song : allSongs) {
            if (song.artist != null && !out.contains(song.artist)) out.add(song.artist);
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private List<Song> artistSongs(String artist) {
        List<Song> out = new ArrayList<>();
        for (Song song : allSongs) if (artist != null && artist.equals(song.artist)) out.add(song);
        return out;
    }

    private void recordPlay(Song song) {
        if (song == null) return;
        String key = songKey(song);
        recentKeys.remove(key);
        recentKeys.add(0, key);
        while (recentKeys.size() > 50) recentKeys.remove(recentKeys.size() - 1);
        playCounts.put(key, playCounts.getOrDefault(key, 0) + 1);
        saveStats();
    }

    private void saveStats() {
        try {
            JSONObject counts = new JSONObject();
            for (Map.Entry<String,Integer> e : playCounts.entrySet()) {
                counts.put(e.getKey(), e.getValue());
            }
            List<String> queueKeys = new ArrayList<>();
            for (Song song : playQueue) queueKeys.add(songKey(song));
            getSharedPreferences("mimi", MODE_PRIVATE).edit()
                    .putString("recentKeys", new JSONArray(recentKeys).toString())
                    .putString("playCounts", counts.toString())
                    .putString("playQueueKeys", new JSONArray(queueKeys).toString())
                    .apply();
        } catch (Exception ignored) { }
    }

    private void loadStats() {
        SharedPreferences prefs = getSharedPreferences("mimi", MODE_PRIVATE);
        try {
            JSONArray recent = new JSONArray(prefs.getString("recentKeys", "[]"));
            recentKeys.clear();
            for (int i = 0; i < recent.length(); i++) recentKeys.add(recent.getString(i));
            JSONObject counts = new JSONObject(prefs.getString("playCounts", "{}"));
            playCounts.clear();
            java.util.Iterator<String> keys = counts.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                playCounts.put(key, counts.optInt(key, 0));
            }
        } catch (Exception ignored) { }
    }

    private void restoreQueue() {
        try {
            JSONArray arr = new JSONArray(getSharedPreferences("mimi", MODE_PRIVATE)
                    .getString("playQueueKeys", "[]"));
            List<String> keys = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) keys.add(arr.getString(i));
            playQueue.clear();
            playQueue.addAll(songsForKeys(keys));
        } catch (Exception ignored) { }
    }

    private void addToQueue(Song song, boolean playNext) {
        if (song == null) return;
        if (playNext) playQueue.add(0, song); else playQueue.add(song);
        saveStats();
        Toast.makeText(this, playNext ? "Toca em seguida ♪" : "Entrou na fila ♪",
                Toast.LENGTH_SHORT).show();
    }

    private void showQueueDialog() {
        if (playQueue.isEmpty()) {
            Toast.makeText(this, "Fila vazia. Segura numa música e adiciona.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[playQueue.size()];
        for (int i = 0; i < playQueue.size(); i++) {
            labels[i] = (i + 1) + ". " + playQueue.get(i).title + " — " + playQueue.get(i).artist;
        }
        new AlertDialog.Builder(this)
                .setTitle("Fila de reprodução")
                .setItems(labels, (dialog, which) -> queueItemOptions(which))
                .setNeutralButton("Limpar fila", (d, w) -> {
                    playQueue.clear();
                    saveStats();
                    Toast.makeText(this, "Fila limpa", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void queueItemOptions(int index) {
        if (index < 0 || index >= playQueue.size()) return;
        Song song = playQueue.get(index);
        String[] options = {"Tocar agora", "Subir na fila", "Descer na fila", "Remover da fila"};
        new AlertDialog.Builder(this)
                .setTitle(song.title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        playQueue.remove(index);
                        saveStats();
                        playFrom(song, contextSongs());
                        showPage(0);
                    } else if (which == 1 && index > 0) {
                        Collections.swap(playQueue, index, index - 1);
                        saveStats();
                        showQueueDialog();
                    } else if (which == 2 && index < playQueue.size() - 1) {
                        Collections.swap(playQueue, index, index + 1);
                        saveStats();
                        showQueueDialog();
                    } else if (which == 3) {
                        playQueue.remove(index);
                        saveStats();
                        showQueueDialog();
                    }
                })
                .show();
    }


    // ---------- equalizador (5 bandas, presets, persistente) ----------

    private static final String[] EQ_PRESET_NAMES = {
            "Flat", "Rock", "Pop", "Jazz", "Classical", "Electronic", "Bass Boost", "Acoustic"};
    private static final int[][] EQ_PRESETS = {
            {0, 0, 0, 0, 0}, {6, 3, -1, 3, 6}, {-2, 3, 5, 3, -2}, {4, 2, -1, 2, 4},
            {5, 3, -2, 3, 4}, {6, 4, 0, 3, 6}, {9, 6, 1, 0, 0}, {4, 3, 2, 3, 2}};

    private void loadEqSettings() {
        SharedPreferences prefs = getSharedPreferences("mimi", MODE_PRIVATE);
        eqEnabled = prefs.getBoolean("eqEnabled", true);
        String saved = prefs.getString("eqLevels", "0,0,0,0,0");
        String[] parts = saved.split(",");
        for (int i = 0; i < 5 && i < parts.length; i++) {
            try { eqLevels[i] = Integer.parseInt(parts[i]); } catch (Exception ignored) { }
        }
        lyricsOffsetMs = prefs.getInt("lyricsOffsetMs", 0);
    }

    private void saveEqSettings() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            if (i > 0) sb.append(',');
            sb.append(eqLevels[i]);
        }
        getSharedPreferences("mimi", MODE_PRIVATE).edit()
                .putBoolean("eqEnabled", eqEnabled)
                .putString("eqLevels", sb.toString())
                .putInt("lyricsOffsetMs", lyricsOffsetMs)
                .apply();
    }

    private void attachEqualizer() {
        try {
            if (equalizer != null) { equalizer.release(); equalizer = null; }
            if (player == null) return;
            equalizer = new Equalizer(0, player.getAudioSessionId());
            applyEqualizer();
        } catch (Exception ignored) { }
    }

    private void applyEqualizer() {
        if (equalizer == null) return;
        try {
            equalizer.setEnabled(eqEnabled);
            if (!eqEnabled) return;
            short bands = equalizer.getNumberOfBands();
            short[] range = equalizer.getBandLevelRange();
            for (int i = 0; i < Math.min(5, bands); i++) {
                int level = Math.max(range[0], Math.min(range[1], eqLevels[i] * 100));
                equalizer.setBandLevel((short) i, (short) level);
            }
        } catch (Exception ignored) { }
    }

    private void showEqualizerDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        String[] labels = {"60 Hz", "230 Hz", "910 Hz", "3,6 kHz", "14 kHz"};
        SeekBar[] bars = new SeekBar[5];
        for (int i = 0; i < 5; i++) {
            final int band = i;
            box.addView(text(labels[i] + "   " + eqLevels[i] + " dB", 13, INK, true));
            SeekBar bar = new SeekBar(this);
            bar.setMax(24);
            bar.setProgress(eqLevels[i] + 12);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    if (fromUser) {
                        eqLevels[band] = progress - 12;
                        applyEqualizer();
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar sb) { }
                @Override public void onStopTrackingTouch(SeekBar sb) { saveEqSettings(); }
            });
            bars[i] = bar;
            box.addView(bar);
        }
        android.widget.CheckBox enabledBox = new android.widget.CheckBox(this);
        enabledBox.setText("Equalizador ligado");
        enabledBox.setChecked(eqEnabled);
        enabledBox.setOnCheckedChangeListener((button, checked) -> {
            eqEnabled = checked;
            applyEqualizer();
            saveEqSettings();
        });
        box.addView(enabledBox);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Equalizador")
                .setView(box)
                .setPositiveButton("Pronto", (d, w) -> saveEqSettings())
                .setNeutralButton("Presets...", (d, w) -> showEqPresets())
                .create();
        dialog.show();
    }

    private void showEqPresets() {
        new AlertDialog.Builder(this)
                .setTitle("Preset do equalizador")
                .setItems(EQ_PRESET_NAMES, (dialog, which) -> {
                    System.arraycopy(EQ_PRESETS[which], 0, eqLevels, 0, 5);
                    eqEnabled = true;
                    applyEqualizer();
                    saveEqSettings();
                    Toast.makeText(this, "Preset " + EQ_PRESET_NAMES[which] + " aplicado",
                            Toast.LENGTH_SHORT).show();
                    showEqualizerDialog();
                })
                .show();
    }

    // ---------- sleep timer com fade ----------

    private void showSleepDialog() {
        String[] options = {"Desligar timer", "5 minutos", "10 minutos", "15 minutos",
                "30 minutos", "45 minutos", "1 hora", "Personalizado..."};
        new AlertDialog.Builder(this)
                .setTitle(sleepEndsAt > 0
                        ? "Timer: faltam " + Math.max(0, (sleepEndsAt - System.currentTimeMillis()) / 60000) + " min"
                        : "Sleep timer")
                .setItems(options, (dialog, which) -> {
                    int[] minutes = {0, 5, 10, 15, 30, 45, 60};
                    if (which < minutes.length) {
                        setSleepTimer(minutes[which]);
                    } else {
                        EditText input = new EditText(this);
                        input.setHint("minutos");
                        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                        new AlertDialog.Builder(this)
                                .setTitle("Timer personalizado")
                                .setView(input)
                                .setPositiveButton("Começar", (d, w) -> {
                                    try {
                                        setSleepTimer(Integer.parseInt(
                                                input.getText().toString().trim()));
                                    } catch (Exception e) {
                                        Toast.makeText(this, "Número inválido",
                                                Toast.LENGTH_SHORT).show();
                                    }
                                })
                                .setNegativeButton("Cancelar", null)
                                .show();
                    }
                })
                .show();
    }

    private void setSleepTimer(int minutes) {
        if (minutes <= 0) {
            sleepEndsAt = 0;
            if (player != null) try { player.setVolume(1f, 1f); } catch (Exception ignored) { }
            if (sleepBtn != null) sleepBtn.setText("timer");
            Toast.makeText(this, "Timer desligado", Toast.LENGTH_SHORT).show();
            return;
        }
        sleepEndsAt = System.currentTimeMillis() + minutes * 60000L;
        Toast.makeText(this, "A música para em " + minutes + " min, com fade. Boa noite ♪",
                Toast.LENGTH_LONG).show();
    }

    private void tickSleepTimer() {
        if (sleepEndsAt <= 0) return;
        long remaining = sleepEndsAt - System.currentTimeMillis();
        if (sleepBtn != null) {
            sleepBtn.setText(remaining > 0 ? "timer " + (remaining / 60000 + 1) + "m" : "timer");
        }
        if (remaining <= 10000 && remaining > 0 && player != null) {
            float volume = Math.max(0f, remaining / 10000f);
            try { player.setVolume(volume, volume); } catch (Exception ignored) { }
        }
        if (remaining <= 0) {
            sleepEndsAt = 0;
            if (isPlaying()) togglePlay();
            if (player != null) try { player.setVolume(1f, 1f); } catch (Exception ignored) { }
            if (sleepBtn != null) sleepBtn.setText("timer");
        }
    }

    // ---------- ajustes, temas e dados ----------

    private void applyBodyTheme(String theme) {
        if (mainLayout == null) return;
        int[] colors;
        if ("preto".equals(theme)) {
            colors = new int[]{0xFF3A3F46, 0xFF23272E, 0xFF14171C, 0xFF0B0D10};
        } else if ("prata".equals(theme)) {
            colors = new int[]{0xFFF4F5F7, 0xFFD9DCE0, 0xFFB7BDC5, 0xFF9AA1A9};
        } else {
            colors = new int[]{0xFFFFFFFF, 0xFFF2F3F5, 0xFFDFE3E8, 0xFFC9CFD6};
        }
        mainLayout.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, colors));
        getSharedPreferences("mimi", MODE_PRIVATE).edit()
                .putString("bodyTheme", theme).apply();
    }

    private void showSettingsDialog() {
        String[] options = {
                "Corpo branco (clássico)", "Corpo preto", "Corpo prateado",
                "Ajuste da letra: " + (lyricsOffsetMs / 1000.0) + "s (tocar pra mudar)",
                "Exportar meus dados", "Importar meus dados",
                "Limpar cache de letras",
                "Buscar capas da biblioteca",
                "Capas automáticas: " + (autoCoversEnabled() ? "ligadas" : "desligadas"),
                "Limpar cache de capas",
                "Tema escuro da telinha"};
        new AlertDialog.Builder(this)
                .setTitle("Ajustes do Mimi")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) applyBodyTheme("branco");
                    else if (which == 1) applyBodyTheme("preto");
                    else if (which == 2) applyBodyTheme("prata");
                    else if (which == 3) showLyricsOffsetDialog();
                    else if (which == 4) exportData();
                    else if (which == 5) importData();
                    else if (which == 6) {
                        lyricsCache.clear();
                        getSharedPreferences("mimi", MODE_PRIVATE).edit()
                                .remove("lyricsCacheJson").apply();
                        Toast.makeText(this, "Cache de letras limpo", Toast.LENGTH_SHORT).show();
                    } else if (which == 7) {
                        scanAllCovers();
                    } else if (which == 8) {
                        boolean next = !autoCoversEnabled();
                        getSharedPreferences("mimi", MODE_PRIVATE).edit()
                                .putBoolean("autoCovers", next).apply();
                        Toast.makeText(this, "Capas automáticas "
                                + (next ? "ligadas" : "desligadas"), Toast.LENGTH_SHORT).show();
                    } else if (which == 9) {
                        java.io.File[] files = coverCacheDir().listFiles();
                        if (files != null) for (java.io.File f : files) f.delete();
                        Toast.makeText(this, "Cache de capas limpo", Toast.LENGTH_SHORT).show();
                    } else if (which == 10) {
                        boolean dark = !getSharedPreferences("mimi", MODE_PRIVATE)
                                .getBoolean("darkScreen", false);
                        getSharedPreferences("mimi", MODE_PRIVATE).edit()
                                .putBoolean("darkScreen", dark).apply();
                        ArtView.darkScreen = dark;
                        if (artView != null) artView.invalidate();
                        Toast.makeText(this, dark ? "Telinha escura" : "Telinha clara",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showLyricsOffsetDialog() {
        String[] options = {"-2s", "-1s", "-0,5s", "Zerar", "+0,5s", "+1s", "+2s"};
        int[] deltas = {-2000, -1000, -500, 0, 500, 1000, 2000};
        new AlertDialog.Builder(this)
                .setTitle("Sincronia da letra (atual: " + (lyricsOffsetMs / 1000.0) + "s)")
                .setItems(options, (dialog, which) -> {
                    lyricsOffsetMs = which == 3 ? 0 : lyricsOffsetMs + deltas[which];
                    saveEqSettings();
                    currentLyricIndex = -2;
                    Toast.makeText(this, "Ajuste: " + (lyricsOffsetMs / 1000.0) + "s",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private String exportJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("favorites", new JSONArray(favKeys));
            JSONArray pls = new JSONArray();
            for (Map.Entry<String, List<String>> e : playlists.entrySet()) {
                JSONObject obj = new JSONObject();
                obj.put("name", e.getKey());
                obj.put("songs", new JSONArray(e.getValue()));
                pls.put(obj);
            }
            root.put("playlists", pls);
            root.put("recentKeys", new JSONArray(recentKeys));
            JSONObject counts = new JSONObject();
            for (Map.Entry<String,Integer> e : playCounts.entrySet()) {
                counts.put(e.getKey(), e.getValue());
            }
            root.put("playCounts", counts);
            return root.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    private void exportData() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "mimi-player-dados.json");
        try { startActivityForResult(intent, 78); }
        catch (Exception e) {
            Toast.makeText(this, "Nenhum app pra salvar o arquivo", Toast.LENGTH_SHORT).show();
        }
    }

    private void importData() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        try { startActivityForResult(intent, 79); }
        catch (Exception e) {
            Toast.makeText(this, "Nenhum app pra abrir o arquivo", Toast.LENGTH_SHORT).show();
        }
    }


    // ---------- integracao Spotify / YouTube Music ----------
    // Sem chave de desenvolvedor, a integracao honesta e por deep link:
    // abre o app oficial ja na busca certa (musica, artista ou album).
    // Tocar dentro do Mimi exigiria conta Premium + SDK oficial do servico.

    private String streamingService() {
        return getSharedPreferences("mimi", MODE_PRIVATE)
                .getString("streamingService", "spotify");
    }

    private void showStreamingDialog(Song song) {
        if (song == null) return;
        String preferred = streamingService();
        String[] options = {
                "▶  Ouvir no Spotify",
                "▶  Ouvir no YouTube Music",
                "Artista no Spotify",
                "Artista no YouTube Music",
                "Álbum no Spotify",
                "Álbum no YouTube Music",
                "Descobrir mais do artista",
                "Serviço preferido: " + ("ytmusic".equals(preferred) ? "YouTube Music" : "Spotify")};
        new AlertDialog.Builder(this)
                .setTitle(song.title + " — " + song.artist)
                .setItems(options, (dialog, which) -> {
                    String songQuery = song.artist + " " + song.title;
                    if (which == 0) openStreaming("spotify", songQuery);
                    else if (which == 1) openStreaming("ytmusic", songQuery);
                    else if (which == 2) openStreaming("spotify", song.artist);
                    else if (which == 3) openStreaming("ytmusic", song.artist);
                    else if (which == 4) openStreaming("spotify", song.artist + " " + song.album);
                    else if (which == 5) openStreaming("ytmusic", song.artist + " " + song.album);
                    else if (which == 6) openDiscover(song);
                    else {
                        String next = "ytmusic".equals(preferred) ? "spotify" : "ytmusic";
                        getSharedPreferences("mimi", MODE_PRIVATE).edit()
                                .putString("streamingService", next).apply();
                        Toast.makeText(this, "Preferido agora: "
                                + ("ytmusic".equals(next) ? "YouTube Music" : "Spotify"),
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void openStreaming(String service, String query) {
        try {
            String encoded = URLEncoder.encode(query, "UTF-8");
            Intent intent;
            if ("ytmusic".equals(service)) {
                intent = new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://music.youtube.com/search?q=" + encoded));
                intent.setPackage("com.google.android.apps.youtube.music");
                try {
                    startActivity(intent);
                    return;
                } catch (Exception noApp) {
                    intent.setPackage(null);
                    startActivity(intent);
                    return;
                }
            }
            intent = new Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + encoded));
            intent.setPackage("com.spotify.music");
            try {
                startActivity(intent);
            } catch (Exception noApp) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://open.spotify.com/search/" + encoded)));
            }
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui abrir o serviço de streaming",
                    Toast.LENGTH_SHORT).show();
        }
    }


    // ---------- capas automaticas (MusicBrainz + Cover Art Archive + iTunes) ----------

    private java.io.File coverCacheDir() {
        java.io.File dir = new java.io.File(getFilesDir(), "covers");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private String coverKey(Song song) {
        String raw = (song.artist + "|" + song.album).toLowerCase(Locale.ROOT);
        return Integer.toHexString(raw.hashCode());
    }

    private Bitmap loadCachedCover(Song song) {
        try {
            java.io.File file = new java.io.File(coverCacheDir(), coverKey(song) + ".jpg");
            if (file.exists()) return BitmapFactory.decodeFile(file.getAbsolutePath());
        } catch (Exception ignored) { }
        return null;
    }

    private void saveCachedCover(Song song, Bitmap bitmap) {
        try {
            java.io.File file = new java.io.File(coverCacheDir(), coverKey(song) + ".jpg");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
        } catch (Exception ignored) { }
    }

    private Bitmap downloadBitmap(String url) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", "MimiPlayer/3.0 (player pessoal)");
            if (conn.getResponseCode() != 200) { conn.disconnect(); return null; }
            Bitmap bmp;
            try (InputStream in = conn.getInputStream()) {
                bmp = BitmapFactory.decodeStream(in);
            }
            conn.disconnect();
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    /** Procura capa: Cover Art Archive (via MusicBrainz) e depois iTunes. */
    private Bitmap fetchCoverOnline(Song song) {
        try {
            String query = URLEncoder.encode(
                    "artist:\"" + cleanForSearch(song.artist) + "\" AND release:\""
                            + cleanForSearch(song.album) + "\"", "UTF-8");
            String body = httpGet("https://musicbrainz.org/ws/2/release/?query=" + query
                    + "&fmt=json&limit=5");
            if (body != null) {
                JSONArray releases = new JSONObject(body).optJSONArray("releases");
                if (releases != null) {
                    for (int i = 0; i < releases.length(); i++) {
                        JSONObject release = releases.getJSONObject(i);
                        if (release.optInt("score", 0) < 80) continue;
                        String mbid = release.optString("id", "");
                        if (mbid.isEmpty()) continue;
                        Bitmap bmp = downloadBitmap(
                                "https://coverartarchive.org/release/" + mbid + "/front-500");
                        if (bmp != null) return bmp;
                    }
                }
            }
        } catch (Exception ignored) { }
        try {
            String term = URLEncoder.encode(
                    cleanForSearch(song.artist) + " " + cleanForSearch(song.album), "UTF-8");
            String body = httpGet("https://itunes.apple.com/search?term=" + term
                    + "&media=music&entity=album&limit=5");
            if (body != null) {
                JSONArray results = new JSONObject(body).optJSONArray("results");
                if (results != null && results.length() > 0) {
                    String art = results.getJSONObject(0).optString("artworkUrl100", "");
                    if (!art.isEmpty()) {
                        return downloadBitmap(art.replace("100x100", "600x600"));
                    }
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private boolean autoCoversEnabled() {
        return getSharedPreferences("mimi", MODE_PRIVATE).getBoolean("autoCovers", true);
    }

    /** Busca em massa com progresso e cancelamento. */
    private volatile boolean coverScanCancelled;
    private void scanAllCovers() {
        coverScanCancelled = false;
        java.util.LinkedHashMap<String, Song> albums = new java.util.LinkedHashMap<>();
        for (Song song : allSongs) {
            if (!song.isDemo()) albums.putIfAbsent(coverKey(song), song);
        }
        android.app.ProgressDialog progress = new android.app.ProgressDialog(this);
        progress.setTitle("Buscando capas");
        progress.setMessage("Procurando artes dos álbuns...");
        progress.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(albums.size());
        progress.setCancelable(true);
        progress.setButton(android.app.ProgressDialog.BUTTON_NEGATIVE, "Cancelar",
                (d, w) -> coverScanCancelled = true);
        progress.show();
        new Thread(() -> {
            int done = 0, found = 0;
            for (Song song : albums.values()) {
                if (coverScanCancelled) break;
                if (loadCachedCover(song) == null) {
                    Bitmap bmp = fetchCoverOnline(song);
                    if (bmp != null) { saveCachedCover(song, bmp); found++; }
                    try { Thread.sleep(350); } catch (Exception ignored) { }
                }
                done++;
                int currentDone = done;
                runOnUiThread(() -> progress.setProgress(currentDone));
            }
            int finalFound = found;
            runOnUiThread(() -> {
                progress.dismiss();
                Toast.makeText(this, coverScanCancelled
                        ? "Busca cancelada. " + finalFound + " capas novas."
                        : "Pronto: " + finalFound + " capas encontradas ♪",
                        Toast.LENGTH_LONG).show();
                if (current != null) loadAlbumArt(current);
                refreshCurrentList();
            });
        }).start();
    }


    /** Capa real na linha da biblioteca: arquivo > cache > busca online. */
    private void loadRowCover(Song song, ImageView target) {
        String key = coverKey(song);
        Bitmap cached = coverThumbCache.get(key);
        if (cached != null) { target.setImageBitmap(cached); return; }
        if (!coverFetching.add(key)) return;
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                android.media.MediaMetadataRetriever mmr =
                        new android.media.MediaMetadataRetriever();
                mmr.setDataSource(MainActivity.this, song.uri);
                byte[] pic = mmr.getEmbeddedPicture();
                if (pic != null) bmp = BitmapFactory.decodeByteArray(pic, 0, pic.length);
                mmr.release();
            } catch (Exception ignored) { }
            if (bmp == null) bmp = loadCachedCover(song);
            if (bmp == null && autoCoversEnabled()) {
                bmp = fetchCoverOnline(song);
                if (bmp != null) saveCachedCover(song, bmp);
            }
            coverFetching.remove(key);
            if (bmp != null) {
                Bitmap thumb = Bitmap.createScaledBitmap(bmp, 160, 160, true);
                coverThumbCache.put(key, thumb);
                runOnUiThread(() -> {
                    if (key.equals(target.getTag())) target.setImageBitmap(thumb);
                    if (adapter != null) adapter.notifyDataSetChanged();
                });
            }
        }).start();
    }

    private void refreshList(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        rows.clear();
        String emptyText = "nada por aqui... tenta outro nome";
        if (tab == 0) {
            addSongRows(allSongs, q);
        } else if (tab == 2) {
            addSongRows(favoriteSongs(), q);
            emptyText = "nenhuma favorita ainda\ntoca no coração da música que você ama";
        } else if (tab == 1 && openPlaylist == null) {
            rows.add(new Row(Row.ACTION, null, "+  nova playlist", "cria uma lista do seu jeito"));
            for (Map.Entry<String, List<String>> e : playlists.entrySet()) {
                if (q.isEmpty() || e.getKey().toLowerCase(Locale.ROOT).contains(q)) {
                    int n = songsForKeys(e.getValue()).size();
                    rows.add(new Row(Row.PLAYLIST, null, e.getKey(),
                            n + (n == 1 ? " música" : " músicas")));
                }
            }
            emptyText = "nenhuma playlist ainda";
        } else if (tab == 1) {
            List<Song> songs = songsForKeys(playlists.containsKey(openPlaylist)
                    ? playlists.get(openPlaylist) : new ArrayList<>());
            rows.add(new Row(Row.HEADER, null, "‹  " + openPlaylist,
                    songs.size() + (songs.size() == 1 ? " música" : " músicas") + " · toca pra voltar"));
            rows.add(new Row(Row.ACTION, null, "▶  tocar tudo", "na ordem da playlist"));
            rows.add(new Row(Row.ACTION, null, "+  adicionar a música atual",
                    current != null ? current.title : "nenhuma tocando"));
            addSongRows(songs, q);
            emptyText = "playlist vazia por enquanto";
        } else if (tab == 3 && openAlbum == null) {
            for (String album : albumNames()) {
                List<Song> songs = albumSongs(album);
                String artist = songs.isEmpty() ? "" : songs.get(0).artist;
                if (q.isEmpty() || album.toLowerCase(Locale.ROOT).contains(q)
                        || artist.toLowerCase(Locale.ROOT).contains(q)) {
                    rows.add(new Row(Row.ALBUM, songs.isEmpty() ? null : songs.get(0), album,
                            artist + " · " + songs.size() + (songs.size() == 1 ? " música" : " músicas")));
                }
            }
            emptyText = "nenhum álbum por aqui";
        } else if (tab == 4 && openArtist == null) {
            for (String artist : artistNames()) {
                List<Song> songs = artistSongs(artist);
                if (q.isEmpty() || artist.toLowerCase(Locale.ROOT).contains(q)) {
                    rows.add(new Row(Row.ARTIST, songs.isEmpty() ? null : songs.get(0), artist,
                            songs.size() + (songs.size() == 1 ? " música" : " músicas")));
                }
            }
            emptyText = "nenhum artista por aqui";
        } else if (tab == 4) {
            List<Song> songs = artistSongs(openArtist);
            rows.add(new Row(Row.HEADER, null, "‹  " + openArtist,
                    songs.size() + (songs.size() == 1 ? " música" : " músicas") + " · toca pra voltar"));
            rows.add(new Row(Row.ACTION, null, "▶  tocar o artista", "tudo dele em sequência"));
            addSongRows(songs, q);
        } else if (tab == 5) {
            addSongRows(songsForKeys(recentKeys), q);
            emptyText = "nada tocado ainda\nsua história começa no play";
        } else if (tab == 6) {
            List<Song> most = new ArrayList<>(allSongs);
            most.removeIf(song -> !playCounts.containsKey(songKey(song)));
            Collections.sort(most, (a, b) -> playCounts.getOrDefault(songKey(b), 0)
                    - playCounts.getOrDefault(songKey(a), 0));
            addSongRows(most, q);
            emptyText = "sem contagem ainda\ntoca suas favoritas";
        } else if (tab == 3) {
            List<Song> songs = albumSongs(openAlbum);
            rows.add(new Row(Row.HEADER, null, "‹  " + openAlbum,
                    songs.size() + (songs.size() == 1 ? " música" : " músicas") + " · toca pra voltar"));
            rows.add(new Row(Row.ACTION, null, "▶  tocar o álbum", "do começo ao fim"));
            addSongRows(songs, q);
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (emptyView != null) {
            emptyView.setText(emptyText);
            boolean onlyChrome = rows.stream().noneMatch(r -> r.type == Row.SONG
                    || r.type == Row.PLAYLIST || r.type == Row.ALBUM || r.type == Row.ARTIST);
            emptyView.setVisibility(onlyChrome && tab != 1 ? View.VISIBLE : View.GONE);
        }
    }

    private void refreshCurrentList() {
        refreshList(searchView != null ? searchView.getText().toString() : "");
    }

    // ---------- favoritos e playlists (salvos no aparelho) ----------

    private void loadLibraryData() {
        SharedPreferences prefs = getSharedPreferences("mimi", MODE_PRIVATE);
        favKeys.clear();
        favKeys.addAll(prefs.getStringSet("favorites", new HashSet<>()));
        playlists.clear();
        try {
            JSONArray arr = new JSONArray(prefs.getString("playlists", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                List<String> keys = new ArrayList<>();
                JSONArray songs = obj.optJSONArray("songs");
                if (songs != null) {
                    for (int j = 0; j < songs.length(); j++) keys.add(songs.getString(j));
                }
                playlists.put(obj.getString("name"), keys);
            }
        } catch (Exception ignored) { }
    }

    private void saveLibraryData() {
        try {
            JSONArray arr = new JSONArray();
            for (Map.Entry<String, List<String>> e : playlists.entrySet()) {
                JSONObject obj = new JSONObject();
                obj.put("name", e.getKey());
                obj.put("songs", new JSONArray(e.getValue()));
                arr.put(obj);
            }
            getSharedPreferences("mimi", MODE_PRIVATE).edit()
                    .putStringSet("favorites", new HashSet<>(favKeys))
                    .putString("playlists", arr.toString())
                    .apply();
        } catch (Exception ignored) { }
    }

    private boolean isFavorite(Song song) {
        return song != null && favKeys.contains(songKey(song));
    }

    private void toggleFavorite(Song song) {
        if (song == null) return;
        String key = songKey(song);
        if (favKeys.contains(key)) {
            favKeys.remove(key);
            Toast.makeText(this, "Tirei dos favoritos", Toast.LENGTH_SHORT).show();
        } else {
            favKeys.add(key);
            Toast.makeText(this, "Favoritada ♥", Toast.LENGTH_SHORT).show();
        }
        saveLibraryData();
        updateFavButton();
        refreshCurrentList();
    }

    private void updateFavButton() {
        if (favBtn == null) return;
        boolean fav = isFavorite(current);
        favBtn.setText(fav ? "♥" : "♡");
        favBtn.setTextColor(fav ? TERRA : MUTED);
    }

    private void songOptions(Song song) {
        String[] options = {
                "Tocar agora",
                "Tocar em seguida",
                "Adicionar à fila",
                isFavorite(song) ? "Tirar dos favoritos" : "Favoritar ♥",
                "Adicionar a uma playlist...",
                "Ver a letra"
        };
        new AlertDialog.Builder(this)
                .setTitle(song.title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) playFrom(song, contextSongs());
                    else if (which == 1) addToQueue(song, true);
                    else if (which == 2) addToQueue(song, false);
                    else if (which == 3) toggleFavorite(song);
                    else if (which == 4) addToPlaylistDialog(song);
                    else openLyrics(song);
                })
                .show();
    }

    /** Lista que manda no proxima/anterior conforme a aba aberta. */
    private List<Song> contextSongs() {
        if (tab == 1 && openPlaylist != null && playlists.containsKey(openPlaylist)) {
            return songsForKeys(playlists.get(openPlaylist));
        }
        if (tab == 2) return favoriteSongs();
        if (tab == 3 && openAlbum != null) return albumSongs(openAlbum);
        if (tab == 4 && openArtist != null) return artistSongs(openArtist);
        if (tab == 5) return songsForKeys(recentKeys);
        if (tab == 6) {
            List<Song> most = new ArrayList<>(allSongs);
            most.removeIf(song -> !playCounts.containsKey(songKey(song)));
            Collections.sort(most, (a, b) -> playCounts.getOrDefault(songKey(b), 0)
                    - playCounts.getOrDefault(songKey(a), 0));
            return most;
        }
        return allSongs;
    }

    private void addToPlaylistDialog(Song song) {
        List<String> names = new ArrayList<>(playlists.keySet());
        names.add("+  nova playlist...");
        new AlertDialog.Builder(this)
                .setTitle("Adicionar a...")
                .setItems(names.toArray(new String[0]), (dialog, which) -> {
                    if (which == names.size() - 1) {
                        createPlaylistDialog(song);
                    } else {
                        addSongToPlaylist(names.get(which), song);
                    }
                })
                .show();
    }

    private void addSongToPlaylist(String name, Song song) {
        List<String> keys = playlists.get(name);
        if (keys == null) return;
        if (!keys.contains(songKey(song))) keys.add(songKey(song));
        saveLibraryData();
        Toast.makeText(this, "Entrou em \"" + name + "\"", Toast.LENGTH_SHORT).show();
        refreshCurrentList();
    }

    private void createPlaylistDialog(Song songToAdd) {
        EditText input = new EditText(this);
        input.setHint("nome da playlist");
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Nova playlist")
                .setView(input)
                .setPositiveButton("Criar", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = "Minha playlist";
                    if (!playlists.containsKey(name)) playlists.put(name, new ArrayList<>());
                    saveLibraryData();
                    if (songToAdd != null) addSongToPlaylist(name, songToAdd);
                    openPlaylist = name;
                    tab = 1;
                    updateTabs();
                    refreshCurrentList();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void playlistOptions(String name) {
        String[] options = {"Abrir", "Tocar tudo", "Excluir playlist"};
        new AlertDialog.Builder(this)
                .setTitle(name)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        openPlaylist = name;
                        refreshCurrentList();
                    } else if (which == 1) {
                        List<Song> songs = songsForKeys(playlists.get(name));
                        if (!songs.isEmpty()) playFrom(songs.get(0), songs);
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("Excluir \"" + name + "\"?")
                                .setMessage("As músicas continuam no aparelho, só a lista some.")
                                .setPositiveButton("Excluir", (d, w) -> {
                                    playlists.remove(name);
                                    if (name.equals(openPlaylist)) openPlaylist = null;
                                    saveLibraryData();
                                    refreshCurrentList();
                                })
                                .setNegativeButton("Cancelar", null)
                                .show();
                    }
                })
                .show();
    }

    private void onRowClick(Row row) {
        if (row.type == Row.SONG) {
            if (row.song == current && prepared) togglePlay();
            else playFrom(row.song, contextSongs());
            showPage(0);
        } else if (row.type == Row.PLAYLIST) {
            openPlaylist = row.name;
            refreshCurrentList();
        } else if (row.type == Row.ALBUM) {
            openAlbum = row.name;
            refreshCurrentList();
        } else if (row.type == Row.ARTIST) {
            openArtist = row.name;
            refreshCurrentList();
        } else if (row.type == Row.HEADER) {
            openPlaylist = null;
            openAlbum = null;
            openArtist = null;
            refreshCurrentList();
        } else if (row.type == Row.ACTION) {
            if (row.name.startsWith("+  nova")) {
                createPlaylistDialog(null);
            } else if (row.name.startsWith("▶")) {
                List<Song> songs = contextSongs();
                if (!songs.isEmpty()) playFrom(songs.get(0), songs);
                else Toast.makeText(this, "Nada pra tocar aqui ainda", Toast.LENGTH_SHORT).show();
            } else if (row.name.startsWith("+  adicionar")) {
                if (current != null && openPlaylist != null) {
                    addSongToPlaylist(openPlaylist, current);
                } else {
                    Toast.makeText(this, "Nenhuma música tocando", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void updateTabs() {
        String[] hints = {
                "buscar música ou artista...",
                "buscar playlist...",
                "buscar nas favoritas...",
                "buscar álbum ou artista...",
                "buscar artista...",
                "buscar nas recentes...",
                "buscar nas mais tocadas..."
        };
        for (int i = 0; i < tabButtons.length; i++) {
            if (tabButtons[i] == null) continue;
            boolean selected = tab == i;
            tabButtons[i].setBackground(glass(selected));
            tabButtons[i].setTextColor(selected ? PAPER : INK);
        }
        if (searchView != null) searchView.setHint(hints[tab]);
    }


    // ---------- reproducao ----------

    private boolean isPlaying() {
        try {
            return player != null && prepared && player.isPlaying();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    private void selectSong(Song song, boolean autoplay) {
        current = song;
        prepared = false;
        if (player != null) {
            player.release();
            player = null;
        }
        if (song == null) {
            titleView.setText("Nada por aqui");
            artistView.setText("libera o acesso às músicas pra começar");
            phraseView.setText("");
            artView.setSong(null, null);
            currentArt = null;
            playButton.setPlaying(false);
            stopPlaybackService();
            return;
        }
        titleView.setText(song.title);
        artistView.setText(song.artist + (song.format != null ? "  ·  " + song.format : ""));
        phraseView.setText(song.phrase());
        durView.setText(fmtTime(song.duration));
        posView.setText("0:00");
        seekBar.setProgress(0);
        artView.discIn = 0.25f;
        updateCoverFlowNeighbors(song);
        artView.setSong(song, null);
        loadAlbumArt(song);
        if (adapter != null) adapter.notifyDataSetChanged();
        updateFavButton();
        updateMiniPlayer();
        if (autoplay) playSong(song);
        else playButton.setPlaying(false);
    }

    private void playSong(Song song) {
        if (song == null) return;
        if (song != current || player == null) {
            current = song;
            titleView.setText(song.title);
            artistView.setText(song.artist + (song.format != null ? "  ·  " + song.format : ""));
            phraseView.setText(song.phrase());
            artView.setSong(song, null);
            currentArt = null;
            loadAlbumArt(song);
            if (adapter != null) adapter.notifyDataSetChanged();
        }
        try {
            if (player != null) player.release();
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            if (song.isDemo()) {
                android.content.res.AssetFileDescriptor afd =
                        getResources().openRawResourceFd(song.rawRes);
                player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            } else {
                player.setDataSource(this, song.uri);
            }
            attachEqualizer();
            player.setOnCompletionListener(mp -> nextSong(true));
            player.setOnErrorListener((mp, what, extra) -> {
                prepared = false;
                preparing = false;
                playButton.setPlaying(false);
                Toast.makeText(this, "O Android não toca " + song.format
                        + " nativamente. Pulando...", Toast.LENGTH_LONG).show();
                nextSong(true);
                return true;
            });
            requestFocus();
            prepared = false;
            preparing = true;
            wantPlaying = true;
            player.setOnPreparedListener(mp -> {
                prepared = true;
                recordPlay(song);
                preparing = false;
                if (song.duration <= 0) song.duration = mp.getDuration();
                if (wantPlaying) {
                    mp.start();
                    playButton.setPlaying(true);
                } else {
                    playButton.setPlaying(false);
                }
                savePlaybackPosition();
                refreshPlaybackUi();
            });
            player.prepareAsync(); // FLAC/WAV grande nao trava a tela
            updateCoverFlowNeighbors(song);
            if (discoverOpen) openDiscover(song);
        } catch (Exception e) {
            prepared = false;
            playButton.setPlaying(false);
            Toast.makeText(this, "Ops, esse " + song.format + " não abriu.", Toast.LENGTH_SHORT).show();
        }
    }

    private void togglePlay() {
        if (current == null) {
            if (!allSongs.isEmpty()) playFrom(allSongs.get(0), allSongs);
            return;
        }
        if (preparing) {
            // ainda carregando: so inverte a intencao, o OnPrepared respeita
            wantPlaying = !wantPlaying;
            playButton.setPlaying(wantPlaying);
            refreshPlaybackUi();
            return;
        }
        if (player == null || !prepared) {
            playSong(current);
            return;
        }
        try {
            if (player.isPlaying()) {
                wantPlaying = false;
                player.pause();
                playButton.setPlaying(false);
                savePlaybackPosition();
            } else {
                wantPlaying = true;
                requestFocus();
                player.start();
                playButton.setPlaying(true);
            }
        } catch (IllegalStateException e) {
            playSong(current);
            return;
        }
        refreshPlaybackUi();
    }

    private List<Song> queueList() {
        return (queue != null && queue.contains(current)) ? queue : allSongs;
    }

    private void playFrom(Song song, List<Song> from) {
        queue = new ArrayList<>(from);
        playSong(song);
    }

    private void nextSong(boolean automatic) {
        if (!playQueue.isEmpty()) {
            Song nextQueued = playQueue.remove(0);
            saveStats();
            playSong(nextQueued);
            return;
        }
        List<Song> list = queueList();
        if (list.isEmpty()) return;
        if (automatic && repeatMode == 2 && current != null) {
            playSong(current);
            return;
        }
        int idx = list.indexOf(current);
        int next;
        if (shuffle && list.size() > 1) {
            do { next = random.nextInt(list.size()); } while (next == idx);
        } else {
            next = idx + 1;
            if (next >= list.size()) {
                if (automatic && repeatMode == 0) {
                    playButton.setPlaying(false);
                    seekBar.setProgress(0);
                    posView.setText("0:00");
                    refreshPlaybackUi();
                    return;
                }
                next = 0;
            }
        }
        playSong(list.get(next));
    }

    private void prevSong() {
        List<Song> list = queueList();
        if (list.isEmpty()) return;
        // se ja passou de 3s, volta pro comeco (classico)
        if (player != null && prepared && player.getCurrentPosition() > 3000) {
            player.seekTo(0);
            return;
        }
        int idx = list.indexOf(current);
        int prev = idx - 1;
        if (prev < 0) prev = list.size() - 1;
        playSong(list.get(prev));
    }

    private void requestFocus() {
        if (audioManager == null) return;
        if (focusRequest != null) {
            audioManager.requestAudioFocus(focusRequest);
            return;
        }
        AudioManager.OnAudioFocusChangeListener listener = change -> {
            if (change == AudioManager.AUDIOFOCUS_LOSS
                    || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                if (isPlaying()) {
                    resumeAfterFocus = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;
                    player.pause();
                    playButton.setPlaying(false);
                    refreshPlaybackUi();
                }
            } else if (change == AudioManager.AUDIOFOCUS_GAIN && resumeAfterFocus) {
                resumeAfterFocus = false;
                if (player != null && prepared) {
                    player.start();
                    playButton.setPlaying(true);
                    refreshPlaybackUi();
                }
            }
        };
        focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .setOnAudioFocusChangeListener(listener)
                .build();
        audioManager.requestAudioFocus(focusRequest);
    }

    private void loadAlbumArt(Song song) {
        if (song.isDemo()) return;
        new Thread(() -> {
            Bitmap bmp = null;
            Uri artUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"), song.albumId);
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    bmp = getContentResolver().loadThumbnail(artUri, new Size(600, 600), null);
                } else {
                    try (InputStream in = getContentResolver().openInputStream(artUri)) {
                        if (in != null) bmp = BitmapFactory.decodeStream(in);
                    }
                }
            } catch (Exception ignored) { }
            if (bmp == null && song.uri != null) {
                // foto embutida no arquivo (MP3/FLAC/M4A importado ou do aparelho)
                try {
                    MediaMetadataRetriever retriever = new MediaMetadataRetriever();
                    retriever.setDataSource(this, song.uri);
                    byte[] embedded = retriever.getEmbeddedPicture();
                    retriever.release();
                    if (embedded != null) {
                        bmp = BitmapFactory.decodeByteArray(embedded, 0, embedded.length);
                    }
                } catch (Exception ignored) { }
            }
            if (bmp == null && song.uri != null && Build.VERSION.SDK_INT >= 29) {
                try {
                    bmp = getContentResolver().loadThumbnail(
                            song.uri, new Size(600, 600), null);
                } catch (Exception ignored) { }
            }
            if (bmp == null) bmp = loadCachedCover(song);
            if (bmp == null && autoCoversEnabled()) {
                bmp = fetchCoverOnline(song);
                if (bmp != null) saveCachedCover(song, bmp);
            }
            if (bmp != null) {
                Bitmap finalBmp = bmp;
                runOnUiThread(() -> {
                    if (current == song) {
                        artView.setSong(song, finalBmp);
                        currentArt = finalBmp;
                        refreshPlaybackUi();
                    }
                });
            }
        }).start();
    }


    // ---------- notificacao, tela de bloqueio e ultima musica ----------

    private void setupMediaSession() {
        session = new MediaSession(this, "MimiPlayer");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { if (!isPlaying()) togglePlay(); }
            @Override public void onPause() { if (isPlaying()) togglePlay(); }
            @Override public void onSkipToNext() { nextSong(false); }
            @Override public void onSkipToPrevious() { prevSong(); }
            @Override public void onSeekTo(long pos) {
                if (player != null && prepared) {
                    player.seekTo((int) pos);
                    updateSessionState();
                    savePlaybackPosition();
                }
            }
            @Override public void onStop() { stopFromNotification(); }
        });
        session.setActive(true);
        if (Build.VERSION.SDK_INT >= 26 && notifManager != null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Reprodução", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Controles da música que está tocando");
            channel.setShowBadge(false);
            notifManager.createNotificationChannel(channel);
        }
    }

    void handleNotificationAction(String action) {
        runOnUiThread(() -> {
            if (PlayerService.ACTION_TOGGLE.equals(action)) togglePlay();
            else if (PlayerService.ACTION_NEXT.equals(action)) nextSong(false);
            else if (PlayerService.ACTION_PREV.equals(action)) prevSong();
            else if (PlayerService.ACTION_STOP.equals(action)) stopFromNotification();
        });
    }

    private void stopFromNotification() {
        if (isPlaying()) player.pause();
        playButton.setPlaying(false);
        savePlaybackPosition();
        stopPlaybackService();
        updateSessionState();
    }

    private void updateSessionState() {
        if (session == null) return;
        long pos = 0;
        try {
            if (player != null && prepared) pos = player.getCurrentPosition();
        } catch (IllegalStateException ignored) { }
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(actions)
                .setState(isPlaying() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        pos, isPlaying() ? 1f : 0f)
                .build());
    }

    private void updateSessionMetadata() {
        if (session == null || current == null) return;
        MediaMetadata.Builder builder = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, current.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, current.artist)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, current.phrase())
                .putLong(MediaMetadata.METADATA_KEY_DURATION, current.duration);
        if (currentArt != null) {
            builder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, currentArt);
        }
        session.setMetadata(builder.build());
    }

    private PendingIntent serviceIntent(String action, int requestCode) {
        Intent intent = new Intent(this, PlayerService.class).setAction(action);
        return PendingIntent.getService(this, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean playing = isPlaying();
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        builder.setSmallIcon(R.drawable.ic_stat_music)
                .setContentTitle(current != null ? current.title : "Mimi Player")
                .setContentText(current != null
                        ? current.artist + " · " + current.phrase() : "")
                .setContentIntent(contentIntent)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(playing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setColor(TEAL)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, android.R.drawable.ic_media_previous),
                        "Anterior", serviceIntent(PlayerService.ACTION_PREV, 1)).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, playing
                                ? android.R.drawable.ic_media_pause
                                : android.R.drawable.ic_media_play),
                        playing ? "Pausar" : "Tocar",
                        serviceIntent(PlayerService.ACTION_TOGGLE, 2)).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, android.R.drawable.ic_media_next),
                        "Próxima", serviceIntent(PlayerService.ACTION_NEXT, 3)).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                        "Parar", serviceIntent(PlayerService.ACTION_STOP, 4)).build())
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session != null ? session.getSessionToken() : null)
                        .setShowActionsInCompactView(0, 1, 2));
        if (currentArt != null) builder.setLargeIcon(currentArt);
        return builder.build();
    }

    /** Atualiza sessao + notificacao; sobe o servico quando comeca a tocar. */
    private void refreshPlaybackUi() {
        boolean playing = isPlaying() || (preparing && wantPlaying);
        if (miniTitle != null) {
            miniTitle.setText(current != null
                    ? current.title + " — " + current.artist : "nada tocando");
        }
        if (miniPlayBtn != null) miniPlayBtn.setText(playing ? "❚❚" : "▶");
        if (playPauseBtn != null) playPauseBtn.setText(playing ? "❚❚ pausar" : "▶ tocar");
        if (wheelView != null) wheelView.setPlaying(playing);
        updateMiniPlayer();
        updateSessionMetadata();
        updateSessionState();
        if (current == null) return;
        if (isPlaying()) requestNotificationPermissionIfNeeded();
        if (serviceStarted) {
            // servico ja de pe: so atualiza a notificacao (vale em segundo plano)
            if (notifManager != null) notifManager.notify(NOTIF_ID, buildNotification());
        } else if (isPlaying()) {
            Intent intent = new Intent(this, PlayerService.class)
                    .setAction(Intent.ACTION_MAIN)
                    .putExtra(PlayerService.EXTRA_NOTIFICATION, buildNotification());
            try {
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
                else startService(intent);
                serviceStarted = true;
            } catch (Exception ignored) {
                // sem servico a musica continua; so perde a notificacao
            }
        }
    }

    private void stopPlaybackService() {
        if (serviceStarted) {
            stopService(new Intent(this, PlayerService.class));
            serviceStarted = false;
        }
        if (notifManager != null) notifManager.cancel(NOTIF_ID);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, 43);
        }
    }

    private String songKey(Song song) {
        if (song.isDemo()) return "demo:" + song.rawRes;
        return song.id > 0 ? "id:" + song.id : "uri:" + song.uri;
    }

    private void savePlaybackPosition() {
        if (current == null) return;
        int pos = 0;
        try {
            if (player != null && prepared) pos = player.getCurrentPosition();
        } catch (IllegalStateException ignored) { }
        getSharedPreferences("mimi", MODE_PRIVATE).edit()
                .putString("lastSong", songKey(current))
                .putInt("lastPos", pos)
                .apply();
    }

    /** Volta pra ultima musica, pausada onde parou. True se achou. */
    private boolean restoreLastSong() {
        SharedPreferences prefs = getSharedPreferences("mimi", MODE_PRIVATE);
        String key = prefs.getString("lastSong", null);
        if (key == null) {
            if (current == null && !allSongs.isEmpty()) selectSong(allSongs.get(0), false);
            return false;
        }
        for (Song song : allSongs) {
            if (songKey(song).equals(key)) {
                if (song == current && prepared) return true;
                int pos = prefs.getInt("lastPos", 0);
                selectSong(song, false);
                preparePaused(song, pos);
                return true;
            }
        }
        if (current == null && !allSongs.isEmpty()) selectSong(allSongs.get(0), false);
        return false;
    }

    private void preparePaused(Song song, int posMs) {
        try {
            if (player != null) player.release();
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            if (song.isDemo()) {
                android.content.res.AssetFileDescriptor afd =
                        getResources().openRawResourceFd(song.rawRes);
                player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            } else {
                player.setDataSource(this, song.uri);
            }
            player.setOnCompletionListener(mp -> nextSong(true));
            player.prepare();
            prepared = true;
            if (posMs > 0 && posMs < player.getDuration() - 2000) {
                player.seekTo(posMs);
                seekBar.setMax(player.getDuration());
                seekBar.setProgress(posMs);
                posView.setText(fmtTime(posMs));
            }
            playButton.setPlaying(false);
            updateSessionMetadata();
            updateSessionState();
        } catch (Exception e) {
            prepared = false;
        }
    }

    static String fmtTime(long ms) {
        long sec = Math.max(ms, 0) / 1000;
        return String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
    }


    // ---------- letras em tempo real (LRCLIB) ----------

    private View buildLyricsOverlay() {
        lyricsOverlay = new LinearLayout(this);
        lyricsOverlay.setOrientation(LinearLayout.VERTICAL);
        lyricsOverlay.setBackgroundColor(0xFFF4F6F8);
        lyricsOverlay.setPadding(dp(20), dp(18), dp(20), dp(12));
        lyricsOverlay.setVisibility(View.GONE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        lyricsTitle = text("letra", 23, INK, true);
        if (PIXEL != null) lyricsTitle.setTypeface(PIXEL); lyricsTitle.setTextSize(16);
        lyricsTitle.setSingleLine(true);
        lyricsTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(lyricsTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = pill("fechar ✕");
        close.setOnClickListener(v -> closeLyrics());
        header.addView(close);
        lyricsOverlay.addView(header);

        lyricsStatus = text("", 13, TEAL, false);
        lyricsStatus.setPadding(0, dp(4), 0, dp(10));
        lyricsOverlay.addView(lyricsStatus);

        lyricsScroll = new ScrollView(this);
        lyricsLines = new LinearLayout(this);
        lyricsLines.setOrientation(LinearLayout.VERTICAL);
        lyricsLines.setPadding(0, dp(6), 0, dp(40));
        lyricsScroll.addView(lyricsLines);
        lyricsOverlay.addView(lyricsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return lyricsOverlay;
    }

    private void openLyrics(Song song) {
        if (song == null) {
            Toast.makeText(this, "Escolhe uma música primeiro", Toast.LENGTH_SHORT).show();
            return;
        }
        lyricsOpen = true;
        setView("lyrics");
        lyricsTitle.setText(song.title);
        String key = songKey(song);
        if (key.equals(lyricsForKey) && !lyricViews.isEmpty()) return;
        lyricsForKey = key;
        lyricTimes.clear();
        lyricViews.clear();
        lyricsLines.removeAllViews();
        currentLyricIndex = -1;
        if (song.isDemo()) {
            lyricsStatus.setText(song.artist);
            addLyricLine("Essa é uma demo instrumental da Mimi — sem letra, só o clima. ♪", -1);
            return;
        }
        String[] cached = lyricsCache.get(key);
        if (cached == null) cached = loadCachedLyrics(key);
        if (cached != null) {
            lyricsCache.put(key, cached);
            showLyrics(song, cached[0], cached[1]);
            return;
        }
        lyricsStatus.setText("buscando a letra na internet...");
        fetchLyrics(song, key);
    }

    private void closeLyrics() {
        lyricsOpen = false;
        setView("now");
    }

    private String cleanForSearch(String value) {
        if (value == null) return "";
        return value.replaceAll("\\([^)]*\\)", " ")
                .replaceAll("\\[[^]]*\\]", " ")
                .replaceAll("(?i)\\b(feat\\.?|ft\\.?|remaster.*|ao vivo|live)\\b.*", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String httpGet(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "MimiPlayer/3.0 (Android; player pessoal)");
        int code = conn.getResponseCode();
        if (code != 200) {
            conn.disconnect();
            return null;
        }
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) body.append(line).append('\n');
        }
        conn.disconnect();
        return body.toString();
    }

    private void fetchLyrics(Song song, String key) {
        new Thread(() -> {
            String synced = null, plain = null;
            try {
                String artist = URLEncoder.encode(cleanForSearch(song.artist), "UTF-8");
                String track = URLEncoder.encode(cleanForSearch(song.title), "UTF-8");
                String album = URLEncoder.encode(cleanForSearch(song.album), "UTF-8");
                long seconds = Math.max(song.duration / 1000, 0);
                String body = httpGet("https://lrclib.net/api/get?artist_name=" + artist
                        + "&track_name=" + track + "&album_name=" + album
                        + "&duration=" + seconds);
                JSONObject found = body != null ? new JSONObject(body) : null;
                if (found == null || (found.isNull("syncedLyrics") && found.isNull("plainLyrics"))) {
                    String search = httpGet("https://lrclib.net/api/search?track_name=" + track
                            + "&artist_name=" + artist);
                    if (search != null) {
                        JSONArray results = new JSONArray(search);
                        long bestDiff = Long.MAX_VALUE;
                        for (int i = 0; i < results.length(); i++) {
                            JSONObject item = results.getJSONObject(i);
                            if (item.isNull("syncedLyrics") && item.isNull("plainLyrics")) continue;
                            long diff = Math.abs(item.optLong("duration", 0) - seconds);
                            if (diff < bestDiff) {
                                bestDiff = diff;
                                found = item;
                            }
                        }
                    }
                }
                if (found != null) {
                    if (!found.isNull("syncedLyrics")) synced = found.getString("syncedLyrics");
                    if (!found.isNull("plainLyrics")) plain = found.getString("plainLyrics");
                    if (found.optBoolean("instrumental", false) && synced == null && plain == null) {
                        plain = "Essa faixa é instrumental. Só fecha o olho e ouve. ♪";
                    }
                }
            } catch (Exception ignored) { }
            String finalSynced = synced, finalPlain = plain;
            runOnUiThread(() -> {
                if (!key.equals(lyricsForKey)) return;
                if (finalSynced == null && finalPlain == null) {
                    lyricsStatus.setText("não achei a letra dessa... pode ser o nome do arquivo, ou falta de internet");
                    addLyricLine("Tenta de novo daqui a pouco, ou confere se o título e o artista estão certinhos no arquivo.", -1);
                    return;
                }
                lyricsCache.put(key, new String[]{finalSynced, finalPlain});
                saveCachedLyrics(key, finalSynced, finalPlain);
                showLyrics(song, finalSynced, finalPlain);
            });
        }).start();
    }

    private void addLyricLine(String text, long timeMs) {
        TextView line = text(text.isEmpty() ? "♪" : text, 17, INK, false);
        line.setPadding(dp(4), dp(5), dp(4), dp(5));
        line.setLineSpacing(0, 1.15f);
        if (timeMs >= 0) {
            lyricTimes.add(timeMs);
            lyricViews.add(line);
            line.setOnClickListener(v -> {
                if (player != null && prepared && current != null
                        && songKey(current).equals(lyricsForKey)) {
                    player.seekTo((int) timeMs);
                    if (!isPlaying()) togglePlay();
                }
            });
        }
        lyricsLines.addView(line);
    }

    private void showLyrics(Song song, String synced, String plain) {
        lyricTimes.clear();
        lyricViews.clear();
        lyricsLines.removeAllViews();
        currentLyricIndex = -1;
        if (synced != null && !synced.trim().isEmpty()) {
            lyricsStatus.setText(song.artist + " · letra sincronizada — toca numa linha pra pular pra ela");
            for (String raw : synced.split("\n")) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("\\[(\\d+):(\\d+)(?:\\.(\\d+))?\\](.*)")
                        .matcher(raw.trim());
                if (m.matches()) {
                    long ms = Long.parseLong(m.group(1)) * 60000
                            + Long.parseLong(m.group(2)) * 1000
                            + (m.group(3) != null
                                    ? Long.parseLong((m.group(3) + "00").substring(0, 3)) : 0);
                    addLyricLine(m.group(4).trim(), ms);
                }
            }
            if (!lyricViews.isEmpty()) return;
        }
        lyricsStatus.setText(song.artist + " · letra completa");
        if (plain != null) {
            for (String raw : plain.split("\n")) addLyricLine(raw.trim(), -1);
        }
    }

    private String[] loadCachedLyrics(String key) {
        try {
            JSONObject cache = new JSONObject(getSharedPreferences("mimi", MODE_PRIVATE)
                    .getString("lyricsCacheJson", "{}"));
            JSONObject item = cache.optJSONObject(key);
            if (item == null) return null;
            return new String[]{
                    item.isNull("synced") ? null : item.optString("synced", null),
                    item.isNull("plain") ? null : item.optString("plain", null)};
        } catch (Exception e) {
            return null;
        }
    }

    private void saveCachedLyrics(String key, String synced, String plain) {
        try {
            SharedPreferences prefs = getSharedPreferences("mimi", MODE_PRIVATE);
            JSONObject cache = new JSONObject(prefs.getString("lyricsCacheJson", "{}"));
            JSONObject item = new JSONObject();
            item.put("synced", synced == null ? JSONObject.NULL : synced);
            item.put("plain", plain == null ? JSONObject.NULL : plain);
            cache.put(key, item);
            prefs.edit().putString("lyricsCacheJson", cache.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void updateLyricsHighlight(int posMs) {
        posMs += lyricsOffsetMs;
        if (lyricTimes.isEmpty() || current == null
                || !songKey(current).equals(lyricsForKey)) return;
        int index = -1;
        for (int i = 0; i < lyricTimes.size(); i++) {
            if (lyricTimes.get(i) <= posMs) index = i;
            else break;
        }
        if (index == currentLyricIndex) return;
        currentLyricIndex = index;
        for (int i = 0; i < lyricViews.size(); i++) {
            TextView view = lyricViews.get(i);
            if (i == index) {
                view.setTextColor(TEAL);
                view.setTypeface(Typeface.DEFAULT_BOLD);
                view.setTextSize(19);
            } else {
                view.setTextColor(i < index ? MUTED : INK);
                view.setTypeface(Typeface.DEFAULT);
                view.setTextSize(17);
            }
        }
        if (index >= 0 && index < lyricViews.size()) {
            TextView target = lyricViews.get(index);
            lyricsScroll.post(() -> lyricsScroll.smoothScrollTo(
                    0, Math.max(target.getTop() - dp(120), 0)));
        }
    }


    // ---------- descobrir mais do artista (capas + Spotify) ----------

    private View buildDiscoverOverlay() {
        discoverOverlay = new LinearLayout(this);
        discoverOverlay.setOrientation(LinearLayout.VERTICAL);
        discoverOverlay.setBackgroundColor(0xFFF4F6F8);
        discoverOverlay.setPadding(dp(20), dp(18), dp(20), dp(12));
        discoverOverlay.setVisibility(View.GONE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        discoverTitle = text("mais do artista", 20, INK, true);
        discoverTitle.setSingleLine(true);
        discoverTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(discoverTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = pill("fechar ✕");
        close.setOnClickListener(v -> closeDiscover());
        header.addView(close);
        discoverOverlay.addView(header);

        discoverStatus = text("", 13, TEAL, false);
        discoverStatus.setPadding(0, dp(4), 0, dp(10));
        discoverOverlay.addView(discoverStatus);

        ScrollView scroll = new ScrollView(this);
        discoverList = new LinearLayout(this);
        discoverList.setOrientation(LinearLayout.VERTICAL);
        discoverList.setPadding(0, dp(2), 0, dp(40));
        scroll.addView(discoverList);
        discoverOverlay.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return discoverOverlay;
    }

    private void openDiscover(Song song) {
        if (song == null) {
            Toast.makeText(this, "Escolhe uma música primeiro", Toast.LENGTH_SHORT).show();
            return;
        }
        discoverOpen = true;
        setView("spotify");
        String artist = cleanForSearch(song.artist);
        discoverTitle.setText("mais de " + artist);
        if (artist.equals(discoverForArtist) && discoverList.getChildCount() > 0) return;
        discoverForArtist = artist;
        discoverList.removeAllViews();
        if (song.isDemo() || artist.isEmpty()
                || artist.equalsIgnoreCase("Artista desconhecido")) {
            discoverStatus.setText("essa é demo da casa — o Spotify fica pra próxima faixa");
            addDiscoverAction("Buscar música no Spotify", "abre a busca do Spotify",
                    song.title);
            return;
        }
        List<DiscoverItem> cached = discoverCache.get(artist.toLowerCase(Locale.ROOT));
        if (cached != null) {
            showDiscover(song, artist, cached);
            return;
        }
        discoverStatus.setText("procurando álbuns e lançamentos de " + artist + "...");
        fetchDiscover(song, artist);
    }

    private void closeDiscover() {
        discoverOpen = false;
        setView("now");
    }

    private void openSpotify(String query) {
        String url = "https://open.spotify.com/search/"
                + Uri.encode(query);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.setPackage("com.spotify.music");
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (ActivityNotFoundException ignored) {
                Toast.makeText(this, "Não consegui abrir o Spotify", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void addDiscoverAction(String title, String subtitle, String spotifyQuery) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(rounded(0xFFE3F5E9, 14));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 15, 0xFF0B2E1F, true));
        texts.addView(text(subtitle, 12, MUTED, false));
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text("›", 20, 0xFF1DB954, true));
        row.setOnClickListener(v -> openSpotify(spotifyQuery));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        discoverList.addView(row, params);
    }

    private void addDiscoverCard(DiscoverItem item) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(10), dp(8));
        row.setBackground(rounded(PAPER, 14));

        ImageView cover = new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(rounded(
                PALETTE[Math.abs(item.title.hashCode()) % PALETTE.length], 10));
        cover.setTag(item.artworkUrl);
        row.addView(cover, new LinearLayout.LayoutParams(dp(58), dp(58)));
        loadCover(cover, item.artworkUrl);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(8), 0);
        TextView title = text(item.title, 15, INK, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(title);
        TextView subtitle = text(item.subtitle, 12, MUTED, false);
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(subtitle);
        texts.addView(text("ouvir no Spotify ›", 12, 0xFF128C43, true));
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(v -> openSpotify(item.spotifyQuery));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        discoverList.addView(row, params);
    }

    private void loadCover(ImageView cover, String url) {
        if (url == null) return;
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                try (InputStream in = conn.getInputStream()) {
                    Bitmap bmp = BitmapFactory.decodeStream(in);
                    if (bmp != null) {
                        runOnUiThread(() -> {
                            if (url.equals(cover.getTag())) cover.setImageBitmap(bmp);
                        });
                    }
                }
                conn.disconnect();
            } catch (Exception ignored) { }
        }).start();
    }

    private void showDiscover(Song song, String artist, List<DiscoverItem> items) {
        discoverList.removeAllViews();
        discoverStatus.setText("toca numa capa pra ouvir mais no Spotify");
        addDiscoverAction("Abrir " + artist + " no Spotify",
                "página do artista e discografia completa", artist);
        if (song.album != null && !song.album.equals("Álbum desconhecido")) {
            addDiscoverAction("Álbum atual: " + song.album,
                    "ouvir esse álbum no Spotify", artist + " " + song.album);
        }
        String section = null;
        for (DiscoverItem item : items) {
            if (!item.section.equals(section)) {
                section = item.section;
                TextView header = text(section, 14, TEAL, true);
                header.setPadding(dp(2), dp(12), 0, dp(8));
                discoverList.addView(header);
            }
            addDiscoverCard(item);
        }
        if (items.isEmpty()) {
            TextView empty = text("não achei álbuns desse artista na busca... "
                    + "mas o botão aí em cima abre ele direto no Spotify", 14, MUTED, false);
            empty.setPadding(dp(2), dp(10), dp(2), 0);
            discoverList.addView(empty);
        }
    }

    private String normalize(String value) {
        return java.text.Normalizer.normalize(value.toLowerCase(Locale.ROOT),
                        java.text.Normalizer.Form.NFD)
                .replaceAll("[^a-z0-9 ]", "").trim();
    }

    private void fetchDiscover(Song song, String artist) {
        new Thread(() -> {
            List<DiscoverItem> items = new ArrayList<>();
            try {
                String term = URLEncoder.encode(artist, "UTF-8");
                // lancamentos recentes (musicas, mais novas primeiro)
                items.addAll(fetchItunes(term, "song", artist, "lançamentos recentes", 6));
                // albuns
                items.addAll(fetchItunes(term, "album", artist, "álbuns", 12));
            } catch (Exception ignored) { }
            discoverCache.put(artist.toLowerCase(Locale.ROOT), items);
            runOnUiThread(() -> {
                if (discoverOpen && artist.equals(discoverForArtist)) {
                    showDiscover(song, artist, items);
                }
            });
        }).start();
    }

    private List<DiscoverItem> fetchItunes(String term, String entity, String artist,
                                           String section, int limit) throws Exception {
        List<DiscoverItem> out = new ArrayList<>();
        String body = httpGet("https://itunes.apple.com/search?term=" + term
                + "&entity=" + entity + "&limit=30&country=BR");
        if (body == null) return out;
        JSONArray results = new JSONObject(body).optJSONArray("results");
        if (results == null) return out;
        List<JSONObject> matches = new ArrayList<>();
        String wanted = normalize(artist);
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.getJSONObject(i);
            String itemArtist = normalize(item.optString("artistName", ""));
            if (itemArtist.equals(wanted) || itemArtist.contains(wanted)
                    || wanted.contains(itemArtist)) {
                matches.add(item);
            }
        }
        Collections.sort(matches, (a, b) -> b.optString("releaseDate", "")
                .compareTo(a.optString("releaseDate", "")));
        Set<String> seen = new HashSet<>();
        for (JSONObject item : matches) {
            boolean isAlbum = entity.equals("album");
            String title = isAlbum
                    ? item.optString("collectionName", "")
                    : item.optString("trackName", "");
            if (title.isEmpty() || !seen.add(normalize(title))) continue;
            String date = item.optString("releaseDate", "");
            String year = date.length() >= 4 ? date.substring(0, 4) : "";
            DiscoverItem discover = new DiscoverItem();
            discover.title = title;
            discover.section = section;
            discover.subtitle = isAlbum
                    ? (year.isEmpty() ? "álbum" : "álbum · " + year)
                    : item.optString("collectionName", "") + (year.isEmpty() ? "" : " · " + year);
            String artwork = item.optString("artworkUrl100", "");
            discover.artworkUrl = artwork.isEmpty() ? null
                    : artwork.replace("100x100bb", "300x300bb");
            discover.spotifyQuery = artist + " " + title;
            out.add(discover);
            if (out.size() >= limit) break;
        }
        return out;
    }


    private void updateCoverFlowNeighbors(Song song) {
        if (artView == null) return;
        List<Song> list = queue != null && queue.contains(song) ? queue : allSongs;
        int idx = list.indexOf(song);
        artView.prevSong = idx > 0 ? list.get(idx - 1) : null;
        artView.nextSong = idx >= 0 && idx < list.size() - 1 ? list.get(idx + 1) : null;
        artView.invalidate();
    }

    private void changeVolume(int steps) {
        if (audioManager == null || steps == 0) return;
        int direction = steps > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        for (int i = 0; i < Math.abs(steps); i++) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction,
                    AudioManager.FLAG_SHOW_UI);
        }
    }

    // ---------- interface (iPod, sem firula) ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private void loadFonts() {
        try {
            DISPLAY = Typeface.createFromAsset(getAssets(), "fonts/fraunces-900.ttf");
            DISPLAY_SEMI = Typeface.createFromAsset(getAssets(), "fonts/fraunces-600.ttf");
            DISPLAY_ITALIC = Typeface.createFromAsset(getAssets(), "fonts/fraunces-italic.ttf");
            BODY = Typeface.createFromAsset(getAssets(), "fonts/grotesk-400.ttf");
            BODY_MED = Typeface.createFromAsset(getAssets(), "fonts/grotesk-500.ttf");
            BODY_BOLD = Typeface.createFromAsset(getAssets(), "fonts/grotesk-700.ttf");
            PIXEL = Typeface.createFromAsset(getAssets(), "fonts/press-start.ttf");
        } catch (Exception ignored) { }
    }

    private TextView text(String s, int sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (BODY != null) t.setTypeface(bold ? BODY_BOLD : BODY);
        else if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Telas dinamicas dentro da tela do iPod: now, library, lyrics, spotify. */
    private void setView(String view) {
        page = view.equals("library") ? 1 : 0;
        if (nowPage != null) nowPage.setVisibility(view.equals("now") ? View.VISIBLE : View.GONE);
        if (libraryPage != null) libraryPage.setVisibility(view.equals("library") ? View.VISIBLE : View.GONE);
        if (lyricsOverlay != null) lyricsOverlay.setVisibility(view.equals("lyrics") ? View.VISIBLE : View.GONE);
        if (discoverOverlay != null) discoverOverlay.setVisibility(view.equals("spotify") ? View.VISIBLE : View.GONE);
    }

    private void showPage(int newPage) {
        setView(newPage == 1 ? "library" : "now");
    }

    private void updateMiniPlayer() {
        // sem mini-player: o MENU do wheel e a navegacao
        updateWidget();
    }

    String widgetTitle() { return current != null ? current.title : null; }
    String widgetArtist() { return current != null ? current.artist : null; }
    boolean widgetPlaying() { return isPlaying(); }

    private void updateWidget() {
        try {
            PlayerWidgetProvider.updateAll(this, widgetTitle(), widgetArtist(), isPlaying(), currentArt);
        } catch (Exception ignored) { }
    }

    private void buildUi() {
        LinearLayout main = new LinearLayout(this);
        mainLayout = main;
        main.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bodyBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFFFFFF, 0xFFF2F3F5, 0xFFDFE3E8, 0xFFC9CFD6});
        main.setBackground(bodyBg);
        main.setPadding(dp(18), dp(16), dp(18), dp(14));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = text("mimi player", 27, INK, true);
        if (DISPLAY != null) logo.setTypeface(DISPLAY);
        logo.setLetterSpacing(-0.02f);
        header.addView(logo, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView badge = text(" v3.0 ", 12, PAPER, true);
        badge.setBackground(rounded(TERRA, 10));
        badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        header.addView(badge);
        header.setVisibility(View.GONE);
        main.addView(header);

        headerPhrase = text("cover flow · click wheel · estrelinhas", 13, TEAL, false);
        headerPhrase.setPadding(0, dp(2), 0, dp(12));
        headerPhrase.setVisibility(View.GONE);
        main.addView(headerPhrase);

        // ===== a tela do iPod (todas as telas moram aqui dentro) =====
        FrameLayout screen = new FrameLayout(this);
        GradientDrawable screenBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFFFFFF, 0xFFE3E7EB});
        screenBg.setCornerRadius(dp(7));
        screenBg.setStroke(dp(2), 0xFF4B5563);
        screen.setBackground(screenBg);
        main.addView(screen, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ----- tela Tocando -----
        nowPage = new LinearLayout(this);
        nowPage.setOrientation(LinearLayout.VERTICAL);
        nowPage.setPadding(dp(14), dp(10), dp(14), dp(10));
        screen.addView(nowPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        artView = new ArtView(this);
        LinearLayout.LayoutParams artParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        artParams.bottomMargin = dp(10);
        nowPage.addView(artView, artParams);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleView = text("", 22, INK, true);
        if (DISPLAY_SEMI != null) titleView.setTypeface(DISPLAY_SEMI);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleRow.addView(titleView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        favBtn = text("♡", 25, MUTED, false);
        favBtn.setPadding(dp(10), 0, dp(2), 0);
        favBtn.setContentDescription("Favoritar música atual");
        favBtn.setOnClickListener(v -> toggleFavorite(current));
        titleRow.addView(favBtn);
        titleRow.setVisibility(View.GONE);
        nowPage.addView(titleRow);

        artistView = text("", 14, MUTED, false);
        artistView.setSingleLine(true);
        artistView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artistView.setVisibility(View.GONE);
        nowPage.addView(artistView);

        LinearLayout phraseRow = new LinearLayout(this);
        phraseRow.setOrientation(LinearLayout.HORIZONTAL);
        phraseRow.setGravity(Gravity.CENTER_VERTICAL);
        phraseView = text("", 12, TERRA, false);
        if (DISPLAY_ITALIC != null) phraseView.setTypeface(DISPLAY_ITALIC);
        phraseView.setTextSize(13);
        phraseView.setSingleLine(true);
        phraseView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        phraseView.setVisibility(View.GONE);
        phraseRow.addView(phraseView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView lyricsBtn = pill("letra ♪");
        lyricsBtn.setOnClickListener(v -> openLyrics(current));
        phraseRow.addView(lyricsBtn);
        TextView spotifyBtn = pill("streaming");
        spotifyBtn.setTextColor(0xFF14532D);
        spotifyBtn.setOnClickListener(v -> showStreamingDialog(current));
        LinearLayout.LayoutParams spotifyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spotifyParams.leftMargin = dp(8);
        phraseRow.addView(spotifyBtn, spotifyParams);
        phraseRow.setPadding(0, dp(4), 0, dp(6));
        nowPage.addView(phraseRow);

        seekBar = new SeekBar(this);
        seekBar.setProgressTintList(android.content.res.ColorStateList.valueOf(TEAL));
        seekBar.setThumbTintList(android.content.res.ColorStateList.valueOf(INK));
        seekBar.setProgressBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0xFFB9BEC6));
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) posView.setText(fmtTime(progress));
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { seeking = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                seeking = false;
                if (player != null && prepared) {
                    player.seekTo(sb.getProgress());
                    updateSessionState();
                    savePlaybackPosition();
                }
            }
        });
        nowPage.addView(seekBar);

        LinearLayout times = new LinearLayout(this);
        times.setOrientation(LinearLayout.HORIZONTAL);
        posView = text("0:00", 12, MUTED, false);
        durView = text("0:00", 12, MUTED, false);
        durView.setGravity(Gravity.END);
        times.addView(posView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        times.addView(durView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nowPage.addView(times);

        LinearLayout toggles = new LinearLayout(this);
        toggles.setOrientation(LinearLayout.HORIZONTAL);
        toggles.setGravity(Gravity.CENTER);
        toggles.setPadding(0, dp(6), 0, dp(2));
        shuffleBtn = pill("⇄ aleatório");
        shuffleBtn.setOnClickListener(v -> {
            shuffle = !shuffle;
            updateToggles();
            saveState();
        });
        toggles.addView(shuffleBtn);
        playPauseBtn = pill("▶ tocar");
        playPauseBtn.setOnClickListener(v -> togglePlay());
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        playParams.leftMargin = dp(10);
        toggles.addView(playPauseBtn, playParams);
        repeatBtn = pill("↻ repetir");
        repeatBtn.setOnClickListener(v -> {
            repeatMode = (repeatMode + 1) % 3;
            updateToggles();
            saveState();
        });
        LinearLayout.LayoutParams repParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        repParams.leftMargin = dp(10);
        toggles.addView(repeatBtn, repParams);
        nowPage.addView(toggles);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER);
        tools.setPadding(0, dp(8), 0, dp(2));
        TextView queueBtn = pill("fila");
        queueBtn.setOnClickListener(v -> showQueueDialog());
        tools.addView(queueBtn);
        TextView eqBtn = pill("equalizador");
        eqBtn.setOnClickListener(v -> showEqualizerDialog());
        LinearLayout.LayoutParams eqParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eqParams.leftMargin = dp(8);
        tools.addView(eqBtn, eqParams);
        sleepBtn = pill("timer");
        sleepBtn.setOnClickListener(v -> showSleepDialog());
        LinearLayout.LayoutParams sleepParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sleepParams.leftMargin = dp(8);
        tools.addView(sleepBtn, sleepParams);
        TextView settingsBtn = pill("ajustes");
        settingsBtn.setOnClickListener(v -> showSettingsDialog());
        LinearLayout.LayoutParams setParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        setParams.leftMargin = dp(8);
        tools.addView(settingsBtn, setParams);
        nowPage.addView(tools);

        // ----- tela Biblioteca (abas dentro da tela) -----
        libraryPage = new LinearLayout(this);
        libraryPage.setOrientation(LinearLayout.VERTICAL);
        libraryPage.setPadding(dp(12), dp(10), dp(12), dp(8));
        libraryPage.setVisibility(View.GONE);
        screen.addView(libraryPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout libraryHeader = new LinearLayout(this);
        libraryHeader.setOrientation(LinearLayout.HORIZONTAL);
        libraryHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView libraryTitle = text("biblioteca", 23, INK, true);
        if (PIXEL != null) libraryTitle.setTypeface(PIXEL); libraryTitle.setTextSize(16);
        libraryHeader.addView(libraryTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView mineBtn = pill("↻");
        mineBtn.setOnClickListener(v -> {
            if (hasAudioPermission()) loadDeviceSongs();
            else requestAudioPermission();
        });
        libraryHeader.addView(mineBtn);
        TextView openBtn = pill("+ arquivo");
        openBtn.setOnClickListener(v -> openAudioFile());
        LinearLayout.LayoutParams openParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        openParams.leftMargin = dp(8);
        libraryHeader.addView(openBtn, openParams);
        TextView sortBtn = pill("ordenar");
        sortBtn.setOnClickListener(v -> {
            String[] options = {"Título", "Artista", "Álbum", "Duração"};
            new AlertDialog.Builder(this)
                    .setTitle("Ordenar faixas por")
                    .setItems(options, (dialog, which) -> {
                        sortMode = which;
                        refreshCurrentList();
                    })
                    .show();
        });
        LinearLayout.LayoutParams sortParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sortParams.leftMargin = dp(8);
        libraryHeader.addView(sortBtn, sortParams);
        TextView homeBtn = pill("início");
        homeBtn.setOnClickListener(v -> {
            try {
                startActivity(new Intent().setClassName(this,
                        "com.antonio.mimiplayer.ComposeHomeActivity"));
            } catch (Exception e) {
                Toast.makeText(this, "Tela inicial nova só na build Gradle",
                        Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams homeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        homeParams.leftMargin = dp(8);
        libraryHeader.addView(homeBtn, homeParams);
        libraryPage.addView(libraryHeader);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, dp(10), 0, dp(8));
        String[] tabNames = {"faixas", "playlists", "favoritos", "álbuns", "artistas", "recentes", "mais tocadas"};
        for (int i = 0; i < tabNames.length; i++) {
            final int index = i;
            TextView tabBtn = text(tabNames[i], 12, INK, true);
            tabBtn.setGravity(Gravity.CENTER);
            tabBtn.setPadding(dp(3), dp(7), dp(3), dp(7));
            tabBtn.setBackground(glass(false));
            tabBtn.setOnClickListener(v -> {
                tab = index;
                updateTabs();
                refreshCurrentList();
            });
            LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(
                    dp(104), ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) tabParams.leftMargin = dp(6);
            tabs.addView(tabBtn, tabParams);
            tabButtons[i] = tabBtn;
        }
        android.widget.HorizontalScrollView tabsScroll =
                new android.widget.HorizontalScrollView(this);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsScroll.addView(tabs);
        libraryPage.addView(tabsScroll);

        searchView = new EditText(this);
        searchView.setHint("buscar música ou artista...");
        searchView.setHintTextColor(MUTED);
        searchView.setTextColor(INK);
        searchView.setTextSize(14);
        searchView.setSingleLine(true);
        searchView.setBackground(glass(false));
        searchView.setPadding(dp(14), dp(9), dp(14), dp(9));
        searchView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                refreshList(s.toString());
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchParams.bottomMargin = dp(6);
        libraryPage.addView(searchView, searchParams);

        FrameLayout listFrame = new FrameLayout(this);
        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        adapter = new SongAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < rows.size()) onRowClick(rows.get(position));
        });
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= rows.size()) return false;
            Row row = rows.get(position);
            if (row.type == Row.SONG) { songOptions(row.song); return true; }
            if (row.type == Row.PLAYLIST) { playlistOptions(row.name); return true; }
            return false;
        });
        listFrame.addView(listView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        emptyView = text("nada por aqui... tenta outro nome", 14, MUTED, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setVisibility(View.GONE);
        listFrame.addView(emptyView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        libraryPage.addView(listFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        // mini-player persistente na biblioteca
        LinearLayout mini = new LinearLayout(this);
        mini.setOrientation(LinearLayout.HORIZONTAL);
        mini.setGravity(Gravity.CENTER_VERTICAL);
        mini.setBackground(glass(true));
        mini.setPadding(dp(14), dp(8), dp(10), dp(8));
        miniTitle = text("nada tocando", 11, PAPER, true);
        if (PIXEL != null) miniTitle.setTypeface(PIXEL);
        miniTitle.setSingleLine(true);
        miniTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mini.addView(miniTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        miniPlayBtn = text("▶", 18, PAPER, true);
        miniPlayBtn.setPadding(dp(12), dp(4), dp(8), dp(4));
        miniPlayBtn.setContentDescription("Tocar ou pausar");
        miniPlayBtn.setOnClickListener(v -> togglePlay());
        mini.addView(miniPlayBtn);
        mini.setOnClickListener(v -> showPage(0));
        LinearLayout.LayoutParams miniParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        miniParams.topMargin = dp(8);
        libraryPage.addView(mini, miniParams);

        // ----- letra e Spotify dentro da tela -----
        screen.addView(buildLyricsOverlay(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        screen.addView(buildDiscoverOverlay(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ===== click wheel de vidro =====
        ClickWheelView wheel = new ClickWheelView(this);
        wheelView = wheel;
        wheel.setContentDescription("Click wheel: centro toca ou pausa, MENU abre a biblioteca, laterais trocam de faixa, girar ajusta o volume");
        wheel.setOnWheelListener(new ClickWheelView.OnWheelListener() {
            @Override public void onCenter() { togglePlay(); }
            @Override public void onMenu() {
                if (lyricsOpen) closeLyrics();
                else if (discoverOpen) closeDiscover();
                else if (page == 1 && (openPlaylist != null || openAlbum != null)) {
                    openPlaylist = null;
                    openAlbum = null;
                    refreshCurrentList();
                } else {
                    showPage(page == 1 ? 0 : 1);
                }
            }
            @Override public void onPrev() { prevSong(); }
            @Override public void onNext() { nextSong(false); }
            @Override public void onPlayPause() { togglePlay(); }
            @Override public void onRotate(int steps) {
                if (page == 1 && listView != null) {
                    int target = Math.max(0, Math.min(rows.size() - 1,
                            listView.getFirstVisiblePosition() + steps));
                    listView.smoothScrollToPosition(target);
                } else {
                    changeVolume(steps);
                }
            }
        });
        LinearLayout.LayoutParams wheelParams = new LinearLayout.LayoutParams(dp(232), dp(232));
        wheelParams.gravity = Gravity.CENTER_HORIZONTAL;
        wheelParams.topMargin = dp(16);
        main.addView(wheel, wheelParams);
        playButton = new PlayButton(this);

        setContentView(main);
        setView("now");
    }

    /** Vidro fosco cinza (glassmorphism da referencia, sem cor). */
    private GradientDrawable glass(boolean active) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                active
                        ? new int[]{0xB378808A, 0x8C5A626C, 0xB3464E58}
                        : new int[]{0xB3FFFFFF, 0x4DFFFFFF, 0x66D2D7DD});
        d.setCornerRadius(dp(16));
        d.setStroke(dp(1), active ? 0x8CFFFFFF : 0xBFFFFFFF);
        return d;
    }

    private TextView pill(String label) {
        TextView t = text(label, 13, INK, true);
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        t.setBackground(glass(false));
        return t;
    }

    private void updateToggles() {
        if (shuffleBtn == null) return;
        shuffleBtn.setBackground(glass(shuffle));
        shuffleBtn.setTextColor(shuffle ? PAPER : INK);
        String rep = repeatMode == 0 ? "repetir: off"
                : repeatMode == 1 ? "repetir: tudo" : "repetir: uma";
        repeatBtn.setText(rep);
        repeatBtn.setBackground(glass(repeatMode != 0));
        repeatBtn.setTextColor(repeatMode == 0 ? INK : PAPER);
    }

    // ---------- lista ----------

    private class SongAdapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = rows.get(position);
            LinearLayout layout = new LinearLayout(MainActivity.this);
            layout.setOrientation(LinearLayout.HORIZONTAL);
            layout.setGravity(Gravity.CENTER_VERTICAL);
            layout.setPadding(dp(10), dp(8), dp(10), dp(8));

            if (row.type == Row.HEADER) {
                layout.setBackgroundColor(0xFFE8EAED);
                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                TextView headerName = text(row.name, 12, INK, true);
                if (PIXEL != null) headerName.setTypeface(PIXEL);
                texts.addView(headerName);
                texts.addView(text(row.subtitle, 12, MUTED, false));
                layout.addView(texts);
                return layout;
            }
            if (row.type == Row.ACTION) {
                TextView action = text(row.name, 15, TEAL, true);
                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(6), 0, 0, 0);
                texts.addView(action);
                if (row.subtitle != null) texts.addView(text(row.subtitle, 12, MUTED, false));
                layout.addView(texts);
                return layout;
            }

            Song song = row.song;
            boolean isCurrent = row.type == Row.SONG && song == current;
            if (isCurrent) {
                layout.setBackground(new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0xFF5EA9F5, 0xFF1D6FE0}));
            } else {
                layout.setBackgroundColor(PAPER);
            }

            String title = row.type == Row.SONG ? song.title : row.name;
            String subtitle = row.type == Row.SONG
                    ? song.artist + "  ·  " + fmtTime(song.duration) + (song.format != null ? "  ·  " + song.format : "")
                    : row.subtitle;
            int color = song != null ? song.color()
                    : PALETTE[Math.abs(title.hashCode()) % PALETTE.length];
            String glyph = row.type == Row.PLAYLIST ? "♪"
                    : title.isEmpty() ? "?" : title.substring(0, 1).toUpperCase(Locale.ROOT);
            TextView tile = text(glyph, 14, PAPER, true);
            if (PIXEL != null) tile.setTypeface(PIXEL);
            tile.setGravity(Gravity.CENTER);
            tile.setBackground(rounded(color, 4));
            android.widget.FrameLayout tileFrame = new android.widget.FrameLayout(MainActivity.this);
            tileFrame.addView(tile, new android.widget.FrameLayout.LayoutParams(dp(46), dp(46)));
            if (row.type == Row.SONG && song != null && !song.isDemo()) {
                ImageView coverImg = new ImageView(MainActivity.this);
                coverImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
                coverImg.setTag(coverKey(song));
                tileFrame.addView(coverImg, new android.widget.FrameLayout.LayoutParams(dp(46), dp(46)));
                loadRowCover(song, coverImg);
            }
            layout.addView(tileFrame, new LinearLayout.LayoutParams(dp(46), dp(46)));

            LinearLayout texts = new LinearLayout(MainActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, dp(8), 0);
            TextView t = text(title, 11, isCurrent ? PAPER : INK, isCurrent);
            if (PIXEL != null) t.setTypeface(PIXEL);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView a = text(subtitle != null ? subtitle : "", 9, isCurrent ? 0xFFD6E6FA : MUTED, false);
            if (PIXEL != null) a.setTypeface(PIXEL);
            a.setSingleLine(true);
            a.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(t);
            texts.addView(a);
            layout.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (row.type == Row.SONG && isFavorite(song)) {
                TextView heart = text("♥", 15, TERRA, false);
                heart.setPadding(0, 0, dp(6), 0);
                layout.addView(heart);
            }
            if (isCurrent) {
                layout.addView(text(isPlaying() ? "▶ tocando" : "❚❚ pausado", 11, PAPER, true));
            } else if (row.type != Row.SONG) {
                layout.addView(text("›", 20, MUTED, true));
            }
            return layout;
        }
    }

    // ---------- views desenhadas a mao (flat de verdade) ----------

    /** Capa gerada: blocos de cor + disco que gira. Se tiver capa do album, mostra ela. */
    /**
     * Tela do iPod: Cover Flow com a capa atual no centro, vizinhas inclinadas
     * dos lados, reflexo no "chao", barra de titulo prateada e progresso.
     * O disco continua entrando/girando sobre a capa quando a musica comeca.
     */
    static class ArtView extends View {
        float angle;
        float discIn = 0.25f;
        float progress;
        boolean playingNow;
        int batteryLevel = -1;
        static boolean darkScreen;
        long positionMs, durationMs;
        boolean batteryCharging;

        void setBattery(int level, boolean charging) {
            if (batteryLevel != level || batteryCharging != charging) {
                batteryLevel = level;
                batteryCharging = charging;
                invalidate();
            }
        }
        Song prevSong, nextSong;
        private Song song;
        private Bitmap bitmap;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        ArtView(Context context) { super(context); }

        void setSong(Song song, Bitmap bitmap) {
            this.song = song;
            this.bitmap = bitmap;
            invalidate();
        }

        private void drawPixelWrapped(Canvas canvas, String text, float x, float y,
                                      float maxWidth, float lineHeight, int maxLines) {
            if (text == null || text.isEmpty()) return;
            String[] words = text.split(" ");
            String line = "";
            int lines = 0;
            for (String word : words) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (paint.measureText(candidate) > maxWidth && !line.isEmpty()) {
                    canvas.drawText(line, x, y + lines * lineHeight, paint);
                    lines++;
                    if (lines >= maxLines) return;
                    line = word;
                } else {
                    line = candidate;
                }
            }
            if (!line.isEmpty() && lines < maxLines) {
                while (paint.measureText(line) > maxWidth && line.length() > 3) {
                    line = line.substring(0, line.length() - 2);
                }
                canvas.drawText(line, x, y + lines * lineHeight, paint);
            }
        }

        private void drawStar(Canvas canvas, float cx, float cy, float r, int color) {
            Path path = new Path();
            for (int i = 0; i < 10; i++) {
                double a = -Math.PI / 2 + i * Math.PI / 5;
                float radius = i % 2 == 0 ? r : r * 0.45f;
                float x = cx + (float) Math.cos(a) * radius;
                float y = cy + (float) Math.sin(a) * radius;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f);
            paint.setColor(color);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawCover(Canvas canvas, Song coverSong, Bitmap coverBitmap,
                               float cx, float cy, float size, float tilt) {
            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(1f - Math.abs(tilt) * 0.35f, 1f);
            canvas.skew(tilt * 0.18f, 0);
            RectF rect = new RectF(-size / 2, -size / 2, size / 2, size / 2);
            if (coverBitmap != null) {
                float scale = Math.max(size / coverBitmap.getWidth(),
                        size / coverBitmap.getHeight());
                float bw = coverBitmap.getWidth() * scale;
                float bh = coverBitmap.getHeight() * scale;
                canvas.save();
                Path clip = new Path();
                clip.addRect(rect, Path.Direction.CW);
                canvas.clipPath(clip);
                canvas.drawBitmap(coverBitmap, null,
                        new RectF(-bw / 2, -bh / 2, bw / 2, bh / 2), paint);
                canvas.restore();
            } else {
                // sem foto da musica: imagem minimalista
                int base = coverSong != null ? coverSong.color() : TEAL;
                paint.setColor(0xFFF7F5EF);
                canvas.drawRect(rect, paint);
                paint.setColor(base);
                canvas.drawCircle(0, -size * 0.06f, size * 0.20f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(size * 0.012f);
                paint.setColor(0xFF9AA1A9);
                canvas.drawCircle(0, -size * 0.06f, size * 0.30f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(INK);
                paint.setTextSize(size * 0.16f);
                paint.setTypeface(PIXEL != null ? PIXEL : Typeface.DEFAULT_BOLD);
                paint.setTextAlign(Paint.Align.CENTER);
                String initial = coverSong != null && !coverSong.title.isEmpty()
                        ? coverSong.title.substring(0, 1).toLowerCase(Locale.ROOT) : "♪";
                canvas.drawText(initial, 0, size * 0.40f, paint);
            }
            // moldura fina da capa
            paint.setColor(0x33FFFFFF);
            Path shine = new Path();
            shine.moveTo(-size / 2, -size / 2);
            shine.lineTo(size * 0.05f, -size / 2);
            shine.lineTo(-size * 0.30f, size / 2);
            shine.lineTo(-size / 2, size / 2);
            shine.close();
            canvas.drawPath(shine, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setColor(0xFF9AA1A9);
            canvas.drawRect(rect, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.restore();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float r = h * 0.045f;
            RectF screen = new RectF(0, 0, w, h);

            canvas.save();
            Path clip = new Path();
            clip.addRoundRect(screen, r, r, Path.Direction.CW);
            canvas.clipPath(clip);

            // fundo da tela: branco LCD com leve gradiente
            android.graphics.LinearGradient bg = new android.graphics.LinearGradient(
                    0, 0, 0, h,
                    darkScreen ? 0xFF1C201E : 0xFFFFFFFF,
                    darkScreen ? 0xFF111312 : 0xFFE3E7EB,
                    android.graphics.Shader.TileMode.CLAMP);
            paint.setShader(bg);
            canvas.drawRect(screen, paint);
            paint.setShader(null);

            // barra de titulo prateada estilo iPod
            float barH = h * 0.11f;
            android.graphics.LinearGradient bar = new android.graphics.LinearGradient(
                    0, 0, 0, barH, 0xFFF2F4F6, 0xFFB9BEC6,
                    android.graphics.Shader.TileMode.CLAMP);
            paint.setShader(bar);
            canvas.drawRect(0, 0, w, barH, paint);
            paint.setShader(null);
            paint.setColor(0xFF8A9199);
            canvas.drawRect(0, barH - 1.5f, w, barH, paint);
            paint.setColor(INK);
            paint.setTypeface(PIXEL != null ? PIXEL : Typeface.DEFAULT_BOLD);
            paint.setTextSize(barH * 0.34f);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(playingNow ? "▶ Now Playing" : "Now Playing", w * 0.04f, barH * 0.66f, paint);
            // bateria real do celular
            int level = batteryLevel >= 0 ? batteryLevel : 78;
            float bw = w * 0.075f, bh = barH * 0.42f, bx = w - bw - w * 0.045f, by = barH * 0.29f;
            // porcentagem ao lado
            paint.setColor(0xFF565E68);
            paint.setTypeface(PIXEL != null ? PIXEL : Typeface.DEFAULT_BOLD);
            paint.setTextSize(barH * 0.30f);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(level + "%", bx - w * 0.018f, barH * 0.68f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f);
            paint.setColor(0xFF6E757E);
            canvas.drawRect(bx, by, bx + bw, by + bh, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(batteryCharging ? 0xFF57B25E
                    : level <= 20 ? 0xFFD9534F : level <= 40 ? 0xFFE9B44C : 0xFF57B25E);
            float fill = (bw - 4) * Math.max(0, Math.min(100, level)) / 100f;
            if (fill > 0) canvas.drawRect(bx + 2, by + 2, bx + 2 + fill, by + bh - 2, paint);
            paint.setColor(0xFF6E757E);
            canvas.drawRect(bx + bw + 1.5f, by + bh * 0.28f, bx + bw + 4.5f, by + bh * 0.72f, paint);
            if (batteryCharging) {
                // raiozinho de carregando sobre a bateria
                paint.setColor(0xFFFFFFFF);
                Path bolt = new Path();
                float cxb = bx + bw / 2, cyb = by + bh / 2, bs = bh * 0.42f;
                bolt.moveTo(cxb + bs * 0.25f, cyb - bs);
                bolt.lineTo(cxb - bs * 0.45f, cyb + bs * 0.15f);
                bolt.lineTo(cxb - bs * 0.02f, cyb + bs * 0.15f);
                bolt.lineTo(cxb - bs * 0.25f, cyb + bs);
                bolt.lineTo(cxb + bs * 0.45f, cyb - bs * 0.15f);
                bolt.lineTo(cxb + bs * 0.02f, cyb - bs * 0.15f);
                bolt.close();
                canvas.drawPath(bolt, paint);
            }

            // Now Playing fiel: capa a esquerda, infos a direita, texto pixel
            float coverSize = Math.min(h * 0.52f, w * 0.40f);
            float coverCx = w * 0.06f + coverSize / 2;
            float coverCy = barH + h * 0.10f + coverSize / 2;
            // sombra da capa
            paint.setColor(0x33000000);
            canvas.drawRect(coverCx - coverSize / 2 + 5, coverCy - coverSize / 2 + 7,
                    coverCx + coverSize / 2 + 5, coverCy + coverSize / 2 + 7, paint);
            drawCover(canvas, song, bitmap, coverCx, coverCy, coverSize, 0f);

            float infoX = w * 0.06f + coverSize + w * 0.05f;
            float infoW = w - infoX - w * 0.05f;
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTypeface(PIXEL != null ? PIXEL : Typeface.DEFAULT_BOLD);
            paint.setColor(INK);
            paint.setTextSize(h * 0.042f);
            String title = song != null ? song.title : "mimi player";
            drawPixelWrapped(canvas, title, infoX, barH + h * 0.17f, infoW, h * 0.075f, 3);
            paint.setColor(0xFF374151);
            paint.setTextSize(h * 0.034f);
            String artist = song != null ? song.artist : "";
            drawPixelWrapped(canvas, artist, infoX, barH + h * 0.44f, infoW, h * 0.062f, 2);
            paint.setColor(MUTED);
            String album = song != null && song.album != null ? song.album : "";
            drawPixelWrapped(canvas, album, infoX, barH + h * 0.58f, infoW, h * 0.062f, 2);
            paint.setColor(0xFF9CA3AF);
            paint.setTextSize(h * 0.028f);
            String meta = song != null && song.format != null ? song.format : "";
            canvas.drawText(meta, infoX, barH + h * 0.72f, paint);

            // progresso fininho azul
            float px0 = w * 0.10f, px1 = w * 0.90f, py = h * 0.955f;
            paint.setColor(0xFFC9CED4);
            canvas.drawRect(px0, py, px1, py + h * 0.012f, paint);
            paint.setColor(TEAL);
            canvas.drawRect(px0, py, px0 + (px1 - px0) * Math.max(0f, Math.min(1f, progress)),
                    py + h * 0.012f, paint);

            canvas.restore();

            // moldura da tela
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f);
            paint.setColor(0xFF9AA1A9);
            canvas.drawRoundRect(screen, r, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    /** Click wheel do iPod: centro, MENU, anterior, proxima, play/pause e giro = volume. */
    static class ClickWheelView extends View {
        interface OnWheelListener {
            void onCenter();
            void onMenu();
            void onPrev();
            void onNext();
            void onPlayPause();
            void onRotate(int steps);
        }

        private OnWheelListener listener;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX, downY, lastAngle, rotateAccum;
        private long downTime;
        private boolean rotating;
        private boolean playing;
        private boolean consumedDown;

        ClickWheelView(Context context) {
            super(context);
            setClickable(true);
        }

        void setOnWheelListener(OnWheelListener listener) { this.listener = listener; }

        void setPlaying(boolean playing) {
            if (this.playing != playing) { this.playing = playing; invalidate(); }
        }

        private void star(Canvas canvas, float cx, float cy, float r, int color) {
            Path path = new Path();
            for (int i = 0; i < 10; i++) {
                double a = -Math.PI / 2 + i * Math.PI / 5;
                float radius = i % 2 == 0 ? r : r * 0.45f;
                float x = cx + (float) Math.cos(a) * radius;
                float y = cy + (float) Math.sin(a) * radius;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f);
            paint.setColor(color);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float cx = w / 2, cy = h / 2;
            float outer = Math.min(w, h) / 2 - 4;
            float inner = outer * 0.42f;

            // adesivos de estrela nos cantos, igual a foto

            // sombra e anel prateado
            paint.setColor(0x33000000);
            canvas.drawCircle(cx, cy + 5, outer, paint);
            android.graphics.RadialGradient ring = new android.graphics.RadialGradient(
                    cx - outer * 0.3f, cy - outer * 0.35f, outer * 1.5f,
                    new int[]{0xFFFFFFFF, 0xFFEEF0F2, 0xFFD4D9DF},
                    new float[]{0f, 0.55f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
            paint.setShader(ring);
            canvas.drawCircle(cx, cy, outer, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f);
            paint.setColor(0xFF9AA1A9);
            canvas.drawCircle(cx, cy, outer, paint);
            paint.setStyle(Paint.Style.FILL);

            // botao central
            android.graphics.RadialGradient center = new android.graphics.RadialGradient(
                    cx - inner * 0.3f, cy - inner * 0.35f, inner * 1.6f,
                    new int[]{0xFFFFFFFF, 0xFFE8EBEE, 0xFFCCD2D9},
                    new float[]{0f, 0.6f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
            paint.setShader(center);
            canvas.drawCircle(cx, cy, inner, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f);
            paint.setColor(0xFF9AA1A9);
            canvas.drawCircle(cx, cy, inner, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF3A4048);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(inner * 0.62f);
            canvas.drawText(playing ? "❚❚" : "▶", cx, cy + inner * 0.24f, paint);

            // rotulos do wheel
            float labelR = (outer + inner) / 2;
            paint.setColor(0xFF6E757E);
            paint.setTypeface(BODY_BOLD != null ? BODY_BOLD : Typeface.DEFAULT_BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(outer * 0.135f);
            canvas.drawText("MENU", cx, cy - labelR + outer * 0.05f, paint);
            paint.setTextSize(outer * 0.17f);
            canvas.drawText("|◀◀", cx - labelR, cy + outer * 0.06f, paint);
            canvas.drawText("▶▶|", cx + labelR, cy + outer * 0.06f, paint);
            canvas.drawText("▶❚❚", cx, cy + labelR + outer * 0.06f, paint);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent event) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float dx = event.getX() - cx, dy = event.getY() - cy;
            float dist = (float) Math.hypot(dx, dy);
            float outer = Math.min(getWidth(), getHeight()) / 2f - 4;
            float inner = outer * 0.42f;
            float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = event.getX(); downY = event.getY();
                    lastAngle = angle;
                    rotateAccum = 0;
                    rotating = false;
                    consumedDown = false;
                    downTime = System.currentTimeMillis();
                    // centro e play/pause do anel respondem no toque, sem esperar soltar
                    if (listener != null && dist <= inner) {
                        consumedDown = true;
                        listener.onCenter();
                    } else if (listener != null && dist <= outer + 16
                            && angle >= 45 && angle < 135) {
                        consumedDown = true;
                        listener.onPlayPause();
                    }
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (dist > inner && dist < outer + 24) {
                        float delta = angle - lastAngle;
                        if (delta > 180) delta -= 360;
                        if (delta < -180) delta += 360;
                        rotateAccum += delta;
                        lastAngle = angle;
                        if (!consumedDown && Math.abs(rotateAccum) > 30) {
                            rotating = true;
                            int steps = (int) (rotateAccum / 30);
                            rotateAccum -= steps * 30;
                            if (listener != null) listener.onRotate(steps);
                        }
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    if (!consumedDown && !rotating && listener != null
                            && System.currentTimeMillis() - downTime < 1000) {
                        if (dist <= inner) {
                            listener.onCenter();
                        } else if (dist <= outer + 16) {
                            if (angle > -135 && angle < -45) listener.onMenu();
                            else if (angle >= -45 && angle < 45) listener.onNext();
                            else if (angle >= 45 && angle < 135) listener.onPlayPause();
                            else listener.onPrev();
                        }
                    }
                    performClick();
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }
    }

    static class PlayButton extends View {
        private boolean playing;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PlayButton(Context context) {
            super(context);
            setClickable(true);
        }

        void setPlaying(boolean playing) {
            this.playing = playing;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float cx = w / 2, cy = h / 2, r = Math.min(w, h) / 2;
            paint.setColor(MUSTARD);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setColor(INK);
            if (playing) {
                float bw = r * 0.22f, bh = r * 0.85f;
                canvas.drawRect(cx - bw - r * 0.14f, cy - bh / 2, cx - r * 0.14f, cy + bh / 2, paint);
                canvas.drawRect(cx + r * 0.14f, cy - bh / 2, cx + bw + r * 0.14f, cy + bh / 2, paint);
            } else {
                Path tri = new Path();
                tri.moveTo(cx - r * 0.32f, cy - r * 0.45f);
                tri.lineTo(cx + r * 0.52f, cy);
                tri.lineTo(cx - r * 0.32f, cy + r * 0.45f);
                tri.close();
                canvas.drawPath(tri, paint);
            }
        }
    }

    static class IconButton extends View {
        static final int PREV = 0, NEXT = 1;
        private final int type;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        IconButton(Context context, int type) {
            super(context);
            this.type = type;
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float cx = w / 2, cy = h / 2, s = Math.min(w, h) * 0.30f;
            paint.setColor(INK);
            if (type == NEXT) {
                triangle(canvas, cx - s * 0.9f, cy, s, true);
                triangle(canvas, cx + s * 0.1f, cy, s, true);
                canvas.drawRect(cx + s * 1.05f, cy - s, cx + s * 1.35f, cy + s, paint);
            } else {
                triangle(canvas, cx + s * 0.9f, cy, s, false);
                triangle(canvas, cx - s * 0.1f, cy, s, false);
                canvas.drawRect(cx - s * 1.35f, cy - s, cx - s * 1.05f, cy + s, paint);
            }
        }

        private void triangle(Canvas canvas, float x, float cy, float s, boolean right) {
            Path p = new Path();
            if (right) {
                p.moveTo(x, cy - s);
                p.lineTo(x + s * 1.1f, cy);
                p.lineTo(x, cy + s);
            } else {
                p.moveTo(x, cy - s);
                p.lineTo(x - s * 1.1f, cy);
                p.lineTo(x, cy + s);
            }
            p.close();
            canvas.drawPath(p, paint);
        }
    }
}
