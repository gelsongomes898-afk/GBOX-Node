package com.gbox.node

import android.content.Context
import java.util.UUID

enum class ConnectionState(val label: String) {
    DESCONECTADO("Desconectado"),
    CONECTADO("Conectado"),
    PAUSADO("Pausado");

    companion object {
        fun fromSaved(value: String?): ConnectionState {
            return entries.firstOrNull { it.name == value } ?: DESCONECTADO
        }
    }
}

class NodeStorage(context: Context) {

    private val prefs = context.getSharedPreferences("gbox_node_prefs", Context.MODE_PRIVATE)

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) {
            return existing
        }
        val created = "gbox-${UUID.randomUUID()}"
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun getNodeKey(): String {
        return prefs.getString(KEY_NODE_KEY, "") ?: ""
    }

    fun saveNodeKey(key: String) {
        prefs.edit().putString(KEY_NODE_KEY, key.trim()).apply()
    }

    fun isRegistered(): Boolean {
        return prefs.getBoolean(KEY_IS_REGISTERED, false)
    }

    fun setRegistered(registered: Boolean) {
        prefs.edit().putBoolean(KEY_IS_REGISTERED, registered).apply()
    }

    fun isKeyActivated(): Boolean {
        return prefs.getBoolean(KEY_IS_ACTIVATED, false)
    }

    fun setKeyActivated(activated: Boolean) {
        prefs.edit().putBoolean(KEY_IS_ACTIVATED, activated).apply()
    }

    fun getSavedConnectionState(): ConnectionState {
        return ConnectionState.fromSaved(prefs.getString(KEY_CONNECTION_STATE, null))
    }

    fun saveConnectionState(state: ConnectionState) {
        prefs.edit().putString(KEY_CONNECTION_STATE, state.name).apply()
    }

    fun clearRegistration() {
        prefs.edit()
            .remove(KEY_NODE_KEY)
            .putBoolean(KEY_IS_REGISTERED, false)
            .putBoolean(KEY_IS_ACTIVATED, false)
            .putString(KEY_CONNECTION_STATE, ConnectionState.DESCONECTADO.name)
            .apply()
    }

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_NODE_KEY = "node_key"
        private const val KEY_IS_REGISTERED = "is_registered"
        private const val KEY_IS_ACTIVATED = "is_key_activated"
        private const val KEY_CONNECTION_STATE = "connection_state"
    }
}
