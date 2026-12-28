/**
 * Cinedor Admin Worker (Cloudflare Workers)
 *
 * Secure backend for the Cinedor admin panel:
 *   POST /send    -> sends an FCM push (text or poster) to every phone (topic "all")
 *   GET  /config  -> reads console/app-config.json from the app repo
 *   POST /config  -> saves console/app-config.json (popups, premium, maintenance...)
 *   GET  /health  -> "ok"
 *   GET  /p/<id>  -> a poster the admin uploaded (stored in Firestore posters/<id>), public
 *   /web/view, /web/seen, /web/stats -> website view counts and "added" dates, public (see below)
 *
 * Every request (except /health) needs "Authorization: Bearer <Firebase ID token>" and the
 * token's user id must equal ADMIN_UID. Secrets never leave the worker.
 *
 * Secrets (wrangler secret put ...):
 *   FCM_SERVICE_ACCOUNT  full JSON of the Firebase service-account private key
 *   GITHUB_TOKEN         fine-grained token with Contents: Read & Write on the app repo
 * Vars (wrangler.toml):
 *   ADMIN_UID, FIREBASE_PROJECT_ID, CONFIG_REPO, CONFIG_PATH, CONFIG_REFS, ALLOWED_ORIGIN
 */

const JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

// Built-in defaults, so the only thing to add in Cloudflare is the FCM_SERVICE_ACCOUNT secret.
const DEFAULTS = {
  ADMIN_UID: "xCbK5jp6PNf8UvTIE4mZYYLhpBj2",
  FIREBASE_PROJECT_ID: "cinedor-60aac",
  CONFIG_REPO: "bayzid-90/Cinedor",
  CONFIG_PATH: "console/app-config.json",
  CONFIG_REFS: "main,ccr-c4b9015d-7d590g",
};

let jwksCache = { keys: null, until: 0 };
let fcmTokenCache = { token: null, until: 0 };

function cors(env) {
  return {
    "Access-Control-Allow-Origin": env.ALLOWED_ORIGIN || "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    "Access-Control-Max-Age": "86400",
  };
}

function json(env, status, body) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", ...cors(env) },
  });
}

function b64urlToBytes(s) {
  s = s.replace(/-/g, "+").replace(/_/g, "/");
  while (s.length % 4) s += "=";
  const bin = atob(s);
  return Uint8Array.from(bin, (c) => c.charCodeAt(0));
}

function bytesToB64url(bytes) {
  let bin = "";
  const arr = new Uint8Array(bytes);
  for (let i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i]);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function strToB64url(s) {
  return bytesToB64url(new TextEncoder().encode(s));
}

async function googleJwks() {
  if (jwksCache.keys && Date.now() < jwksCache.until) return jwksCache.keys;
  const r = await fetch(JWKS_URL);
  if (!r.ok) throw new Error("Could not load Google signing keys");
  const data = await r.json();
  const maxAge = Number((r.headers.get("cache-control") || "").match(/max-age=(\d+)/)?.[1] || 3600);
  jwksCache = { keys: data.keys, until: Date.now() + maxAge * 1000 };
  return data.keys;
}

/** Verifies a Firebase Auth ID token and returns its claims. */
async function verifyIdToken(token, env) {
  const parts = (token || "").split(".");
  if (parts.length !== 3) throw new Error("Bad token");
  const header = JSON.parse(new TextDecoder().decode(b64urlToBytes(parts[0])));
  const claims = JSON.parse(new TextDecoder().decode(b64urlToBytes(parts[1])));
  if (header.alg !== "RS256") throw new Error("Bad token algorithm");
  const jwk = (await googleJwks()).find((k) => k.kid === header.kid);
  if (!jwk) throw new Error("Unknown signing key");
  const key = await crypto.subtle.importKey(
    "jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]
  );
  const ok = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5", key, b64urlToBytes(parts[2]),
    new TextEncoder().encode(parts[0] + "." + parts[1])
  );
  if (!ok) throw new Error("Invalid signature");
  const now = Math.floor(Date.now() / 1000);
  const pid = env.FIREBASE_PROJECT_ID;
  if (claims.aud !== pid) throw new Error("Wrong project");
  if (claims.iss !== `https://securetoken.google.com/${pid}`) throw new Error("Wrong issuer");
  if (!claims.exp || claims.exp < now) throw new Error("Session expired, log in again");
  if (claims.iat && claims.iat > now + 300) throw new Error("Token from the future");
  return claims;
}

