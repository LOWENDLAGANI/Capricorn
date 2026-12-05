/**
 * Capricorn backend.
 *
 * `chat`  — authenticated SSE proxy to an OpenAI-compatible provider. The provider key never
 *           leaves the server. Charges tokens FIFO (expiring bundles first, free grant last).
 * `billing` — bundle orders: a signed-in user opens an order (referenced against the SociaBuzz
 *           checkout link) and submits their payment reference; an admin credits the order, which
 *           writes the FIFO bundle and the user's balance in one transaction.
 * `admin` — admin action API. Requires a Firebase ID token, the ADMIN_PASSPHRASE secret and
 *           either the `admin` custom claim or an allowlisted email.
 *
 * Deploy:
 *   firebase functions:secrets:set PROVIDER_API_KEY
 *   firebase functions:secrets:set ADMIN_PASSPHRASE
 *   firebase deploy --only functions,firestore:rules
 */
import { onRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, FieldValue } from "firebase-admin/firestore";

initializeApp();
const db = getFirestore();

const PROVIDER_API_KEY = defineSecret("PROVIDER_API_KEY");
const ADMIN_PASSPHRASE = defineSecret("ADMIN_PASSPHRASE");

const DAY = 86_400_000;

type Member = { uid: string; email: string; data: FirebaseFirestore.DocumentData };

async function member(req: any): Promise<Member> {
  const header = String(req.headers.authorization || "");
  if (!header.startsWith("Bearer ")) throw new Error("unauthenticated");
  const decoded = await getAuth().verifyIdToken(header.slice(7));
  const snap = await db.doc(`users/${decoded.uid}`).get();
  if (!snap.exists) throw new Error("no profile");
  const data = snap.data() || {};
  if (data.banned === true) throw new Error("account suspended");
  return { uid: decoded.uid, email: String(decoded.token.email || ""), data };
}

function isAdmin(m: Member): boolean {
  const allow = (process.env.ADMIN_EMAILS || "")
    .split(",")
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean);
  return m.data.role === "admin" || (!!m.email && allow.includes(m.email.toLowerCase()));
}

async function audit(actor: string, action: string, target: string, detail: string) {
  await db.collection("audit").add({ actor, action, target, detail, at: Date.now() });
}

/** Consumes `amount` tokens: bundles by expiry first, then the permanent free grant. */
async function consume(uid: string, amount: number): Promise<number> {
  const userRef = db.doc(`users/${uid}`);
  const bundlesRef = userRef.collection("bundles");

  return db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    const user = userSnap.data() || {};
    let left = Math.max(0, Math.round(amount));

    const bundlesSnap = await tx.get(bundlesRef.orderBy("expiresAt", "asc"));
    let bundleTotal = 0;
    for (const doc of bundlesSnap.docs) {
      const b = doc.data();
      const remaining = Number(b.remaining || 0);
      if (remaining <= 0) continue;
      const take = Math.min(remaining, left);
      if (take > 0) {
        tx.update(doc.ref, { remaining: remaining - take });
        left -= take;
      }
      bundleTotal += remaining - take;
    }

    const free = Number(user.freeTokens || 0);
    const freeTake = Math.min(free, left);
    left -= freeTake;

    tx.update(userRef, {
      freeTokens: free - freeTake,
      bundleTokens: bundleTotal,
      tokensUsed: FieldValue.increment(Math.round(amount) - left),
    });
    return Math.round(amount) - left;
  });
}

