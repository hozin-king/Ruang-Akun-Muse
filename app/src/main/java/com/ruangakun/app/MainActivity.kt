package com.ruangakun.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.fragment.app.FragmentActivity
import com.ruangakun.app.data.Account
import com.ruangakun.app.data.AccountStore
import com.ruangakun.app.ui.AppRoot
import com.ruangakun.app.web.SessionManager
import java.io.File

private const val EXTRA_ACCOUNT = "account_id"
private const val STATE_ACCOUNT = "current_account"
private const val LOCK_AFTER_MS = 15_000L
private const val LOCK_AFTER_PICKER_MS = 120_000L
private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

class MainActivity : FragmentActivity() {
    private lateinit var store: AccountStore
    var sessions: SessionManager? = null
        private set

    var accounts by mutableStateOf(listOf<Account>())
        private set
    var favorites by mutableStateOf(setOf<String>())
        private set
    var currentId by mutableStateOf<String?>(null)
        private set
    var locked by mutableStateOf(false)
        private set
    var lockEnabled by mutableStateOf(false)
        private set
    var sharedFiles by mutableStateOf(listOf<Uri>())
        private set

    private var resumed = false
    private var stoppedAt = 0L
    private var pickerOpen = false
    private var prompting = false
    private var autoPrompt = true
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var cameraUri: Uri? = null