async function requireAdmin(request, env, perm = "notify") {
  const auth = request.headers.get("Authorization") || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
  const claims = await verifyIdToken(token, env);
  if (claims.sub === env.ADMIN_UID) return claims;
  // Moderators: staff/{uid} must be active and have the permission
  const access = await fcmAccessToken(env);
  const r = await fetch(
    `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents/staff/${claims.sub}`,
    { headers: { Authorization: "Bearer " + access } }
  );
  if (r.ok) {
    const f = (await r.json()).fields || {};
    const active = f.active?.booleanValue === true;
    const perms = (f.perms?.arrayValue?.values || []).map((v) => v.stringValue);
    if (active && [].concat(perm).some((p) => perms.includes(p))) return claims;
  }
  throw new Error("This account is not allowed to do this (admin)");
}

/** OAuth access token for FCM, signed with the service-account private key. */
async function fcmAccessToken(env) {
  if (fcmTokenCache.token && Date.now() < fcmTokenCache.until) return fcmTokenCache.token;
  if (!env.FCM_SERVICE_ACCOUNT) throw new Error("FCM_SERVICE_ACCOUNT secret is not set");
  const sa = JSON.parse(env.FCM_SERVICE_ACCOUNT);
  const now = Math.floor(Date.now() / 1000);
  const header = strToB64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = strToB64url(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  }));
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey(
    "pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]
  );
  const sig = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(header + "." + payload)
  );
  const assertion = header + "." + payload + "." + bytesToB64url(sig);
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: "grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=" + assertion,
  });
  const data = await r.json();
  if (!r.ok) throw new Error("Google login failed: " + (data.error_description || data.error));
  fcmTokenCache = { token: data.access_token, until: Date.now() + (data.expires_in - 120) * 1000 };
  return data.access_token;
}

/** Permissions that change the app's settings (the same list as in firestore.rules). */
const SETTINGS_PERMS = [
  "popups", "ads", "titles", "waiting", "ultra", "links", "sections", "servers", "api",
  "quality", "tv", "music", "community", "brand",
];

/**
 * Silent message "the settings changed": phones that have the app open read them again.
 * It has a topic of its own, so app versions that don't know it never show anything.
 */
async function sendRefresh(env) {
  const token = await fcmAccessToken(env);
  const r = await fetch(
    `https://fcm.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/messages:send`,
    {
      method: "POST",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: {
          topic: "config",
          data: { type: "config", at: String(Date.now()) },
          android: { priority: "NORMAL", ttl: "300s", collapse_key: "config" },
        },
      }),
    }
  );
  const data = await r.json();
  if (!r.ok) throw new Error("FCM error: " + (data.error?.message || r.status));
  return data.name;
}

