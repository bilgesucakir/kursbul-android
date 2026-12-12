package com.kursbul.core.auth

/** The coarse session label sent to the API: "Android app (<device model>)", never the name the user gave the phone. */
public object DeviceLabel {
    private const val MAX = 100

    public fun forModel(model: String?): String {
        val clean = model.orEmpty().filter { !it.isISOControl() }.trim()
        val label = if (clean.isEmpty()) "Android app" else "Android app ($clean)"
        return if (label.length <= MAX) label else label.take(MAX - 1).trimEnd() + ")"
    }
}
