/**
 * StradaOS Pro — admin page for moving a Lifetime purchase to another car screen.
 *
 *   GET  /api/pro/admin              -> the admin page (HTML, no secrets inside)
 *   POST /api/pro/admin/api/lookup   -> { email }                      -> lock, purchase status (Whop), history
 *   POST /api/pro/admin/api/release  -> { email, note }                -> frees the lock (next screen to activate takes it)
 *   POST /api/pro/admin/api/bind     -> { email, device_id, note }     -> moves the lock straight to one screen ID
 *   POST /api/pro/admin/api/recent   -> {}                             -> last transfers of every customer
 *   POST /api/pro/admin/api/grant    -> { email, note }                -> approve an email by hand (activates without a Whop purchase)
 *   POST /api/pro/admin/api/revoke   -> { email, note }                -> remove that manual approval
 *   POST /api/pro/admin/api/grants   -> {}                             -> every manually approved email
 *
 * Manual approvals are stored as grant:<email> = { at, note } in PRO_KV (the note is also the key's metadata so the
 * list can be read in one call). Both workers treat such an email like a paid purchase.
 *
 * Every API call needs `Authorization: Bearer <ADMIN_SECRET>` (wrangler secret put ADMIN_SECRET, 24+ chars).
 * Without that secret the admin is switched off. 5 wrong secrets from one IP lock that IP out for 15 minutes.
 *
 * Note: a Pro token is verified offline on the screen, so the old screen keeps Pro after a transfer.
 * The page shows how many times a purchase was already moved so you can apply your own policy.
 */

const MAX_FAILS = 5;
const FAIL_WINDOW_S = 15 * 60;
const HISTORY_MAX = 30;
const RECENT_MAX = 50;

export async function handleAdmin(request, env, path, helpers) {
  if (path === "/admin" || path === "/admin/") {
    if (request.method !== "GET" && request.method !== "HEAD") return adminJson({ ok: false, error: "method" }, 405);
    return adminPage(request);
  }
  if (!path.startsWith("/admin/api/") || request.method !== "POST") {
    return adminJson({ ok: false, error: "not_found" }, 404);
  }
  if (!env.ADMIN_SECRET || env.ADMIN_SECRET.length < 24 || env.ADMIN_SECRET.includes("replace_with_")) {
    return adminJson({ ok: false, error: "admin_disabled" }, 503);
  }
  if (!env.PRO_KV) return adminJson({ ok: false, error: "kv_not_configured" }, 500);

  const auth = await checkAuth(request, env);
  if (auth) return auth;

  const body = (await safeBody(request)) || {};
  const action = path.slice("/admin/api/".length);

  if (action === "recent") {
    return adminJson({ ok: true, recent: (await env.PRO_KV.get("log:recent", "json")) || [] });
  }

  if (action === "grants") {
    return adminJson({ ok: true, grants: await listGrants(env) });
  }

  const email = helpers.normEmail(body.email);
  if (!email) return adminJson({ ok: false, error: "bad_email" }, 400);
  const note = String(body.note || "").trim().slice(0, 300);

  if (action === "lookup") {
    const [device, history, rl, tries, grant] = await Promise.all([
      env.PRO_KV.get(`dev:${email}`),
      env.PRO_KV.get(`log:${email}`, "json"),
      env.PRO_KV.get(`rl:${email}`),
      env.PRO_KV.get(`tries:${email}`),
      env.PRO_KV.get(`grant:${email}`, "json"),
    ]);
    let purchase;
    try {
      purchase = await helpers.checkPurchase(email, env);
    } catch (e) {
      purchase = { ok: false, error: "server" };
    }
    return adminJson({
      ok: true,
      email,
      device: device ? shownId(device) : null,
      purchase: purchase.ok ? "ok" : purchase.error || "unknown",
      otpWait: !!rl,
      otpTries: parseInt(tries || "0", 10),
      grant: grant || null,
      history: history || [],
    });
  }

  if (action === "grant" || action === "revoke") {
    if (action === "grant") {
      const value = { at: new Date().toISOString(), note };
      await env.PRO_KV.put(`grant:${email}`, JSON.stringify(value), { metadata: value });
      // let the customer ask for a code straight away
      await Promise.all([env.PRO_KV.delete(`rl:${email}`), env.PRO_KV.delete(`tries:${email}`)]);
    } else {
      await env.PRO_KV.delete(`grant:${email}`);
    }
    const entry = await addLog(env, { at: new Date().toISOString(), email, action, from: null, to: null, note });
    return adminJson({ ok: true, entry, grants: await listGrants(env) });
  }

  if (action === "release" || action === "bind") {
    let to = null;
    if (action === "bind") {
      to = normDeviceId(body.device_id);
      if (!to) return adminJson({ ok: false, error: "bad_device_id" }, 400);
    }
    const from = await env.PRO_KV.get(`dev:${email}`);
    if (to) await env.PRO_KV.put(`dev:${email}`, to);
    else await env.PRO_KV.delete(`dev:${email}`);
    // let the customer ask for a new code straight away
    await Promise.all([env.PRO_KV.delete(`rl:${email}`), env.PRO_KV.delete(`tries:${email}`)]);

    const entry = {
      at: new Date().toISOString(),
      email,
      action,
      from: from ? shownId(from) : null,
      to: to ? shownId(to) : null,
      note,
    };
    const history = await addLog(env, entry, true);
    return adminJson({ ok: true, entry, history });
  }

  return adminJson({ ok: false, error: "not_found" }, 404);
}

