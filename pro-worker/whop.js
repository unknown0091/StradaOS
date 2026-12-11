/**
 * StradaOS Pro (Value Added Version) purchases made on Whop.
 *
 * checkWhopPurchase(key, env) -> { ok: true, membershipId } or { ok: false, error }
 *   key:    the purchase email, or a Whop membership ID (mem_...) / Whop license key
 *   errors: "not_found" (no purchase), "inactive" (purchase expired, cancelled or refunded), "server"
 *
 * Whop API (plain REST):
 *   Email:  GET /members?query=<email>                  -> members with exactly that email, then
 *           GET /memberships?member_id=<mber_...>       -> memberships (status, product_id)
 *   Key/ID: GET /memberships/<mem_... or license key>
 *
 * Secrets / vars:
 *   WHOP_API_KEY    (secret) company API key, permissions member:basic:read + member:email:read.
 *   WHOP_PRODUCT_ID (secret or var, optional) prod_... : only memberships of this product count. Comma-separated for several.
 *   WHOP_API_BASE   (var, optional) overrides the API address (tests).
 */

const WHOP_DEFAULT = "https://api.whop.com/api/v1";
const VALID_STATUS = new Set(["active", "trialing", "completed"]);

export function whopApiKey(env) {
  // the secret may have been pasted with spaces, quotes or "Bearer " in front: keep only the key
  return String(env.WHOP_API_KEY || "").replace(/^\s*["']?\s*(Bearer\s+)?/i, "").replace(/\s*["']?\s*$/, "");
}

function products(env) {
  return String(env.WHOP_PRODUCT_ID || "").split(",").map((s) => s.trim()).filter(Boolean);
}

async function get(env, path) {
  const base = String(env.WHOP_API_BASE || WHOP_DEFAULT).replace(/\/+$/, "");
  const res = await fetch(base + path, {
    headers: { Authorization: `Bearer ${whopApiKey(env)}`, Accept: "application/json" },
  });
  if (res.status === 404) return null;
  if (!res.ok) {
    console.error("whop", path.split("?")[0], res.status, (await res.text()).slice(0, 300));
    throw new Error(`whop ${res.status}`);
  }
  return res.json();
}

/** All memberships of the product for this email (exact match) or membership ID / license key. */
async function memberships(env, key) {
  const want = products(env);
  const forProduct = (m) => m && (!want.length || want.includes(m.product_id || (m.product && m.product.id)));
  if (!key.includes("@")) {
    const m = await get(env, `/memberships/${encodeURIComponent(key)}`);
    return forProduct(m) ? [m] : [];
  }
  const j = await get(env, `/members?query=${encodeURIComponent(key)}&first=20`);
  const members = ((j && j.data) || []).filter((x) => String(x.email || (x.user && x.user.email) || "").trim().toLowerCase() === key);
  const list = [];
  for (const mb of members.slice(0, 5)) {
    let q = `/memberships?member_id=${encodeURIComponent(mb.id)}&first=50`;
    for (const p of want) q += `&product_ids=${encodeURIComponent(p)}`;
    const r = await get(env, q);
    for (const m of (r && r.data) || []) if (forProduct(m)) list.push(m);
  }
  return list;
}

export async function checkWhopPurchase(key, env) {
  if (!whopApiKey(env) || whopApiKey(env).includes("replace_with_")) {
    if (env.DEV_LOCAL === "1") return { ok: true, membershipId: "dev" };
    console.error("WHOP_API_KEY secret is not set on this Worker");
    return { ok: false, error: "server" };
  }
  try {
    const list = await memberships(env, key);
    const valid = list.find((m) => VALID_STATUS.has(String(m.status || "")));
    if (valid) return { ok: true, membershipId: valid.id };
    return { ok: false, error: list.length ? "inactive" : "not_found" };
  } catch (e) {
    return { ok: false, error: "server" };
  }
}
