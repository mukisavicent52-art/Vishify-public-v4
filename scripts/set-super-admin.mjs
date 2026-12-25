#!/usr/bin/env node
/**
 * VISHIFY UG — One-Time Permanent Super Admin Claim Setup Script
 *
 * Assigns Firebase Auth custom claims ({ superAdmin: true, admin: true, role: "super_admin" })
 * to the single permanent Super Admin owner account using the local Firebase Admin SDK.
 *
 * Requirements:
 * - Zero Cloud Functions / Zero Blaze billing required.
 * - Run locally once from a trusted owner machine with a Firebase Service Account JSON key.
 *
 * Usage:
 *   GOOGLE_APPLICATION_CREDENTIALS="/path/to/vishify-ug-service-account.json" \
 *   node scripts/set-super-admin.mjs birungicatherine069@gmail.com
 */

import fs from "node:fs";
import path from "node:path";
import process from "node:process";
import { initializeApp, cert } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";

const PRIMARY_SUPER_ADMIN_EMAIL = "birungicatherine069@gmail.com";

async function main() {
  const emailArg = (process.argv[2] || PRIMARY_SUPER_ADMIN_EMAIL).trim().toLowerCase();
  if (emailArg !== PRIMARY_SUPER_ADMIN_EMAIL) {
    console.error(
      `Refusing to assign super_admin claim to "${emailArg}". ` +
        `VISHIFY UG enforces a single permanent Super Admin: ${PRIMARY_SUPER_ADMIN_EMAIL}`
    );
    process.exit(1);
  }

  const credPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (!credPath || !fs.existsSync(credPath)) {
    console.error(
      "Missing GOOGLE_APPLICATION_CREDENTIALS pointing to your Firebase service account JSON file.\n" +
        "Download it from Firebase Console -> Project Settings -> Service accounts -> Generate new private key."
    );
    process.exit(1);
  }

  const serviceAccount = JSON.parse(fs.readFileSync(path.resolve(credPath), "utf8"));
  initializeApp({
    credential: cert(serviceAccount),
    projectId: serviceAccount.project_id || "vishify-ug",
  });

  const auth = getAuth();
  const user = await auth.getUserByEmail(emailArg);

  const existingClaims = user.customClaims || {};
  await auth.setCustomUserClaims(user.uid, {
    ...existingClaims,
    superAdmin: true,
    admin: true,
    role: "super_admin",
  });

  // Revoke refresh tokens so the next sign-in or getIdToken(true) immediately carries the claims
  await auth.revokeRefreshTokens(user.uid);

  const updatedUser = await auth.getUser(user.uid);
  console.log("Permanent Super Admin custom claims assigned successfully:");
  console.log("  UID:", updatedUser.uid);
  console.log("  Email:", updatedUser.email);
  console.log("  Custom Claims:", JSON.stringify(updatedUser.customClaims));
  console.log("\nNext step: Sign out and sign back in on Listener APK and Admin APK (or let getIdToken(true) refresh).");
}

main().catch((err) => {
  console.error("Failed to assign Super Admin custom claims:", err);
  process.exit(1);
});
