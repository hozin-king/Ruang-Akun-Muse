package com.ruangakun.app.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.ruangakun.app.MainActivity
import com.ruangakun.app.data.Account

// Istana Virtual: token warna dari ui-redesign-istana-virtual.md
// (bg #0D1017, kartu #161B21, aksen teal #05C5C0; varian terang selaras).
private val IstanaTeal = Color(0xFF05C5C0)
private val IstanaTealDark = Color(0xFF05A8A3) // teal lebih gelap, kontras di tema terang
private val IstanaGreen = Color(0xFF16B783)
private val IstanaCyan = Color(0xFF07C2AF)

private val IstanaDarkColors = darkColorScheme(
    primary = IstanaTeal,
    onPrimary = Color(0xFF0D1017),
    primaryContainer = IstanaTeal,
    onPrimaryContainer = Color(0xFF0D1017),
    secondary = IstanaCyan,
    onSecondary = Color(0xFF0D1017),
    tertiary = IstanaGreen,
    background = Color(0xFF0D1017),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF171A21),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF15181F),
    onSurfaceVariant = Color(0xFFCBD2DA),
    surfaceContainerLow = Color(0xFF15181F),
    surfaceContainer = Color(0xFF1E2128),
    surfaceContainerHigh = Color(0xFF161B21),
    surfaceContainerHighest = Color(0xFF1E2128),
    outline = Color(0xFF2A2D34),
    outlineVariant = Color(0xFF2A2D34),
)

private val IstanaLightColors = lightColorScheme(
    primary = IstanaTealDark,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = IstanaTeal,
    onPrimaryContainer = Color(0xFF0D1017),
    secondary = IstanaCyan,
    onSecondary = Color(0xFFFFFFFF),
    tertiary = IstanaGreen,
    background = Color(0xFFF4F6F8),
    onBackground = Color(0xFF0D1017),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D1017),
    surfaceVariant = Color(0xFFECEFF1),
    onSurfaceVariant = Color(0xFF3A4149),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF2F4F6),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE8EBEE),
    outline = Color(0xFFC9CFD6),
    outlineVariant = Color(0xFFE2E6EB),
)

/** Warna titik status akun (sama seperti Multi Account Pro). */
private val StatusBusy = Color(0xFF4CAF50)
private val StatusIdle = Color(0xFF9E9E9E)

/** Warna bintang favorit (teal Istana). */
private val StarFavorite = Color(0xFF05C5C0)

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) IstanaDarkColors else IstanaLightColors
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun AppRoot(app: MainActivity) = AppTheme {
    Surface(Modifier.fillMaxSize()) {
        val current = app.accounts.firstOrNull { it.id == app.currentId }
        when {
            app.locked -> Message("Aplikasi terkunci", "Buka kunci", app::unlock)
            app.sessions == null -> Message(
                "WebView di HP ini belum mendukung banyak profil. Perbarui \"Android System WebView\" dan Chrome dari Play Store, lalu buka lagi.",
            )
            current == null -> HomeScreen(app)
            else -> SessionScreen(app, current)
        }
    }
}

@Composable
private fun Message(text: String, button: String? = null, onClick: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        if (button != null) Button(onClick, Modifier.padding(top = 24.dp)) { Text(button) }
    }
}