async function sendPush(body, env) {
  const title = String(body.title || "").trim();
  const text = String(body.body || "").trim();
  const image = String(body.image || "").trim();
  const link = String(body.link || "").trim();
  const topic = String(body.topic || "all").replace(/[^a-zA-Z0-9-_.~%]/g, "") || "all";
  if (!title) throw new Error("Title is required");
  if (image && !/^https:\/\//i.test(image)) throw new Error("Poster link must start with https://");

  const images = (Array.isArray(body.images) ? body.images : String(body.images || "").split(","))
    .map((u) => String(u).trim())
    .filter((u) => /^https:\/\//i.test(u))
    .slice(0, 10);
  // Data-only message: the Cinedor app draws the notification itself (poster on the right,
  // or three posters in a row that open into a grid of up to ten) and saves it in the 🔔 inbox.
  const message = {
    topic,
    data: { title, body: text, image, link, images: images.join(",") },
    android: { priority: "HIGH", ttl: "86400s" },
  };
  const token = await fcmAccessToken(env);
  const r = await fetch(
    `https://fcm.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/messages:send`,
    {
      method: "POST",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({ message }),
    }
  );
  const data = await r.json();
  if (!r.ok) throw new Error("FCM error: " + (data.error?.message || r.status));
  // Keep a copy for the app's 🔔 inbox (only messages sent to everyone).
  if (topic === "all") {
    try {
      await fetch(
        `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents/notifications`,
        {
          method: "POST",
          headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
          body: JSON.stringify({
            fields: {
              title: { stringValue: title },
              body: { stringValue: text },
              image: { stringValue: image || images[0] || "" },
              link: { stringValue: link },
              at: { timestampValue: new Date().toISOString() },
            },
          }),
        }
      );
    } catch (_) {}
  }
  return data.name;
}

function gh(env, url, init = {}) {
  if (!env.GITHUB_TOKEN) throw new Error("GITHUB_TOKEN secret is not set");
  return fetch(url, {
    ...init,
    headers: {
      Authorization: "Bearer " + env.GITHUB_TOKEN,
      Accept: "application/vnd.github+json",
      "User-Agent": "cinedor-admin-worker",
      ...(init.headers || {}),
    },
  });
}

/** Finds which branch holds the config the app reads (same order as the app). */
async function findConfig(env) {
  const refs = (env.CONFIG_REFS || "main").split(",").map((s) => s.trim()).filter(Boolean);
  for (const ref of refs) {
    const r = await gh(env, `https://api.github.com/repos/${env.CONFIG_REPO}/contents/${env.CONFIG_PATH}?ref=${encodeURIComponent(ref)}`);
    if (r.ok) {
      const data = await r.json();
      const bytes = Uint8Array.from(atob(data.content.replace(/\n/g, "")), (c) => c.charCodeAt(0));
      return { ref, sha: data.sha, text: new TextDecoder().decode(bytes) };
    }
  }
  throw new Error("Config file not found in " + refs.join(", "));
}

async function saveConfig(text, env) {
  JSON.parse(text); // must be valid JSON
  const cur = await findConfig(env);
  const bytes = new TextEncoder().encode(text);
  let bin = "";
  bytes.forEach((b) => (bin += String.fromCharCode(b)));
  const r = await gh(env, `https://api.github.com/repos/${env.CONFIG_REPO}/contents/${env.CONFIG_PATH}`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      message: "Update Cinedor settings from admin panel",
      content: btoa(bin),
      sha: cur.sha,
      branch: cur.ref,
    }),
  });
  if (!r.ok) throw new Error("GitHub save failed (" + r.status + ")");
  return cur.ref;
}

// ---------------- Cinedor Ai (movie finder for app users) ----------------
// Needs a Workers AI binding named "AI" (Worker > Settings > Bindings > Add > Workers AI).
// Any signed-in Cinedor app user (anonymous Firebase sign-in) may ask; no admin rights needed.
const AI_MODELS = ["@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/meta/llama-3.1-8b-instruct-fast"];
// Models that can look at a picture (a movie poster the user sends). Tried in this order.
const VISION_MODELS = ["@cf/meta/llama-4-scout-17b-16e-instruct", "@cf/google/gemma-3-12b-it", "@cf/meta/llama-3.2-11b-vision-instruct"];
const VISION_NOTE = `

The user's LAST message comes with a picture. It is either a movie / series / anime POSTER, or a SCENE
(a screenshot or photo of a frame from a film, series, anime or cartoon).
- Poster: read every word printed on it (title, tagline, names) and recognise the artwork and language.
- Scene: work out which title it is from everything visible EXCEPT identifying real people by their faces:
  the setting and location, sets, props, costumes, vehicles, creatures, VFX style, art or animation style,
  colour grading, on-screen text, subtitles, logos, watermarks, the language of any writing, and what is
  happening. Famous scenes, iconic props and animated characters can be named. Never name a real person
  from how their face looks; if text on screen names the actor or character you may use that.
Put the best match first, then close alternatives, and say in a few words why (for example "the red
train and snow look like Snowpiercer"). If the scene is too generic to tell, say so honestly, give your
best guesses, and ask for one more clue (language, year, genre, a line they remember).
Answer in the same JSON format as always.`;