    private val filePicker =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            var uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            if (uris == null && result.resultCode == RESULT_OK) {
                // Kamera menulis ke cameraUri dan tidak mengembalikan data.
                val photo = cameraUri
                if (photo != null && hasContent(photo)) uris = arrayOf(photo)
            }
            pickerOpen = false
            fileCallback?.onReceiveValue(uris)
            fileCallback = null
        }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        store = AccountStore(this)
        accounts = store.load()
        favorites = store.favorites
        lockEnabled = store.lockEnabled
        locked = lockEnabled
        applySecureFlag()
        Notifications.createChannel(this)

        if (SessionManager.isSupported()) {
            sessions = SessionManager(this, ::onReplyDone, ::chooseFile).also { manager ->
                store.pendingDeletion = store.pendingDeletion.filterNot(manager::deleteProfile).toSet()
            }
        }
        currentId = savedInstanceState?.getString(STATE_ACCOUNT)?.takeIf { id -> accounts.any { it.id == id } }
        if (savedInstanceState == null) handle(intent)
        updateShortcuts()
        setContent { AppRoot(this) }

        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        if (lockEnabled && stoppedAt != 0L) {
            val limit = if (pickerOpen) LOCK_AFTER_PICKER_MS else LOCK_AFTER_MS
            if (SystemClock.elapsedRealtime() - stoppedAt > limit) {
                locked = true
                autoPrompt = true
            }
        }
        stoppedAt = 0L
        pickerOpen = false
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        currentId?.let { Notifications.cancel(this, it) }
        // Sekali saja per penguncian, supaya membatalkan prompt tidak berulang terus.
        if (locked && autoPrompt) {
            autoPrompt = false
            unlock()
        }
    }

    override fun onPause() {
        resumed = false
        sessions?.flush()
        super.onPause()
    }

    override fun onStop() {
        stoppedAt = SystemClock.elapsedRealtime()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_ACCOUNT, currentId)
    }

    override fun onDestroy() {
        sessions?.destroy()
        super.onDestroy()
    }

    // --- Akun ---

    fun open(id: String?) {
        currentId = id?.takeIf { wanted -> accounts.any { it.id == wanted } }
        currentId?.let {
            Notifications.cancel(this, it)
            ShortcutManagerCompat.reportShortcutUsed(this, it)
        }
    }

    fun addAccount(name: String) {
        val account = store.newAccount(name.trim().take(30))
        update(accounts + account)
        open(account.id)
    }

    fun renameAccount(id: String, name: String) =
        update(accounts.map { if (it.id == id) it.copy(name = name.trim().take(30)) else it })

    fun toggleFavorite(id: String) {
        store.setFavorite(id, id !in favorites)
        favorites = store.favorites
    }

    fun deleteAccount(id: String) {
        if (currentId == id) currentId = null
        if (id in favorites) {
            store.setFavorite(id, false)
            favorites = store.favorites
        }
        update(accounts.filterNot { it.id == id })
        Notifications.cancel(this, id)
        ShortcutManagerCompat.removeLongLivedShortcuts(this, listOf(id))
        if (sessions?.delete(id) == false) store.pendingDeletion = store.pendingDeletion + id
    }

    private fun update(next: List<Account>) {
        accounts = next
        store.save(next)
        updateShortcuts()
    }

    private fun updateShortcuts() {
        val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(this).coerceAtMost(4)
        val shortcuts = accounts.take(max).map {
            ShortcutInfoCompat.Builder(this, it.id)
                .setShortLabel(it.name)
                .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(openIntent(this, it.id))
                .build()
        }
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(this, shortcuts) }
    }

    private fun onReplyDone(id: String) {
        if (resumed && !locked && currentId == id) return
        accounts.firstOrNull { it.id == id }?.let { Notifications.replyDone(this, it) }
    }

    // --- Intent masuk: pintasan, notifikasi, dan "Bagikan" ---

    private fun handle(intent: Intent) {
        intent.getStringExtra(EXTRA_ACCOUNT)?.let(::open)
        val incoming = when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        // Hanya content:// milik aplikasi lain; jangan sampai file internal ikut terkirim.
        val files = incoming.filter { it.scheme == "content" && it.authority != "$packageName.files" }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
        if (files.isNotEmpty()) {
            sharedFiles = files
            currentId = null
        } else if (!text.isNullOrBlank()) {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Dibagikan", text))
            currentId = null
            toast("Teks disalin. Pilih akun, lalu tempel.")
        }
    }

    fun clearShared() {
        sharedFiles = emptyList()
    }

    // --- Upload ---

    private fun chooseFile(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean {
        fileCallback?.onReceiveValue(null)
        fileCallback = null
        if (sharedFiles.isNotEmpty()) {
            val many = params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
            callback.onReceiveValue((if (many) sharedFiles else sharedFiles.take(1)).toTypedArray())
            clearShared()
            return true
        }
        val pick = params.createIntent().apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        val chooser = Intent.createChooser(pick, "Lampirkan")
        cameraIntent()?.let { chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(it)) }
        return try {
            fileCallback = callback
            pickerOpen = true
            filePicker.launch(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            fileCallback = null
            false
        }
    }

    private fun cameraIntent(): Intent? = runCatching {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }
            ?.forEach { it.delete() }
        val uri = FileProvider.getUriForFile(
            this, "$packageName.files", File(dir, "foto-${System.currentTimeMillis()}.jpg"),
        )
        cameraUri = uri
        Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri("foto", uri) }
    }.getOrNull()

    private fun hasContent(uri: Uri): Boolean = runCatching {
        contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize > 0 } ?: false
    }.getOrDefault(false)

    // --- Kunci aplikasi ---

    private fun canAuthenticate() =
        BiometricManager.from(this).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun toggleLock() {
        if (!canAuthenticate()) {
            toast("Aktifkan dulu kunci layar HP")
            return
        }
        authenticate { setLock(!lockEnabled) }
    }

    fun unlock() {
        if (!canAuthenticate()) {
            // Kunci layar HP sudah dimatikan; jangan sampai pengguna terkunci permanen.
            setLock(false)
            locked = false
            return
        }
        authenticate { locked = false }
    }

    private fun setLock(enabled: Boolean) {
        lockEnabled = enabled
        store.lockEnabled = enabled
        applySecureFlag()
    }

    private fun applySecureFlag() {
        if (lockEnabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun authenticate(onSuccess: () -> Unit) {
        if (prompting) return
        prompting = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    prompting = false
                    pickerOpen = false
                    stoppedAt = 0L
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    prompting = false
                    pickerOpen = false
                }
            },
        )
        // PIN di Android 10 membuka activity lain; jangan hitung sebagai keluar aplikasi.
        pickerOpen = true
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Buka Ruang Akun")
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build(),
        )
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        fun openIntent(context: Context, accountId: String): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(EXTRA_ACCOUNT, accountId)
    }
}
