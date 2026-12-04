# StradaOS Pro — Whop + Email OTP Worker

This Cloudflare Worker powers **Email + 6-Digit OTP Lifetime Activation** for StradaOS (`https://www.stradaos.com/api/pro/*`).

## How It Works
1. **`POST /api/pro/send-otp`**: Receives `{ email, device_id }` from StradaOS, verifies with the **Whop API** that `email` owns an active/completed Lifetime purchase, checks device lock in Cloudflare KV (`PRO_KV`), and sends a 6-digit OTP email via **Resend**.
2. **`POST /api/pro/verify-otp`**: Verifies the 6-digit OTP, locks the purchase to `device_id` in `PRO_KV`, and signs `"STRADAOS-PRO-1|email|deviceId|date"` with the **RSA-2048 Private Key**.
3. **Offline Verification**: The Android app (`Pro.java`) verifies the RSA-2048 signature locally using the embedded Public Key and works **100% offline** forever in the car.

## Local Testing (Emulator)
1. Copy `.dev.vars.example` to `.dev.vars` and fill in `WHOP_API_KEY` (leave `RESEND_API_KEY` empty during local dev to print the 6-digit OTP right in the terminal!).
2. Start the local worker:
   ```bash
   cd whop-worker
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
   npx wrangler secret put WHOP_API_KEY
   npx wrangler secret put RESEND_API_KEY
   npx wrangler secret put OTP_HMAC_SECRET
   npx wrangler secret put PRO_PRIVATE_KEY
   ```
3. Deploy:
   ```bash
   npx wrangler deploy
   ```

## Moving a purchase to another screen (admin page)
Each Lifetime purchase is locked to one screen (`dev:<email>` in `PRO_KV`). To move it:

1. One-time setup: `npx wrangler secret put ADMIN_SECRET` (24+ random characters), then `npx wrangler deploy` (adds the `/api/pro/admin*` routes).
2. Open `https://www.stradaos.com/api/pro/admin`, enter the secret and look up the buyer's email.
3. Either **Move purchase** to the new screen's ID (shown as `XXXX-XXXX` in the app's Pro activation dialog), or **Release lock** so the next screen that activates with that email takes it.
4. The customer then activates on the new screen with the same email (6-digit code to their inbox).

Every move is logged with a note (`log:<email>`, `log:recent`). The old screen keeps Pro because tokens are verified offline. 5 wrong secrets lock that IP out for 15 minutes. Without `ADMIN_SECRET` the admin API is off.
