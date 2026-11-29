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
