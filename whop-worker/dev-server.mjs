import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import worker from "./index.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const kvMap = new Map();
const kvStore = {
  async get(key) {
    const entry = kvMap.get(key);
    if (!entry) return null;
    if (entry.exp && Date.now() > entry.exp) {
      kvMap.delete(key);
      return null;
    }
    return entry.val;
  },
  async put(key, val, opts) {
    const exp = opts?.expirationTtl ? Date.now() + opts.expirationTtl * 1000 : 0;
    kvMap.set(key, { val: String(val), exp });
  },
  async delete(key) {
    kvMap.delete(key);
  },
};

function loadDevVars() {
  const env = { DEV_LOCAL: "1", PRO_KV: kvStore };
  const p = path.join(__dirname, ".dev.vars");
  if (fs.existsSync(p)) {
    for (const rawLine of fs.readFileSync(p, "utf8").split(/\r?\n/)) {
      const line = rawLine.trim();
      if (!line || line.startsWith("#")) continue;
      const eq = line.indexOf("=");
      if (eq <= 0) continue;
      const k = line.slice(0, eq).trim();
      let v = line.slice(eq + 1).trim();
      if ((v.startsWith('"') && v.endsWith('"')) || (v.startsWith("'") && v.endsWith("'"))) {
        v = v.slice(1, -1);
      }
      env[k] = v;
    }
  }
  return env;
}

const PORT = Number(process.env.PORT || 8787);

const server = http.createServer(async (req, res) => {
  try {
    const env = loadDevVars();
    const chunks = [];
    for await (const ch of req) chunks.push(ch);
    const bodyBuf = Buffer.concat(chunks);
    const fullUrl = `http://${req.headers.host || `localhost:${PORT}`}${req.url}`;
    const webReq = new Request(fullUrl, {
      method: req.method,
      headers: req.headers,
      body: req.method === "GET" || req.method === "HEAD" ? undefined : bodyBuf,
    });
    const webRes = await worker.fetch(webReq, env);
    const headersObj = {};
    webRes.headers.forEach((v, k) => {
      headersObj[k] = v;
    });
    res.writeHead(webRes.status, headersObj);
    const respBuf = Buffer.from(await webRes.arrayBuffer());
    res.end(respBuf);
    console.log(`[${new Date().toISOString()}] ${req.method} ${req.url} -> ${webRes.status} ${respBuf.toString("utf8")}`);
  } catch (err) {
    console.error("Dev server error:", err);
    res.writeHead(500, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ ok: false, error: "server" }));
  }
});

server.listen(PORT, "0.0.0.0", () => {
  const initEnv = loadDevVars();
  const whopLive = initEnv.WHOP_API_KEY && !initEnv.WHOP_API_KEY.includes("replace_with_");
  const resendLive = initEnv.RESEND_API_KEY && !initEnv.RESEND_API_KEY.includes("replace_with_");
  console.log(`StradaOS Whop+OTP Worker listening on http://0.0.0.0:${PORT}/api/pro (Whop=${whopLive ? "LIVE" : "DEV"}, Email=${resendLive ? "LIVE" : "CONSOLE"})`);
});
