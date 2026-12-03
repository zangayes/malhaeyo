package com.malhaeyo.korean.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A topic she created (or a starter topic). Practice categories = topics. */
data class Category(val id: String, val name: String, val created: Long = 0)

/** One thing to learn: a word, phrase or short sentence. */
data class Item(
    val id: String,
    val cat: String,
    /** Hangul. */
    val ko: String,
    /** Accepted English meanings; the first is shown. */
    val en: List<String>,
    /** Revised Romanization. */
    val rom: String = "",
    val note: String? = null,
    val example: String? = null,
    val exampleEn: String? = null,
    /** "word", "phrase" or "sentence". */
    val kind: String = "word",
    val created: Long = 0,
) {
    val meaning: String get() = en.first()
}

data class Deck(val categories: List<Category>, val items: List<Item>) {
    fun itemsOf(catId: String) = items.filter { it.cat == catId }
    fun category(id: String) = categories.firstOrNull { it.id == id }

    companion object {
        val EMPTY = Deck(emptyList(), emptyList())
    }
}

private var idCounter = 0

/** Unique, stable id (progress and stars are stored per id). */
fun newId(prefix: String): String {
    idCounter = (idCounter + 1) % 1000
    return prefix + java.lang.Long.toString(System.currentTimeMillis(), 36) + idCounter.toString(36)
}

/**
 * Her topics live in files/deck.json – created on the phone, so they must never get lost:
 * writes go to a temp file first, the previous version is kept as deck.json.bak, and the whole
 * files/ folder is part of Android's automatic backup (plus Export/Import in Settings).
 */
object DeckIO {
    private fun file(context: Context) = File(context.filesDir, "deck.json")
    private fun backup(context: Context) = File(context.filesDir, "deck.json.bak")

    /** The saved deck, or null on the very first start. */
    fun load(context: Context): Deck? {
        for (f in listOf(file(context), backup(context))) {
            if (!f.exists()) continue
            runCatching { return fromJson(JSONObject(f.readText(Charsets.UTF_8))) }
        }
        return null
    }

    @Synchronized
    fun save(context: Context, deck: Deck) {
        val f = file(context)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(toJson(deck).toString(), Charsets.UTF_8)
        if (f.exists()) f.copyTo(backup(context), overwrite = true)
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
    }

    fun starter(context: Context): Deck {
        val text = context.assets.open("starter.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return fromJson(JSONObject(text))
    }

    // ---------------------------------------------------------------- JSON

    fun toJson(deck: Deck): JSONObject = JSONObject()
        .put("format", "malhaeyo-deck")
        .put("version", 1)
        .put("categories", JSONArray().apply {
            deck.categories.forEach { c -> put(JSONObject().put("id", c.id).put("name", c.name).put("created", c.created)) }
        })
        .put("items", JSONArray().apply { deck.items.forEach { put(itemToJson(it)) } })

    fun itemToJson(i: Item): JSONObject = JSONObject().apply {
        put("id", i.id); put("cat", i.cat); put("ko", i.ko); put("en", JSONArray(i.en))
        if (i.rom.isNotBlank()) put("rom", i.rom)
        i.note?.let { put("note", it) }
        i.example?.let { put("example", it) }
        i.exampleEn?.let { put("exampleEn", it) }
        put("kind", i.kind)
        put("created", i.created)
    }

    fun fromJson(o: JSONObject): Deck {
        val cats = o.optJSONArray("categories") ?: JSONArray()
        val items = o.optJSONArray("items") ?: JSONArray()
        val categories = (0 until cats.length()).mapNotNull { idx ->
            val c = cats.optJSONObject(idx) ?: return@mapNotNull null
            val id = c.optString("id").ifBlank { return@mapNotNull null }
            Category(id, c.optString("name").ifBlank { "Topic" }, c.optLong("created"))
        }
        val catIds = categories.map { it.id }.toSet()
        val list = (0 until items.length()).mapNotNull { idx ->
            items.optJSONObject(idx)?.let { parseItem(it) }?.takeIf { it.cat in catIds }
        }
        return Deck(categories, list)
    }

    /** Lenient parsing (also used for AI output): returns null when Hangul or meaning is missing. */
    fun parseItem(o: JSONObject, idFallback: String? = null, catFallback: String? = null): Item? {
        val ko = o.optString("ko").trim()
        val en = when (val raw = o.opt("en")) {
            is JSONArray -> (0 until raw.length()).map { raw.optString(it).trim() }
            is String -> raw.split(';', '\n').map { it.trim() }
            else -> emptyList()
        }.filter { it.isNotEmpty() }.distinct()
        if (ko.isEmpty() || en.isEmpty() || !ko.any { it.isHangul() }) return null
        fun opt(k: String) = o.optString(k).trim().takeIf { it.isNotEmpty() && it != "null" }
        return Item(
            id = opt("id") ?: idFallback ?: return null,
            cat = opt("cat") ?: catFallback ?: return null,
            ko = ko,
            en = en,
            rom = opt("rom") ?: opt("romanization") ?: "",
            note = opt("note"),
            example = opt("example"),
            exampleEn = opt("exampleEn") ?: opt("example_en"),
            kind = opt("kind")?.lowercase()?.takeIf { it in setOf("word", "phrase", "sentence") } ?: "word",
            created = o.optLong("created"),
        )
    }
}

fun Char.isHangul(): Boolean = this in '\uAC00'..'\uD7A3' || this in '\u1100'..'\u11FF' || this in '\u3130'..'\u318F'