export const chat = onRequest(
  { secrets: [PROVIDER_API_KEY], timeoutSeconds: 300, memory: "512MiB", cors: false },
  async (req, res) => {
    let m: Member;
    try {
      m = await member(req);
    } catch (e: any) {
      res.status(401).json({ error: String(e?.message || e) });
      return;
    }

    const body = req.body || {};
    const conversationId = String(body.conversationId || "");
    const text = String(body.message || "");
    if (!conversationId || !text) {
      res.status(400).json({ error: "conversationId and message are required" });
      return;
    }

    const convRef = db.doc(`conversations/${conversationId}`);
    const convSnap = await convRef.get();
    if (!convSnap.exists || convSnap.get("ownerUid") !== m.uid) {
      res.status(403).json({ error: "not your conversation" });
      return;
    }

    const global = (await db.doc("settings/global").get()).data() || {};
    const baseUrl = String(global.baseUrl || "https://openrouter.ai/api/v1").replace(/\/$/, "");
    const model = String(body.modelId || global.defaultModelId || "openrouter/auto");
    const systemPrompt = String(global.systemPrompt || "You are Capricorn, a concise and helpful assistant.");
    const temperature = Number(global.temperature ?? 0.7);
    const maxTokens = Number(global.maxTokens ?? 1024);

    const history = Array.isArray(body.history) ? body.history : [];
    const messages = [
      { role: "system", content: systemPrompt },
      ...history
        .filter((h: any) => h && (h.role === "user" || h.role === "assistant") && h.content)
        .slice(-10)
        .map((h: any) => ({ role: h.role, content: String(h.content) })),
      { role: "user", content: text },
    ];

    res.setHeader("Content-Type", "text/event-stream");
    res.setHeader("Cache-Control", "no-cache, no-transform");
    res.setHeader("Connection", "keep-alive");
    res.flushHeaders?.();

    const send = (obj: unknown) => res.write(`data: ${JSON.stringify(obj)}\n\n`);

    let answer = "";
    let usageTokens = 0;

    try {
      const upstream = await fetch(`${baseUrl}/chat/completions`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${PROVIDER_API_KEY.value()}`,
        },
        body: JSON.stringify({
          model,
          stream: true,
          temperature,
          max_tokens: maxTokens,
          stream_options: { include_usage: true },
          messages,
        }),
      });

      if (!upstream.ok || !upstream.body) {
        const detail = await upstream.text().catch(() => "");
        send({ error: `Provider error ${upstream.status}: ${detail.slice(0, 300)}` });
        res.end();
        return;
      }

      const reader = upstream.body.getReader();
      const decoder = new TextDecoder();
      let buffer = "";

      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
        const lines = buffer.split("\n");
        buffer = lines.pop() || "";
        for (const raw of lines) {
          const line = raw.trim();
          if (!line.startsWith("data:")) continue;
          const payload = line.slice(5).trim();
          if (!payload || payload === "[DONE]") continue;
          try {
            const json = JSON.parse(payload);
            const delta = json.choices?.[0]?.delta?.content || "";
            if (delta) {
              answer += delta;
              send({ delta });
            }
            if (json.usage?.total_tokens) usageTokens = Number(json.usage.total_tokens);
          } catch {
            /* keep-alive or partial frame */
          }
        }
      }
    } catch (e: any) {
      send({ error: String(e?.message || e) });
      res.end();
      return;
    }

    const charged = await consume(m.uid, usageTokens || Math.ceil(answer.length / 4));
    const now = Date.now();

    await convRef.collection("messages").add({
      role: "assistant",
      text: answer,
      modelId: model,
      createdAt: now,
      tokens: charged,
    });
    await convRef.update({
      updatedAt: now,
      messageCount: FieldValue.increment(1),
      modelId: model,
    });

    const profile = await db.doc(`users/${m.uid}`).get();
    const balance = Number(profile.get("freeTokens") || 0);

    send({ done: true, usage: { tokens: charged, balance } });
    res.write("data: [DONE]\n\n");
    res.end();
  },
);

type OrderData = FirebaseFirestore.DocumentData;

function toOrder(id: string, d: OrderData) {
  return {
    id,
    uid: String(d.uid || ""),
    email: String(d.email || ""),
    planId: String(d.planId || ""),
    label: String(d.label || ""),
    tokens: Number(d.tokens || 0),
    priceMyr: Number(d.priceMyr || 0),
    days: Number(d.days || 30),
    status: String(d.status || "pending"),
    reference: String(d.reference || ""),
    paymentRef: String(d.paymentRef || ""),
    createdAt: Number(d.createdAt || 0),
  };
}

/** Bundle purchases: create → pay → claim → admin credit. */
export const billing = onRequest(
  { secrets: [ADMIN_PASSPHRASE], timeoutSeconds: 60, memory: "256MiB", cors: false },
  async (req, res) => {
    res.setHeader("Content-Type", "application/json");

    let m: Member;
    try {
      m = await member(req);
    } catch (e: any) {
      res.status(401).json({ ok: false, error: String(e?.message || e) });
      return;
    }

    const action = String(req.body?.action || "");
    try {
      switch (action) {
        case "create": {
          const planId = String(req.body?.planId || "");
          const global = (await db.doc("settings/global").get()).data() || {};
          const plans: any[] = Array.isArray(global.plans) ? global.plans : [];
          const plan = plans.find((p: any) => String(p?.id) === planId);
          if (!plan) throw new Error("unknown plan");
          const tokens = Math.max(0, Math.round(Number(plan.tokens || 0)));
          if (tokens <= 0) throw new Error("plan has no tokens");
          const checkout = String(global.sociabuzzUrl || "").trim();
          if (!checkout) throw new Error("checkout is not configured");

          const reference = `CAP-${Math.random().toString(36).slice(2, 8).toUpperCase()}`;
          let checkoutUrl = checkout;
          try {
            const url = new URL(checkout);
            url.searchParams.set("ref", reference);
            checkoutUrl = url.toString();
          } catch {
            /* not a full URL; the reference is still shown in the app */
          }

          const ref = db.collection("orders").doc();
          const order = {
            uid: m.uid,
            email: m.email,
            planId,
            label: String(plan.label || planId),
            tokens,
            priceMyr: Number(plan.priceMyr || 0),
            days: Number(plan.days || 30),
            status: "pending",
            reference,
            paymentRef: "",
            createdAt: Date.now(),
          };
          await ref.set(order);
          await audit(m.uid, "order", ref.id, `${planId} / ${tokens} tokens / ${reference}`);
          res.json({ ok: true, order: toOrder(ref.id, order), checkoutUrl });
          return;
        }

        case "mine": {
          const snap = await db.collection("orders").where("uid", "==", m.uid).limit(50).get();
          const orders = snap.docs
            .map((d: any) => toOrder(d.id, d.data()))
            .sort((a: any, b: any) => b.createdAt - a.createdAt)
            .slice(0, 20);
          res.json({ ok: true, orders });
          return;
        }

        case "claim": {
          const orderId = String(req.body?.orderId || "");
          const paymentRef = String(req.body?.paymentRef || "").trim().slice(0, 120);
          if (!orderId || paymentRef.length < 3) {
            throw new Error("orderId and the payment reference are required");
          }
          const ref = db.doc(`orders/${orderId}`);
          const snap = await ref.get();
          if (!snap.exists) throw new Error("order not found");
          if (snap.get("uid") !== m.uid) throw new Error("not your order");
          const status = String(snap.get("status") || "pending");
          if (status !== "pending" && status !== "submitted") throw new Error(`order is ${status}`);
          await ref.update({ status: "submitted", paymentRef, submittedAt: Date.now() });
          await audit(m.uid, "claim", orderId, paymentRef);
          res.json({ ok: true, order: toOrder(orderId, (await ref.get()).data() || {}) });
          return;
        }

        default:
          break;
      }

      // ---- admin-only actions ----
      const passphrase = String(req.body?.passphrase || "");
      if (!passphrase || passphrase !== ADMIN_PASSPHRASE.value() || !isAdmin(m)) {
        res.status(403).json({ ok: false, error: "not authorised" });
        return;
      }

      switch (action) {
        case "orders": {
          const snap = await db
            .collection("orders")
            .where("status", "in", ["pending", "submitted"])
            .limit(50)
            .get();
          const orders = snap.docs
            .map((d: any) => toOrder(d.id, d.data()))
            .sort((a: any, b: any) => b.createdAt - a.createdAt);
          res.json({ ok: true, orders });
          return;
        }

        case "fulfil": {
          const orderId = String(req.body?.orderId || "");
          if (!orderId) throw new Error("orderId required");
          const orderRef = db.doc(`orders/${orderId}`);

          const result = await db.runTransaction(async (tx) => {
            const snap = await tx.get(orderRef);
            if (!snap.exists) throw new Error("order not found");
            const o = snap.data() || {};
            const uid = String(o.uid || "");
            const tokens = Math.max(0, Math.round(Number(o.tokens || 0)));
            if (String(o.status) === "credited") return { credited: false, uid, tokens };
            if (!uid || tokens <= 0) throw new Error("order is incomplete");

            const userRef = db.doc(`users/${uid}`);
            const userSnap = await tx.get(userRef);
            if (!userSnap.exists) throw new Error("user not found");

            const days = Math.max(1, Number(o.days || 30));
            const now = Date.now();
            tx.set(db.doc(`users/${uid}`).collection("bundles").doc(orderId), {
              tokens,
              remaining: tokens,
              expiresAt: now + days * DAY,
              grantedAt: now,
              source: "sociabuzz",
              orderId,
              reference: String(o.reference || ""),
            });
            tx.update(userRef, { bundleTokens: FieldValue.increment(tokens) });
            tx.update(orderRef, { status: "credited", creditedAt: now, creditedBy: m.uid });
            return { credited: true, uid, tokens };
          });

          if (result.credited) await audit(m.uid, "credit", orderId, `${result.tokens} tokens to ${result.uid}`);
          res.json({ ok: true, alreadyCredited: !result.credited });
          return;
        }

        case "reject": {
          const orderId = String(req.body?.orderId || "");
          if (!orderId) throw new Error("orderId required");
          const ref = db.doc(`orders/${orderId}`);
          const snap = await ref.get();
          if (!snap.exists) throw new Error("order not found");
          if (String(snap.get("status")) === "credited") throw new Error("order already credited");
          await ref.update({ status: "rejected", rejectedAt: Date.now(), rejectedBy: m.uid });
          await audit(m.uid, "reject", orderId, String(snap.get("reference") || ""));
          res.json({ ok: true });
          return;
        }

        default:
          res.status(400).json({ ok: false, error: `unknown action ${action}` });
      }
    } catch (e: any) {
      res.status(500).json({ ok: false, error: String(e?.message || e) });
    }
  },
);

export const admin = onRequest(
  { secrets: [ADMIN_PASSPHRASE], timeoutSeconds: 120, memory: "512MiB", cors: false },
  async (req, res) => {
    res.setHeader("Content-Type", "application/json");

    let m: Member;
    try {
      m = await member(req);
    } catch (e: any) {
      res.status(401).json({ ok: false, error: String(e?.message || e) });
      return;
    }

    const passphrase = String(req.body?.passphrase || "");
    if (!passphrase || passphrase !== ADMIN_PASSPHRASE.value()) {
      res.status(403).json({ ok: false, error: "not authorised" });
      return;
    }
    if (!isAdmin(m)) {
      res.status(403).json({ ok: false, error: "not authorised" });
      return;
    }

    const action = String(req.body?.action || "");
    try {
      switch (action) {
        case "unlock":
          res.json({ ok: true, uid: m.uid });
          return;

        case "stats": {
          const users = await db.collection("users").count().get();
          const conversations = await db.collection("conversations").count().get();
          const messages = await db.collectionGroup("messages").count().get();
          const admins = await db.collection("users").where("role", "==", "admin").count().get();
          const banned = await db.collection("users").where("banned", "==", true).count().get();
          const all = await db.collection("users").select("tokensUsed").get();
          let tokensUsed = 0;
          all.forEach((d: any) => {
            tokensUsed += Number(d.get("tokensUsed") || 0);
          });
          res.json({
            ok: true,
            users: users.data().count,
            conversations: conversations.data().count,
            messages: messages.data().count,
            admins: admins.data().count,
            banned: banned.data().count,
            tokensUsed,
          });
          return;
        }

        case "users": {
          const search = String(req.body?.search || "").trim().toLowerCase();
          let snap;
          if (search) {
            snap = await db
              .collection("users")
              .orderBy("email")
              .startAt(search)
              .endAt(search + "\uf8ff")
              .limit(50)
              .get();
          } else {
            snap = await db.collection("users").limit(50).get();
          }
          const users = snap.docs.map((d: any) => {
            const u = d.data();
            return {
              uid: d.id,
              email: u.email || "",
              displayName: u.displayName || "",
              role: u.role || "user",
              banned: !!u.banned,
              freeTokens: Number(u.freeTokens || 0),
              bundleTokens: Number(u.bundleTokens || 0),
              tokensUsed: Number(u.tokensUsed || 0),
            };
          });
          res.json({ ok: true, users });
          return;
        }

        case "ban": {
          const uid = String(req.body?.uid || "");
          const banned = !!req.body?.banned;
          if (!uid) throw new Error("uid required");
          await db.doc(`users/${uid}`).update({ banned });
          await audit(m.uid, banned ? "ban" : "unban", uid, m.email);
          res.json({ ok: true });
          return;
        }

        case "role": {
          const uid = String(req.body?.uid || "");
          const role = String(req.body?.role || "user");
          if (!uid) throw new Error("uid required");
          await db.doc(`users/${uid}`).update({ role });
          const authUser = await getAuth().getUser(uid);
          await getAuth().setCustomUserClaims(uid, {
            ...(authUser.customClaims || {}),
            admin: role === "admin",
          });
          await audit(m.uid, "role", uid, `${m.email} -> ${role}`);
          res.json({ ok: true });
          return;
        }

        case "grant": {
          const uid = String(req.body?.uid || "");
          const tokens = Number(req.body?.tokens || 0);
          const days = Number(req.body?.days || 30);
          if (!uid || tokens <= 0) throw new Error("uid and positive tokens required");
          const ref = db.doc(`users/${uid}`).collection("bundles").doc();
          await ref.set({
            tokens,
            remaining: tokens,
            expiresAt: Date.now() + days * DAY,
            grantedAt: Date.now(),
            source: "manual",
            grantedBy: m.uid,
          });
          await db.doc(`users/${uid}`).update({
            bundleTokens: FieldValue.increment(tokens),
          });
          await audit(m.uid, "grant", uid, `${tokens} tokens / ${days}d`);
          res.json({ ok: true });
          return;
        }

        default:
          res.status(400).json({ ok: false, error: `unknown action ${action}` });
      }
    } catch (e: any) {
      res.status(500).json({ ok: false, error: String(e?.message || e) });
    }
  },
);
