package com.ruangakun.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** id dipakai sebagai nama profil WebView dan tidak pernah dipakai ulang. */
data class Account(val id: String, val name: String)

class AccountStore(context: Context) {
    private val prefs = context.getSharedPreferences("accounts", Context.MODE_PRIVATE)

    fun load(): List<Account> {
        return try {
            val array = JSONArray(prefs.getString(KEY_LIST, "[]"))
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Account(o.getString("id"), o.getString("name"))
            }
        } catch (_: Exception) {
            // Data akun corrupt (mis. JSON tidak lengkap) — mulai dari daftar
            // kosong daripada crash saat aplikasi dibuka. Data yang corrupt
            // akan tertimpa sendiri saat daftar disimpan lagi.
            emptyList()
        }
    }

    fun save(accounts: List<Account>) {
        val array = JSONArray()
        accounts.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name)) }
        prefs.edit().putString(KEY_LIST, array.toString()).apply()
    }

    fun newAccount(name: String) = Account("acc-" + UUID.randomUUID(), name)

    var lockEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_LOCK, value).apply()

    /** Profil yang menunggu dihapus saat aplikasi dibuka berikutnya. */
    var pendingDeletion: Set<String>
        get() = prefs.getStringSet(KEY_DELETE, emptySet()).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet(KEY_DELETE, value).apply()

    /** Id akun yang dipin (favorit). Disimpan terpisah dari daftar akun. */
    var favorites: Set<String>
        get() = prefs.getStringSet(KEY_FAV, emptySet()).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet(KEY_FAV, value).apply()

    fun isFavorite(id: String): Boolean = id in favorites

    fun setFavorite(id: String, fav: Boolean) {
        favorites = if (fav) favorites + id else favorites - id
    }

    private companion object {
        const val KEY_LIST = "list"
        const val KEY_LOCK = "lock"
        const val KEY_DELETE = "pending_deletion"
        const val KEY_FAV = "favorites"
    }
}
