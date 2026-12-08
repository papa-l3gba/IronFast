package com.ludwig.pushup.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Tolerant JSON helpers. The saved data was written by JavaScript, where every number is a double,
 * so a value that should be a whole number may come back as 5.0 and anything may be missing.
 * Nothing here throws: a bad or missing value gives null and the caller picks a default.
 */
val JsonFormat = Json { ignoreUnknownKeys = true; isLenient = true }

fun parseJson(text: String?): JsonElement? =
    if (text.isNullOrBlank()) null else runCatching { JsonFormat.parseToJsonElement(text) }.getOrNull()

val JsonElement?.obj: JsonObject? get() = this as? JsonObject
val JsonElement?.arr: JsonArray? get() = this as? JsonArray

private val JsonElement?.prim: JsonPrimitive? get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }

fun JsonObject.num(key: String): Double? {
    val p = this[key].prim ?: return null
    return p.doubleOrNull ?: p.content.toDoubleOrNull()
}

fun JsonObject.int(key: String): Int? = num(key)?.takeIf { it.isFinite() }?.let { Math.round(it).toInt() }
fun JsonObject.long(key: String): Long? {
    val p = this[key].prim ?: return null
    return p.longOrNull ?: p.doubleOrNull?.takeIf { it.isFinite() }?.let { Math.round(it) }
}

fun JsonObject.str(key: String): String? = this[key].prim?.takeIf { it.isString }?.content
fun JsonObject.bool(key: String): Boolean? {
    val p = this[key].prim ?: return null
    return p.booleanOrNull ?: p.doubleOrNull?.let { it != 0.0 }
}

val JsonElement?.asString: String? get() = this.prim?.content
val JsonElement?.asDouble: Double? get() = this.prim?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }
val JsonElement?.asLong: Long? get() = this.prim?.let { it.longOrNull ?: it.doubleOrNull?.let(Math::round) }

/** Writes a double the way JavaScript would: 20.0 becomes 20, 22.5 stays 22.5. */
fun JsonObjectBuilder.putNum(key: String, v: Double) {
    if (v == Math.floor(v) && !v.isInfinite() && Math.abs(v) < 1e15) put(key, v.toLong()) else put(key, v)
}

fun jsNum(v: Double): JsonPrimitive =
    if (v == Math.floor(v) && !v.isInfinite() && Math.abs(v) < 1e15) JsonPrimitive(v.toLong()) else JsonPrimitive(v)
