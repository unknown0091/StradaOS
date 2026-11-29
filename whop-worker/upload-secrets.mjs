import fs from "node:fs";
import path from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const varsPath = path.join(__dirname, ".dev.vars");

if (!fs.existsSync(varsPath)) {
  console.error("Error: .dev.vars file not found in whop-worker/");
  process.exit(1);
}

const secrets = {};
for (const rawLine of fs.readFileSync(varsPath, "utf8").split(/\r?\n/)) {
  const line = rawLine.trim();
  if (!line || line.startsWith("#")) continue;
  const eq = line.indexOf("=");
  if (eq <= 0) continue;
  const k = line.slice(0, eq).trim();
  let v = line.slice(eq + 1).trim();
  if ((v.startsWith('"') && v.endsWith('"')) || (v.startsWith("'") && v.endsWith("'"))) {
    v = v.slice(1, -1);
  }
  secrets[k] = v;
}

const required = ["WHOP_API_KEY", "RESEND_API_KEY", "OTP_HMAC_SECRET", "PRO_PRIVATE_KEY"];
for (const k of required) {
  if (!secrets[k] || secrets[k].includes("replace_with_")) {
    console.error(`Please set a real value for ${k} in whop-worker/.dev.vars before uploading!`);
    process.exit(1);
  }
}

const tmpJson = path.join(__dirname, ".secrets-temp.json");
fs.writeFileSync(tmpJson, JSON.stringify(secrets, null, 2), "utf8");

try {
  console.log("Uploading secrets from .dev.vars to Cloudflare Worker...");
  const res = spawnSync("npx", ["--yes", "wrangler", "secret", "bulk", tmpJson], {
    cwd: __dirname,
    stdio: "inherit",
    shell: true,
  });
  if (res.status !== 0) process.exit(res.status || 1);
  console.log("All secrets uploaded successfully!");
} finally {
  if (fs.existsSync(tmpJson)) fs.unlinkSync(tmpJson);
}
