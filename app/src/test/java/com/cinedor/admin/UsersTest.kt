package com.cinedor.admin

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.UserControls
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
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** The Users pages against a real Firestore (the emulator) with the real rules: USERS_EMULATOR=127.0.0.1:8081 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class UsersTest {
    private val c get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val host = System.getenv("USERS_EMULATOR")
    private val docs = "projects/cinedor-60aac/databases/(default)/documents"
    private var who = "xCbK5jp6PNf8UvTIE4mZYYLhpBj2"
    private val admin by lazy { UserAdmin({ jwt(who) }, { "admin@x.test" }, "http://$host/v1/") }
    private val now = System.currentTimeMillis()

    private fun b64(s: String) = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray())
    private fun jwt(uid: String): String { val t = System.currentTimeMillis() / 1000; return b64("""{"alg":"none","typ":"JWT"}""") + "." + b64("""{"sub":"$uid","user_id":"$uid","iat":$t,"exp":${t + 3600},"aud":"cinedor-60aac","iss":"https://securetoken.google.com/cinedor-60aac","firebase":{"sign_in_provider":"password"}}""") + "." }
    private fun commit(w: List<JSONObject>) { val r = http("http://$host/v1/$docs:commit", "POST", JSONObject().put("writes", JSONArray(w)).toString(), headers = mapOf("Authorization" to "Bearer owner")); assertEquals(r.body, 200, r.code) }
    private fun s(v: String) = JSONObject().put("stringValue", v); private fun n(v: Long) = JSONObject().put("integerValue", "$v"); private fun b(v: Boolean) = JSONObject().put("booleanValue", v)
    private fun t(ms: Long) = JSONObject().put("timestampValue", java.time.Instant.ofEpochMilli(ms / 1000 * 1000).toString())
    private fun doc(path: String, vararg f: Pair<String, JSONObject>) = JSONObject().put("update", JSONObject().put("name", "$docs/$path").put("fields", JSONObject().apply { f.forEach { put(it.first, it.second) } }))
    private fun user(id: String, name: String, no: String, day: Double, seen: Long, blocked: Boolean = false, google: Boolean = true) = listOf(
        doc("users/$id", "name" to s(name), "email" to s("$id@x.test"), "provider" to s(if (google) "google" else "email"), "number" to s(no), "photo" to s("none"), "createdAt" to n((now - day * DAY_MS).toLong()), "seenAt" to n(now - seen * 60_000), "blocked" to b(blocked),
            "devices" to JSONObject().put("mapValue", JSONObject().put("fields", JSONObject().apply { listOf("Galaxy A54" to seen, "Redmi Note 12" to 5000L).forEachIndexed { i, p -> put("k$i$id", JSONObject().put("mapValue", JSONObject().put("fields", JSONObject().put("n", s(p.first)).put("t", n(now - p.second * 60_000))))) } }))),
        doc("userIds/$no", "uid" to s(id)))
    private fun plan(id: String, plan: String, days: Long, ago: Long, code: String) = listOf(doc("premium/$id", "plan" to s(plan), "days" to n(days), "code" to s(code), "device" to s("d"), "account" to b(true), "start" to t(now - ago * DAY_MS)),
        doc("codes/$code", "plan" to s(plan), "days" to n(days), "used" to b(true), "usedBy" to s(id), "usedDevice" to s("d"), "usedAt" to t(now - ago * DAY_MS)))

    @Before fun begin() {
        Assume.assumeTrue(host != null)
        val h = URL("http://$host/emulator/v1/$docs").openConnection() as HttpURLConnection; h.requestMethod = "DELETE"; h.setRequestProperty("Authorization", "Bearer owner"); assertEquals(200, h.responseCode)
        UsersNav.at = UsersNav.At.ALL; UsersNav.user = null; UsersNav.picked.clear()
        commit(user("rahim", "Rahim Uddin", "482913", 40.0, 2) + user("nusrat", "Nusrat Jahan", "710255", 0.001, 6) + user("arif", "Arif Hossain", "336048", 3.0, 60, google = false) + user("sumaiya", "Sumaiya Akter", "908117", 6.0, 180) + user("jony", "Jony", "551362", 12.0, 3000, blocked = true) +
            plan("rahim", "promax", 30, 7, "CINE-RAHI-0001") + plan("sumaiya", "basic", 30, 28, "CINE-SUMA-0001") + plan("anon1", "pro", 30, 5, "CINE-ANON-0001") + plan("arif", "pro", 30, 90, "CINE-ARIF-0001") +
            listOf(doc("devices/dev1", "account" to s("rahim"), "country" to s("BD"), "countryName" to s("Bangladesh"), "brand" to s("Samsung"), "model" to s("A54"), "android" to s("14"), "appVersion" to s("1.0.137"), "lastSeen" to t(now)), doc("referrals/REF-0000AAAA", "owner" to s("dev1"), "count" to n(4))) +
            (1..15).flatMap { i -> user("p$i", "Person $i", "%06d".format(100000 + i), i * 1.2, 60L * i) })
    }
    private fun <T> run(f: suspend () -> T): T = runBlocking { f() }
    private fun fails(f: suspend () -> Unit): String = runCatching { run(f) }.exceptionOrNull()?.message ?: error("It should have failed")

    @Test fun listsTotalsAndSearch() {
        val st = run { admin.stats(c) }; assertEquals(20, st.total); assertEquals(1, st.today); assertEquals(19, st.google); assertEquals(20, st.perDay.size); assertEquals(st.perDay, run { admin.stats(c) }.perDay)
        assertEquals("nusrat", run { admin.newest() }.first().uid); assertEquals(listOf("jony"), run { admin.blocked() }.map { it.uid })
        val plans = run { admin.plans() }; assertEquals("Ended plans don't count", setOf("rahim", "sumaiya", "anon1"), plans.keys); assertEquals(23, plans["rahim"]!!.left); assertEquals(2, plans["sumaiya"]!!.left)
        for (q in listOf("482913", "CD 482 913", "cine-rahi-0001", "rahim@x.test", "Rahim", "rahim")) assertEquals(q, listOf("rahim"), run { admin.search(q) }.map { it.uid })
        val phone = run { admin.search("CINE-ANON-0001") }.single(); assertFalse(phone.account); assertTrue(run { admin.search("999999") }.isEmpty())
        val p = run { admin.page(run { admin.search("482913") }.first()) }
        assertEquals("Bangladesh", p.country); assertEquals("1.0.137", p.app); assertEquals(4, p.invited); assertEquals("promax", p.plan!!.plan); assertEquals(1, p.codes.size); assertEquals(2, p.user.phones.size)
        assertEquals("pro", run { admin.page(phone) }.plan!!.plan)
    }

    @Test fun everyRealPhoneIsCountedAndNoRobot() {
        // More than one page of one brand, so the pages break in the middle of it; robots in between.
        val brands = listOf("Samsung", "Samsung", "Samsung", "Xiaomi", "Robolectric", "realme", "", "Robolectric", "vivo")
        (1..1800).chunked(450).forEach { l -> commit(l.map { i -> val b = brands[i % brands.size]; doc("devices/ph$i", "country" to s("BD"), "brand" to s(b), "model" to s("M$i"), "appVersion" to s("1.0.${i % 64}"), "lastSeen" to t(now - i * 60_000L)) }) }
        val real = (1..1800).filter { brands[it % brands.size] != "Robolectric" }.map { "ph$it" } + "dev1"
        fun auth() = mapOf("Authorization" to "Bearer " + jwt(who))
        for (page in listOf(1000, 300, real.size)) {
            val l = RealPhones.all("http://$host/v1/$docs", ::auth, page) { assertEquals(it.body, 200, it.code) }
            assertEquals("None twice, none missing", real.sorted(), l.map { it.uid }.sorted()); assertTrue(l.none { it.brand == "Robolectric" })
            assertEquals("1.0.5", l.first { it.uid == "ph69" }.appVersion); assertTrue(l.all { it.firstSeen.isNotBlank() && it.lastSeen.isNotBlank() })
        }
        // The notification counts with the same question.
        val q = JSONObject().put("structuredAggregationQuery", JSONObject().put("structuredQuery", JSONObject().put("from", JSONArray().put(JSONObject().put("collectionId", "devices"))).put("where", RealPhones.only))
            .put("aggregations", JSONArray().put(JSONObject().put("alias", "n").put("count", JSONObject()))))
        val r = http("http://$host/v1/$docs:runAggregationQuery", "POST", q.toString(), headers = auth()); assertTrue(r.body, "\"${real.size}\"" in r.body)
        who = "stranger"; assertNotEquals(200, runCatching { RealPhones.all("http://$host/v1/$docs", ::auth) { if (it.code != 200) error("no") }; 200 }.getOrDefault(403))
    }

    @Test fun thePhonesPage() {
        fun iso(ms: Long) = java.time.Instant.ofEpochMilli(ms).toString()
        val h = 3600_000L; val r = java.util.Random(3)
        val lands = listOf("BD" to "Bangladesh", "BD" to "Bangladesh", "IN" to "India", "ID" to "Indonesia", "SA" to "Saudi Arabia"); val makes = listOf("Xiaomi" to "Redmi Note 12", "Samsung" to "SM-S928B", "Realme" to "RMX3710", "Vivo" to "V2206", "OPPO" to "CPH2387")
        val l = (1..3627).map { i -> val c = lands[r.nextInt(5)]; val m = makes[r.nextInt(5)]; DeviceInfo("u$i", c.first, c.second, m.first, m.second, "${11 + r.nextInt(5)}", "1.0.${listOf(64, 63, 60, 30)[r.nextInt(4)]}", iso(now - r.nextInt(500) * h), iso(now - (500 + r.nextInt(900)) * h)) }
        val kept = CloudAdmin::class.java.getDeclaredField("devicesCache").apply { isAccessible = true }
        kept.set(null, now to l)
        val a = org.robolectric.Robolectric.buildActivity(ComponentActivity::class.java).setup().get(); val store = AdminStore(c)
        a.setContent { androidx.compose.material3.MaterialTheme(androidx.compose.material3.darkColorScheme()) { androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Color.Black).padding(top = 12.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) { UsersSection(CloudAdmin(AdminAuth(store))) } } }
        wait(a) { nodes(a).any { "3627" in texts(it) } }; assertTrue(nodes(a).none { n -> texts(n).any { "Robolectric" in it } }); shot(a, "phones_new")
        kept.set(null, null); a.finish(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
    }

    @Test fun changeAndUndo() {
        val u = run { admin.search("482913") }.first(); fun page() = run { admin.page(u) }
        run { admin.controls(listOf("rahim"), "Ads off", "tune") { UserControls.set(it, "ads", false) } }
        assertEquals(false, UserControls.on(page().controls, "ads"))
        run { admin.controls(listOf("rahim"), "Shorts off", "tune") { UserControls.set(it, "s:shorts", false) } }
        val log = run { admin.history() }; assertEquals(listOf("Shorts off", "Ads off"), log.map { it.text })
        assertTrue("An older change waits for the newer one", "Undo this first" in fails { admin.undo(log[1], log) })
        run { admin.undo(log[0], log) }; assertEquals(false, UserControls.on(page().controls, "ads")); assertNull(UserControls.on(page().controls, "s:shorts"))
        val l2 = run { admin.history() }; run { admin.undo(l2[1], l2) }; assertEquals(0, page().controls.length())
        // the plan: more days, another plan, stop (its code too) and back
        run { admin.apply("+7", "plan", admin.addDays("rahim", page().plan, 7)) }; assertEquals(30, page().plan!!.left); assertEquals("promax", page().plan!!.plan)
        run { admin.apply("Basic", "plan", admin.planWrites("rahim", page().plan, "basic", 10)) }; assertEquals(10, page().plan!!.left); assertEquals("CINE-RAHI-0001", page().plan!!.code)
        run { admin.apply("stop", "plan", admin.planWrites("rahim", page().plan, "basic", 0)) }; assertFalse(page().plan!!.active); assertEquals(0, page().codes[0].days)
        run { admin.undo(admin.history()[0], admin.history()) }; assertEquals(10, page().plan!!.left); assertEquals(30, page().codes[0].days)
        val nusrat = run { admin.search("710255") }.first(); run { admin.apply("gift", "plan", admin.addDays("nusrat", null, 7)) }; assertEquals(7, run { admin.page(nusrat) }.plan!!.left)
        run { admin.undo(admin.history()[0], admin.history()) }; assertNull(run { admin.page(nusrat) }.plan)
        // two codes one after the other: the second one starts when the first one ends
        commit(plan("arif", "pro", 30, -7, "CINE-ARIF-0002")); val arif = run { admin.search("336048") }.first()
        fun a(): UserPlan = run { admin.page(arif) }.plan!!
        assertTrue(a().left in 37..38)
        run { admin.apply("less", "plan", admin.planWrites("arif", a(), "pro", 3)) }; assertEquals(3, a().left); run { admin.undo(admin.history()[0], admin.history()) }
        run { admin.apply("stop", "plan", admin.planWrites("arif", a(), "pro", 0)) }; assertFalse(a().active)
        // the number, block, phones, name
        assertTrue("already" in fails { admin.number(u, "710255") }); run { admin.number(u, "777777") }
        assertEquals("rahim", run { admin.search("777777") }.single().uid); assertTrue(run { admin.search("482913") }.isEmpty())
        run { admin.undo(admin.history()[0], admin.history()) }; assertEquals("rahim", run { admin.search("482913") }.single().uid); assertTrue(run { admin.search("777777") }.isEmpty())
        run { admin.block(u, 7, "Test") }; assertTrue(page().user.isBlocked()); run { admin.unblock(page().user) }; assertFalse(page().user.isBlocked())
        run { admin.signOut(u, page().user.phones[0]) }; assertEquals(listOf("Redmi Note 12"), page().user.phones.map { it.name }); run { admin.signOut(u, null) }; assertTrue(page().user.phones.isEmpty())
        run { admin.rename(u, "Rahim") }; run { admin.note(u, "bKash") }; assertEquals("Rahim", page().user.name); assertEquals("bKash", page().note)
    }

    @Test fun manyAndOnlyTheAdmin() {
        commit((1..150).flatMap { i -> user("z$i", "Z $i", "%06d".format(200000 + i), 50.0 + i, 9999) }); 
        val free = run { admin.crowd(UserAdmin.Crowd.FREE, emptyList()) }; assertEquals(168, free.size); assertTrue(free.none { it.uid == "rahim" || it.uid == "sumaiya" })
        assertEquals(3, run { admin.crowd(UserAdmin.Crowd.PREMIUM, emptyList()) }.size)
        run { admin.controls(free.map { it.uid }, "Many", "tune") { UserControls.set(it, "popups", false) } }
        assertEquals(false, UserControls.on(run { admin.page(free[100]) }.controls, "popups"))
        val log = run { admin.history() }; run { admin.undo(log[0], log) }; assertEquals(0, run { admin.page(free[100]) }.controls.length()); assertTrue(run { admin.history() }[0].undone)
        // a moderator who may see users can look, not change
        commit(listOf(doc("staff/mod", "active" to b(true), "perms" to JSONObject().put("arrayValue", JSONObject().put("values", JSONArray().put(s("users"))))))); who = "mod"
        assertTrue(run { admin.newest() }.isNotEmpty()); fails { admin.controls(listOf("rahim"), "x", "tune") { UserControls.set(it, "ads", false) } }
        who = "rahim"; fails { admin.newest() }; fails { admin.apply("x", "plan", admin.planWrites("rahim", null, "lifetime", 1)) }
    }

    /** Every page, tapped through. Pictures go to SCREENSHOT_DIR. */
    @Test fun pages() {
        run { admin.controls(listOf("rahim"), "Badges", "special") { UserAdmin.setSpecial(it, "badges", JSONArray(listOf("vip", "early"))); UserControls.set(it, "ads", false); UserControls.set(it, "popups", false, now + 7 * DAY_MS) } }
        val a = org.robolectric.Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val store = AdminStore(c); val auth = AdminAuth(store)
        a.setContent { androidx.compose.material3.MaterialTheme(androidx.compose.material3.darkColorScheme()) { Box(Modifier.fillMaxSize().background(Color.Black).padding(top = 12.dp)) { UsersScreen(admin, CloudAdmin(auth), store) } } }
        wait(a) { nodes(a).any { "Nusrat Jahan" in texts(it) } }; wait(a) { nodes(a).any { "20" in texts(it) } && nodes(a).any { texts(it).any { t -> "Free" in t } } }; shot(a, "users_a1")
        tap(a, "Ending soon"); wait(a) { nodes(a).any { n -> texts(n).any { "2 days left" in it } } }; shot(a, "users_a1b"); tap(a, "New"); wait(a) { tag(a, "user_rahim") != null || tag(a, "user_nusrat") != null }
        UsersNav.user = run { admin.search("482913") }.first(); UsersNav.at = UsersNav.At.ONE; wait(a) { nodes(a).any { "Bangladesh" in texts(it) } }; shot(a, "users_a2"); end(a); shot(a, "users_a2b")
        UsersNav.at = UsersNav.At.CONTROLS; idle(20); shot(a, "users_a3"); press(a, "voiceIntro_Off"); tap(a, "7 days"); press(a, "save"); wait(a) { run { admin.page(UsersNav.user!!) }.controls.optJSONObject("on")?.has("voiceIntro") == true }
        for (g in listOf("Video", "Pages", "Home", "Download")) { tap(a, g); shot(a, "users_a3_$g") }
        UsersNav.at = UsersNav.At.PREMIUM; idle(20); shot(a, "users_a4"); tap(a, "+7"); press(a, "save"); wait(a) { run { admin.page(UsersNav.user!!) }.plan!!.left == 30 }
        UsersNav.at = UsersNav.At.SPECIAL; idle(20); shot(a, "users_a5")
        for (id in listOf("badge", "card", "number", "welcome", "films", "price", "tester", "theme")) { press(a, "tile_$id"); idle(5) ; if (id == "price") shot(a, "users_a5b") }
        press(a, "tile_gift"); tap(a, "Send to Rahim Uddin"); wait(a) { run { admin.page(UsersNav.user!!) }.plan!!.left == 37 }; assertEquals("days", UserAdmin.special(run { admin.page(UsersNav.user!!) }.controls).getJSONObject("gift").getString("kind"))
        UsersNav.at = UsersNav.At.MANY; wait(a) { nodes(a).any { n -> "Undo" in texts(n) } }; shot(a, "users_a6"); press(a, "ads_Off"); end(a); shot(a, "users_a6b"); press(a, "many_go")
        wait(a) { allTexts().any { "Do this for 3 users?" in it } }
    }
    private fun wait(a: ComponentActivity, ok: () -> Boolean) { var i = 0; while (i++ < 300) { idle(3); draw(a); if (ok()) { idle(12); return } }; if (System.getenv("SCREENSHOT_DIR") != null) shot(a, "users_err"); fail("Never came. " + nodes(a).flatMap { texts(it) }) }
    /** Rows of a list are only laid out when the page is drawn. */
    private fun draw(a: ComponentActivity) { val v = a.window.decorView; v.draw(android.graphics.Canvas(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888))) }
    private fun idle(n: Int) = repeat(n) { Thread.sleep(12); org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)) }
    private fun roots(v: android.view.View): List<RootForTest> = (if (v is RootForTest) listOf(v) else emptyList()) + if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
    private fun nodes(a: ComponentActivity) = roots(a.window.decorView).flatMap { it.semanticsOwner.getAllSemanticsNodes(true) }
    /** Also in dialogs. */
    private fun allTexts(): List<String> = org.robolectric.shadows.ShadowDialog.getShownDialogs().filter { it.isShowing }.flatMap { d -> roots(d.window!!.decorView) }.flatMap { it.semanticsOwner.getAllSemanticsNodes(true) }.flatMap { texts(it) }
    private fun texts(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun has(a: ComponentActivity, t: String) = nodes(a).any { t in texts(it) && it.config.getOrNull(SemanticsActions.OnClick) != null }
    private fun tag(a: ComponentActivity, t: String) = nodes(a).firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    private fun press(a: ComponentActivity, t: String) { (tag(a, t) ?: error("No $t")).config[SemanticsActions.OnClick].action!!.invoke(); idle(8) }
    private fun tap(a: ComponentActivity, t: String) { nodes(a).first { t in texts(it) && it.config.getOrNull(SemanticsActions.OnClick) != null }.config[SemanticsActions.OnClick].action!!.invoke(); idle(8) }
    private fun end(a: ComponentActivity) { nodes(a).filter { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }.forEach { it.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, 100000f) }; idle(12) }
    private fun shot(a: ComponentActivity, n: String) { val dir = System.getenv("SCREENSHOT_DIR") ?: return; val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); File(dir, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
}
