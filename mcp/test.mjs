// Smoke test: drives the MCP server in-process over an in-memory transport.
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { buildServer } from "./server.mjs";

const [a, b] = InMemoryTransport.createLinkedPair();
await buildServer().connect(a);
const client = new Client({ name: "test", version: "1" });
await client.connect(b);
const call = async (name, args = {}) => JSON.parse((await client.callTool({ name, arguments: args })).content[0].text);

console.log("tools:", (await client.listTools()).tools.map((t) => t.name).join(", "));
console.log("lats:", (await call("list_exercises", { muscle: "LATS" })).map((e) => e.id).join(", "));
const good = JSON.stringify({ format: "myoza.bundle", version: 1, programme: { id: "t", name: "T", workouts: [{ id: "A", name: "A", exercises: [{ key: "a1", exerciseId: "lat_pulldown", sets: 3, repMin: 8, repMax: 12, restSec: 90 }] }], schedule: { 1: "A" } } });
const bad = good.replace("lat_pulldown", "not_an_exercise");
const v1 = await call("validate_plan", { plan: good });
const v2 = await call("validate_plan", { plan: bad });
console.log("valid plan ok:", v1.ok, "| invalid plan ok:", v2.ok, v2.issues?.[0]?.code);
const fmt = await call("get_plan_format");
console.log("schema present:", !!fmt.schema);
if (!v1.ok || v2.ok || !fmt.schema) { console.log("FAIL"); process.exit(1); }
console.log("PASS");
process.exit(0);
