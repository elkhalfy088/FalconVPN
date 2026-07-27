package com.falconvpn.app

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("falcon_vpn_prefs", Context.MODE_PRIVATE)

    var lastConfig: String
        get() = prefs.getString(KEY_LAST_CONFIG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_CONFIG, value).apply()

    var lastConfigLink: String
        get() = prefs.getString(KEY_LAST_LINK, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_LINK, value).apply()

    var serverName: String
        get() = prefs.getString(KEY_SERVER_NAME, "My Server") ?: "My Server"
        set(value) = prefs.edit().putString(KEY_SERVER_NAME, value).apply()

    companion object {
        private const val KEY_LAST_CONFIG = "last_config"
        private const val KEY_LAST_LINK = "last_link"
        private const val KEY_SERVER_NAME = "server_name"
    }
}
