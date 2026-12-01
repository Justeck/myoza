#!/usr/bin/env node
/**
 * Myoza MCP bridge (local, stdio only — it never opens a network port).
 *
 * Tools
 *   list_exercises      Valid Myoza exercise ids with muscles/equipment (filterable).
 *   get_plan_format     How to write a Myoza bundle (rules + example + JSON Schema).
 *   get_athlete_context Profile, strict constraints, programme and recent sessions, from the
 *                       snapshot the user exported in Myoza › Connect › "Export AI context".
 *   validate_plan       Validates a bundle/programme with the app's own validator (Kotlin CLI).
 *   save_plan_for_import Writes a validated .myoza file to the outbox and, if MYOZA_ADB=1 and a
 *                       phone is connected, opens it in Myoza for the user to review and Apply.
 *
 * Authorisation model: the assistant can only read the context the user exported and propose
 * plans; nothing changes in Myoza until the user taps Apply. Remote deployment would add OAuth
 * and per-user scopes (see docs/MCP.md).
 */
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { z } from "zod";
import { execFileSync, spawnSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, "..");
const home = process.env.MYOZA_HOME || path.join(os.homedir(), ".myoza", "mcp");
const outbox = path.join(home, "outbox");
const cliBin = path.join(root, "tools", "connect-cli", "build", "install", "myoza-connect", "bin", process.platform === "win32" ? "myoza-connect.bat" : "myoza-connect");
const schemaPath = path.join(root, "docs", "schema", "bundle.v1.json");
const sdkAdb = process.env.LOCALAPPDATA ? path.join(process.env.LOCALAPPDATA, "Android", "Sdk", "platform-tools", "adb.exe") : "";
const adb = process.env.ADB || (sdkAdb && fs.existsSync(sdkAdb) ? sdkAdb : "adb");
const adbArgs = process.env.ANDROID_SERIAL ? ["-s", process.env.ANDROID_SERIAL] : [];

function cli(args, input) {
  if (!fs.existsSync(cliBin)) throw new Error(`Connect CLI not built. Run: ./gradlew :tools:connect-cli:installDist`);
  const r = spawnSync(cliBin, args, { input, encoding: "utf8", shell: process.platform === "win32", maxBuffer: 20 * 1024 * 1024 });
  if (r.error) throw r.error;
  return r.stdout.trim();
}

let exerciseCache;
function exercises() { return (exerciseCache ??= JSON.parse(cli(["exercises"]))); }

function readContext() {
  const f = path.join(home, "context.json");
  if (!fs.existsSync(f)) return null;
  return JSON.parse(fs.readFileSync(f, "utf8"));
}

function strictConstraintsFile() {
  const ctx = readContext();
  const strict = ctx?.profile?.constraints?.filter((c) => c.strict) ?? [];
  if (!strict.length) return null;
  const f = path.join(os.tmpdir(), `myoza-constraints-${process.pid}.json`);
  fs.writeFileSync(f, JSON.stringify(strict));
  return f;
}

function validate(text) {
  const args = ["validate", "-"];
  const cf = strictConstraintsFile();
  if (cf) args.push("--constraints", cf);
  return JSON.parse(cli(args, text));
}

const asText = (obj) => ({ content: [{ type: "text", text: typeof obj === "string" ? obj : JSON.stringify(obj, null, 2) }] });

export function buildServer() {
  const server = new McpServer({ name: "myoza", version: "0.1.0" });

  server.tool(
    "list_exercises",
    "List valid Myoza exercise ids. Always use these ids in plans.",
    { query: z.string().optional().describe("Substring filter on id"), muscle: z.string().optional().describe("Muscle group e.g. CHEST, LATS, SIDE_DELTS") },
    async ({ query, muscle }) => {
      const list = exercises().filter((e) => (!query || e.id.includes(query.toLowerCase())) && (!muscle || [...e.primary, ...e.secondary].includes(muscle.toUpperCase())));
      return asText(list);
    },
  );

  server.tool("get_plan_format", "Rules, example and JSON Schema for Myoza plan bundles.", {}, async () => {
    const schema = fs.existsSync(schemaPath) ? JSON.parse(fs.readFileSync(schemaPath, "utf8")) : null;
    return asText({
      rules: [
        "Return one object with format 'myoza.bundle', version 1, and a 'programme'.",
        "schedule maps ISO weekdays (1=Mon…7=Sun) to workout ids; missing days are rest days.",
        "Each exercise: key unique in workout, exerciseId from list_exercises, sets 1-10, repMin<=repMax, restSec 15-600, targetRir 0-5.",
        "Never include starting weights; Myoza calibrates loads from real sessions.",
        "Respect every strict constraint from get_athlete_context.",
      ],
      schema,
    });
  });

  server.tool("get_athlete_context", "The athlete's profile, strict constraints, current programme and recent training, as exported by the user.", {}, async () => {
    const ctx = readContext();
    return asText(ctx ?? { error: `No context exported yet. In Myoza open Coach › Myoza Connect › Export AI context and save it as ${path.join(home, "context.json")}.` });
  });

  server.tool(
    "validate_plan",
    "Validate a Myoza bundle or programme JSON with the app's own rules (including the athlete's strict constraints).",
    { plan: z.string().describe("The bundle/programme JSON text") },
    async ({ plan }) => asText(validate(plan)),
  );

  server.tool(
    "save_plan_for_import",
    "Validate and save a plan as a .myoza file for the user to import. Nothing changes in Myoza until the user taps Apply.",
    { plan: z.string(), name: z.string().regex(/^[\w-]{1,40}$/).describe("File name without extension") },
    async ({ plan, name }) => {
      const v = validate(plan);
      if (!v.ok) return asText({ saved: false, validation: v });
      fs.mkdirSync(outbox, { recursive: true });
      const file = path.join(outbox, `${name}.myoza`);
      fs.writeFileSync(file, plan);
      let delivered = false;
      if (process.env.MYOZA_ADB === "1") {
        try {
          // App-specific external dir: readable by Myoza without storage permissions.
          execFileSync(adb, [...adbArgs, "push", file, `/sdcard/Android/data/app.myoza/files/inbox/${name}.myoza`], { stdio: "ignore" });
          execFileSync(adb, [...adbArgs, "shell", "am", "start", "-n", "app.myoza/.phone.MainActivity", "-a", "app.myoza.IMPORT", "--es", "file", `${name}.myoza`], { stdio: "ignore" });
          delivered = true;
        } catch { delivered = false; }
      }
      return asText({ saved: true, file, openedOnPhone: delivered, next: delivered ? "Review and tap Apply in Myoza." : "Share this file to the phone and open it with Myoza (or paste its contents in Coach › Myoza Connect)." });
    },
  );

  server.resource("plan-schema", "myoza://schema/bundle.v1", async (uri) => ({
    contents: [{ uri: uri.href, mimeType: "application/schema+json", text: fs.existsSync(schemaPath) ? fs.readFileSync(schemaPath, "utf8") : "{}" }],
  }));
  return server;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  await buildServer().connect(new StdioServerTransport());
}
