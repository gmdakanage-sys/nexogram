package com.nexogram.app.data

import android.content.Context

/** Хранит токен и профиль, чтобы не входить заново при каждом запуске. */
class Session(context: Context) {
    private val prefs = context.getSharedPreferences("nexogram_session", Context.MODE_PRIVATE)

    val token: String?
        get() = prefs.getString("token", null)

    var user: User?
        get() {
            val id = prefs.getLong("user_id", -1L)
            val email = prefs.getString("user_email", null)
            if (id < 0 || email == null) return null
            return User(id, email, prefs.getString("user_name", null))
        }
        set(value) {
            val editor = prefs.edit()
            if (value == null) {
                editor.remove("user_id").remove("user_email").remove("user_name")
            } else {
                editor.putLong("user_id", value.id)
                    .putString("user_email", value.email)
                    .putString("user_name", value.name)
            }
            editor.apply()
        }

    fun save(token: String, user: User) {
        prefs.edit().putString("token", token).apply()
        this.user = user
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