/** Appends to log:<email> and log:recent. Returns the entry, or the email's history when wantHistory is set. */
async function addLog(env, entry, wantHistory) {
  const history = ((await env.PRO_KV.get(`log:${entry.email}`, "json")) || []).concat(entry).slice(-HISTORY_MAX);
  const recent = [entry].concat((await env.PRO_KV.get("log:recent", "json")) || []).slice(0, RECENT_MAX);
  await Promise.all([
    env.PRO_KV.put(`log:${entry.email}`, JSON.stringify(history)),
    env.PRO_KV.put("log:recent", JSON.stringify(recent)),
  ]);
  return wantHistory ? history : entry;
}

/** Every manually approved email, newest first (reads the note from the key metadata, no extra reads). */
async function listGrants(env) {
  const out = [];
  let cursor;
  do {
    const page = await env.PRO_KV.list({ prefix: "grant:", cursor });
    for (const k of page.keys) {
      out.push({ email: k.name.slice("grant:".length), at: k.metadata?.at || null, note: k.metadata?.note || "" });
    }
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  return out.sort((a, b) => String(b.at || "").localeCompare(String(a.at || "")));
}

/** Returns an error Response when the caller is not allowed, or null when the secret is right. */
async function checkAuth(request, env) {
  const ip = request.headers.get("CF-Connecting-IP") || "local";
  const failKey = `adm:fail:${ip}`;
  const fails = parseInt((await env.PRO_KV.get(failKey)) || "0", 10);
  if (fails >= MAX_FAILS) return adminJson({ ok: false, error: "locked" }, 429);

  const given = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "");
  // compare digests so the time taken does not depend on the secret
  const [a, b] = await Promise.all([sha256Hex(given), sha256Hex(env.ADMIN_SECRET)]);
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  if (given && diff === 0) {
    if (fails) await env.PRO_KV.delete(failKey);
    return null;
  }
  await env.PRO_KV.put(failKey, String(fails + 1), { expirationTtl: FAIL_WINDOW_S });
  return adminJson({ ok: false, error: "unauthorized", left: Math.max(0, MAX_FAILS - fails - 1) }, 401);
}

