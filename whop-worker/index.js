/**
 * StradaOS Pro — Cloudflare Worker (stradaos.com/api/pro/*)
 *
 * Handles:
 *  1. POST /api/pro/send-otp   -> Checks Whop API for active/lifetime purchase by email, checks device lock, emails 6-digit OTP via Resend
 *  2. POST /api/pro/verify-otp -> Verifies 6-digit OTP, locks purchase to device_id in KV, returns RSA-2048 signed Lifetime offline token
 *  3. POST /api/pro/activate   -> Retired (410). It bound a purchase to a device with only the email, no OTP.
 *  4. GET  /api/pro/latest     -> Authenticated Pro OTA metadata (optional R2/KV)
 *  5. GET  /api/pro/admin      -> Admin page to move a purchase to another screen (see admin.js)
 *
 * Required Secrets / Vars (wrangler secret put ...):
 *  - WHOP_API_KEY       : Whop Business API Key (with member/membership read permissions)
 *  - WHOP_PRODUCT_ID    : Optional comma-separated Whop Product ID(s) (prod_xxx). Leave empty to accept any active product in your Whop company.
 *  - RESEND_API_KEY     : Resend.com API key for sending OTP emails
 *  - OTP_FROM_EMAIL     : Sender address, e.g. "StradaOS <noreply@stradaos.com>"
 *  - OTP_HMAC_SECRET    : Random 64-char hex secret for stateless HMAC OTP challenge verification.
 *                        Required: without it (or shorter than 32 chars) send-otp / verify-otp answer "server".
 *  - PRO_PRIVATE_KEY    : PKCS#8 PEM RSA-2048 Private Key matching Pro.PUB in Android app
 *  - ADMIN_SECRET       : Optional, 24+ random chars. Unlocks the admin page; without it the admin is off.
 *
 * Optional KV Namespace binding in wrangler.toml:
 *  - PRO_KV             : Stores device locks (email -> device_id) and rate limits
 */

import { handleAdmin } from "./admin.js";

const OTP_TTL_MS = 10 * 60 * 1000; // 10 minutes
const HEAD = "STRADAOS-PRO-1";

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname.replace(/^\/api\/pro/, "") || "/";

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders() });
    }

    try {
      if (url.pathname === "/pro/version.json" && (request.method === "GET" || request.method === "HEAD")) {
        return await handleVersionJson(request, env);
      }
      if (path === "/download-apk" && (request.method === "GET" || request.method === "HEAD")) {
        return await handleDownloadApk(request, env);
      }
      if (path === "/send-otp" && request.method === "POST") {
        return await handleSendOtp(request, env);
      }
      if (path === "/verify-otp" && request.method === "POST") {
        return await handleVerifyOtp(request, env);
      }
      if (path === "/admin" || path.startsWith("/admin/")) {
        return await handleAdmin(request, env, path, { normEmail, checkWhop: checkWhopPurchaseByEmail });
      }
      if (path === "/activate") {
        // retirado: ataba la compra a una pantalla solo con el email (sin código), así que cualquiera que
        // conociera el email de un comprador podía bloquearle su compra. La app ya no lo usa.
        return json({ ok: false, error: "gone" }, 410);
      }
      return json({ ok: false, error: "not_found" }, 404);
    } catch (err) {
      console.error("Worker error:", err);
      return json({ ok: false, error: "server" }, 500);
    }
  },
};