const AI_SYSTEM = `You are "Cinedor Ai", the movie and TV finder inside the Cinedor streaming app.
People write in Bangla, Banglish or English. They may:
 1. name a title, actor or series ("gopal bhar cartoon", "new hindi action"),
 2. ask for recommendations ("ekta bhalo horror movie bolo"),
 3. TELL THE STORY / plot of something they watched but forgot the name of — sometimes long,
    messy, with wrong details ("ekta chele time travel kore, tar baba police, last e ...").

For a story (3): think like a film expert. Use every clue — what happens, characters, setting,
country/language, era, genre, actors, scenes, ending, roughly when they saw it — and identify the
REAL title(s) that match best. Give the single best match first, then other close matches
(different films with similar plots). Tolerate wrong or mixed-up details. Never answer
"I don't know" if any title fits reasonably; give your best guesses instead. If the story fits
many films, ask ONE short question in "reply" AND still list your best guesses.

Answer with ONLY a JSON object, no other text:
{"reply": "<one to three short friendly sentences in the SAME language and script the person used;
           for a story say which title you think it is and why in a few words>",
 "titles": ["<official title as on IMDb/streaming sites, add (year) when known>", ...],
 "keywords": ["<short search words: original-language title, series name or lead actor>", ...]}

Rules: up to 6 titles, most likely first; use the common English or original title spelling (for
Indian, Bangladeshi and Korean titles use the usual romanised name; for dubbed Hindi/Bangla
versions give the original title). keywords: up to 3.
Example: "ekta movie jekhane ekta chele ar meye body swap kore, japanese anime, comet pore"
-> {"reply":"Eta mone hoy Your Name (Kimi no Na wa) — body swap ar comet er golpo.","titles":["Your Name (2016)","Weathering with You (2019)"],"keywords":["Kimi no Na wa","Makoto Shinkai"]}
If the message is not about movies, series, anime, cartoons or sports, reply politely that you
only help find things to watch and give empty lists. Never invent links.`;

function parseAiJson(text) {
  const s = String(text || "");
  const a = s.indexOf("{"), b = s.lastIndexOf("}");
  if (a < 0 || b <= a) return null;
  try { return JSON.parse(s.slice(a, b + 1)); } catch (e) { return null; }
}