@Composable
private fun Avatar(name: String) {
    val palette = listOf(0xFF6750A4, 0xFF00695C, 0xFFB3261E, 0xFF1565C0, 0xFF8D5000)
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .background(Color(palette[Math.floorMod(name.hashCode(), palette.size)])),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SharedBanner(app: MainActivity) {
    if (app.sharedFiles.isEmpty()) return
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${app.sharedFiles.size} file siap. Buka akun, lalu ketuk tombol lampiran.", Modifier.weight(1f))
            TextButton(app::clearShared) { Text("Batal") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(app: MainActivity) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Account?>(null) }
    var deleting by remember { mutableStateOf<Account?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    // Titik status ikut berubah saat Muse mulai/selesai menjawab (busyIds State).
    val busyIds = app.sessions?.busyIds ?: emptySet()
    // Favorit selalu di atas (sortedWith stabil: urutan lain tidak berubah).
    val visible = app.accounts
        .filter { it.name.contains(query, ignoreCase = true) }
        .sortedWith(compareByDescending { app.favorites.contains(it.id) })

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Ruang Akun") },
                actions = {
                    IconToggleButton(checked = app.lockEnabled, onCheckedChange = { app.toggleLock() }) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = if (app.lockEnabled) "Matikan kunci aplikasi" else "Aktifkan kunci aplikasi",
                        )
                    }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text("Tambah akun") },
                icon = { Icon(Icons.Filled.Add, null) },
                onClick = { adding = true },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            SharedBanner(app)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                placeholder = { Text("Cari akun...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton({ query = "" }) { Icon(Icons.Filled.Clear, "Hapus pencarian") } }
                } else {
                    null
                },
                singleLine = true,
            )
            if (app.accounts.isEmpty()) {
                Message("Belum ada akun. Ketuk \"Tambah akun\" untuk mulai.")
            } else if (visible.isEmpty()) {
                Message("Tidak ada akun bernama \"$query\".")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visible, key = { it.id }) { account ->
                        val isFav = app.favorites.contains(account.id)
                        var menu by remember { mutableStateOf(false) }
                        ElevatedCard(onClick = { app.open(account.id) }) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = {
                                    Box(Modifier.size(44.dp)) {
                                        Avatar(account.name)
                                        // Titik status: hijau saat Muse sedang menjawab, abu-abu jika tidak.
                                        Box(
                                            Modifier.align(Alignment.BottomEnd).size(12.dp)
                                                .clip(CircleShape)
                                                .background(if (busyIds.contains(account.id)) StatusBusy else StatusIdle)
                                                .border(2.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                        )
                                    }
                                },
                                headlineContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            account.name,
                                            modifier = Modifier.weight(1f, fill = false),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (isFav) {
                                            Icon(
                                                Icons.Filled.Star,
                                                contentDescription = "Favorit",
                                                modifier = Modifier.size(16.dp).padding(start = 4.dp),
                                                tint = StarFavorite,
                                            )
                                        }
                                    }
                                },
                                trailingContent = {
                                    Box {
                                        IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Opsi akun") }
                                        DropdownMenu(menu, { menu = false }) {
                                            DropdownMenuItem(
                                                { Text(if (isFav) "Lepas pin" else "Pin ke atas") },
                                                { menu = false; app.toggleFavorite(account.id) },
                                            )
                                            DropdownMenuItem({ Text("Ubah nama") }, { menu = false; renaming = account })
                                            DropdownMenuItem({ Text("Hapus") }, { menu = false; deleting = account })
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (adding) NameDialog("Tambah akun", "", { adding = false }) { adding = false; app.addAccount(it) }
    renaming?.let { account ->
        NameDialog("Ubah nama", account.name, { renaming = null }) {
            renaming = null
            app.renameAccount(account.id, it)
        }
    }
    deleting?.let { account ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Hapus ${account.name}?") },
            text = { Text("Sesi login akun ini ikut dihapus dan tidak bisa dibatalkan.") },
            confirmButton = { TextButton({ deleting = null; app.deleteAccount(account.id) }) { Text("Hapus") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Batal") } },
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it.take(30) }, label = { Text("Nama akun") }, singleLine = true)
        },
        confirmButton = { TextButton({ onSave(name) }, enabled = name.isNotBlank()) { Text("Simpan") } },
        dismissButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionScreen(app: MainActivity, account: Account) {
    val sessions = app.sessions ?: return
    var switching by remember { mutableStateOf(false) }

    BackHandler { if (!sessions.goBack()) app.open(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton({ app.open(null) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Daftar akun") }
                },
                title = {
                    Row(Modifier.clickable { switching = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(account.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Filled.ArrowDropDown, "Ganti akun")
                    }
                },
                actions = { IconButton(sessions::reload) { Icon(Icons.Filled.Refresh, "Muat ulang") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            SharedBanner(app)
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = {
                    sessions.host.also { (it.parent as? ViewGroup)?.removeView(it) }
                },
                update = { sessions.show(account.id) },
            )
        }
    }

    if (switching) {
        ModalBottomSheet({ switching = false }) {
            LazyColumn(Modifier.navigationBarsPadding()) {
                items(app.accounts, key = { it.id }) {
                    ListItem(
                        modifier = Modifier.clickable { switching = false; app.open(it.id) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Avatar(it.name) },
                        headlineContent = { Text(it.name) },
                        trailingContent = { if (it.id == account.id) Text("Aktif") },
                    )
                }
            }
        }
    }
}
