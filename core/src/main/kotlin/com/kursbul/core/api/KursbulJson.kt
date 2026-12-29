package com.kursbul.core.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/**
 * The one JSON setup. Unknown fields are ignored (a new API field never breaks the app);
 * a null for a field that has a default takes the default (the API writes empty fields as null, for example `socialLinks` of a new kurum);
 * null fields are left out when sending (the API refuses unknown fields, but accepts a missing optional one).
 */
public val KursbulJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = false
}

/**
 * Enums that come from the API decode an unknown value to [fallback] (`UNKNOWN`), so a new API value never crashes the app.
 * The fallback itself is never sent back.
 */
public abstract class UnknownFallbackEnumSerializer<E : Enum<E>>(
    serialName: String,
    private val values: Array<E>,
    private val fallback: E,
) : KSerializer<E> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(serialName, PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): E {
        val raw = decoder.decodeString()
        return values.firstOrNull { it.name == raw } ?: fallback
    }

    override fun serialize(encoder: Encoder, value: E) {
        if (value == fallback) throw SerializationException("The unknown value is never sent")
        encoder.encodeString(value.name)
    }
}
