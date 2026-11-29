/**
 * Uploads the built signed Release APK + release metadata (version, notes, size, sha256)
 * into Cloudflare KV (PRO_KV) so 1-click in-app OTA updates work immediately!
 *
 * Usage (inside whop-worker/):
 *   node publish-release.mjs
 */

import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const gradlePath = path.resolve(__dirname, "../app/build.gradle");
const gradleText = fs.readFileSync(gradlePath, "utf8");
const verMatch = gradleText.match(/versionName\s+['"]([^'"]+)['"]/);
if (!verMatch) {
  console.error("Could not find versionName in app/build.gradle");
  process.exit(1);
}
const version = verMatch[1];
const apkPath = path.resolve(__dirname, `../app/build/outputs/apk/release/StradaOS-Pro-${version}.apk`);
if (!fs.existsSync(apkPath)) {
  console.error(`Release APK not found at: ${apkPath}`);
  process.exit(1);
}

const apkBytes = fs.readFileSync(apkPath);
const size = apkBytes.byteLength;
const sha256 = crypto.createHash("sha256").update(apkBytes).digest("hex");

const defaultNotesEs = [
  `StradaOS Pro ${version}:`,
  "- Nuevo tema «Sport Cockpit» (2.40): tablero en píldora con velocímetro deportivo y mapa redondos, RPM OBD-II y barra configurable.",
  "- Nuevo tema «Premium Cards» (2.39): tres columnas con reproductor deslizable, mapa expandible y tres accesos directos.",
  "- Actualizaciones automáticas con descarga e instalación directa en un toque.",
].join("\n");

const defaultNotesEn = [
  `StradaOS Pro ${version}:`,
  "- New theme “Sport Cockpit” (2.40): pill-shaped dashboard with circular sporty speedometer & map, OBD-II RPM bar, and configurable app bar.",
  "- New theme “Premium Cards” (2.39): clean three-column cards with collapsible tall player, expandable map, and 3 app shortcuts.",
  "- Built-in 1-click in-app update download & install.",
].join("\n");

const customNotes = process.env.RELEASE_NOTES || `${defaultNotesEs}\n\n[](#lang-en)\n${defaultNotesEn}`;

const meta = {
  version,
  notes: customNotes,
  download_url: "https://www.stradaos.com/api/pro/download-apk",
  apk_url: "https://www.stradaos.com/api/pro/download-apk",
  size,
  sha256,
  published_at: new Date().toISOString(),
};

const tmpMetaPath = path.resolve(__dirname, ".tmp-release-meta.json");
fs.writeFileSync(tmpMetaPath, JSON.stringify(meta, null, 2), "utf8");

const npxCmd = process.platform === "win32" ? "npx.cmd" : "npx";

try {
  console.log(`Uploading APK (${(size / (1024 * 1024)).toFixed(2)} MB, sha256=${sha256.slice(0, 16)}...) to PRO_KV...`);
  execFileSync(
    npxCmd,
    ["wrangler", "kv", "key", "put", "--binding=PRO_KV", "--remote", "release:apk", "--path", apkPath],
    { cwd: __dirname, stdio: "inherit", shell: process.platform === "win32" }
  );

  console.log(`Uploading release:meta (v${version}) to PRO_KV...`);
  execFileSync(
    npxCmd,
    ["wrangler", "kv", "key", "put", "--binding=PRO_KV", "--remote", "release:meta", "--path", tmpMetaPath],
    { cwd: __dirname, stdio: "inherit", shell: process.platform === "win32" }
  );

  console.log(`\nSuccessfully published StradaOS Pro v${version} OTA update!`);
} finally {
  if (fs.existsSync(tmpMetaPath)) fs.unlinkSync(tmpMetaPath);
}
