/**
 * "Request now" form of stradaos.com (Value Added Version requests).
 *
 *   POST /api/pro/request  { name, email, model, android, resolution, country, message, lang, page, website }
 *     -> { ok: true } or { ok: false, error: "bad_request" | "invalid_email" | "rate_limit" | "forbidden" | "server" }
 *
 * The request is emailed with Resend to REQUEST_TO_EMAIL (default support.stradaos@gmail.com), with Reply-To set to
 * the visitor, so support can answer straight from the inbox. Then approve the email on the admin page.
 *
 * Spam guards: only pages of stradaos.com may post (Origin), a hidden "website" field that people never fill,
 * at most 5 requests per hour per IP and 1 per 10 minutes per email (PRO_KV rq:ip:<ip>, rq:mail:<email>).
 */

const ALLOWED_ORIGINS = new Set(["https://www.stradaos.com", "https://stradaos.com", "http://localhost:3000", "http://localhost:3001"]);
const DEFAULT_TO = "support.stradaos@gmail.com";
const IP_LIMIT = 5;
const LIMITS = { name: 80, email: 160, model: 120, android: 40, resolution: 40, country: 60, message: 2000, lang: 5, page: 200 };

const clean = (v, max) => String(v ?? "").replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, "").trim().slice(0, max);
const oneLine = (s) => s.replace(/\s+/g, " ");
const esc = (s) => s.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);

export function requestCors(request) {
  const origin = request.headers.get("Origin") || "";
  return {
    "Access-Control-Allow-Origin": ALLOWED_ORIGINS.has(origin) ? origin : "https://www.stradaos.com",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type",
    Vary: "Origin",
  };
}

export async function handleRequest(request, env, { normEmail }) {
  const reply = (obj, status = 200) =>
    new Response(JSON.stringify(obj), {
      status,
      headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store", ...requestCors(request) },
    });

  const origin = request.headers.get("Origin");
  if (origin && !ALLOWED_ORIGINS.has(origin)) return reply({ ok: false, error: "forbidden" }, 403);

  let raw;
  try {
    raw = await request.json();
  } catch {
    return reply({ ok: false, error: "bad_request" }, 400);
  }
  if (!raw || typeof raw !== "object") return reply({ ok: false, error: "bad_request" }, 400);

  // bots fill every field, people never see this one: pretend it worked
  if (clean(raw.website, 200)) return reply({ ok: true });

  const f = {};
  for (const [k, max] of Object.entries(LIMITS)) f[k] = clean(raw[k], max);
  for (const k of Object.keys(f)) if (k !== "message") f[k] = oneLine(f[k]);
  const email = normEmail(f.email);
  if (!email || !/^[^\s@]{1,64}@[^\s@]{1,255}\.[^\s@]{2,63}$/.test(email)) return reply({ ok: false, error: "invalid_email" }, 400);
  if (!f.name || !f.model) return reply({ ok: false, error: "bad_request" }, 400);

  if (env.PRO_KV) {
    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    const ipKey = `rq:ip:${ip}`;
    const mailKey = `rq:mail:${email}`;
    const [ipCount, mailSeen] = await Promise.all([env.PRO_KV.get(ipKey), env.PRO_KV.get(mailKey)]);
    if (mailSeen || Number(ipCount || 0) >= IP_LIMIT) return reply({ ok: false, error: "rate_limit" }, 429);
    await env.PRO_KV.put(ipKey, String(Number(ipCount || 0) + 1), { expirationTtl: 3600 });
  }

  const ok = await sendRequestEmail({ ...f, email }, env);
  if (!ok) return reply({ ok: false, error: "server" }, 502);
  if (env.PRO_KV) await env.PRO_KV.put(`rq:mail:${email}`, "1", { expirationTtl: 600 });
  return reply({ ok: true });
}

async function sendRequestEmail(f, env) {
  const to = env.REQUEST_TO_EMAIL || DEFAULT_TO;
  const rows = [
    ["Name", f.name],
    ["Email", f.email],
    ["Head unit / stereo model", f.model],
    ["Android version", f.android],
    ["Screen resolution", f.resolution],
    ["Country", f.country],
    ["Language", f.lang],
    ["Sent from", f.page],
  ];
  const text =
    "New Value Added Version request\n\n" +
    rows.map(([k, v]) => `${k}: ${v || "-"}`).join("\n") +
    `\n\nMessage:\n${f.message || "-"}\n\n` +
    "Approve: https://www.stradaos.com/api/pro/admin -> Manual activation -> this email.\n";

  if (!env.RESEND_API_KEY || env.RESEND_API_KEY.includes("replace_with_")) {
    console.log(`[DEV REQUEST] to ${to}\n${text}`);
    return true;
  }

  const td = "padding:6px 10px;border-bottom:1px solid #2a2e36;vertical-align:top;";
  const html = `
    <div style="font-family:system-ui,-apple-system,sans-serif;max-width:560px;margin:0 auto;padding:24px;background:#15171c;color:#f2f3f5;border-radius:16px;">
      <h2 style="margin:0 0 6px;color:#ffffff;">New Value Added Version request</h2>
      <p style="margin:0 0 16px;color:#8b9099;font-size:13px;">Reply to this email to answer ${esc(f.name)} directly.</p>
      <table style="width:100%;border-collapse:collapse;font-size:14px;">
        ${rows.map(([k, v]) => `<tr><td style="${td}color:#8b9099;white-space:nowrap;">${k}</td><td style="${td}color:#f2f3f5;">${esc(v || "-")}</td></tr>`).join("")}
      </table>
      <h3 style="margin:18px 0 6px;font-size:14px;color:#ffffff;">Message</h3>
      <div style="padding:12px;background:#1e2128;border-radius:10px;color:#c5c8ce;font-size:14px;line-height:1.5;white-space:pre-wrap;">${esc(f.message || "-")}</div>
      <p style="margin:18px 0 0;font-size:13px;color:#8b9099;">To approve: open the <a style="color:#fe3211;" href="https://www.stradaos.com/api/pro/admin">admin page</a>, Manual activation, and add <b>${esc(f.email)}</b>.</p>
    </div>`;

  const res = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: { Authorization: `Bearer ${env.RESEND_API_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      from: env.OTP_FROM_EMAIL || "StradaOS <noreply@stradaos.com>",
      to: [to],
      reply_to: f.email,
      subject: `Value Added Version request: ${f.name} (${f.model})`.slice(0, 160),
      text,
      html,
    }),
  });
  if (!res.ok) console.error("resend request", res.status, (await res.text()).slice(0, 300));
  return res.ok;
}
