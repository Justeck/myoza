package app.myoza.domain.compat

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.*

/**
 * Compatibility contract between Myoza versions (phone, watch, cloud backup, files, server). See docs/COMPATIBILITY.md.
 *
 * Rules in short: formats only ever grow (new optional fields, new enum values, new event types); nothing is renamed
 * or removed. Older versions read newer data leniently (unknown parts are skipped, never fatal), keep what they don't
 * understand when they write back, and never overwrite cloud data written by a newer version.
 */
object Compat {
    /**
     * Version of the data model shared between installs. Bump when a stored or synced format gains something an older
     * build would drop when writing it back: a new enum value, event type, top-level backup field or kv key family.
     * Never decrease. 1 = up to 0.5.0, 2 = 0.5.1 (cycle tracking data, compatibility layer).
     */
    const val DATA_VERSION = 2

    /** The backup schema itself. Only changes for a breaking change, which the rules above exist to avoid. */
    const val BACKUP_FORMAT_VERSION = 1

    /** Backups are "<product>-backup": also accept those written before the product was renamed. */
    fun isReadableBackup(format: String, formatVersion: Int): Boolean =
        formatVersion <= BACKUP_FORMAT_VERSION && (format == "myoza-backup" || Regex("[a-z]+-backup").matches(format))

    /** True when data written with [remoteDataVersion] may be overwritten by this build without losing anything. */
    fun canOverwrite(remoteDataVersion: Int): Boolean = remoteDataVersion <= DATA_VERSION
}

/**
 * Lenient decoding: tries the normal decoder first; if that fails, removes only the parts this build cannot represent
 * (unknown enum values, unknown polymorphic types such as a newer workout event) and decodes again. Unknown object keys
 * are already ignored by the Json configuration.
 */
fun <T> Json.decodeLenient(deserializer: DeserializationStrategy<T>, text: String): T = try {
    decodeFromString(deserializer, text)
} catch (first: IllegalArgumentException) { // SerializationException is an IllegalArgumentException
    val cleaned = Lenient.sanitize(parseToJsonElement(text), deserializer.descriptor, configuration.classDiscriminator) ?: throw first
    decodeFromJsonElement(deserializer, cleaned)
}

fun <T> Json.decodeLenient(deserializer: DeserializationStrategy<T>, element: JsonElement): T = try {
    decodeFromJsonElement(deserializer, element)
} catch (first: IllegalArgumentException) {
    val cleaned = Lenient.sanitize(element, deserializer.descriptor, configuration.classDiscriminator) ?: throw first
    decodeFromJsonElement(deserializer, cleaned)
}

/**
 * Encodes [value] while keeping keys from [previous] (the stored JSON) that this build does not know, at any depth of
 * nested objects. Known keys always come from [value], so a field this build cleared is not brought back.
 */
fun <T> Json.encodePreserving(serializer: KSerializer<T>, value: T, previous: String?): String {
    val fresh = encodeToJsonElement(serializer, value)
    val old = previous?.let { runCatching { parseToJsonElement(it) }.getOrNull() } ?: return fresh.toString()
    return Lenient.mergeUnknown(old, fresh, serializer.descriptor).toString()
}

@OptIn(ExperimentalSerializationApi::class)
object Lenient {
    /** Returns a copy of [el] this descriptor can decode, or null when [el] itself must be dropped. */
    fun sanitize(el: JsonElement, d: SerialDescriptor, discriminator: String = "type"): JsonElement? {
        if (el is JsonNull) return if (d.isNullable) el else null
        return when (d.kind) {
            SerialKind.ENUM -> {
                val name = (el as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
                if ((0 until d.elementsCount).any { d.getElementName(it) == name }) el else null
            }
            StructureKind.CLASS, StructureKind.OBJECT -> sanitizeObject(el, d, discriminator)
            StructureKind.LIST -> {
                val arr = el as? JsonArray ?: return el
                val item = d.getElementDescriptor(0)
                JsonArray(arr.mapNotNull { sanitize(it, item, discriminator) })
            }
            StructureKind.MAP -> {
                val obj = el as? JsonObject ?: return el
                val keyD = d.getElementDescriptor(0)
                val valueD = d.getElementDescriptor(1)
                JsonObject(obj.mapNotNull { (k, v) ->
                    if (keyD.kind == SerialKind.ENUM && sanitize(JsonPrimitive(k), keyD, discriminator) == null) return@mapNotNull null
                    sanitize(v, valueD, discriminator)?.let { k to it }
                }.toMap())
            }
            PolymorphicKind.SEALED -> {
                val obj = el as? JsonObject ?: return null
                val type = (obj[discriminator] as? JsonPrimitive)?.content ?: return null
                val subclasses = d.getElementDescriptor(1)
                val sub = (0 until subclasses.elementsCount).map { subclasses.getElementDescriptor(it) }.firstOrNull { it.serialName == type } ?: return null
                sanitizeObject(obj, sub, discriminator)
            }
            else -> el
        }
    }

    private fun sanitizeObject(el: JsonElement, d: SerialDescriptor, discriminator: String): JsonElement? {
        val obj = el as? JsonObject ?: return el
        val out = LinkedHashMap<String, JsonElement>()
        for ((k, v) in obj) {
            val i = d.getElementIndex(k)
            if (i == kotlinx.serialization.encoding.CompositeDecoder.UNKNOWN_NAME) { out[k] = v; continue }
            val child = d.getElementDescriptor(i)
            val clean = sanitize(v, child, discriminator)
            when {
                clean != null -> out[k] = clean
                d.isElementOptional(i) -> {} // falls back to the default
                child.isNullable -> out[k] = JsonNull
                else -> return null // a required value this build cannot represent: drop the whole object
            }
        }
        return JsonObject(out)
    }

    /** [fresh] plus every key of [old] that [d] does not know (recursively for nested objects). */
    fun mergeUnknown(old: JsonElement, fresh: JsonElement, d: SerialDescriptor): JsonElement {
        if (old !is JsonObject || fresh !is JsonObject) return fresh
        if (d.kind != StructureKind.CLASS && d.kind != StructureKind.OBJECT) return fresh
        val out = LinkedHashMap(fresh)
        for ((k, v) in old) {
            val i = d.getElementIndex(k)
            if (i == kotlinx.serialization.encoding.CompositeDecoder.UNKNOWN_NAME) { if (k !in out) out[k] = v; continue }
            val nv = out[k]
            if (nv is JsonObject && v is JsonObject) out[k] = mergeUnknown(v, nv, d.getElementDescriptor(i))
        }
        return JsonObject(out)
    }
}
