import { Env, json, sha256 } from "./util";
import { Caller } from "./auth";

/**
 * Account deletion (called by the app before the Firebase account is removed, or by the owner for e-mail requests).
 * Share links are deleted; financial and usage records are kept for accounting but unlinked from the person
 * (uid replaced by a one-way pseudonym); feedback loses its account link.
 */
export async function deleteMe(env: Env, c: Caller): Promise<Response> {
  const anon = "deleted:" + (await sha256("myoza-delete:" + c.uid)).slice(0, 16);
  const stmts = [
    env.DB.prepare("DELETE FROM shares WHERE uid = ?").bind(c.uid),
    env.DB.prepare("DELETE FROM accounts WHERE uid = ?").bind(c.uid),
    env.DB.prepare("UPDATE usage SET uid = ? WHERE uid = ?").bind(anon, c.uid),
    env.DB.prepare("UPDATE grants SET uid = ? WHERE uid = ?").bind(anon, c.uid),
    env.DB.prepare("UPDATE purchases SET uid = ? WHERE uid = ?").bind(anon, c.uid),
    env.DB.prepare("UPDATE submissions SET uid = ? WHERE uid = ?").bind(anon, c.uid),
    env.DB.prepare("UPDATE redemptions SET uid = ? WHERE uid = ?").bind(anon, c.uid),
    env.DB.prepare("UPDATE feedback SET uid = NULL WHERE uid = ?").bind(c.uid),
  ];
  await env.DB.batch(stmts);
  return json({ ok: true });
}
