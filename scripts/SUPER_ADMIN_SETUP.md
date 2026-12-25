# VISHIFY UG — Single-Owner Super Admin Setup (No Cloud Functions / No Blaze)

VISHIFY UG uses **Firebase Authentication**, **Cloud Firestore**, **Firebase Security Rules**, and **Firebase Auth Custom Claims** only — no Cloud Functions, no Cloudflare Workers, and no Blaze billing plan required.

## 1. Permanent Single Super Admin Identity

- Owner Email: `birungicatherine069@gmail.com`
- Required Custom Claims: `{ "superAdmin": true, "admin": true, "role": "super_admin" }`
- Both APKs (`com.vishify.ug` Listener APK and `com.vishify.ug.admin` Admin APK) and `firestore.rules` enforce this single permanent Super Admin identity. Delegated `/admins/{uid}` documents can only hold `moderator` or `editor` roles and can never promote any user to `super_admin`.

## 2. One-Time Local Custom Claim Assignment

1. Open **Firebase Console -> Project `vishify-ug` -> Project Settings -> Service accounts**.
2. Click **Generate new private key** and save the JSON file privately outside the repository (never commit or ship it in any APK).
3. Install `firebase-admin` locally (in a temporary folder or with `npm install --no-save firebase-admin`) using Node.js 18+:
   ```bash
   GOOGLE_APPLICATION_CREDENTIALS="/absolute/path/to/service-account.json" \
   node scripts/set-super-admin.mjs birungicatherine069@gmail.com
   ```
4. Sign out and sign back in (or call `getIdToken(true)`) on both APKs so the refreshed ID token includes the permanent `superAdmin` claims.

## 3. Passcode Management (Super Admin Only)

Once signed in as the Super Admin:
- Open **Profile -> Developer Tools** in the Listener APK (or Admin APK).
- Set an initial passcode, enable or disable passcode protection, change the existing passcode, or reset a forgotten passcode directly from **Security & Access -> Developer Passcode** (or via **Forgot Passcode? Reset** in the verification dialog).
- Passcode hashes are generated with `PBKDF2WithHmacSHA256` (16-byte random salt, 120,000 iterations) and stored in `/securityConfig/developerPasscode`. Passcode protection acts as an app-level convenience lock; real write/admin authorization is enforced by Firebase Auth custom claims and Firestore Security Rules.
