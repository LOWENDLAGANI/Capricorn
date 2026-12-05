# Setup

## 1. Create the Firebase project

1. <https://console.firebase.google.com> → **Add project**.
2. **Build → Authentication → Get started → Email/Password → Enable** (Google sign-in is not wired in this build).
3. **Build → Firestore Database → Create database** (production mode).
4. Upgrade to the **Blaze** plan — Cloud Functions need it for outbound provider calls.

## 2. Point the app at it

**Project settings → General → Your apps → Add app → Android**, package name `com.capricorn.chat`.
Firebase gives you `google-services.json`; Capricorn reads the same values from `local.properties`
instead (no plugin, so the project builds without the file):

```properties
# local.properties  (never committed)
sdk.dir=/path/to/Android/sdk
CAPRICORN_FB_API_KEY=AIza...
CAPRICORN_FB_APP_ID=1:1234567890:android:abc123
CAPRICORN_FB_PROJECT_ID=your-project-id
CAPRICORN_FB_SENDER_ID=1234567890
CAPRICORN_FB_STORAGE_BUCKET=your-project-id.firebasestorage.app
CAPRICORN_FUNCTIONS_REGION=us-central1
```

These are client identifiers, not secrets — Firestore rules and Functions do the enforcing.
With the values blank the app runs in demo mode.

If you already have `google-services.json`, copy `client.api_key.current_key`,
`client.client_info.mobilesdk_app_id`, `project_info.project_id`,
`project_info.project_number` and `project_info.storage_bucket` from it.

## 3. Deploy rules, indexes and functions

```bash
npm --prefix functions install
firebase login
firebase use --add            # select your project

firebase deploy --only firestore:rules,firestore:indexes
firebase deploy --only functions
```

## 4. Set the two secrets

```bash
firebase functions:secrets:set PROVIDER_API_KEY   # OpenRouter / OpenAI / Gemini / DeepSeek key
firebase functions:secrets:set ADMIN_PASSPHRASE   # what you type after the 10 taps
```

Optional allowlist (emails that may enter the admin panel before any claim exists):

```bash
firebase functions:config:set admin.emails="you@example.com"   # functions v1 syntax; v2 prefers env
```

For Functions v2, set it with `firebase functions:secrets:set` or the console's environment
variables and read `process.env.ADMIN_EMAILS`.

## 5. Grant yourself admin

Sign up in the app once, then in **Firestore → users → your uid** set:

```
role: "admin"
```

That is enough for the `admin` action API (it checks `role == "admin"` or `ADMIN_EMAILS`) and for
`firestore.rules` you also need the **custom claim**. Set it with the Admin SDK, e.g. a one-off
local script or the Functions shell:

```js
admin.auth().setCustomUserClaims("YOUR_UID", { admin: true });
```

The admin panel's **Users → role** button does both (`users/role` + custom claims) once you are
already inside.

## 6. Seed `settings/global`

Create the document `settings/global` (any values you want as defaults):

```json
{
  "baseUrl": "https://openrouter.ai/api/v1",
  "defaultModelId": "openrouter/auto",
  "systemPrompt": "You are Capricorn, a concise and helpful assistant.",
  "temperature": 0.7,
  "maxTokens": 1024,
  "signupGrant": 1000000,
  "sociabuzzUrl": "https://sociabuzz.com/your-handle/tribe",
  "plans": [
    { "id": "p5",  "label": "Starter", "tokens": 5000000,  "priceMyr": 15, "days": 30 },
    { "id": "p10", "label": "Plus",    "tokens": 10000000, "priceMyr": 25, "days": 30 },
    { "id": "p15", "label": "Pro",     "tokens": 15000000, "priceMyr": 35, "days": 30 }
  ],
  "models": [
    { "id": "openrouter/auto", "name": "Auto (OpenRouter)", "provider": "openrouter", "paidOnly": false, "contextK": 200 }
  ]
}
```

New accounts start with `signupGrant` free tokens (read from this document at sign-up).

## 7. Bundle purchases

Bundles are sold through the `sociabuzzUrl` checkout link and credited by an admin:

1. The buyer taps a plan in **Tokens**. `billing/create` writes an order in `orders/{id}` with a
   `CAP-xxxxxx` reference and returns the checkout link with `?ref=<reference>` attached.
2. After paying, the buyer enters the payment reference from their receipt (`billing/claim`) — the
   order turns `submitted`.
3. Any admin opens **Admin → Orders**, checks the reference against the payment, and taps ✓.
   `billing/fulfil` writes the bundle to `users/{uid}/bundles` and increments `bundleTokens` in one
   transaction, then marks the order `credited`. ✕ rejects the order without crediting.

Clients can never write `orders` or `bundles`; both collections are server-only (`firestore.rules`).
`billing` is deployed with the other functions and uses the same `ADMIN_PASSPHRASE` secret for the
admin actions.

## 8. Try it

```bash
./gradlew :app:installDebug     # or assembleDebug and sideload app/build/outputs/apk/debug/app-debug.apk
```

Send a message, then **tap the logo 10 times within 3 seconds** and enter the passphrase.

In demo mode (no Firebase values) the same flow runs locally: a purchase is credited immediately so
the balance, bundles and order list can be exercised without a project.

## Troubleshooting

| Symptom | Cause |
| --- | --- |
| App shows "Demo mode" | `CAPRICORN_FB_*` values missing from `local.properties` — rebuild after editing |
| `chat` returns 401 | Not signed in, or the user document does not exist yet |
| `chat` returns 403 | Conversation belongs to another uid |
| "not authorised" after the passphrase | The account is not `admin` and not in `ADMIN_EMAILS`, or the secret was not set |
| Admin writes rejected | `firestore.rules` needs the `admin: true` custom claim |
| Nothing streams | `PROVIDER_API_KEY` wrong for the selected `baseUrl`, or quota exhausted at the provider |