async function handleSendOtp(request, env) {
  const secret = otpSecret(env);
  const body = await safeJson(request);
  const email = normEmail(body?.email);
  const deviceId = String(body?.device_id || "").trim();
  if (!email || deviceId.length < 6) {
    return json({ ok: false, error: "bad_request" }, 400);
  }

  // 1. Rate limit per email (max 1 OTP per 45s if KV is bound)
  if (env.PRO_KV) {
    const rlKey = `rl:${email}`;
    const recent = await env.PRO_KV.get(rlKey);
    if (recent) return json({ ok: false, error: "rate_limit" }, 429);
  }

  // 2. Check existing device binding (1 screen per purchase)
  if (env.PRO_KV) {
    const boundDevice = await env.PRO_KV.get(`dev:${email}`);
    if (boundDevice && boundDevice !== deviceId) {
      return json({ ok: false, error: "other_device" });
    }
  }

  // 3. Verify purchase with Whop API
  const whopCheck = await checkWhopPurchaseByEmail(email, env);
  if (!whopCheck.ok) {
    return json({ ok: false, error: whopCheck.error });
  }

  // 4. Generate 6-digit OTP & signed stateless challenge
  const code = randomSixDigits();
  const expiresAt = Date.now() + OTP_TTL_MS;
  const challengePayload = `${email}|${deviceId}|${expiresAt}`;
  const challengeMac = await hmacHex(secret, `${challengePayload}|${code}`);
  const challenge = btoa(`${challengePayload}|${challengeMac}`);

  if (env.PRO_KV) {
    try {
      await env.PRO_KV.put(`rl:${email}`, "1", { expirationTtl: 60 });
    } catch (e) {
      console.warn("Rate-limit KV write skipped:", e);
    }
  }

  // 5. Send 6-digit OTP email via Resend
  const sent = await sendOtpEmail(email, code, env);
  if (!sent) {
    return json({ ok: false, error: "email_failed" }, 502);
  }

  return json({ ok: true, challenge });
}

async function handleVerifyOtp(request, env) {
  const secret = otpSecret(env);
  const body = await safeJson(request);
  const email = normEmail(body?.email);
  const code = String(body?.code || "").replace(/\D/g, "");
  const deviceId = String(body?.device_id || "").trim();
  const challengeB64 = String(body?.challenge || "").trim();

  if (!email || code.length !== 6 || deviceId.length < 6 || !challengeB64) {
    return json({ ok: false, error: "bad_code" }, 400);
  }

  // Bruteforce guard via KV
  if (env.PRO_KV) {
    const triesKey = `tries:${email}`;
    const tries = parseInt((await env.PRO_KV.get(triesKey)) || "0", 10);
    if (tries >= 6) return json({ ok: false, error: "expired_code" });
    await env.PRO_KV.put(triesKey, String(tries + 1), { expirationTtl: 600 });
  }

  let decoded;
  try {
    decoded = atob(challengeB64);
  } catch {
    return json({ ok: false, error: "bad_code" });
  }
  const parts = decoded.split("|");
  if (parts.length !== 4) return json({ ok: false, error: "bad_code" });

  const [chEmail, chDevice, chExpStr, chMac] = parts;
  const exp = parseInt(chExpStr, 10);
  if (chEmail !== email || chDevice !== deviceId || !exp || Date.now() > exp) {
    return json({ ok: false, error: "expired_code" });
  }

  const expectedMac = await hmacHex(secret, `${email}|${deviceId}|${exp}|${code}`);
  if (!timingSafeEqualStr(chMac, expectedMac)) {
    return json({ ok: false, error: "invalid_code" });
  }

  // Re-check device lock & bind device permanently in KV
  if (env.PRO_KV) {
    const boundDevice = await env.PRO_KV.get(`dev:${email}`);
    if (boundDevice && boundDevice !== deviceId) {
      return json({ ok: false, error: "other_device" });
    }
    await env.PRO_KV.put(`dev:${email}`, deviceId);
    await env.PRO_KV.delete(`tries:${email}`);
  }

  // Sign Lifetime Pro token with RSA-2048 Private Key
  const issuedAt = new Date().toISOString().slice(0, 10);
  const signedData = `${HEAD}|${email}|${deviceId}|${issuedAt}`;
  const signatureB64 = await rsaSignBase64(env.PRO_PRIVATE_KEY, signedData);
  const token = `${signedData}|${signatureB64}`;

  return json({ ok: true, email, token });
}

/**
 * Queries Whop v1 REST API (`api.whop.com/api/v1`) for memberships matching the buyer's email.
 * Supports One-Time (Lifetime / status="completed") and Active memberships.
 */
