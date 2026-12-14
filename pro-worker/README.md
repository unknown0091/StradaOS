# StradaOS Pro — Whop + Email OTP Worker

This Cloudflare Worker powers **Email + 6-Digit OTP Lifetime Activation** for StradaOS (`https://www.stradaos.com/api/pro/*`).

## How It Works
1. **`POST /api/pro/send-otp`**: Receives `{ email, device_id }` from StradaOS, checks that `email` is approved by hand on the admin page (`grant:<email>`) or has an active/completed StradaOS Pro membership on **Whop** (`whop.js`), checks device lock in Cloudflare KV (`PRO_KV`), and sends a 6-digit OTP email via **Resend**.
2. **`POST /api/pro/verify-otp`**: Verifies the 6-digit OTP, locks the purchase to `device_id` in `PRO_KV`, and signs `"STRADAOS-PRO-1|email|deviceId|date"` with the **RSA-2048 Private Key**.
3. **Offline Verification**: The Android app (`Pro.java`) verifies the RSA-2048 signature locally using the embedded Public Key and works **100% offline** forever in the car.

## Local Testing (Emulator)
1. Copy `.dev.vars.example` to `.dev.vars` and fill in `WHOP_API_KEY` (leave it as the placeholder to accept any email locally; leave `RESEND_API_KEY` empty during local dev to print the 6-digit OTP right in the terminal!).
2. Start the local worker:
   ```bash
   cd pro-worker
   npx wrangler dev --port 8787
   ```
3. Point the debug app on `emulator-5554` to your PC's local worker (`10.0.2.2`):
   ```bash
   adb shell am broadcast -a com.stradaos.TEST --es cmd "pro-api:http://10.0.2.2:8787/api/pro"
   ```

## Production Deployment (`stradaos.com`)
1. Create a Cloudflare KV namespace for device locking:
   ```bash
   npx wrangler kv namespace create PRO_KV
   ```
   Paste the `id` into `wrangler.toml`.
2. Upload your secrets (copy `PRO_PRIVATE_KEY` and `OTP_HMAC_SECRET` from `.dev.vars.example`):
   ```bash
   npx wrangler secret put WHOP_API_KEY      # Whop company API key (member:basic:read + member:email:read)
   npx wrangler secret put WHOP_PRODUCT_ID   # optional: prod_... of StradaOS Pro (empty = any product)
   npx wrangler secret put RESEND_API_KEY
   npx wrangler secret put OTP_HMAC_SECRET
   npx wrangler secret put PRO_PRIVATE_KEY
   ```
3. Deploy:
   ```bash
   npx wrangler deploy
   ```

## Whop (earlier buyers)

- There is no online checkout now; earlier buyers paid on Whop. They activate (or re-activate) with the email they used on Whop.
- `whop.js` finds the purchase by email: `GET /members?query=<email>` (exact email match), then
  `GET /memberships?member_id=<mber_...>`; a membership with status `active`, `trialing` or `completed` (of
  `WHOP_PRODUCT_ID`, when set) counts. `expired`, `canceled` or refunded memberships answer `inactive`.
- The same file is in the site repo (`worker/whop.js`), used by the update API, so activated buyers keep getting updates.

## Manual activation without a Whop purchase (admin page)
For customers who ask by email (the site's "Request now" buttons) instead of buying:

1. Open `https://www.stradaos.com/api/pro/admin` and enter `ADMIN_SECRET`.
2. Under **Manual activation**, enter the customer's email and a note (request date, payment reference), then **Approve email**.
3. Tell the customer to open **Settings → StradaOS Pro** on their screen and activate with that email. A 6-digit code goes to that inbox, exactly as for a buyer. One screen per email; moving it works the same as for a purchase.

Approvals are stored as `grant:<email>` in `PRO_KV`. Both this worker (activation) and the stradaos-site worker
(update API) treat an approved email like a paid purchase. **Remove** on the approved list stops the email from
activating a new screen and from getting updates; a screen that already activated keeps Pro, because tokens are
verified offline.

## Moving a purchase to another screen (admin page)
Each Lifetime purchase is locked to one screen (`dev:<email>` in `PRO_KV`). To move it:

1. One-time setup: `npx wrangler secret put ADMIN_SECRET` (24+ random characters), then `npx wrangler deploy` (adds the `/api/pro/admin*` routes).
2. Open `https://www.stradaos.com/api/pro/admin`, enter the secret and look up the buyer's email.
3. Either **Move purchase** to the new screen's ID (shown as `XXXX-XXXX` in the app's Pro activation dialog), or **Release lock** so the next screen that activates with that email takes it.
4. The customer then activates on the new screen with the same email (6-digit code to their inbox).

Every move is logged with a note (`log:<email>`, `log:recent`). The old screen keeps Pro because tokens are verified offline. 5 wrong secrets lock that IP out for 15 minutes. Without `ADMIN_SECRET` the admin API is off.

## "Request now" form (`POST /api/pro/request`, request.js)
The site's "Request now" buttons open a form (stradaos-site `components/ProRequestForm.tsx`). This worker emails each
request with Resend (same `RESEND_API_KEY` / `OTP_FROM_EMAIL` as the codes) to `support.stradaos@gmail.com`
(override with the var `REQUEST_TO_EMAIL`), with Reply-To set to the visitor. Only stradaos.com pages may post; a
hidden honeypot field, 5 requests per hour per IP and 1 per 10 minutes per email (`rq:*` keys in `PRO_KV`) stop spam.
To grant the request, approve the email under **Manual activation** on the admin page.
