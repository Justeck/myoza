// End-to-end: save a plan via MCP and deliver it to a connected phone (MYOZA_ADB=1 ANDROID_SERIAL=...).
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { buildServer } from "./server.mjs";

const [a, b] = InMemoryTransport.createLinkedPair();
await buildServer().connect(a);
const client = new Client({ name: "test", version: "1" });
await client.connect(b);
const plan = JSON.stringify({
  format: "myoza.bundle", version: 1, title: "MCP test plan",
  programme: { id: "mcp_test", name: "MCP Full Body", workouts: [{ id: "A", name: "Full Body", exercises: [
    { key: "a1", exerciseId: "leg_press", sets: 3, repMin: 10, repMax: 12, restSec: 120 },
    { key: "a2", exerciseId: "chest_press_machine", sets: 3, repMin: 8, repMax: 12, restSec: 120 },
    { key: "a3", exerciseId: "lat_pulldown", sets: 3, repMin: 8, repMax: 12, restSec: 120 },
  ], cardio: { segments: [{ label: "steady", minutes: 20, intensity: "MODERATE", rpmMin: 75, rpmMax: 90 }] } }], schedule: { 1: "A", 4: "A" } },
});
const r = JSON.parse((await client.callTool({ name: "save_plan_for_import", arguments: { plan, name: "mcp-test" } })).content[0].text);
console.log(r);
process.exit(r.saved ? 0 : 1);