/** Screen IDs are 8 Crockford base32 characters, shown in the app as XXXX-XXXX. */
function normDeviceId(s) {
  const id = String(s || "")
    .toUpperCase()
    .replace(/[^0-9A-Z]/g, "")
    .replace(/[IL]/g, "1")
    .replace(/O/g, "0");
  return /^[0-9A-HJKMNP-TV-Z]{8}$/.test(id) ? id : null;
}

function shownId(id) {
  return id.length === 8 ? `${id.slice(0, 4)}-${id.slice(4)}` : id;
}

async function sha256Hex(s) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(String(s || "")));
  return Array.from(new Uint8Array(d), (x) => x.toString(16).padStart(2, "0")).join("");
}

async function safeBody(req) {
  try {
    return await req.json();
  } catch {
    return null;
  }
}

const NO_STORE = {
  "Cache-Control": "no-store",
  "X-Robots-Tag": "noindex, nofollow",
  "X-Content-Type-Options": "nosniff",
  "Referrer-Policy": "no-referrer",
};

/** Admin JSON: no CORS headers, so other sites cannot read it. */
function adminJson(obj, status = 200) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { "Content-Type": "application/json; charset=UTF-8", ...NO_STORE },
  });
}

function adminPage(request) {
  return new Response(request.method === "HEAD" ? null : PAGE, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=UTF-8",
      ...NO_STORE,
      "X-Frame-Options": "DENY",
      "Content-Security-Policy":
        "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src data:; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
    },
  });
}

