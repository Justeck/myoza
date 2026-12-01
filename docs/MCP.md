# Myoza Connect & the MCP bridge

## Without MCP (any assistant)
1. Myoza › Coach › Myoza Connect › **Copy instructions** and paste them into ChatGPT, Claude or Gemini.
2. Discuss your goals; ask it to output the final plan as a Myoza bundle.
3. Share the reply to Myoza (Android share sheet), open a saved `.myoza`/`.json` file, or paste it into Connect.
4. Myoza validates it (exercise ids, ranges, your strict constraints), shows a preview, and only changes your programme when you tap **Apply**. Every version is kept and can be restored from Coach › Programme.

Format: `docs/schema/bundle.v1.json` (`format: "myoza.bundle"`, `version: 1`).

## Local MCP bridge (`mcp/`)
A stdio MCP server — it opens **no network port**.

| Tool | Purpose |
|---|---|
| `list_exercises` | Valid exercise ids with muscles/equipment (filter by `query`/`muscle`). |
| `get_plan_format` | Rules + JSON Schema. |
| `get_athlete_context` | Reads the snapshot you export in Connect › **Export AI context** (save it as `~/.myoza/mcp/context.json`). |
| `validate_plan` | Runs the app's own Kotlin validator (`tools/connect-cli`) including your strict constraints. |
| `save_plan_for_import` | Validates, writes `~/.myoza/mcp/outbox/<name>.myoza`; with `MYOZA_ADB=1` pushes it to the connected phone and opens the Myoza preview. |

Setup:
```
./gradlew :tools:connect-cli:installDist
cd mcp && npm install && node test.mjs     # smoke test
```
Claude Desktop / other MCP clients config:
```json
{ "mcpServers": { "myoza": { "command": "node", "args": ["C:/Users/justi/Projects/Myoza/mcp/server.mjs"], "env": { "MYOZA_ADB": "1" } } } }
```
Verified: tools listed, validation shared with the app, plan delivered to the phone emulator and shown as a preview; Apply → new programme version; Restore → previous version.

## Future remote deployment
Run the same tool surface behind HTTPS (Streamable HTTP transport) with OAuth 2.1, per-user scopes (`plans:write`, `context:read`), and the cloud sync API instead of adb. Writes stay proposals that the user approves in the app.
