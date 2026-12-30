package com.cinedor.admin

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Firebase's free reads: how many documents each page really costs, on a real Firestore (the emulator) with the real rules. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReadsTest {
    private val host = System.getenv("USERS_EMULATOR")
    private val root = "projects/cinedor-60aac/databases/(default)/documents"
    private val dir get() = File(ApplicationProvider.getApplicationContext<android.content.Context>().noBackupFilesDir, "reads").apply { mkdirs() }
    private val now = System.currentTimeMillis()
    private var who = "xCbK5jp6PNf8UvTIE4mZYYLhpBj2"
    /** Every document an answer carried. */
    private val cost = CopyOnWriteArrayList<Int>()
    @Volatile private var down = false

    private fun b64(s: String) = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray())
    private fun jwt(): String { val t = now / 1000; return b64("""{"alg":"none","typ":"JWT"}""") + "." + b64("""{"sub":"$who","user_id":"$who","iat":$t,"exp":${t + 3600},"auth_time":$t,"aud":"cinedor-60aac","iss":"https://securetoken.google.com/cinedor-60aac","firebase":{"sign_in_provider":"password","identities":{}}}""") + "." }
    private fun s(v: String) = JSONObject().put("stringValue", v)
    private fun t(ms: Long) = JSONObject().put("timestampValue", java.time.Instant.ofEpochMilli(ms / 1000 * 1000).toString())
    private fun doc(path: String, vararg f: Pair<String, JSONObject>) = JSONObject().put("update", JSONObject().put("name", "$root/$path").put("fields", JSONObject().apply { f.forEach { put(it.first, it.second) } }))
    private fun commit(w: List<JSONObject>) = w.chunked(400).forEach { p -> assertEquals(200, http("http://$host/v1/$root:commit", "POST", JSONObject().put("writes", JSONArray(p)).toString(), headers = mapOf("Authorization" to "Bearer owner")).code) }
    private fun phone(i: Int, seen: Long, brand: String = "Xiaomi", version: String = "1.0.64") = doc("devices/ph$i", "country" to s("BD"), "brand" to s(brand), "model" to s("M$i"), "appVersion" to s(version), "lastSeen" to t(seen))
    private fun note(i: Int, at: Long) = doc("feedback/f$i", "uid" to s("u$i"), "message" to s("m$i"), "category" to s("Bug"), "status" to s("open"), "createdAt" to t(at))

    /** Stands between the app and Firestore and counts the documents that come back. */
    private fun counted(): String {
        val gate = ServerSocket(0)
        thread(isDaemon = true) {
            while (true) {
                val c = runCatching { gate.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { c.use { k ->
                    val input = k.getInputStream().buffered()
                    fun line(): String { val b = StringBuilder(); while (true) { val x = input.read(); if (x < 0 || x == 10) return b.toString().trimEnd('\r'); b.append(x.toChar()) } }
                    val (method, path) = line().split(" "); val h = generateSequence { line().ifEmpty { null } }.map { it.substringBefore(":").lowercase() to it.substringAfter(":").trim() }.toMap()
                    val body = ByteArray(h["content-length"]?.toInt() ?: 0).also { b -> var n = 0; while (n < b.size) n += input.read(b, n, b.size - n) }
                    val r = if (down) HttpResult(429, "{}") else if ("x-http-method-override" in h) patch(path, String(body), h["authorization"]!!) else http("http://$host$path", method, if (method == "POST") String(body) else null, headers = h.filterKeys { it == "authorization" })
                    cost += "\"createTime\"".toRegex().findAll(r.body).count()
                    val out = r.body.toByteArray(); k.getOutputStream().apply { write("HTTP/1.1 ${r.code} X\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(out); flush() }
                } } }
            }
        }
        return "http://127.0.0.1:${gate.localPort}/v1/$root"
    }
    /** The emulator doesn't know the header that the real one takes in place of PATCH. */
    private fun patch(path: String, body: String, auth: String) = java.net.http.HttpClient.newHttpClient().send(
        java.net.http.HttpRequest.newBuilder(java.net.URI("http://$host$path")).method("PATCH", java.net.http.HttpRequest.BodyPublishers.ofString(body)).header("Authorization", auth).build(),
        java.net.http.HttpResponse.BodyHandlers.ofString()).let { HttpResult(it.statusCode(), it.body()) }
    private fun cloud(at: String) = CloudAdmin({ jwt() }, dir, at)
    private fun <T> reads(n: IntRange, f: suspend () -> T): T { cost.clear(); val x = runBlocking { f() }; assertTrue("Cost ${cost.sum()}, expected $n", cost.sum() in n); return x }
    /** As if the app was closed and opened again, [hours] later. */
    private fun later(hours: Int) {
        CloudAdmin::class.java.getDeclaredField("devicesCache").apply { isAccessible = true }.set(null, null)
        dir.listFiles()!!.filter { it.name.endsWith(".json") }.forEach { f -> val o = JSONObject(f.readText()); f.writeText(o.put("at", o.getLong("at") - hours * 3600_000L).toString()) }
    }

    @Before fun begin() {
        Assume.assumeTrue(host != null)
        (URL("http://$host/emulator/v1/$root").openConnection() as HttpURLConnection).run { requestMethod = "DELETE"; setRequestProperty("Authorization", "Bearer owner"); assertEquals(200, responseCode) }
        dir.listFiles()!!.forEach { it.delete() }; CloudAdmin.forget(dir)
    }

    @Test fun phonesAreReadOnce() {
        commit((1..2500).map { phone(it, now - 86_400_000L - it * 60_000L) } + phone(9001, now, "Robolectric"))
        val c = cloud(counted())
        assertEquals(2500, reads(2500..2500) { c.devices() }.size)
        assertEquals(2500, reads(0..0) { c.devices() }.size); later(1); assertEquals("From the phone's own file", 2500, reads(0..0) { c.devices() }.size)
        // Reload: a new phone, one that updated, a robot. Nobody else is read.
        commit(listOf(phone(3000, now + 1000), phone(7, now + 1000, version = "1.0.65"), phone(9002, now + 1000, "Robolectric")))
        val l = reads(3..4) { c.devices(true) }
        assertEquals(2501, l.size); assertEquals("1.0.65", l.single { it.uid == "ph7" }.appVersion); assertTrue(l.single { it.uid == "ph3000" }.firstSeen.isNotBlank())
        later(13); assertEquals("By itself after half a day", 2501, reads(1..5) { c.devices() }.size)
        // Firebase says no: the last list still shows.
        down = true; assertEquals(2501, runBlocking { c.devices(true) }.size); down = false
        // More phones than one page since the last time.
        commit((4001..5300).map { phone(it, now + 2000) }); assertEquals(3801, reads(1300..1306) { c.devices(true) }.size)
        CloudAdmin.forget(dir); assertNull(Kept.phones(dir)); who = "stranger"; assertNotNull(runCatching { runBlocking { c.devices() } }.exceptionOrNull())
    }

    @Test fun onlyNewFeedbackIsRead() {
        commit((1..350).map { note(it, now - 86_400_000L - it * 60_000L) })
        val c = cloud(counted())
        val seen = reads(1..1) { c.newFeedback(null) }.single().createdAt
        assertTrue(reads(0..0) { c.newFeedback(seen) }.isEmpty())
        assertEquals(300, reads(300..300) { c.feedback() }.size); assertEquals(300, reads(0..0) { c.feedback() }.size)
        commit(listOf(note(900, now)))
        assertEquals("f900", reads(1..1) { c.newFeedback(seen) }.single().id)
        val l = reads(1..1) { c.feedback() }; assertEquals("f900", l.first().id); assertEquals(300, l.size)
        // An answer and a delete show at once, without reading all again.
        reads(0..1) { c.setStatus("f900", true, "Done") }; reads(0..0) { c.delete("f1") }
        val m = reads(0..0) { c.feedback() }; assertEquals("Done", m.first().reply); assertTrue(m.first().isFixed); assertTrue(m.none { it.id == "f1" })
        // Another moderator's answers come with the whole list, every 6 hours.
        commit(listOf(doc("feedback/f900", "message" to s("m900"), "status" to s("open"), "createdAt" to t(now)))); later(7)
        assertFalse(reads(300..300) { c.feedback() }.first().isFixed)
    }

    @Test fun onlyThreeNotificationsStay() {
        fun left(): List<String> {
            val out = ArrayList<String>(); var next = ""
            do {
                val o = JSONObject(http("http://$host/v1/$root/notifications?pageSize=300&pageToken=$next", headers = mapOf("Authorization" to "Bearer owner")).body)
                o.optJSONArray("documents")?.let { a -> (0 until a.length()).forEach { out += a.getJSONObject(it).getString("name").substringAfterLast('/') } }
                next = o.optString("nextPageToken")
            } while (next.isNotBlank())
            return out.sorted()
        }
        commit((1..640).map { doc("notifications/n$it", "title" to s("t$it"), "at" to t(now - it * 60_000L)) })
        val c = cloud(counted())
        who = "stranger"; runBlocking { c.tidyNotices() }; assertEquals("Nobody else may delete", 640, left().size)
        // Whoever may send notifications may tidy up as well.
        commit(listOf(doc("staff/mod", "active" to JSONObject().put("booleanValue", true), "perms" to JSONObject().put("arrayValue", JSONObject().put("values", JSONArray().put(s("notify"))))))); who = "mod"
        assertEquals(637, runBlocking { c.tidyNotices() }); assertEquals(listOf("n1", "n2", "n3"), left())
        assertEquals(0, reads(0..0) { c.tidyNotices() })
        commit(listOf(doc("notifications/new", "title" to s("new"), "at" to t(now)))); assertEquals(1, runBlocking { c.tidyNotices() }); assertEquals(listOf("n1", "n2", "new"), left())
    }
}