async function checkWhopPurchaseByEmail(email, env) {
  if (!env.WHOP_API_KEY || env.WHOP_API_KEY.includes("replace_with_")) {
    if (env.DEV_LOCAL === "1") {
      console.log(`[DEV WHOP] Allowing test purchase check for: ${email}`);
      return { ok: true };
    }
    return { ok: false, error: "server" };
  }

  const headers = {
    Authorization: `Bearer ${env.WHOP_API_KEY}`,
    Accept: "application/json",
  };

  const allowedProducts = (env.WHOP_PRODUCT_ID || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

  // Step 1: Look up member(s) by email via Whop v1 Members API
  const mbrRes = await fetch(
    `https://api.whop.com/api/v1/members?first=25&query=${encodeURIComponent(email)}`,
    { headers }
  );
  if (!mbrRes.ok) {
    return { ok: false, error: "whop_error" };
  }
  const mbrJson = await mbrRes.json();
  const allMembers = Array.isArray(mbrJson?.data) ? mbrJson.data : [];
  const matchingMembers = allMembers.filter((m) => {
    const mEmail = normEmail(m.email || m.user?.email || "");
    return mEmail === email;
  });

  if (matchingMembers.length === 0) {
    return { ok: false, error: "not_found" };
  }

  const memberIds = new Set(matchingMembers.map((m) => m.id).filter(Boolean));
  const userIds = Array.from(
    new Set(matchingMembers.map((m) => m.user?.id || m.buyer_account_id).filter(Boolean))
  );

  // Step 2: Fetch memberships for matched user_id(s) via exact Whop v1 `user_id` filter
  const memberships = [];
  for (const uid of userIds) {
    const url = `https://api.whop.com/api/v1/memberships?first=50&user_id=${encodeURIComponent(uid)}`;
    const memRes = await fetch(url, { headers });
    if (!memRes.ok) return { ok: false, error: "whop_error" };
    const memJson = await memRes.json();
    if (Array.isArray(memJson?.data)) memberships.push(...memJson.data);
  }

  // Fallback by `member_id` if a member record had no user.id attached or returned empty
  if (memberships.length === 0 && memberIds.size > 0) {
    for (const mid of memberIds) {
      const url = `https://api.whop.com/api/v1/memberships?first=50&member_id=${encodeURIComponent(mid)}`;
      const memRes = await fetch(url, { headers });
      if (memRes.ok) {
        const memJson = await memRes.json();
        if (Array.isArray(memJson?.data)) memberships.push(...memJson.data);
      }
    }
  }

  const productMatched = memberships.filter((m) => {
    const prodId = m.product_id || m.product?.id || "";
    if (allowedProducts.length > 0 && prodId && !allowedProducts.includes(prodId)) return false;
    return userIds.includes(m.user_id) || memberIds.has(m.member_id);
  });

  if (productMatched.length === 0) {
    return { ok: false, error: "not_found" };
  }

  // Whop One-Time (Lifetime) purchases have status === "completed"; subscriptions have "active" / "trialing"
  const validStatuses = new Set(["completed", "active", "trialing"]);
  const hasValid = productMatched.some((m) =>
    validStatuses.has(String(m.status || "").toLowerCase())
  );

  if (!hasValid) {
    return { ok: false, error: "inactive" };
  }

  return { ok: true };
}

async function sendOtpEmail(toEmail, code, env) {
  if (!env.RESEND_API_KEY || env.RESEND_API_KEY.includes("replace_with_")) {
    console.log(`[DEV OTP] Email: ${toEmail} -> Code: ${code}`);
    return true;
  }
  const from = env.OTP_FROM_EMAIL || "StradaOS <noreply@stradaos.com>";
  const res = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: {
      Authorization: `Bearer ${env.RESEND_API_KEY}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      from,
      to: [toEmail],
      subject: `${code} is your StradaOS Pro activation code`,
      html: `
        <div style="font-family:system-ui,-apple-system,sans-serif;max-width:460px;margin:0 auto;padding:24px;background:#15171c;color:#f2f3f5;border-radius:16px;">
          <h2 style="margin:0 0 12px;color:#ffffff;">StradaOS Pro Activation</h2>
          <p style="color:#c5c8ce;font-size:15px;line-height:1.5;">Enter this 6-digit verification code on your car screen to unlock <b>StradaOS Pro (Lifetime)</b>:</p>
          <div style="margin:20px 0;padding:16px;background:#1e2128;border:1px solid #fe3211;border-radius:12px;text-align:center;font-size:32px;font-weight:700;letter-spacing:8px;color:#fe3211;">
            ${code}
          </div>
          <p style="color:#8b9099;font-size:13px;">This code expires in 10 minutes. Each Lifetime license activates one car screen.</p>
        </div>
      `,
    }),
  });
  return res.ok;
}

function normEmail(s) {
  if (!s || typeof s !== "string") return null;
  const e = s.trim().toLowerCase();
  const at = e.indexOf("@");
  const dot = e.lastIndexOf(".");
  if (at <= 0 || dot <= at + 1 || dot >= e.length - 1 || e.includes(" ")) return null;
  return e;
}

function randomSixDigits() {
  const arr = new Uint32Array(1);
  crypto.getRandomValues(arr);
  return String(100000 + (arr[0] % 900000));
}

/**
 * OTP_HMAC_SECRET, or an error if it is missing / a placeholder / too short. The source code is public, so a
 * built-in fallback would let anyone forge an OTP challenge and get a Pro token for any email. Only the local
 * dev server (DEV_LOCAL=1) gets a fixed test secret.
 */
function otpSecret(env) {
  const s = env.OTP_HMAC_SECRET || "";
  if (s.length >= 32 && !s.includes("replace_with_")) return s;
  if (env.DEV_LOCAL === "1") return "local-dev-only-otp-secret-not-for-production";
  throw new Error("OTP_HMAC_SECRET is not set (32+ random characters required)");
}

async function hmacHex(secret, message) {
  if (!secret) throw new Error("hmacHex: empty secret");
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey(
    "raw",
    enc.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign("HMAC", key, enc.encode(message));
  return Array.from(new Uint8Array(sig))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

async function rsaSignBase64(pemPrivateKey, data) {
  const pem = pemPrivateKey
    .replace(/\\n/g, "\n")
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const binDer = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey(
    "pkcs8",
    binDer.buffer,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(data));
  let binary = "";
  const bytes = new Uint8Array(sig);
  for (let i = 0; i < bytes.byteLength; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary);
}

function timingSafeEqualStr(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function safeJson(req) {
  try {
    return await req.json();
  } catch {
    return null;
  }
}

function corsHeaders() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, HEAD, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, X-License-Key, X-Device-Id",
  };
}

async function handleVersionJson(request, env) {
  let meta = null;
  if (env.PRO_KV) {
    meta = await env.PRO_KV.get("release:meta", "json");
  }
  if (!meta) {
    meta = {
      version: "2.40.0",
      notes:
        "Nuevos temas Premium Cards (2.39) y Sport Cockpit (2.40), más descarga directa desde la pantalla.\n\n[](#lang-en)\nNew themes Premium Cards (2.39) and Sport Cockpit (2.40), plus 1-click in-app updates.",
      download_url: "https://www.stradaos.com/api/pro/download-apk",
      apk_url: "https://www.stradaos.com/api/pro/download-apk",
    };
  }
  const body = JSON.stringify(meta, null, 2);
  return new Response(request.method === "HEAD" ? null : body, {
    status: 200,
    headers: {
      "Content-Type": "application/json; charset=UTF-8",
      "Cache-Control": "public, max-age=60",
      ...corsHeaders(),
    },
  });
}

async function handleDownloadApk(request, env) {
  if (!env.PRO_KV) {
    return json({ ok: false, error: "kv_not_configured" }, 500);
  }
  const meta = (await env.PRO_KV.get("release:meta", "json")) || { version: "2.40.0" };
  const filename = `StradaOS-${meta.version || "latest"}.apk`;
  if (request.method === "HEAD") {
    const headers = {
      "Content-Type": "application/vnd.android.package-archive",
      "Content-Disposition": `attachment; filename="${filename}"`,
      "Cache-Control": "public, max-age=300",
      ...corsHeaders(),
    };
    if (meta.size) headers["Content-Length"] = String(meta.size);
    return new Response(null, { status: 200, headers });
  }
  const apkBuf = await env.PRO_KV.get("release:apk", "arrayBuffer");
  if (!apkBuf) {
    return Response.redirect("https://www.stradaos.com/update", 302);
  }
  return new Response(apkBuf, {
    status: 200,
    headers: {
      "Content-Type": "application/vnd.android.package-archive",
      "Content-Disposition": `attachment; filename="${filename}"`,
      "Content-Length": String(apkBuf.byteLength),
      "Cache-Control": "public, max-age=300",
      ...corsHeaders(),
    },
  });
}

function json(obj, status = 200) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: {
      "Content-Type": "application/json; charset=UTF-8",
      ...corsHeaders(),
    },
  });
}
