package com.cinedor.admin

import android.content.Context
import com.example.data.model.MediaItem
import com.example.data.remote.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The whole list as it is saved: what shows, and what was taken out by hand and stays out. */
class UltraDoc(val list: List<Ultra.Entry>, val out: List<Ultra.Entry>) {
    fun has(m: MediaItem) = list.any { Ultra.same(it.item, m) }
    fun isOut(m: MediaItem) = out.any { Ultra.same(it.item, m) }
    fun json(): String = JSONObject().put("list", JSONArray(list.map(Ultra::write))).put("out", JSONArray(out.map(Ultra::write))).toString()
    companion object {
        fun of(text: String?): UltraDoc = text?.ifBlank { null }?.let { JSONObject(it) }.let { UltraDoc(Ultra.readList(it?.optJSONArray("list")), Ultra.readList(it?.optJSONArray("out"))) }
    }
}

/**
 * Keeps "Cinedor Ultra": looks into the servers' new titles, and little by little into their old ones, for a
 * 2K or 4K video, and puts those that have one in the list the phones read.
 *
 * What was looked at is remembered on this phone, so no title is asked for twice. A new title without a sharp
 * video is asked again after 1, 3 and 7 days: the 4K file often comes later.
 */
internal class UltraAdmin(
    private val dir: File, private val desk: WaitAdmin,
    private val loadDoc: suspend () -> String?, private val saveDoc: suspend (String) -> Unit,
    private val now: () -> Long = System::currentTimeMillis
) {
    constructor(context: Context, desk: WaitAdmin, repo: ConfigRepo) : this(context.filesDir, desk, { repo.loadExtra(Ultra.DOC) }, { repo.saveExtra(Ultra.DOC, it) })

    // ---------- The list ----------

    suspend fun doc(): UltraDoc = UltraDoc.of(loadDoc())

    /** Changes the newest list, then tells the phones about it through the settings. */
    suspend fun change(cs: ConfigState?, edit: (UltraDoc) -> UltraDoc): UltraDoc = gate.withLock {
        val old = doc()
        val d = edit(old).let { e ->
            val sorted = e.list.sortedByDescending { it.at }
            // Too many: the oldest go, never the ones put in by hand.
            val keep = if (sorted.size <= Ultra.MAX) sorted else (sorted.filter { it.mine } + sorted.filter { !it.mine }).take(Ultra.MAX).sortedByDescending { it.at }
            UltraDoc(keep, e.out.take(300))
        }
        saveDoc(d.json())
        desk.change(cs) { c -> box(c).put("at", now()).put("top", JSONArray(d.list.take(Ultra.TOP).map(Ultra::write))) }
        d
    }

    suspend fun switch(cs: ConfigState?, on: Boolean) = desk.change(cs) { box(it).put("on", on) }

    suspend fun add(cs: ConfigState?, e: Ultra.Entry) = change(cs) { d -> UltraDoc(listOf(e) + d.list.filter { !Ultra.same(it.item, e.item) }, d.out.filter { !Ultra.same(it.item, e.item) }) }
    suspend fun takeOut(cs: ConfigState?, e: Ultra.Entry) = change(cs) { d -> UltraDoc(d.list.filter { !Ultra.same(it.item, e.item) }, listOf(e) + d.out.filter { !Ultra.same(it.item, e.item) }) }

    /** Puts found titles in, without touching what was decided by hand. */
    private fun merge(d: UltraDoc, found: List<Ultra.Entry>): UltraDoc {
        val list = d.list.toMutableList()
        for (e in found) {
            if (d.isOut(e.item)) continue
            val i = list.indexOfFirst { Ultra.same(it.item, e.item) }
            if (i < 0) list += e else list[i] = Ultra.Entry(e.item, e.quality, list[i].at, list[i].mine)
        }
        return UltraDoc(list, d.out)
    }

    // ---------- Looking ----------

    /** null = nobody answered; 0 = nothing sharper than 1080p. */
    class Look(val quality: Int, val best: Int, val servers: List<Int>, val item: MediaItem)

    /** Looks into one title ([same] = its copies). Only servers that are switched on for the viewers count. */
    suspend fun look(config: JSONObject?, same: List<MediaItem>): Look? {
        val i = withTimeoutOrNull(45_000L) { runCatching { WaitSource.now.look(same) }.onFailure { if (it is CancellationException) throw it }.getOrNull() } ?: return null
        if ("Adult" in i.genres) return Look(0, 0, emptyList(), same.first())
        val on = i.servers.filter { QualityPlans.serverOn(config, it.server) && it.qualities.isNotEmpty() }
        if (on.isEmpty()) return null
        val sharp = on.filter { it.sharp >= 1440 }
        val q = sharp.maxOfOrNull { it.sharp } ?: 0
        val from = sharp.filter { it.sharp == q }.map { it.server }
        val copies = same.sortedWith(compareBy({ TitleVersions.serverOf(it) !in from }, { TitleVersions.languageOf(it) != "Original" }, { it.posterUrl.isBlank() }))
        val face = copies.first()
        // Without a genre of its own the title takes the ones its page gives.
        val item = face.copy(posterUrl = face.posterUrl.ifBlank { same.firstNotNullOfOrNull { m -> m.posterUrl.takeIf { it.isNotBlank() } }.orEmpty() }, genres = face.genres.ifEmpty { i.genres }, rating = face.rating.ifBlank { i.rating })
        return Look(if (item.posterUrl.isBlank()) 0 else q, on.maxOf { s -> s.qualities.maxOf { QualityPlan.valueOf(it) } }, from.ifEmpty { on.map { it.server } }, item)
    }

    /** What this phone remembers: titles that were looked at, those to ask again, and how far the old ones got. */
    private inner class Memory {
        private val f = File(dir, "ultra_seen.json")
        private val o = runCatching { JSONObject(f.readText()) }.getOrDefault(JSONObject())
        val seen = LinkedHashSet<String>().apply { o.optString("seen").split(',').filterTo(this) { it.isNotBlank() } }
        val later = o.optJSONObject("later") ?: JSONObject()
        val pages = o.optJSONObject("pages") ?: JSONObject()
        var turn = o.optInt("turn")
        fun save() {
            val s = if (seen.size > 40_000) seen.toList().takeLast(40_000) else seen
            runCatching { f.writeText(JSONObject().put("seen", s.joinToString(",")).put("later", later).put("pages", pages).put("turn", turn).toString()) }
        }
    }

    private fun hash(m: MediaItem) = (Waiting.key(m) + (if ("|s" in Waiting.key(m)) "" else m.year.take(4))).hashCode().toString(36)

    class Progress(val looked: Int, val found: Int)

    /**
     * One round: titles whose time has come again, the new ones in [newest], then old ones, [most] in all.
     * What was found is saved at the end (and every 12 titles), so a stopped round loses nothing.
     */
    suspend fun round(config: JSONObject?, newest: Map<Int, List<MediaItem>>, most: Int, millis: Long, cs: ConfigState? = null, onStep: (Progress) -> Unit = {}): Progress = withContext(Dispatchers.IO) {
        if (!work.tryLock()) return@withContext Progress(0, 0)
        try {
            val end = now() + millis
            val mem = Memory()
            val doc = doc()
            class Job(val copies: List<MediaItem>, val fresh: Boolean, val tries: Int)
            val jobs = ArrayList<Job>()
            val taken = HashSet<String>()
            fun take(items: List<MediaItem>, fresh: Boolean) {
                val left = items.filter { it.title.isNotBlank() && !Waiting.isAdult(it) }.toMutableList()
                while (left.isNotEmpty() && jobs.size < most) {
                    val m = left.first(); val same = left.filter { Ultra.same(it, m) }; left.removeAll(same)
                    val h = hash(m)
                    if (h in mem.seen || mem.later.has(h) || !taken.add(h) || doc.isOut(m)) continue
                    if (doc.has(m)) { mem.seen += h; continue }
                    jobs += Job(same, fresh, 0)
                }
            }
            mem.later.keys().asSequence().toList().forEach { h ->
                val l = mem.later.getJSONObject(h)
                if (jobs.size < most / 2 && l.optLong("at") <= now()) Ultra.read(l.getJSONObject("e"))?.let { taken += h; jobs += Job(listOf(it.item), l.optBoolean("new"), l.optInt("n")) } ?: mem.later.remove(h)
            }
            take(newest.values.flatten(), true)
            // Old titles, one page of one server after the other.
            var empty = 0
            while (jobs.size < most && empty < OLD_FROM.size && now() < end) {
                val n = OLD_FROM[mem.turn % OLD_FROM.size]; mem.turn = (mem.turn + 1) % OLD_FROM.size
                val p = mem.pages.optInt("$n", 1)
                if (mem.pages.optLong("rest$n") > now() || !QualityPlans.serverOn(config, n)) { empty++; continue }
                val got = runCatching { WaitSource.now.page(config, n, p) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                val before = jobs.size
                // null = no answer now: the same page next time.
                if (got == null) { empty++; continue }
                if (got.isEmpty()) {
                    // The end, or a server that is down: soon again, and after four times only once a week.
                    val k = mem.pages.optInt("none$n") + 1
                    mem.pages.put("none$n", k).put("rest$n", now() + if (k < 4) 3_600_000L else 7 * DAY_MS)
                    empty++; continue
                }
                mem.pages.put("none$n", 0)
                take(got, false)
                // A page that didn't fit whole is read again; what was looked at is skipped then.
                if (jobs.size < most) mem.pages.put("$n", p + 1)
                if (jobs.size > before) empty = 0
            }

            var looked = 0; var count = 0
            val found = ArrayList<Ultra.Entry>()
            suspend fun keep() { if (found.isNotEmpty()) { val l = found.toList(); change(cs) { merge(it, l) }; count += l.size; found.clear() }; mem.save() }
            for (some in jobs.chunked(3)) {
                // No time left: the rest is asked first the next time.
                if (now() >= end) {
                    jobs.drop(looked).forEach { j -> val m = j.copies.first(); if (mem.later.length() < 600) mem.later.put(hash(m), JSONObject().put("at", now()).put("n", j.tries).put("new", j.fresh).put("e", Ultra.write(Ultra.Entry(m, 1440, 0)))) }
                    break
                }
                val answers = coroutineScope { some.map { j -> async { j to look(config, j.copies) } }.awaitAll() }
                for ((j, a) in answers) {
                    val m = j.copies.first(); val h = hash(m); looked++
                    mem.later.remove(h)
                    if (a != null && a.quality >= 1440) {
                        mem.seen += h
                        found += Ultra.Entry(a.item, a.quality, if (j.fresh) now() else placeOf(a.item))
                        continue
                    }
                    val wait = if (a == null || j.fresh) listOf(1, 3, 7).getOrNull(j.tries) else null
                    if (wait == null) mem.seen += h
                    else if (mem.later.length() < 600) mem.later.put(h, JSONObject().put("at", now() + wait * DAY_MS).put("n", j.tries + 1).put("new", j.fresh).put("e", Ultra.write(Ultra.Entry(m, 1440, 0))))
                }
                onStep(Progress(looked, count + found.size))
                if (looked % 12 == 0) keep()
            }
            keep()
            Progress(looked, count)
        } finally { work.unlock() }
    }

    /** Where an old title stands in the list: when it was put up, else when it came out. */
    private fun placeOf(m: MediaItem): Long {
        val day = AddedTime.parseDay(m.releaseDate)
        val year = (m.year.take(4).toIntOrNull() ?: 1970).coerceIn(1970, 2100)
        return (if (m.addedAt > 0) m.addedAt else if (day > 0) day else java.util.GregorianCalendar(year, 0, 1).timeInMillis).coerceIn(0L, now() - DAY_MS)
    }

    companion object {
        /** Servers whose old titles are read, the ones that carry 2K and 4K files first. */
        val OLD_FROM = listOf(2, 4, 6, 3, 7, 5, 1)
        private val gate = Mutex()
        private val work = Mutex()
        const val DAY_MS = 24 * 3_600_000L
        fun box(c: JSONObject): JSONObject = c.optJSONObject("ultra") ?: JSONObject().also { c.put("ultra", it) }
        /** On unless it was switched off. */
        fun on(c: JSONObject?): Boolean = c?.optJSONObject("ultra")?.optBoolean("on", true) ?: true
    }
}