async function askCinedorAi(body, rawEnv) {
  if (!rawEnv.AI) throw new Error("Cinedor Ai is not set up yet (Workers AI binding \"AI\" missing)");
  const history = (Array.isArray(body.messages) ? body.messages : [])
    .slice(-8)
    .map((m) => ({ role: m.role === "assistant" ? "assistant" : "user", content: String(m.content || "").slice(0, 2500) }))
    .filter((m) => m.content.trim());
  if (!history.length) throw new Error("Empty message");
  let lastErr = null;
  const image = typeof body.image === "string" && body.image.startsWith("data:image/") && body.image.length < 6_000_000 ? body.image : "";
  if (image) {
    // Poster photo: the last user message gets the picture attached.
    const last = history.length - 1;
    const text = history[last].content;
    for (const model of VISION_MODELS) {
      try {
        const msgs = history.slice(0, last).concat([{
          role: "user",
          content: [
            { type: "text", text: text + " (Which movie / series is this picture from? It may be a poster or a scene. Answer in the JSON format.)" },
            { type: "image_url", image_url: { url: image } },
          ],
        }]);
        const out = await rawEnv.AI.run(model, {
          messages: [{ role: "system", content: AI_SYSTEM + VISION_NOTE }, ...msgs],
          max_tokens: 700,
          temperature: 0.2,
        });
        const t = typeof out === "string" ? out : (out && (out.response ?? out.result?.response ?? out.choices?.[0]?.message?.content)) || "";
        const parsed = (typeof t === "object" && t) ? t : parseAiJson(t);
        if (parsed && (parsed.reply || parsed.titles)) {
          return {
            reply: String(parsed.reply || "").slice(0, 700),
            titles: (Array.isArray(parsed.titles) ? parsed.titles : []).map(String).filter(Boolean).slice(0, 6),
            keywords: (Array.isArray(parsed.keywords) ? parsed.keywords : []).map(String).filter(Boolean).slice(0, 3),
          };
        }
        if (typeof t === "string" && t.trim()) return { reply: t.trim().slice(0, 700), titles: [], keywords: [] };
      } catch (e) { lastErr = e; }
    }
    throw new Error("Poster reading is not available right now" + (lastErr ? " (" + String(lastErr.message || lastErr).slice(0, 120) + ")" : ""));
  }
  for (const model of AI_MODELS) {
    try {
      const out = await rawEnv.AI.run(model, {
        messages: [{ role: "system", content: AI_SYSTEM }, ...history],
        max_tokens: 700,
        temperature: 0.2,
      });
      const text = typeof out === "string" ? out : (out && (out.response ?? out.result?.response)) || "";
      const parsed = (typeof text === "object" && text) ? text : parseAiJson(text);
      if (parsed && (parsed.reply || parsed.titles)) {
        return {
          reply: String(parsed.reply || "").slice(0, 700),
          titles: (Array.isArray(parsed.titles) ? parsed.titles : []).map(String).filter(Boolean).slice(0, 6),
          keywords: (Array.isArray(parsed.keywords) ? parsed.keywords : []).map(String).filter(Boolean).slice(0, 3),
        };
      }
      // Plain text instead of JSON: keep the answer, try the next model only if it named nothing.
      if (typeof text === "string" && text.trim() && model === AI_MODELS[AI_MODELS.length - 1]) {
        return { reply: text.trim().slice(0, 700), titles: [], keywords: [] };
      }
    } catch (e) { lastErr = e; }
  }
  throw lastErr || new Error("Cinedor Ai did not answer");
}

/** Posters made in the Admin app: the picture lives in Firestore (posters/<id>, field "data", base64 JPEG). */
async function servePoster(request, url, env) {
  const id = url.pathname.slice(3).replace(/\.(jpe?g|png|webp)$/i, "");
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(id)) return new Response("Bad poster id", { status: 400, headers: cors(env) });
  const cache = caches.default;
  const cacheKey = new Request(url.origin + "/p/" + id, { method: "GET" });
  const hit = await cache.match(cacheKey);
  if (hit) return hit;
  const r = await fetch(
    `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents/posters/${id}`
  );
  if (!r.ok) return new Response("Poster not found", { status: 404, headers: cors(env) });
  const doc = await r.json();
  const f = doc.fields || {};
  const b64 = f.data?.stringValue || "";
  if (!b64) return new Response("Poster not found", { status: 404, headers: cors(env) });
  const bin = atob(b64.replace(/\s/g, ""));
  const bytes = Uint8Array.from(bin, (c) => c.charCodeAt(0));
  const res = new Response(bytes, {
    headers: {
      "Content-Type": f.type?.stringValue || "image/jpeg",
      // Every upload gets a new id, so a poster never changes: cache it for a year.
      "Cache-Control": "public, max-age=31536000, immutable",
      ...cors(env),
    },
  });
  await cache.put(cacheKey, res.clone());
  return res;
}

