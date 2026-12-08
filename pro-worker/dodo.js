/**
 * StradaOS Pro purchases on Dodo Payments (https://docs.dodopayments.com).
 *
 * checkDodoPurchaseByEmail(email, env) -> { ok: true, paymentId } or { ok: false, error }
 *   errors: "not_found" (no paid purchase with that email), "inactive" (paid but fully refunded), "server"
 *
 * How a purchase is found (plain REST, no SDK):
 *   1. GET /customers?email=<email>             -> customers whose email is exactly <email>
 *   2. GET /payments?customer_id=<id>&status=succeeded
 *   3. GET /payments/<payment_id>               -> product_cart[].product_id and refund_status
 * A payment counts when it contains one of DODO_PRODUCT_ID and is not fully refunded (refund_status "full").
 *
 * Secrets / vars:
 *   DODO_API_KEY     (secret) API key from Dodo dashboard -> Developer -> API keys.
 *                    dodo_test_... keys use the test API, dodo_live_... keys the live API.
 *   DODO_PRODUCT_ID  (var) comma-separated product IDs (pdt_...) that unlock Pro. Empty = any product.
 *   DODO_MODE        (var, optional) "test" or "live" for keys without a prefix. Default "test".
 *   DODO_API_BASE    (var, optional) overrides the API address (tests).
 */

const DODO_TEST = "https://test.dodopayments.com";
const DODO_LIVE = "https://live.dodopayments.com";
const PAGE = 100;
const MAX_PAGES = 10;
const MAX_PAYMENTS = 25;

export function dodoApiKey(env) {
  // the secret may have been pasted with spaces, quotes or "Bearer " in front: keep only the key
  return String(env.DODO_API_KEY || "").replace(/^\s*["']?\s*(Bearer\s+)?/i, "").replace(/\s*["']?\s*$/, "");
}

export function dodoBase(env) {
  if (env.DODO_API_BASE) return String(env.DODO_API_BASE).replace(/\/+$/, "");
  const key = dodoApiKey(env);
  if (key.startsWith("dodo_live_")) return DODO_LIVE;
  if (key.startsWith("dodo_test_")) return DODO_TEST;
  return String(env.DODO_MODE || "test").toLowerCase() === "live" ? DODO_LIVE : DODO_TEST;
}

function products(env) {
  return String(env.DODO_PRODUCT_ID || "").split(",").map((s) => s.trim()).filter(Boolean);
}

async function get(env, path) {
  const res = await fetch(dodoBase(env) + path, {
    headers: { Authorization: `Bearer ${dodoApiKey(env)}`, Accept: "application/json" },
  });
  if (!res.ok) {
    console.error("dodo", path.split("?")[0], res.status, (await res.text()).slice(0, 300));
    throw new Error(`dodo ${res.status}`);
  }
  return res.json();
}

/** Customers whose email is exactly `email` (the API filter is not documented as exact, so check here too). */
async function customersByEmail(env, email) {
  const out = [];
  for (let page = 0; page < MAX_PAGES; page++) {
    const j = await get(env, `/customers?email=${encodeURIComponent(email)}&page_size=${PAGE}&page_number=${page}`);
    const items = Array.isArray(j?.items) ? j.items : [];
    for (const c of items) if (String(c.email || "").trim().toLowerCase() === email && c.customer_id) out.push(c.customer_id);
    if (items.length < PAGE || out.length) break;
  }
  return [...new Set(out)];
}

async function succeededPayments(env, customerId) {
  const j = await get(env, `/payments?customer_id=${encodeURIComponent(customerId)}&status=succeeded&page_size=${PAGE}`);
  return (Array.isArray(j?.items) ? j.items : []).filter((p) => p.payment_id && (!p.customer || !p.customer.customer_id || p.customer.customer_id === customerId));
}

export async function checkDodoPurchaseByEmail(email, env) {
  if (!dodoApiKey(env) || dodoApiKey(env).includes("replace_with_")) {
    if (env.DEV_LOCAL === "1") {
      console.log(`[DEV DODO] Allowing test purchase check for: ${email}`);
      return { ok: true, paymentId: "dev" };
    }
    console.error("DODO_API_KEY secret is not set on this Worker");
    return { ok: false, error: "server" };
  }
  const want = products(env);
  try {
    const customers = await customersByEmail(env, email);
    if (!customers.length) return { ok: false, error: "not_found" };
    let refunded = false, checked = 0;
    for (const cid of customers) {
      for (const p of await succeededPayments(env, cid)) {
        if (checked++ >= MAX_PAYMENTS) break;
        const d = await get(env, `/payments/${encodeURIComponent(p.payment_id)}`);
        if (String(d.status || "") !== "succeeded") continue;
        const cart = Array.isArray(d.product_cart) ? d.product_cart.map((x) => x && x.product_id) : [];
        if (want.length && !cart.some((id) => want.includes(id))) continue;
        if (d.refund_status === "full") { refunded = true; continue; }
        return { ok: true, paymentId: d.payment_id };
      }
    }
    return { ok: false, error: refunded ? "inactive" : "not_found" };
  } catch (e) {
    return { ok: false, error: "server" };
  }
}