const PAGE = `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex, nofollow">
<title>StradaOS Pro · Admin</title>
<style>
  :root { --bg:#0f1115; --card:#171a20; --line:#2a2e37; --text:#f2f3f5; --soft:#a9aeb8; --muted:#7c818c; --accent:#fe3211; --ok:#2fbf71; --warn:#f2b33d; --bad:#ff5a5a; }
  * { box-sizing: border-box; }
  body { margin:0; background:var(--bg); color:var(--text); font:15px/1.5 system-ui,-apple-system,"Segoe UI",sans-serif; }
  main { max-width:760px; margin:0 auto; padding:32px 20px 60px; }
  h1 { font-size:1.35rem; margin:0 0 4px; }
  h2 { font-size:1rem; margin:0 0 12px; }
  p.lead { color:var(--soft); margin:0 0 24px; }
  .card { background:var(--card); border:1px solid var(--line); border-radius:14px; padding:18px; margin-bottom:16px; }
  label { display:block; font-size:.8rem; color:var(--soft); margin:0 0 6px; font-weight:600; }
  input { width:100%; padding:10px 12px; border-radius:9px; border:1px solid var(--line); background:#0c0e12; color:var(--text); font:inherit; }
  input:focus { outline:2px solid var(--accent); outline-offset:1px; border-color:transparent; }
  .row { display:flex; gap:10px; align-items:flex-end; flex-wrap:wrap; }
  .row > .grow { flex:1 1 240px; }
  button { padding:10px 16px; border-radius:9px; border:1px solid var(--line); background:#232731; color:var(--text); font:inherit; font-weight:600; cursor:pointer; }
  button:hover { border-color:var(--accent); }
  button.primary { background:var(--accent); border-color:var(--accent); color:#fff; }
  button.danger { border-color:#5a2a2a; color:#ffb3a8; }
  button:disabled { opacity:.5; cursor:default; }
  .msg { margin-top:10px; font-size:.9rem; min-height:1.2em; }
  .msg.bad { color:var(--bad); } .msg.ok { color:var(--ok); }
  dl { display:grid; grid-template-columns:150px 1fr; gap:8px 14px; margin:0 0 6px; }
  dt { color:var(--muted); } dd { margin:0; font-weight:600; }
  .mono { font-family:ui-monospace,Consolas,monospace; letter-spacing:.04em; }
  .pill { display:inline-block; padding:1px 9px; border-radius:99px; font-size:.8rem; font-weight:700; }
  .pill.ok { background:rgba(47,191,113,.15); color:var(--ok); }
  .pill.warn { background:rgba(242,179,61,.15); color:var(--warn); }
  .pill.bad { background:rgba(255,90,90,.15); color:var(--bad); }
  .actions { display:grid; grid-template-columns:1fr 1fr; gap:14px; margin-top:16px; }
  .actions .card { margin:0; background:#12151a; }
  .actions p { color:var(--soft); font-size:.86rem; margin:0 0 12px; }
  .note { margin-top:14px; }
  table { width:100%; border-collapse:collapse; font-size:.86rem; }
  th, td { text-align:left; padding:7px 6px; border-bottom:1px solid var(--line); vertical-align:top; }
  th { color:var(--muted); font-weight:600; }
  .empty { color:var(--muted); font-size:.9rem; }
  .hidden { display:none; }
  .warnbox { border:1px solid rgba(242,179,61,.35); background:rgba(242,179,61,.07); color:#f5d796; border-radius:10px; padding:10px 12px; font-size:.86rem; margin-top:14px; }
  .top { display:flex; justify-content:space-between; align-items:flex-start; gap:12px; }
  @media (max-width:640px) { .actions { grid-template-columns:1fr; } dl { grid-template-columns:1fr; gap:2px; } dd { margin-bottom:8px; } }
</style>
</head>
<body>
<main>
  <div class="top">
    <div>
      <h1>StradaOS Pro · Admin</h1>
      <p class="lead">Approve an email by hand so it can activate Pro, or move a purchase to a customer's new car screen.</p>
    </div>
    <button id="logout" class="hidden" type="button">Sign out</button>
  </div>

  <section id="login" class="card">
    <h2>Admin secret</h2>
    <div class="row">
      <div class="grow"><label for="secret">ADMIN_SECRET</label><input id="secret" type="password" autocomplete="current-password"></div>
      <button id="enter" class="primary" type="button">Unlock</button>
    </div>
    <div id="loginMsg" class="msg"></div>
  </section>

  <div id="app" class="hidden">
    <section class="card">
      <h2>Manual activation (no Whop purchase)</h2>
      <p class="lead" style="margin-bottom:14px">Approve a customer's email. They then open Settings → StradaOS Pro on their screen, enter this email and the 6-digit code sent to it, like a normal buyer. One screen per email.</p>
      <div class="row">
        <div class="grow"><label for="gEmail">Customer email</label><input id="gEmail" type="email" autocomplete="off" placeholder="customer@example.com"></div>
      </div>
      <div class="row" style="margin-top:10px">
        <div class="grow"><label for="gNote">Note (request email date, payment reference…)</label><input id="gNote" maxlength="300" placeholder="e.g. request by email 11 Dec, paid by bank transfer"></div>
        <button id="grant" class="primary" type="button">Approve email</button>
      </div>
      <div id="grantMsg" class="msg"></div>
      <h2 style="margin-top:18px">Approved emails</h2>
      <div id="grants"></div>
    </section>

    <section class="card">
      <h2>Find a purchase</h2>
      <div class="row">
        <div class="grow"><label for="email">Purchase email (the one used at checkout)</label><input id="email" type="email" autocomplete="off" placeholder="customer@example.com"></div>
        <button id="find" class="primary" type="button">Look up</button>
      </div>
      <div id="findMsg" class="msg"></div>
    </section>

    <section id="result" class="card hidden">
      <h2 id="rEmail"></h2>
      <dl>
        <dt>Purchase</dt><dd id="rPurchase"></dd>
        <dt>Manual approval</dt><dd id="rGrant"></dd>
        <dt>Locked to screen</dt><dd id="rDevice" class="mono"></dd>
        <dt>Times moved</dt><dd id="rMoves"></dd>
        <dt>OTP state</dt><dd id="rOtp"></dd>
      </dl>
      <div id="rWarn" class="warnbox hidden"></div>

      <div class="note"><label for="note">Note for the log (ticket, reason)</label><input id="note" maxlength="300" placeholder="e.g. new head unit, email of 12 Mar"></div>

      <div class="actions">
        <div class="card">
          <h2>Move to a screen ID</h2>
          <p>Ask the customer for the <b>ID of this screen</b> shown in the app's Pro activation dialog (XXXX-XXXX). Only that screen can activate.</p>
          <label for="devId">New screen ID</label>
          <input id="devId" class="mono" maxlength="9" placeholder="XXXX-XXXX" autocomplete="off">
          <div style="margin-top:10px"><button id="bind" class="primary" type="button">Move purchase</button></div>
        </div>
        <div class="card">
          <h2>Release the lock</h2>
          <p>Frees the purchase. The <b>next screen</b> that activates with this email (OTP to the buyer's inbox) takes it.</p>
          <button id="release" class="danger" type="button">Release lock</button>
        </div>
      </div>
      <div id="actMsg" class="msg"></div>

      <h2 style="margin-top:20px">History</h2>
      <div id="rHistory"></div>
    </section>

    <section class="card">
      <div class="top"><h2>Recent activity</h2><button id="reload" type="button">Refresh</button></div>
      <div id="recent"></div>
    </section>
  </div>
</main>
<script>
(function () {
  var $ = function (id) { return document.getElementById(id); };
  var KEY = "stradaos-admin-secret";
  var secret = sessionStorage.getItem(KEY) || "";
  var current = null;
  var ERR = {
    unauthorized: "Wrong secret.", locked: "Too many wrong secrets. This IP is locked for 15 minutes.",
    admin_disabled: "Admin is switched off: set ADMIN_SECRET (24+ characters) on the worker.",
    bad_email: "That is not a valid email.", bad_device_id: "Screen ID must be 8 characters, like ABCD-1234.",
    kv_not_configured: "PRO_KV is not bound to the worker.", network: "Network error.", server: "Server error."
  };
  var ACTION = { bind: "Moved", release: "Released", grant: "Approved by hand", revoke: "Approval removed" };
  var PURCHASE = { ok: ["ok", "Paid Lifetime purchase"], not_found: ["bad", "No purchase for this email"], inactive: ["warn", "Purchase refunded"], server: ["warn", "Whop API error or WHOP_API_KEY not set"] };

  function call(action, body) {
    return fetch("/api/pro/admin/api/" + action, {
      method: "POST",
      headers: { "Content-Type": "application/json", "Authorization": "Bearer " + secret },
      body: JSON.stringify(body || {})
    }).then(function (r) { return r.json().catch(function () { return { ok: false, error: "server" }; }); })
      .catch(function () { return { ok: false, error: "network" }; });
  }
  function errText(r) {
    var t = ERR[r.error] || ("Error: " + r.error);
    if (r.error === "unauthorized" && typeof r.left === "number") t += " " + r.left + " tries left.";
    return t;
  }
  function say(el, text, kind) { el.textContent = text || ""; el.className = "msg" + (kind ? " " + kind : ""); }
  function when(iso) { try { return new Date(iso).toLocaleString(); } catch (e) { return iso; } }
  function cell(tr, text, cls) { var td = document.createElement("td"); td.textContent = text == null ? "–" : text; if (cls) td.className = cls; tr.appendChild(td); }

  function table(el, rows, withEmail) {
    el.textContent = "";
    if (!rows.length) { var p = document.createElement("p"); p.className = "empty"; p.textContent = "Nothing yet."; el.appendChild(p); return; }
    var t = document.createElement("table"), h = document.createElement("tr");
    (withEmail ? ["When", "Email", "Action", "From", "To", "Note"] : ["When", "Action", "From", "To", "Note"]).forEach(function (x) { var th = document.createElement("th"); th.textContent = x; h.appendChild(th); });
    t.appendChild(h);
    rows.forEach(function (e) {
      var tr = document.createElement("tr");
      cell(tr, when(e.at));
      if (withEmail) cell(tr, e.email);
      cell(tr, ACTION[e.action] || e.action);
      var moved = e.action === "bind" || e.action === "release";
      cell(tr, moved ? e.from : null, "mono"); cell(tr, e.action === "bind" ? e.to : (e.action === "release" ? "(next screen)" : null), "mono"); cell(tr, e.note || "");
      t.appendChild(tr);
    });
    el.appendChild(t);
  }

  function show(r) {
    current = r.email;
    $("result").classList.remove("hidden");
    $("rEmail").textContent = r.email;
    var w = PURCHASE[r.purchase] || ["warn", r.purchase];
    $("rPurchase").textContent = ""; var pill = document.createElement("span"); pill.className = "pill " + w[0]; pill.textContent = w[1]; $("rPurchase").appendChild(pill);
    $("rGrant").textContent = r.grant ? "Yes, since " + when(r.grant.at) + (r.grant.note ? " (" + r.grant.note + ")" : "") : "No";
    $("rDevice").textContent = r.device || "Not locked (any screen can activate)";
    var moves = r.history.filter(function (e) { return e.action === "bind" || e.action === "release"; }).length;
    $("rMoves").textContent = moves ? moves + (moves === 1 ? " time" : " times") : "Never";
    $("rOtp").textContent = (r.otpWait ? "Code sent less than a minute ago. " : "") + (r.otpTries ? r.otpTries + " wrong code tries" : (r.otpWait ? "" : "Normal"));
    var warn = [];
    if (r.purchase !== "ok" && !r.grant) warn.push("This email has no purchase on Whop and is not approved by hand, so it cannot activate.");
    if (moves >= 2) warn.push("This purchase was already moved " + moves + " times. The old screens keep Pro offline, so check your transfer policy.");
    $("rWarn").textContent = warn.join(" ");
    $("rWarn").classList.toggle("hidden", !warn.length);
    table($("rHistory"), r.history.slice().reverse(), false);
  }

  function lookup() {
    var email = $("email").value.trim();
    if (!email) return;
    say($("findMsg"), "Looking up…"); say($("actMsg"), "");
    call("lookup", { email: email }).then(function (r) {
      if (!r.ok) { if (r.error === "unauthorized" || r.error === "locked") logout(errText(r)); else say($("findMsg"), errText(r), "bad"); return; }
      say($("findMsg"), ""); show(r);
    });
  }

  function act(action) {
    if (!current) return;
    var body = { email: current, note: $("note").value.trim() };
    var q;
    if (action === "bind") {
      body.device_id = $("devId").value.trim();
      if (!body.device_id) { say($("actMsg"), ERR.bad_device_id, "bad"); return; }
      q = "Move " + current + " to screen " + body.device_id.toUpperCase() + "?\\n\\nOnly that screen will be able to activate Pro with this email.";
    } else {
      q = "Release the lock for " + current + "?\\n\\nThe next screen that activates with this email will take the purchase.";
    }
    if (!confirm(q)) return;
    $("bind").disabled = $("release").disabled = true;
    call(action, body).then(function (r) {
      $("bind").disabled = $("release").disabled = false;
      if (!r.ok) { say($("actMsg"), errText(r), "bad"); return; }
      say($("actMsg"), action === "bind"
        ? "Done. Tell the customer to open Settings → StradaOS Pro on screen " + r.entry.to + " and activate with " + current + "."
        : "Done. Tell the customer to activate on the new screen with " + current + " (a 6-digit code goes to that inbox).", "ok");
      $("devId").value = ""; $("note").value = "";
      lookup(); recent();
    });
  }

  function recent() {
    call("recent").then(function (r) { if (r.ok) table($("recent"), r.recent, true); });
  }

  function grantsTable(list) {
    var el = $("grants");
    el.textContent = "";
    if (!list.length) { var p = document.createElement("p"); p.className = "empty"; p.textContent = "No emails approved by hand yet."; el.appendChild(p); return; }
    var t = document.createElement("table"), h = document.createElement("tr");
    ["Email", "Approved", "Note", ""].forEach(function (x) { var th = document.createElement("th"); th.textContent = x; h.appendChild(th); });
    t.appendChild(h);
    list.forEach(function (g) {
      var tr = document.createElement("tr");
      cell(tr, g.email); cell(tr, g.at ? when(g.at) : null); cell(tr, g.note || "");
      var td = document.createElement("td"), b = document.createElement("button");
      b.type = "button"; b.className = "danger"; b.textContent = "Remove";
      b.onclick = function () { revoke(g.email); };
      td.appendChild(b); tr.appendChild(td); t.appendChild(tr);
    });
    el.appendChild(t);
  }

  function grants() {
    call("grants").then(function (r) { if (r.ok) grantsTable(r.grants); });
  }

  function grant() {
    var email = $("gEmail").value.trim();
    if (!email) { say($("grantMsg"), ERR.bad_email, "bad"); return; }
    if (!confirm("Approve " + email + "?\\n\\nThis email will be able to activate StradaOS Pro on one screen without a Whop purchase.")) return;
    $("grant").disabled = true;
    call("grant", { email: email, note: $("gNote").value.trim() }).then(function (r) {
      $("grant").disabled = false;
      if (!r.ok) { say($("grantMsg"), errText(r), "bad"); return; }
      say($("grantMsg"), "Approved. Tell the customer to open Settings → StradaOS Pro on their screen and activate with " + r.entry.email + " (a 6-digit code goes to that inbox).", "ok");
      $("gEmail").value = ""; $("gNote").value = "";
      grantsTable(r.grants); recent();
      if (current === r.entry.email) lookup();
    });
  }

  function revoke(email) {
    if (!confirm("Remove the manual approval for " + email + "?\\n\\nIt can no longer activate a new screen. A screen that already activated keeps Pro (tokens are checked offline), but it stops getting updates.")) return;
    call("revoke", { email: email, note: "" }).then(function (r) {
      if (!r.ok) { say($("grantMsg"), errText(r), "bad"); return; }
      say($("grantMsg"), "Approval removed for " + email + ".", "ok");
      grantsTable(r.grants); recent();
      if (current === email) lookup();
    });
  }

  function enter() {
    secret = $("secret").value;
    say($("loginMsg"), "Checking…");
    call("recent").then(function (r) {
      if (!r.ok) { say($("loginMsg"), errText(r), "bad"); return; }
      sessionStorage.setItem(KEY, secret);
      $("secret").value = ""; say($("loginMsg"), "");
      $("login").classList.add("hidden"); $("app").classList.remove("hidden"); $("logout").classList.remove("hidden");
      table($("recent"), r.recent, true);
      grants();
      $("gEmail").focus();
    });
  }

  function logout(reason) {
    secret = ""; sessionStorage.removeItem(KEY); current = null;
    $("app").classList.add("hidden"); $("logout").classList.add("hidden"); $("result").classList.add("hidden");
    $("login").classList.remove("hidden"); say($("loginMsg"), reason || "", reason ? "bad" : "");
  }

  $("enter").onclick = enter;
  $("secret").onkeydown = function (e) { if (e.key === "Enter") enter(); };
  $("find").onclick = lookup;
  $("email").onkeydown = function (e) { if (e.key === "Enter") lookup(); };
  $("bind").onclick = function () { act("bind"); };
  $("release").onclick = function () { act("release"); };
  $("reload").onclick = function () { recent(); grants(); };
  $("grant").onclick = grant;
  $("gEmail").onkeydown = function (e) { if (e.key === "Enter") grant(); };
  $("logout").onclick = function () { logout(); };
  if (secret) { $("secret").value = secret; enter(); }
})();
</script>
</body>
</html>`;