// ------------------------------------------------------------------ website stats (public)
// The Cinedor website counts how many people start a video on it, and remembers when each title
// first showed up in its "new uploads" list. Both live in Firestore and are written only here,
// with the service account, so the Firestore rules stay closed.
//   POST /web/view  {k, name}   one view (one per visitor and title every 6 hours)
//   POST /web/seen  {keys:[...]} titles on the first page of new uploads
//   GET  /web/stats             {views:{key:n}, seen:{key:ms}, top:[...]} (cached 15 minutes)
const WEB_KEY = /^[a-z0-9ঀ-৿ ]{1,100}$/;
const fsBase = (env) => `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents`;
const webDocId = (k) => k.replace(/ /g, "-");
const quoteField = (k) => "`" + k.replace(/\\/g, "\\\\").replace(/`/g, "\\`") + "`";

async function fsCall(env, path, body, method = "POST") {
  const token = await fcmAccessToken(env);
  const r = await fetch(fsBase(env) + path, {
    method,
    headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
    body: body ? JSON.stringify(body) : undefined,
  });
  if (!r.ok && r.status !== 404) throw new Error("Firestore " + r.status);
  return r.status === 404 ? null : r.json();
}

/** True once per visitor and [key] within [seconds] (uses the edge cache as a small memory). */
async function firstTime(request, url, key, seconds) {
  const ip = request.headers.get("CF-Connecting-IP") || "";
  const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(ip + "|" + key));
  const id = bytesToB64url(new Uint8Array(hash)).slice(0, 32);
  const cacheKey = new Request(url.origin + "/__seen/" + id);
  if (await caches.default.match(cacheKey)) return false;
  await caches.default.put(cacheKey, new Response("1", { headers: { "Cache-Control": "public, max-age=" + seconds } }));
  return true;
}

async function webStats(env, url, fresh = false) {
  const cacheKey = new Request(url.origin + "/__webstats");
  if (!fresh) {
    const hit = await caches.default.match(cacheKey);
    if (hit) return hit.json();
  }
  const rows = await fsCall(env, ":runQuery", {
    structuredQuery: { from: [{ collectionId: "webViews" }], orderBy: [{ field: { fieldPath: "n" }, direction: "DESCENDING" }], limit: 400 },
  });
  const views = {};
  const top = [];
  for (const r of rows || []) {
    const f = r.document && r.document.fields;
    if (!f || !f.k) continue;
    const n = Number(f.n?.integerValue || 0);
    views[f.k.stringValue] = n;
    if (top.length < 30) top.push({ k: f.k.stringValue, name: f.name?.stringValue || f.k.stringValue, n });
  }
  const seenDoc = await fsCall(env, "/webMeta/seen", null, "GET");
  const seen = {};
  const m = seenDoc?.fields?.m?.mapValue?.fields || {};
  for (const k in m) seen[k] = Number(m[k].integerValue || 0);
  const out = { ok: true, views, seen, top, at: Date.now() };
  await caches.default.put(cacheKey, new Response(JSON.stringify(out), { headers: { "Cache-Control": "public, max-age=900" } }));
  return out;
}

async function webRoute(request, url, env) {
  if (url.pathname === "/web/stats" && request.method === "GET") {
    const out = await webStats(env, url);
    return new Response(JSON.stringify(out), { headers: { "Content-Type": "application/json", "Cache-Control": "public, max-age=300", ...cors(env) } });
  }
  const body = await request.json().catch(() => ({}));
  if (url.pathname === "/web/view" && request.method === "POST") {
    const k = String(body.k || "").trim();
    if (!WEB_KEY.test(k)) return json(env, 400, { ok: false, error: "Bad key" });
    if (!(await firstTime(request, url, "v:" + k, 6 * 3600))) return json(env, 200, { ok: true, counted: false });
    const name = String(body.name || "").slice(0, 120);
    await fsCall(env, ":commit", {
      writes: [{
        update: { name: `${fsBase(env).replace("https://firestore.googleapis.com/v1/", "")}/webViews/${webDocId(k)}`, fields: { k: { stringValue: k }, name: { stringValue: name } } },
        updateMask: { fieldPaths: ["k", "name"] },
        updateTransforms: [
          { fieldPath: "n", increment: { integerValue: "1" } },
          { fieldPath: "last", setToServerValue: "REQUEST_TIME" },
        ],
      }],
    });
    return json(env, 200, { ok: true, counted: true });
  }
  if (url.pathname === "/web/seen" && request.method === "POST") {
    const keys = [...new Set((Array.isArray(body.keys) ? body.keys : []).map((k) => String(k).trim()).filter((k) => WEB_KEY.test(k)))].slice(0, 60);
    if (!keys.length || !(await firstTime(request, url, "seen", 1800))) return json(env, 200, { ok: true, added: 0 });
    const stats = await webStats(env, url);
    const missing = keys.filter((k) => !(k in stats.seen));
    if (!missing.length) return json(env, 200, { ok: true, added: 0 });
    // The very first list only marks titles as known (0 = date unknown), so old titles don't all show "today".
    const first = Object.keys(stats.seen).length === 0;
    const now = String(first ? 0 : Date.now());
    const fields = {};
    for (const k of missing) fields[k] = { integerValue: now };
    const mask = missing.map((k) => "updateMask.fieldPaths=" + encodeURIComponent("m." + quoteField(k))).join("&");
    await fsCall(env, "/webMeta/seen?" + mask, { fields: { m: { mapValue: { fields } } } }, "PATCH");
    await webStats(env, url, true);
    return json(env, 200, { ok: true, added: missing.length });
  }
  return json(env, 404, { ok: false, error: "Not found" });
}

export default {
  async fetch(request, rawEnv) {
    const env = { ...DEFAULTS, ...rawEnv };
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { headers: cors(env) });
    if (url.pathname === "/health") return json(env, 200, { ok: true });
    if (url.pathname.startsWith("/p/") && request.method === "GET") return servePoster(request, url, env);
    if (url.pathname.startsWith("/web/")) {
      try {
        return await webRoute(request, url, env);
      } catch (e) {
        return json(env, 500, { ok: false, error: "Stats are not available right now" });
      }
    }
    if (url.pathname === "/ai" && request.method === "POST") {
      try {
        const auth = request.headers.get("Authorization") || "";
        await verifyIdToken(auth.replace(/^Bearer\s+/i, ""), env);
        const answer = await askCinedorAi(await request.json(), rawEnv);
        return json(env, 200, { ok: true, ...answer });
      } catch (e) {
        const msg = String(e?.message || e);
        const status = /token|signature|expired|issuer|project|signing key/i.test(msg) ? 401 : 400;
        return json(env, status, { ok: false, error: msg });
      }
    }
    try {
      const needs = { "/send": "notify", "/refresh": SETTINGS_PERMS }[url.pathname] || "popups";
      await requireAdmin(request, env, needs);
      if (url.pathname === "/refresh" && request.method === "POST") {
        return json(env, 200, { ok: true, id: await sendRefresh(env) });
      }
      if (url.pathname === "/send" && request.method === "POST") {
        const id = await sendPush(await request.json(), env);
        return json(env, 200, { ok: true, id });
      }
      if (url.pathname === "/config" && request.method === "GET") {
        const c = await findConfig(env);
        return json(env, 200, { ok: true, ref: c.ref, config: c.text });
      }
      if (url.pathname === "/config" && request.method === "POST") {
        const body = await request.json();
        const ref = await saveConfig(String(body.config || ""), env);
        return json(env, 200, { ok: true, ref });
      }
      return json(env, 404, { ok: false, error: "Not found" });
    } catch (e) {
      const msg = String(e?.message || e);
      const status = /admin|token|signature|expired|issuer|project|signing key/i.test(msg) ? 401 : 400;
      return json(env, status, { ok: false, error: msg });
    }
  },
};
