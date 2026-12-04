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
        val array = JSONArray(prefs.getString(KEY_LIST, "[]"))
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Account(o.getString("id"), o.getString("name"))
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

    private companion object {
        const val KEY_LIST = "list"
        const val KEY_LOCK = "lock"
        const val KEY_DELETE = "pending_deletion"
    }
}
