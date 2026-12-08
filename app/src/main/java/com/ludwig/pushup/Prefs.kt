package com.ludwig.pushup

import android.content.Context
import android.content.SharedPreferences

/** Small settings shared with the widgets and alarms ("pumpitup" prefs, included in Google backup). */
object Prefs {
    const val NAME = "pumpitup"
    fun of(c: Context): SharedPreferences = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)
}
