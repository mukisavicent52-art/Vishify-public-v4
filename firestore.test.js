const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "admin_789";
const ADMIN_EMAIL = "birungicatherine069@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb
      .collection("tracks")
      .where("publicAccess", "==", true)
      .where("status", "==", "approved")
      .get()
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("tracks").doc("track_unauth").set({
      title: "Hack",
      artistName: "Anon",
      genre: "Afrobeat",
      audioUrl: "https://example.com/a.mp3",
      durationMs: 120000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: true,
      status: "approved",
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
});

test("User profile isolation and PII protection", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();

  const created = pastTime(5000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read or modify Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastTime(1000),
    })
  );

  // Alice can update her own displayName while preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice UG",
      updatedAt: pastTime(1000),
    })
  );

  // Ghost field rejected (Shadow Update test)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );
});

test("Track upload moderation, private isolation, and public catalogue queries", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_999", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();

  const created = pastTime(8000);

  // Regular user cannot self-approve a public track
  await assertFails(
    aliceDb.collection("tracks").doc("track_self_approve").set({
      title: "Kampala Nights",
      artistName: "Alice",
      genre: "Afrobeat",
      audioUrl: "https://example.com/song.mp3",
      durationMs: 185000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: true,
      status: "approved",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Regular user can submit pending public track with album metadata
  await assertSucceeds(
    aliceDb.collection("tracks").doc("track_pending_1").set({
      title: "Kampala Nights",
      artistName: "Alice",
      album: "Lake Breeze LP",
      genre: "Afrobeat",
      audioUrl: "https://example.com/song.mp3",
      durationMs: 185000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: false,
      status: "pending",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Oversized album title (>120 chars) is rejected by rules
  await assertFails(
    aliceDb.collection("tracks").doc("track_bad_album").set({
      title: "Kampala Nights",
      artistName: "Alice",
      album: "A".repeat(121),
      genre: "Afrobeat",
      audioUrl: "https://example.com/song.mp3",
      durationMs: 185000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: false,
      status: "pending",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Regular user can upload private track
  await assertSucceeds(
    aliceDb.collection("tracks").doc("track_private_1").set({
      title: "Studio Demo",
      artistName: "Alice",
      genre: "Hip-hop",
      audioUrl: "file:///data/user/0/demo.mp3",
      durationMs: 90000,
      uploaderId: ALICE_UID,
      publicAccess: false,
      instrumental: true,
      featured: false,
      trending: false,
      downloadable: false,
      status: "private",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read Alice's private track or pending track
  await assertFails(bobDb.collection("tracks").doc("track_private_1").get());
  await assertFails(bobDb.collection("tracks").doc("track_pending_1").get());

  // Unfiltered tracks query fails for regular users
  await assertFails(bobDb.collection("tracks").get());

  // Spoofed unverified admin email cannot approve
  await assertFails(
    spoofedAdminDb.collection("tracks").doc("track_pending_1").update({
      status: "approved",
      updatedAt: pastTime(1000),
    })
  );

  // Verified admin approves and features track
  await assertSucceeds(
    adminDb.collection("tracks").doc("track_pending_1").update({
      status: "approved",
      featured: true,
      trending: true,
      downloadable: true,
      updatedAt: pastTime(1000),
    })
  );

  // Bob can now query approved public tracks
  await assertSucceeds(
    bobDb
      .collection("tracks")
      .where("publicAccess", "==", true)
      .where("status", "==", "approved")
      .get()
  );

  // Alice can query her own uploads
  await assertSucceeds(
    aliceDb.collection("tracks").where("uploaderId", "==", ALICE_UID).get()
  );
});

test("User subcollections: liked, recentSearches, listeningHistory, notifications", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("liked").doc("track_1").set({
      userId: ALICE_UID,
      trackId: "track_1",
      title: "Kampala Nights",
      artistName: "Alice",
      genre: "Afrobeat",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("liked").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("liked").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("recentSearches")
      .doc("search_1")
      .set({
        userId: ALICE_UID,
        query: "afrobeat",
        createdAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("listeningHistory")
      .doc("track_1")
      .set({
        userId: ALICE_UID,
        trackId: "track_1",
        title: "Kampala Nights",
        artistName: "Alice",
        playedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notifications")
      .doc("notif_1")
      .set({
        userId: ALICE_UID,
        title: "Track Submitted",
        message: "Your track is awaiting moderation.",
        category: "system",
        readFlag: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notifications")
      .doc("notif_1")
      .update({
        readFlag: true,
        updatedAt: pastTime(500),
      })
  );
});

test("Playlists, artists, genres, and reports permissions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = pastTime(3000);

  await assertSucceeds(
    aliceDb.collection("playlists").doc("pl_1").set({
      name: "Kampala Drive",
      trackIds: ["track_1"],
      ownerId: ALICE_UID,
      ownerName: "Alice",
      visibility: "private",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("playlists").doc("pl_1").get());
  await assertSucceeds(
    aliceDb.collection("playlists").where("ownerId", "==", ALICE_UID).get()
  );

  // Admin creates artist & genre; regular user cannot
  await assertFails(
    aliceDb.collection("genres").doc("afrobeat").set({
      name: "Afrobeat",
      published: true,
      createdAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("genres").doc("afrobeat").set({
      name: "Afrobeat",
      published: true,
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("genres").where("published", "==", true).get()
  );

  await assertSucceeds(
    adminDb.collection("artists").doc("artist_1").set({
      name: "Kampala Star",
      biography: "Ugandan Afrobeat producer and vocalist.",
      primaryGenre: "Afrobeat",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("artists").where("published", "==", true).get()
  );

  // Admin publishes announcement; regular user reads published only
  await assertFails(
    aliceDb.collection("announcements").doc("ann_1").set({
      title: "Fake Release",
      message: "Unauthorized announcement.",
      published: true,
      createdAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("announcements").doc("ann_1").set({
      title: "New Kampala Drops",
      message: "Fresh Afrobeat releases added this weekend.",
      published: true,
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("announcements").where("published", "==", true).get()
  );

  // Reports: reporter can submit open report, cannot resolve; admin resolves
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      trackId: "track_1",
      reporterId: ALICE_UID,
      reason: "Incorrect artist attribution",
      status: "open",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
  await assertFails(
    aliceDb.collection("reports").doc("rep_1").update({
      status: "resolved",
      updatedAt: pastTime(500),
    })
  );
  await assertSucceeds(
    adminDb.collection("reports").doc("rep_1").update({
      status: "resolved",
      updatedAt: pastTime(500),
    })
  );
});

test("FCM tokens create, overwrite update, cross-user isolation, and admins registry", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const tokenDocId = "a1b2c3d4e5f60718293a4b5c6d7e8f90";

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("fcmTokens")
      .doc(tokenDocId)
      .set({
        userId: ALICE_UID,
        token: "fcm_sample_token_1234567890",
        platform: "android",
        enabled: true,
        updatedAt: pastTime(3000),
      })
  );

  // Re-syncing existing token with .set(...) updates enabled + updatedAt cleanly
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("fcmTokens")
      .doc(tokenDocId)
      .set({
        userId: ALICE_UID,
        token: "fcm_sample_token_1234567890",
        platform: "android",
        enabled: false,
        updatedAt: pastTime(1000),
      })
  );

  // Invalid platform or cross-user write rejected
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("fcmTokens")
      .doc(tokenDocId)
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("fcmTokens")
      .doc("bad_platform_token")
      .set({
        userId: ALICE_UID,
        token: "fcm_sample_token_1234567890",
        platform: "web",
        enabled: true,
        updatedAt: pastTime(1000),
      })
  );

  // Users cannot self-assign admin status in /admins/{uid}
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      email: "alice@example.com",
      createdAt: pastTime(1000),
    })
  );
});

test("Admin APK and Listeners APK parity: admin marker management, Cloudinary track metadata, genres, announcements, and reports", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const primaryAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_admin", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();

  const now = pastTime(4000);

  // Primary verified admin can provision & list another admin in /admins/{uid}
  await assertSucceeds(
    primaryAdminDb.collection("admins").doc(BOB_UID).set({
      email: "bob@example.com",
      createdAt: now,
    })
  );
  await assertSucceeds(primaryAdminDb.collection("admins").get());
  await assertFails(aliceDb.collection("admins").get());
  await assertFails(spoofedAdminDb.collection("admins").get());

  // Newly provisioned Admin APK user can now list/moderate catalogue
  await assertSucceeds(
    bobDb.collection("tracks").doc("track_cloudinary_1").set({
      title: "Entebbe Sunset",
      artistName: "Bob",
      genre: "Afrobeat",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/sunset.mp3",
      coverUrl: "https://res.cloudinary.com/banurqu8/image/upload/v1/vishify/covers/sunset.webp",
      audioPublicId: "vishify/audio/sunset",
      coverPublicId: "vishify/covers/sunset",
      audioFormat: "mp3",
      audioBytes: 3145728,
      durationMs: 210000,
      uploaderId: BOB_UID,
      publicAccess: true,
      instrumental: false,
      featured: true,
      trending: false,
      downloadable: true,
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin APK can update genres and announcements with updatedAt, and resolve reports with resolutionNote
  await assertSucceeds(
    bobDb.collection("genres").doc("afro_fusion").set({
      name: "Afro Fusion",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("genres").doc("afro_fusion").update({
      published: false,
      updatedAt: pastTime(1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("announcements").doc("ann_admin_apk").set({
      title: "Studio Maintenance",
      message: "New creator tools live in Admin Studio.",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin APK can send moderation/announcement notifications to listeners
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_mod_1").set({
      userId: ALICE_UID,
      title: "Track Featured",
      message: "Your release was featured.",
      category: "moderation",
      readFlag: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Listener creates report; Admin APK resolves with resolutionNote
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_admin_apk").set({
      trackId: "track_cloudinary_1",
      reporterId: ALICE_UID,
      reason: "Duplicate upload",
      status: "open",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("reports").doc("rep_admin_apk").update({
      status: "resolved",
      resolutionNote: "Duplicate removed by Admin APK.",
      updatedAt: pastTime(500),
    })
  );
});

test("Single-owner Super Admin, Firebase-only securityConfig passcode rules, under_review moderation, and cross-account song visibility", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const primaryAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
      superAdmin: true,
      admin: true,
      role: "super_admin",
    })
    .firestore();
  const claimsSuperAdminDb = testEnv
    .authenticatedContext("claims_owner_uid", {
      email: "owner_alt@vishify.ug",
      email_verified: true,
      superAdmin: true,
      admin: true,
      role: "super_admin",
    })
    .firestore();

  const now = pastTime(4000);

  // Ordinary listeners cannot read/write /securityConfig
  await assertFails(aliceDb.collection("securityConfig").doc("developerPasscode").get());
  await assertFails(
    aliceDb.collection("securityConfig").doc("developerPasscode").set({
      hashHex: "a".repeat(64),
      saltHex: "b".repeat(32),
      iterations: 120000,
      algorithm: "PBKDF2WithHmacSHA256",
      enabled: true,
      passcodeVersion: 1,
      updatedBy: ALICE_UID,
      updatedAt: now,
    })
  );

  // Ordinary listener cannot self-promote to super_admin without active passcode proof
  await assertFails(
    bobDb.collection("admins").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      role: "super_admin",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Super Admin provisions Bob as delegated moderator; Moderator CANNOT grant or revoke admins
  await assertSucceeds(
    primaryAdminDb.collection("admins").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      role: "moderator",
      active: true,
      permissions: ["moderate", "metadata"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("admins").doc("charlie_uid").set({
      uid: "charlie_uid",
      email: "charlie@example.com",
      role: "moderator",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Delegated moderator can read passcode config & write own attempt doc, CANNOT overwrite passcode config
  await assertSucceeds(
    primaryAdminDb.collection("securityConfig").doc("developerPasscode").set({
      hashHex: "0123456789abcdef".repeat(4),
      saltHex: "fedcba9876543210".repeat(2),
      iterations: 120000,
      algorithm: "PBKDF2WithHmacSHA256",
      enabled: true,
      passcodeVersion: 1,
      updatedBy: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(claimsSuperAdminDb.collection("securityConfig").doc("developerPasscode").get());
  await assertSucceeds(bobDb.collection("securityConfig").doc("developerPasscode").get());
  await assertFails(
    bobDb.collection("securityConfig").doc("developerPasscode").update({
      enabled: false,
      updatedBy: BOB_UID,
      updatedAt: pastTime(1000),
    })
  );
  await assertFails(primaryAdminDb.collection("securityConfig").doc("developerPasscode").delete());
  await assertFails(primaryAdminDb.collection("securityConfig").get());
  await assertSucceeds(
    bobDb.collection("securityConfig").doc(`attempts_${BOB_UID}`).set({
      userId: BOB_UID,
      failedAttempts: 1,
      lockoutUntilMillis: 0,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("securityConfig").doc(`attempts_${ADMIN_UID}`).get()
  );

  // Account A uploads pending track; non-admin listener Charlie cannot read it until Moderator/Super Admin approves with publicAccess=true
  const charlieDb = testEnv
    .authenticatedContext("charlie_uid", { email: "charlie@example.com", email_verified: true })
    .firestore();
  await assertSucceeds(
    aliceDb.collection("tracks").doc("track_staged_1").set({
      title: "Kampala Lights",
      artistName: "Alice",
      album: "Pearl EP",
      genre: "Afrobeat",
      releaseDate: "2026-06-01",
      trackNumber: 2,
      description: "Live studio cut",
      explicitContent: false,
      audioQuality: "High (320 kbps)",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/kampala.mp3",
      coverUrl: "https://res.cloudinary.com/banurqu8/image/upload/v1/vishify/covers/kampala.webp",
      artworkStorageRef: "cloudinary:vishify/covers/kampala",
      durationMs: 195000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: true,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(charlieDb.collection("tracks").doc("track_staged_1").get());

  // Listener Alice cannot approve her own pending track
  await assertFails(
    aliceDb.collection("tracks").doc("track_staged_1").update({
      status: "approved",
      updatedAt: pastTime(2000),
    })
  );

  // Delegated moderator Bob moves Alice's upload to under_review, then approved
  await assertSucceeds(
    bobDb.collection("tracks").doc("track_staged_1").update({
      status: "under_review",
      updatedAt: pastTime(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("tracks").doc("track_staged_1").update({
      status: "approved",
      publicAccess: true,
      updatedAt: pastTime(1000),
    })
  );

  // Any signed-in listener account (including non-admin Charlie) can now read Alice's approved track
  await assertSucceeds(
    charlieDb
      .collection("tracks")
      .where("publicAccess", "==", true)
      .where("status", "==", "approved")
      .get()
  );

  // Immutable activityLogs: Super Admin-only create/read, delegated moderator & listener denied, nobody can update/delete
  await assertFails(
    bobDb.collection("activityLogs").doc("log_1_bob").set({
      actorUid: BOB_UID,
      actorEmail: "bob@example.com",
      action: "approve_track",
      targetType: "track",
      targetId: "track_staged_1",
      details: "Approved Kampala Lights",
      createdAt: now,
    })
  );
  await assertSucceeds(
    primaryAdminDb.collection("activityLogs").doc("log_1").set({
      actorUid: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      action: "approve_track",
      targetType: "track",
      targetId: "track_staged_1",
      details: "Approved Kampala Lights",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("activityLogs").doc("log_1").get());
  await assertFails(primaryAdminDb.collection("activityLogs").doc("log_1").update({ details: "tampered" }));
  await assertFails(primaryAdminDb.collection("activityLogs").doc("log_1").delete());
  await assertFails(aliceDb.collection("activityLogs").doc("log_1").get());

  // PlatformConfig: Super Admin writes, signed-in reads, Moderator & Listener cannot write
  await assertSucceeds(
    primaryAdminDb.collection("platformConfig").doc("settings").set({
      uploadsEnabled: true,
      moderationRequired: true,
      allowListenerDownloads: true,
      maintenanceMode: false,
      maintenanceMessage: "",
      minSupportedVersion: "1.0",
      updatedBy: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("platformConfig").doc("settings").get());
  await assertFails(
    bobDb.collection("platformConfig").doc("settings").update({ uploadsEnabled: false, updatedAt: pastTime(500) })
  );

  // Suspending Bob (active=false) immediately revokes Admin privileges
  await assertSucceeds(
    primaryAdminDb.collection("admins").doc(BOB_UID).update({
      active: false,
      updatedAt: pastTime(400),
    })
  );
  await assertFails(
    bobDb.collection("genres").doc("blocked_genre").set({
      name: "Blocked",
      published: true,
      createdAt: now,
    })
  );
});

test("User restriction enforcement, restoration, cross-account visibility of rejected/pending vs approved tracks, and new admin schemas", async () => {
  const assert = require("node:assert/strict");
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();

  const created = pastTime(6000);

  // Create Alice profile and verify Account A & Account B visibility on approved vs rejected/pending/private tracks
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Account A",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Account A submits a public track (pending) with full cover artwork + metadata
  await assertSucceeds(
    aliceDb.collection("tracks").doc("vis_pending").set({
      title: "Nile Echoes",
      artistName: "Account A",
      album: "Jinja Sessions",
      genre: "Afrobeat",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/nile.mp3",
      coverUrl: "https://res.cloudinary.com/banurqu8/image/upload/v1/vishify/covers/nile.webp",
      durationMs: 204000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: true,
      status: "pending",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Account A submits a second track that gets rejected by Admin
  await assertSucceeds(
    aliceDb.collection("tracks").doc("vis_rejected").set({
      title: "Draft Take",
      artistName: "Account A",
      genre: "Afrobeat",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/draft.mp3",
      durationMs: 120000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: false,
      status: "pending",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    adminDb.collection("tracks").doc("vis_rejected").update({
      status: "rejected",
      publicAccess: false,
      rejectionReason: "Audio distorted",
      updatedAt: pastTime(4000),
    })
  );

  // Account A approves vis_pending -> denied; Admin approves -> Account B reads full track & coverUrl
  await assertFails(
    aliceDb.collection("tracks").doc("vis_pending").update({
      status: "approved",
      updatedAt: pastTime(3500),
    })
  );
  await assertSucceeds(
    adminDb.collection("tracks").doc("vis_pending").update({
      status: "approved",
      publicAccess: true,
      trending: true,
      trendingOrder: 1,
      updatedAt: pastTime(3000),
    })
  );

  const bobPublicSnap = await assertSucceeds(
    bobDb
      .collection("tracks")
      .where("publicAccess", "==", true)
      .where("status", "==", "approved")
      .get()
  );
  assert.equal(bobPublicSnap.size, 1);
  assert.equal(bobPublicSnap.docs[0].id, "vis_pending");
  assert.equal(
    bobPublicSnap.docs[0].data().coverUrl,
    "https://res.cloudinary.com/banurqu8/image/upload/v1/vishify/covers/nile.webp"
  );
  await assertFails(bobDb.collection("tracks").doc("vis_rejected").get());

  // Non-admin cannot manipulate trendingOrder or playCount directly
  await assertFails(
    aliceDb.collection("tracks").doc("vis_pending").update({
      trendingOrder: 99,
      updatedAt: pastTime(2500),
    })
  );

  // Admin restricts Account A -> Rules block Alice from uploading tracks, creating playlists, or submitting reports
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "restricted",
      restrictionReason: "Copyright violation",
      restrictedAt: pastTime(2000),
      restrictedBy: ADMIN_UID,
      updatedAt: pastTime(2000),
    })
  );

  // Alice cannot clear her own restriction
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "active",
      updatedAt: pastTime(1500),
    })
  );
  // Restricted Alice cannot upload new track or create playlist
  await assertFails(
    aliceDb.collection("tracks").doc("vis_blocked").set({
      title: "Blocked Song",
      artistName: "Account A",
      genre: "Afrobeat",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/blocked.mp3",
      durationMs: 120000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: false,
      status: "pending",
      createdAt: pastTime(1500),
      updatedAt: pastTime(1500),
    })
  );
  await assertFails(
    aliceDb.collection("playlists").doc("pl_blocked").set({
      name: "Blocked List",
      trackIds: [],
      ownerId: ALICE_UID,
      ownerName: "Alice",
      visibility: "private",
      createdAt: pastTime(1500),
      updatedAt: pastTime(1500),
    })
  );

  // Admin restores Account A -> writes succeed again
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "active",
      restrictionReason: null,
      restrictedAt: null,
      restrictedBy: null,
      updatedAt: pastTime(1200),
    })
  );
  await assertSucceeds(
    aliceDb.collection("playlists").doc("pl_restored").set({
      name: "Restored Vibes",
      description: "Back online",
      trackIds: ["vis_pending"],
      ownerId: ALICE_UID,
      ownerName: "Alice",
      visibility: "private",
      createdAt: pastTime(1000),
      updatedAt: pastTime(1000),
    })
  );

  // Genres description, Artists popularOrder, and immutable adminNotificationLogs
  await assertSucceeds(
    adminDb.collection("genres").doc("lugaflow").set({
      name: "Lugaflow",
      description: "Ugandan hip-hop storytelling in Luganda",
      published: true,
      createdAt: pastTime(2000),
      updatedAt: pastTime(2000),
    })
  );
  await assertSucceeds(
    adminDb.collection("artists").doc("art_order_1").set({
      name: "Kampala Star",
      primaryGenre: "Afrobeat",
      biography: "Top artist",
      published: true,
      verified: true,
      trending: true,
      popularOrder: 1,
      playCount: 450,
      createdAt: pastTime(2000),
      updatedAt: pastTime(2000),
    })
  );
  await assertSucceeds(
    adminDb.collection("adminNotificationLogs").doc("nlog_1").set({
      title: "New Drop",
      message: "Check out Kampala Lights",
      category: "release",
      audience: "all_listeners",
      recipientCount: 1,
      deliveryStatus: "stored_in_firestore_only",
      deliveryDetail: "In-app alert stored in Firestore.",
      sentByUid: ADMIN_UID,
      sentByEmail: ADMIN_EMAIL,
      createdAt: pastTime(900),
    })
  );
  await assertFails(aliceDb.collection("adminNotificationLogs").doc("nlog_1").get());
  await assertFails(adminDb.collection("adminNotificationLogs").doc("nlog_1").update({ title: "Tampered" }));
  await assertFails(adminDb.collection("adminNotificationLogs").doc("nlog_1").delete());
});

test("Anyone with active admin code (admin@2026) unlocks full Super Admin control and Upload Studio track+cover+notification succeeds", async () => {
  const assert = require("node:assert/strict");
  const crypto = require("node:crypto");
  const firebaseCompatApp = require(
    require.resolve("firebase/compat/app", {
      paths: [require.resolve("@firebase/rules-unit-testing")],
    })
  ).default;
  require(
    require.resolve("firebase/compat/firestore", {
      paths: [require.resolve("@firebase/rules-unit-testing")],
    })
  );
  const daveUid = "dave_passcode_admin";
  const daveDb = testEnv
    .authenticatedContext(daveUid, { email: "dave@example.com", email_verified: true })
    .firestore();
  const listenerDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const now = pastTime(5000);

  // 1. Ordinary listener Upload Studio exact payload + coverUrl + notification ("system") succeeds
  await assertSucceeds(
    listenerDb.collection("tracks").doc("studio_track_1").set({
      title: "Studio Beat",
      artistId: "bob",
      artistName: "Bob",
      albumId: "kampala_vol1",
      album: "Kampala Vol 1",
      genreId: "afrobeat",
      genre: "Afrobeat",
      releaseDate: "2026-12-15",
      trackNumber: 1,
      description: "Uploaded from Upload Studio",
      explicitContent: false,
      audioQuality: "MP3 Studio",
      coverUrl: "https://res.cloudinary.com/banurqu8/image/upload/v1/vishify/covers/studio_art.jpg",
      artworkStorageRef: "vishify/covers/studio_art",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/studio_beat.mp3",
      durationMs: 205000,
      lyrics: "Kampala sunrise",
      uploaderId: BOB_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: false,
      status: "pending",
      audioPublicId: "vishify/audio/studio_beat",
      coverPublicId: "vishify/covers/studio_art",
      audioFormat: "mp3",
      audioBytes: 4200000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    listenerDb.collection("users").doc(BOB_UID).collection("notifications").doc("notif_upload_1").set({
      userId: BOB_UID,
      title: "Upload Complete",
      message: "\"Studio Beat\" was submitted for catalogue moderation.",
      category: "system",
      readFlag: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Wrong admin code fails enrollment
  await assertFails(
    daveDb.collection("admins").doc(daveUid).set({
      uid: daveUid,
      email: "dave@example.com",
      role: "super_admin",
      active: true,
      passcodeVerified: true,
      adminCodeProof: "wrong@2026",
      permissions: ["catalogue_moderate"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. Valid admin@2026 code enrolls Dave as passcode-verified super_admin, then cleans up adminCodeProof
  await assertSucceeds(
    daveDb.collection("admins").doc(daveUid).set({
      uid: daveUid,
      email: "dave@example.com",
      role: "super_admin",
      active: true,
      passcodeVerified: true,
      adminCodeProof: "admin@2026",
      permissions: ["catalogue_moderate", "admins_manage", "passcode_manage"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    daveDb.collection("admins").doc(daveUid).update({
      adminCodeProof: firebaseCompatApp.firestore.FieldValue.delete(),
      updatedAt: pastTime(4000),
    })
  );

  // 4. Dave now has full Super Admin control: upload published track, modify, delete, manage genres/platformConfig, and update passcode
  await assertSucceeds(
    daveDb.collection("tracks").doc("dave_admin_track").set({
      title: "Admin Direct Release",
      artistName: "Dave",
      genre: "Afrobeat",
      coverUrl: "https://res.cloudinary.com/banurqu8/image/upload/v1/vishify/covers/dave.jpg",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/dave.mp3",
      durationMs: 180000,
      uploaderId: daveUid,
      publicAccess: true,
      instrumental: false,
      featured: true,
      trending: true,
      trendingOrder: 1,
      downloadable: true,
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );
  const bobVisible = await assertSucceeds(
    listenerDb
      .collection("tracks")
      .where("publicAccess", "==", true)
      .where("status", "==", "approved")
      .get()
  );
  assert.equal(bobVisible.size, 1);
  assert.equal(bobVisible.docs[0].id, "dave_admin_track");

  await assertSucceeds(
    daveDb.collection("tracks").doc("dave_admin_track").update({
      title: "Admin Direct Release (Remastered)",
      updatedAt: pastTime(3000),
    })
  );
  await assertSucceeds(
    daveDb.collection("genres").doc("kadongo_kamu").set({
      name: "Kadongo Kamu",
      description: "Traditional Ugandan folk storytelling",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    daveDb.collection("platformConfig").doc("settings").set({
      uploadsEnabled: true,
      moderationRequired: false,
      allowListenerDownloads: true,
      maintenanceMode: false,
      maintenanceMessage: "",
      minSupportedVersion: "1.0",
      updatedBy: daveUid,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    daveDb.collection("tracks").doc("dave_admin_track").delete()
  );

  // 5. Rotating passcode updates codeSha256; old admin@2026 no longer enrolls new users while new passcode does
  const newCode = "Kampala#2026";
  const newCodeSha256 = crypto.createHash("sha256").update(newCode).digest("hex");
  await assertSucceeds(
    daveDb.collection("securityConfig").doc("developerPasscode").set({
      hashHex: "f".repeat(64),
      saltHex: "e".repeat(32),
      iterations: 120000,
      algorithm: "PBKDF2WithHmacSHA256",
      codeSha256: newCodeSha256,
      enabled: true,
      passcodeVersion: 2,
      updatedBy: daveUid,
      updatedAt: now,
    })
  );

  const eveUid = "eve_new_admin";
  const eveDb = testEnv
    .authenticatedContext(eveUid, { email: "eve@example.com", email_verified: true })
    .firestore();
  await assertFails(
    eveDb.collection("admins").doc(eveUid).set({
      uid: eveUid,
      email: "eve@example.com",
      role: "super_admin",
      active: true,
      passcodeVerified: true,
      adminCodeProof: "admin@2026",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    eveDb.collection("admins").doc(eveUid).set({
      uid: eveUid,
      email: "eve@example.com",
      role: "super_admin",
      active: true,
      passcodeVerified: true,
      adminCodeProof: newCode,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Full parity: MusicTrack.toCreateMap, user metadata edits, clearTrackMediaReference, and analytics summary", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = pastTime(3000);

  // MusicTrack.toCreateMap exact payload (pending public upload)
  await assertSucceeds(
    aliceDb.collection("tracks").doc("music_track_1").set({
      title: "Savannah Rhythm",
      artistName: "Alice",
      album: "Kampala Echo",
      genre: "Afrobeat",
      coverUrl: "https://res.cloudinary.com/banurqu8/image/upload/v1/vishify/covers/savannah.jpg",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/savannah.mp3",
      durationMs: 198000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: false,
      explicitContent: false,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // User cannot create a track with empty audioUrl
  await assertFails(
    aliceDb.collection("tracks").doc("music_track_empty_audio").set({
      title: "Empty Audio",
      artistName: "Alice",
      genre: "Afrobeat",
      audioUrl: "",
      durationMs: 0,
      uploaderId: ALICE_UID,
      publicAccess: false,
      instrumental: true,
      featured: false,
      trending: false,
      downloadable: true,
      explicitContent: false,
      status: "private",
      createdAt: now,
      updatedAt: now,
    })
  );

  // User updates metadata (title, artistName, genre, lyrics="", publicAccess, instrumental, status)
  await assertSucceeds(
    aliceDb.collection("tracks").doc("music_track_1").update({
      title: "Savannah Rhythm (Acoustic)",
      artistName: "Alice UG",
      genre: "Afro Fusion",
      lyrics: "",
      publicAccess: false,
      instrumental: true,
      status: "private",
      updatedAt: pastTime(1500),
    })
  );

  // Admin can clear broken audioUrl to "" on unpublished track (clearTrackMediaReference)
  await assertSucceeds(
    adminDb.collection("tracks").doc("music_track_1").update({
      audioUrl: "",
      updatedAt: pastTime(1000),
    })
  );

  // Approved track cannot have audioUrl cleared to ""
  await assertFails(
    adminDb.collection("tracks").doc("music_track_1").update({
      status: "approved",
      publicAccess: true,
      audioUrl: "",
      updatedAt: pastTime(500),
    })
  );

  // Analytics summary: Admin writes valid summary; invalid field or non-admin write rejected
  await assertSucceeds(
    adminDb.collection("analytics").doc("summary").set({
      totalPlays: 1200,
      totalDownloads: 340,
      totalTracks: 45,
      approvedTracks: 40,
      pendingTracks: 3,
      underReviewTracks: 1,
      rejectedTracks: 1,
      totalUsers: 210,
      openReports: 2,
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.collection("analytics").doc("summary").set({
      totalPlays: 10,
      ghostMetric: true,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("analytics").doc("summary").get());
});

test("Legacy console-created track documents can be approved/updated by admin while invalid updates still fail", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = pastTime(3000);

  // Seed legacy track doc missing durationMs/instrumental/featured/trending/downloadable/createdAt
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("tracks").doc("legacy_track_1").set({
      title: "Legacy Track",
      artistName: "Legacy Artist",
      genre: "Afrobeat",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/legacy.mp3",
      uploaderId: ALICE_UID,
      publicAccess: true,
      status: "pending",
    });
  });

  // Admin can approve/publish legacy track without PERMISSION_DENIED
  await assertSucceeds(
    adminDb.collection("tracks").doc("legacy_track_1").update({
      status: "approved",
      publicAccess: true,
      downloadable: true,
      updatedAt: now,
    })
  );

  // Non-admin still cannot approve or tamper with trending/featured on legacy track
  await assertFails(
    aliceDb.collection("tracks").doc("legacy_track_1").update({
      featured: true,
      updatedAt: pastTime(1000),
    })
  );
});

test("Favorite local tracks cross-device sync subcollection and playlist integration", async () => {
  const assert = require("node:assert/strict");
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = pastTime(5000);
  const trackId = "lfav_a1b2c3d4e5f67890";

  // Owner creates a synced favorite local track
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc(trackId).set({
      userId: ALICE_UID,
      trackId: trackId,
      title: "Kampala Acoustic Demo",
      artistName: "Alice Local",
      album: "Phone Recordings",
      genre: "Local Favorite",
      durationMs: 184000,
      fileName: "kampala_acoustic_demo.mp3",
      fileSizeBytes: 3456789,
      audioFormat: "mp3",
      deviceName: "Pixel 9",
      contentFingerprint: "a1b2c3d4e5f67890a1b2c3d4e5f67890",
      cloudAudioUrl: "https://firebasestorage.googleapis.com/v0/b/vishify-ug.firebasestorage.app/o/tracks%2Falice_123%2Flfav_a1b2c3d4e5f67890.mp3?alt=media",
      storagePath: `tracks/${ALICE_UID}/${trackId}.mp3`,
      coverUrl: "https://firebasestorage.googleapis.com/v0/b/vishify-ug.firebasestorage.app/o/covers%2Falice_123%2Flfav_a1b2c3d4e5f67890.jpg?alt=media",
      coverStoragePath: `covers/${ALICE_UID}/${trackId}.jpg`,
      favorite: true,
      syncStatus: "synced",
      lastSyncedAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner can read and list their favoriteLocalTracks across devices
  const aliceList = await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").get()
  );
  assert.equal(aliceList.size, 1);
  assert.equal(aliceList.docs[0].data().title, "Kampala Acoustic Demo");

  // Unauthenticated and other users (Bob) cannot read, list, create, update, or delete Alice's favoriteLocalTracks
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc(trackId).get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc(trackId).get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc("lfav_spoof").set({
      userId: ALICE_UID,
      trackId: "lfav_spoof",
      title: "Spoof",
      artistName: "Bob",
      genre: "Local Favorite",
      durationMs: 1000,
      fileName: "spoof.mp3",
      fileSizeBytes: 1024,
      contentFingerprint: "deadbeef",
      favorite: true,
      syncStatus: "synced",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc(trackId).delete()
  );

  // Invalid syncStatus, ghost fields, future timestamps, or mismatched trackId must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc("lfav_bad_status").set({
      userId: ALICE_UID,
      trackId: "lfav_bad_status",
      title: "Bad Status",
      artistName: "Alice",
      genre: "Local Favorite",
      durationMs: 1000,
      fileName: "bad.mp3",
      fileSizeBytes: 1024,
      contentFingerprint: "deadbeef2",
      favorite: true,
      syncStatus: "hacked_status",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc("lfav_ghost").set({
      userId: ALICE_UID,
      trackId: "lfav_ghost",
      title: "Ghost",
      artistName: "Alice",
      genre: "Local Favorite",
      durationMs: 1000,
      fileName: "ghost.mp3",
      fileSizeBytes: 1024,
      contentFingerprint: "deadbeef3",
      favorite: true,
      syncStatus: "synced",
      extraAdminBypass: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc("lfav_future").set({
      userId: ALICE_UID,
      trackId: "lfav_future",
      title: "Future",
      artistName: "Alice",
      genre: "Local Favorite",
      durationMs: 1000,
      fileName: "future.mp3",
      fileSizeBytes: 1024,
      contentFingerprint: "deadbeef4",
      favorite: true,
      syncStatus: "synced",
      createdAt: new Date(Date.now() + 120000),
      updatedAt: now,
    })
  );

  // Owner updates favorite flag and metadata cleanly while immutable fields stay protected
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc(trackId).update({
      title: "Kampala Acoustic Demo (Master)",
      favorite: false,
      updatedAt: pastTime(2000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc(trackId).update({
      contentFingerprint: "tampered_fingerprint",
      updatedAt: pastTime(1500),
    })
  );

  // Synced favorite local track ID can be added to Alice's Firestore playlist cleanly
  await assertSucceeds(
    aliceDb.collection("playlists").doc("pl_local_sync_1").set({
      name: "Synced Local Favorites",
      description: "Cross-device local favorites",
      trackIds: [trackId],
      ownerId: ALICE_UID,
      ownerName: "Alice",
      visibility: "private",
      createdAt: pastTime(1500),
      updatedAt: pastTime(1500),
    })
  );

  // Owner can delete their synced favorite local track
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoriteLocalTracks").doc(trackId).delete()
  );
});

test("Public catalogue synchronization lifecycle: draft, approved-unpublished, published, and unpublished visibility", async () => {
  const assert = require("node:assert/strict");
  const listenerDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = pastTime(4000);

  // 1. Super Admin saves a draft track -> hidden from listeners
  await assertSucceeds(
    adminDb.collection("tracks").doc("lifecycle_track_1").set({
      title: "Kampala Gold",
      artistName: "Admin Artist",
      genre: "Afrobeat",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/gold.mp3",
      durationMs: 190000,
      uploaderId: ADMIN_UID,
      publicAccess: false,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: true,
      status: "draft",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(listenerDb.collection("tracks").doc("lifecycle_track_1").get());

  // 2. Super Admin approves without publishing (approved + publicAccess: false) -> still hidden from listeners
  await assertSucceeds(
    adminDb.collection("tracks").doc("lifecycle_track_1").update({
      status: "approved",
      publicAccess: false,
      updatedAt: pastTime(3000),
    })
  );
  await assertFails(listenerDb.collection("tracks").doc("lifecycle_track_1").get());

  // 3. Super Admin publishes globally (approved + publicAccess: true) -> immediately visible to listeners
  await assertSucceeds(
    adminDb.collection("tracks").doc("lifecycle_track_1").update({
      status: "approved",
      publicAccess: true,
      featured: true,
      trending: true,
      updatedAt: pastTime(2000),
    })
  );
  const liveSnap = await assertSucceeds(
    listenerDb
      .collection("tracks")
      .where("publicAccess", "==", true)
      .where("status", "==", "approved")
      .get()
  );
  assert.equal(liveSnap.size, 1);
  assert.equal(liveSnap.docs[0].id, "lifecycle_track_1");

  // 4. Super Admin unpublishes (status: 'unpublished', publicAccess: false) -> hidden from listeners
  await assertSucceeds(
    adminDb.collection("tracks").doc("lifecycle_track_1").update({
      status: "unpublished",
      publicAccess: false,
      featured: false,
      trending: false,
      updatedAt: pastTime(1000),
    })
  );
  await assertFails(listenerDb.collection("tracks").doc("lifecycle_track_1").get());
  const postUnpublishSnap = await assertSucceeds(
    listenerDb
      .collection("tracks")
      .where("publicAccess", "==", true)
      .where("status", "==", "approved")
      .get()
  );
  assert.equal(postUnpublishSnap.size, 0);
});

test("Passcode Super Admin publishes pending, new, and legacy tracks/playlists/artists/genres/announcements and upgrades legacy admin doc", async () => {
  const assert = require("node:assert/strict");
  const firebaseCompatApp = require(
    require.resolve("firebase/compat/app", {
      paths: [require.resolve("@firebase/rules-unit-testing")],
    })
  ).default;
  require(
    require.resolve("firebase/compat/firestore", {
      paths: [require.resolve("@firebase/rules-unit-testing")],
    })
  );

  const gUid = "gkarungwa_uid_1";
  const gDb = testEnv
    .authenticatedContext(gUid, { email: "gkarungwa@gmail.com", email_verified: true })
    .firestore();
  const listenerDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const now = pastTime(3000);

  // 1. Seed a legacy /admins/{uid} doc without createdAt and legacy catalogue docs
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminSeedDb = context.firestore();
    await adminSeedDb.collection("admins").doc(gUid).set({
      uid: gUid,
      email: "gkarungwa@gmail.com",
      role: "moderator",
      active: true,
    });
    await adminSeedDb.collection("tracks").doc("legacy_artist_field_track").set({
      title: "Kampala Legacy",
      artist: "Old Field Artist",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/legacy_k.mp3",
      uploaderId: "legacy@example.com",
      publicAccess: false,
      status: "pending",
    });
    await adminSeedDb.collection("playlists").doc("legacy_pl_1").set({
      name: "Kampala Throwbacks",
      trackIds: ["legacy_artist_field_track"],
      ownerId: "legacy_owner",
      visibility: "private",
    });
    await adminSeedDb.collection("artists").doc("legacy_art_1").set({
      name: "Legacy Singer",
      primaryGenre: "Kadongo Kamu",
      published: false,
    });
    await adminSeedDb.collection("genres").doc("legacy_gen_1").set({
      name: "Afro-Luganda",
      published: false,
    });
    await adminSeedDb.collection("announcements").doc("legacy_ann_1").set({
      title: "Maintenance Notice",
      message: "Draft announcement",
      published: false,
    });
  });

  // 2. Existing legacy /admins/{uid} doc without createdAt can be upgraded + backfilled with createdAt
  await assertSucceeds(
    gDb.collection("admins").doc(gUid).update({
      uid: gUid,
      email: "gkarungwa@gmail.com",
      role: "super_admin",
      active: true,
      passcodeVerified: true,
      adminCodeProof: "admin@2026",
      permissions: ["catalogue", "moderation", "playlists"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    gDb.collection("admins").doc(gUid).update({
      adminCodeProof: firebaseCompatApp.firestore.FieldValue.delete(),
      updatedAt: pastTime(2000),
    })
  );

  // 3. Publish legacy track missing createdAt, genre, artistName, and numeric/bool flags
  await assertSucceeds(
    gDb.collection("tracks").doc("legacy_artist_field_track").update({
      status: "approved",
      publicAccess: true,
      artistName: "Old Field Artist",
      genre: "Afrobeat",
      rejectionReason: "",
      updatedAt: pastTime(1500),
    })
  );

  // 4. Perform a full 32-field admin track metadata + publish update (must stay well below 1000-expression limit)
  await assertSucceeds(
    gDb.collection("tracks").doc("legacy_artist_field_track").update({
      title: "Kampala Legacy (Remastered)",
      artistId: "art_kampala",
      artistName: "Old Field Artist",
      albumId: "alb_kampala",
      album: "Kampala Nights",
      genreId: "afrobeat",
      genre: "Afrobeat",
      releaseDate: "2026-12-01",
      trackNumber: 2,
      description: "Full metadata update",
      explicitContent: false,
      audioQuality: "320kbps",
      coverUrl: "https://res.cloudinary.com/banurqu8/image/upload/v1/vishify/covers/k.webp",
      artworkStorageRef: "vishify/covers/k",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/legacy_k.mp3",
      durationMs: 215000,
      lyrics: "Kampala lights shining bright",
      lyricsRef: "lyrics/legacy_k.txt",
      publicAccess: true,
      instrumental: false,
      featured: true,
      trending: true,
      trendingOrder: 1,
      downloadable: true,
      playCount: 42,
      status: "approved",
      rejectionReason: "",
      audioPublicId: "vishify/audio/legacy_k",
      coverPublicId: "vishify/covers/k",
      audioFormat: "mp3",
      audioBytes: 5120000,
      updatedAt: pastTime(1000),
    })
  );

  // 5. Publish legacy playlist, artist, genre, and announcement missing createdAt
  await assertSucceeds(
    gDb.collection("playlists").doc("legacy_pl_1").update({
      name: "Kampala Throwbacks",
      visibility: "public",
      trackIds: ["legacy_artist_field_track"],
      updatedAt: pastTime(900),
    })
  );
  await assertSucceeds(
    gDb.collection("artists").doc("legacy_art_1").update({
      name: "Legacy Singer",
      primaryGenre: "Kadongo Kamu",
      biography: "Classic Ugandan voice",
      published: true,
      verified: true,
      trending: true,
      updatedAt: pastTime(900),
    })
  );
  await assertSucceeds(
    gDb.collection("genres").doc("legacy_gen_1").update({
      name: "Afro-Luganda",
      description: "Live band",
      published: true,
      updatedAt: pastTime(900),
    })
  );
  await assertSucceeds(
    gDb.collection("announcements").doc("legacy_ann_1").update({
      title: "Maintenance Complete",
      message: "Catalogue is live",
      published: true,
      updatedAt: pastTime(900),
    })
  );

  // 6. Ordinary listener immediately sees the published track & playlist
  const liveTracks = await assertSucceeds(
    listenerDb
      .collection("tracks")
      .where("publicAccess", "==", true)
      .where("status", "==", "approved")
      .get()
  );
  assert.equal(liveTracks.size, 1);
  assert.equal(liveTracks.docs[0].id, "legacy_artist_field_track");

  const publicPlaylists = await assertSucceeds(
    listenerDb.collection("playlists").where("visibility", "==", "public").get()
  );
  assert.equal(publicPlaylists.size, 1);

  // 7. Ordinary listener still cannot publish or tamper with tracks
  await assertFails(
    listenerDb.collection("tracks").doc("legacy_artist_field_track").update({
      publicAccess: false,
      updatedAt: pastTime(500),
    })
  );
});

test("V2 Missing Song Requests workflow, official admin track/playlist immutability, playlist entry reordering, and artist preferences", async () => {
  const assert = require("node:assert/strict");
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = pastTime(4000);

  // 1. Missing song requests: signed-in user can create pending request for self
  await assertSucceeds(
    aliceDb.collection("missing_song_requests").doc("req_alice_1").set({
      request_id: "req_alice_1",
      user_uid: ALICE_UID,
      song_title: "Nile Symphony",
      artist_name: "Kampala Collective",
      album: "Pearl Dawn",
      song_url: "https://example.com/nile",
      description: "Live studio version please",
      status: "pending",
      normalized_key: "nile symphony::kampala collective",
      created_at: now,
      updated_at: now,
    })
  );

  // Non-admin cannot self-approve, spoof another user's UID, or read another user's requests
  await assertFails(
    aliceDb.collection("missing_song_requests").doc("req_alice_self_approved").set({
      request_id: "req_alice_self_approved",
      user_uid: ALICE_UID,
      song_title: "Fake Approved",
      artist_name: "Hacker",
      status: "approved",
      created_at: now,
      updated_at: now,
    })
  );
  await assertFails(
    bobDb.collection("missing_song_requests").doc("req_alice_1").get()
  );
  await assertFails(
    aliceDb.collection("missing_song_requests").doc("req_alice_1").update({
      status: "fulfilled",
      admin_note: "Tampered",
      updated_at: pastTime(2000),
    })
  );

  // Super Admin can read all requests, mark Approved / Fulfilled with admin_note, and delete requests
  const adminReqs = await assertSucceeds(
    adminDb.collection("missing_song_requests").get()
  );
  assert.equal(adminReqs.size, 1);
  await assertSucceeds(
    adminDb.collection("missing_song_requests").doc("req_alice_1").update({
      status: "fulfilled",
      admin_note: "Added to official Vishify catalogue",
      fulfilled_track_id: "official_track_1",
      updated_at: pastTime(2000),
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_song_req_1").set({
      userId: ALICE_UID,
      title: "Song Request Fulfilled",
      message: "\"Nile Symphony\" has been added to Vishify UG!",
      category: "song_request",
      readFlag: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("missing_song_requests").doc("req_alice_1").delete()
  );
  await assertSucceeds(
    adminDb.collection("missing_song_requests").doc("req_alice_1").delete()
  );

  // 2. Official Admin-uploaded track protection: users can read/play, cannot edit or delete
  await assertSucceeds(
    adminDb.collection("tracks").doc("official_track_1").set({
      title: "Pearl Anthem",
      artistName: "Admin Star",
      genre: "Afrobeat",
      audioUrl: "https://res.cloudinary.com/banurqu8/video/upload/v1/vishify/audio/pearl.mp3",
      durationMs: 200000,
      uploaderId: ADMIN_UID,
      ownerType: "admin",
      ownerUid: ADMIN_UID,
      isAdminUploaded: true,
      publicAccess: true,
      instrumental: false,
      featured: true,
      trending: true,
      downloadable: true,
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("tracks").doc("official_track_1").get());
  await assertFails(
    aliceDb.collection("tracks").doc("official_track_1").update({
      title: "Tampered Title",
      updatedAt: pastTime(1000),
    })
  );
  await assertFails(aliceDb.collection("tracks").doc("official_track_1").delete());

  // 3. Official Admin-created playlist protection vs personal playlist + /entries reordering
  await assertSucceeds(
    adminDb.collection("playlists").doc("official_pl_1").set({
      name: "Vishify Official Hits",
      trackIds: ["official_track_1"],
      ownerId: ADMIN_UID,
      ownerName: "Vishify Official",
      visibility: "public",
      ownerType: "admin",
      isAdminPlaylist: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("playlists").doc("official_pl_1").get());
  await assertFails(
    aliceDb.collection("playlists").doc("official_pl_1").update({
      name: "Stolen Hits",
      updatedAt: pastTime(1000),
    })
  );
  await assertFails(aliceDb.collection("playlists").doc("official_pl_1").delete());
  await assertFails(
    aliceDb.collection("playlists").doc("official_pl_1").collection("entries").doc("official_track_1").set({
      entryId: "official_track_1",
      playlistId: "official_pl_1",
      songId: "official_track_1",
      addedBy: ALICE_UID,
      position: 0,
      addedAt: now,
    })
  );

  // Personal playlist: Alice adds official_track_1, reorders entries, and removes entry without affecting official_track_1
  await assertSucceeds(
    aliceDb.collection("playlists").doc("alice_pl_1").set({
      name: "Alice Personal Mix",
      trackIds: ["official_track_1"],
      ownerId: ALICE_UID,
      ownerName: "Alice",
      visibility: "private",
      ownerType: "user",
      isAdminPlaylist: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("playlists").doc("alice_pl_1").collection("entries").doc("official_track_1").set({
      entryId: "official_track_1",
      playlistId: "alice_pl_1",
      songId: "official_track_1",
      addedBy: ALICE_UID,
      position: 0,
      addedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("playlists").doc("alice_pl_1").collection("entries").doc("official_track_1").delete()
  );
  await assertSucceeds(aliceDb.collection("tracks").doc("official_track_1").get());

  // 4. User custom artist order preferences under /users/{uid}/preferences/artistOrder
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("artistOrder").set({
      userId: ALICE_UID,
      orderedArtistIds: ["art_2", "art_1"],
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("artistOrder").get()
  );
});

test("Bulk Artists Import (country field) and Bulk Songs Import payloads follow Firestore rules", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
    admin: true,
    superAdmin: true,
    role: "super_admin",
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = pastTime(1500);

  await assertSucceeds(
    adminDb.collection("artists").doc("bulk_art_1").set({
      name: "Kampala Echo",
      primaryGenre: "Afrobeat",
      imageUrl: "https://res.cloudinary.com/demo/image/upload/artist.jpg",
      biography: "Bulk imported Ugandan artist profile.",
      country: "Uganda",
      published: true,
      verified: true,
      trending: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("artists").doc("bulk_art_1").update({
      country: "East Africa",
      trending: true,
      updatedAt: pastTime(500),
    })
  );

  await assertFails(
    adminDb.collection("artists").doc("bulk_art_bad_country").set({
      name: "Too Long Country",
      primaryGenre: "Afrobeat",
      biography: "Test bio.",
      country: "X".repeat(81),
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("artists").doc("alice_art_1").set({
      name: "Unauthorized Artist",
      primaryGenre: "Afrobeat",
      biography: "Blocked.",
      country: "Uganda",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("tracks").doc("bulk_track_1").set({
      title: "Midnight Nile",
      artistName: "Kampala Echo",
      album: "Nile Sessions",
      genreId: "afrobeat",
      genre: "Afrobeat",
      releaseDate: "2026-12-01",
      coverUrl: "https://res.cloudinary.com/demo/image/upload/cover.jpg",
      audioUrl: "https://res.cloudinary.com/demo/video/upload/song.mp3",
      durationMs: 215000,
      lyrics: "[00:00.00] Intro line",
      uploaderId: ADMIN_UID,
      ownerUid: ADMIN_UID,
      ownerType: "admin",
      isAdminUploaded: true,
      publicAccess: true,
      instrumental: false,
      featured: true,
      trending: false,
      downloadable: true,
      explicitContent: false,
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("activityLogs").doc("bulk_log_1").set({
      actorUid: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      action: "bulk_import_songs",
      targetType: "track",
      targetId: "bulk_12345",
      details: "Bulk songs import finished: 1 created, 0 skipped, 0 failed.",
      createdAt: now,
    })
  );
});

test("Permanent ID Management, Media Asset History, Lyrics Privacy/Versions, Batches, and Tombstones", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
    admin: true,
    superAdmin: true,
    role: "super_admin",
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = pastTime(2000);
  const later = pastTime(500);

  // 1. idCounters: admin-only, monotonic nextNumber, non-deletable
  await assertSucceeds(
    adminDb.collection("idCounters").doc("song").set({
      prefix: "SNG",
      counterKey: "song",
      nextNumber: 2,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("idCounters").doc("song").get());
  await assertFails(
    adminDb.collection("idCounters").doc("song").update({
      prefix: "SNG",
      counterKey: "song",
      nextNumber: 1,
      updatedAt: later,
    })
  );
  await assertSucceeds(
    adminDb.collection("idCounters").doc("song").update({
      prefix: "SNG",
      counterKey: "song",
      nextNumber: 3,
      updatedAt: later,
    })
  );
  await assertFails(adminDb.collection("idCounters").doc("song").delete());

  // 2. idRegistry: admin-only, immutable identity fields, non-deletable, status active -> deleted
  await assertSucceeds(
    adminDb.collection("idRegistry").doc("SNG001").set({
      code: "SNG001",
      entityType: "song",
      targetDocId: "track_id_1",
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("idRegistry").doc("SNG001").get());
  await assertFails(
    adminDb.collection("idRegistry").doc("SNG001").update({
      targetDocId: "other_doc",
      updatedAt: later,
    })
  );
  await assertSucceeds(
    adminDb.collection("idRegistry").doc("SNG001").update({
      status: "deleted",
      updatedAt: later,
    })
  );
  await assertFails(adminDb.collection("idRegistry").doc("SNG001").delete());

  // 3. Tracks & Artists permanent ID fields: assignable initially, immutable once set
  await assertSucceeds(
    adminDb.collection("artists").doc("art_perm_1").set({
      name: "Nile Poet",
      artistCode: "ART001",
      imageAssetId: "IMG001",
      biography: "Bio text",
      primaryGenre: "Afrobeat",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.collection("artists").doc("art_perm_1").update({
      artistCode: "ART999",
      updatedAt: later,
    })
  );
  await assertSucceeds(
    adminDb.collection("tracks").doc("track_perm_1").set({
      title: "Sunset Kampala",
      artistId: "art_perm_1",
      artistCode: "ART001",
      artistName: "Nile Poet",
      genre: "Afrobeat",
      songCode: "SNG001",
      audioAssetId: "AUD001",
      coverAssetId: "COV001",
      lyricsCode: "LYR001",
      lyricsStatus: "draft",
      audioUrl: "https://res.cloudinary.com/demo/video/upload/sunset.mp3",
      durationMs: 185000,
      uploaderId: ADMIN_UID,
      ownerType: "admin",
      isAdminUploaded: true,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: true,
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.collection("tracks").doc("track_perm_1").update({
      songCode: "SNG999",
      updatedAt: later,
    })
  );
  await assertSucceeds(
    adminDb.collection("tracks").doc("track_perm_1").update({
      title: "Sunset Kampala (Remastered)",
      audioAssetId: "AUD002",
      lyricsStatus: "available",
      updatedAt: later,
    })
  );

  // 4. mediaAssets: admin-only, replacement chain allowed, never deleted
  await assertSucceeds(
    adminDb.collection("mediaAssets").doc("asset_aud_1").set({
      assetCode: "AUD001",
      assetType: "audio",
      parentType: "song",
      parentDocId: "track_perm_1",
      parentCode: "SNG001",
      url: "https://res.cloudinary.com/demo/video/upload/v1.mp3",
      format: "mp3",
      bytes: 1234567,
      status: "active",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("mediaAssets").doc("asset_aud_1").get());
  await assertSucceeds(
    adminDb.collection("mediaAssets").doc("asset_aud_1").update({
      status: "replaced",
      replacedByAssetCode: "AUD002",
      updatedAt: later,
    })
  );
  await assertFails(adminDb.collection("mediaAssets").doc("asset_aud_1").delete());

  // 5. lyricsRecords & versions: draft hidden from listeners, published readable, versions immutable admin-only
  await assertSucceeds(
    adminDb.collection("lyricsRecords").doc("track_perm_1").set({
      lyricsCode: "LYR001",
      songDocId: "track_perm_1",
      songCode: "SNG001",
      songTitle: "Sunset Kampala",
      artistName: "Nile Poet",
      format: "lrc",
      content: "[00:00.00] First line of Sunset Kampala",
      status: "draft",
      published: false,
      version: 1,
      updatedByUid: ADMIN_UID,
      updatedByEmail: ADMIN_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("lyricsRecords").doc("track_perm_1").get());
  await assertSucceeds(
    adminDb.collection("lyricsRecords").doc("track_perm_1").collection("versions").doc("v1").set({
      versionNumber: 1,
      content: "[00:00.00] First line of Sunset Kampala",
      format: "lrc",
      status: "draft",
      editedByUid: ADMIN_UID,
      editedByEmail: ADMIN_EMAIL,
      reason: "Initial draft",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("lyricsRecords").doc("track_perm_1").collection("versions").doc("v1").get()
  );
  await assertFails(
    adminDb.collection("lyricsRecords").doc("track_perm_1").collection("versions").doc("v1").delete()
  );
  await assertSucceeds(
    adminDb.collection("lyricsRecords").doc("track_perm_1").update({
      status: "available",
      published: true,
      version: 2,
      updatedByUid: ADMIN_UID,
      updatedByEmail: ADMIN_EMAIL,
      updatedAt: later,
    })
  );
  await assertSucceeds(aliceDb.collection("lyricsRecords").doc("track_perm_1").get());
  await assertFails(adminDb.collection("lyricsRecords").doc("track_perm_1").delete());

  // 6. lyricsImportBatches: admin-only, retry update allowed, non-deletable
  await assertSucceeds(
    adminDb.collection("lyricsImportBatches").doc("batch_1").set({
      batchCode: "BAT001",
      adminUid: ADMIN_UID,
      adminEmail: ADMIN_EMAIL,
      sourceFile: "lyrics.csv",
      sourceType: "csv",
      approvalMode: "manual",
      totalRecords: 2,
      matchedRecords: 1,
      failedRecords: 1,
      draftRecords: 1,
      publishedRecords: 0,
      completionStatus: "completed_with_errors",
      failedDetails: ["Row 3: Missing Song ID"],
      processedKeys: ["csv_2_track_perm_1"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("lyricsImportBatches").doc("batch_1").get());
  await assertFails(adminDb.collection("lyricsImportBatches").doc("batch_1").delete());

  // 7. deletedRecords & rich activityLogs: immutable, admin-only
  await assertSucceeds(
    adminDb.collection("deletedRecords").doc("del_1").set({
      deletedCode: "DEL001",
      entityType: "song",
      entityCode: "SNG001",
      entityDocId: "track_perm_1",
      displayName: "Sunset Kampala",
      relatedSummary: "Retired AUD001, COV001",
      deletedByUid: ADMIN_UID,
      deletedByEmail: ADMIN_EMAIL,
      deletedAt: now,
    })
  );
  await assertFails(aliceDb.collection("deletedRecords").doc("del_1").get());
  await assertFails(adminDb.collection("deletedRecords").doc("del_1").delete());
  await assertSucceeds(
    adminDb.collection("activityLogs").doc("act_rich_1").set({
      activityCode: "ACT001",
      actorUid: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      action: "replace_track_audio",
      targetType: "track",
      targetId: "SNG001",
      details: "Replaced audio asset",
      previousValue: "AUD001",
      newValue: "AUD002",
      result: "success",
      createdAt: now,
    })
  );
});

test("V3 Super Admin enforcement: delegated admins denied ID/lyrics/audit/tombstone/delete access; new V3 fields accepted", async () => {
  const superDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
    admin: true,
    superAdmin: true,
    role: "super_admin",
  }).firestore();
  const delegatedUid = "delegated_editor_uid";
  const delegatedDb = testEnv.authenticatedContext(delegatedUid, {
    email: "editor@example.com",
    email_verified: true,
  }).firestore();
  const now = pastTime(2000);
  const later = pastTime(500);

  // Seed a delegated editor doc WITHOUT passcodeVerified super_admin
  await assertSucceeds(
    superDb.collection("admins").doc(delegatedUid).set({
      uid: delegatedUid,
      email: "editor@example.com",
      role: "editor",
      active: true,
      passcodeVerified: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Super Admin can write catalogueAuditState, failed mediaAsset, enriched lyrics/version, restorable tombstone
  await assertSucceeds(
    superDb.collection("catalogueAuditState").doc("current").set({
      scannedCount: 10,
      totalCount: 25,
      availableCount: 6,
      missingCount: 2,
      draftCount: 1,
      needsReviewCount: 1,
      instrumentalCount: 2,
      conflictCount: 0,
      nextCursorDocId: "track_010",
      isPaused: true,
      status: "paused",
      lastScanTimestampMs: Date.now() - 1000,
      updatedByUid: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("mediaAssets").doc("asset_failed_1").set({
      assetCode: "AUD099",
      assetType: "audio",
      parentType: "song",
      parentDocId: "track_perm_1",
      parentCode: "SNG001",
      url: "https://res.cloudinary.com/demo/video/upload/bad.mp3",
      status: "failed",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("lyricsRecords").doc("lyr_v3_1").set({
      lyricsCode: "LYR099",
      songDocId: "track_v3_1",
      songCode: "SNG099",
      songTitle: "Kampala Lights",
      artistName: "Nile Poet",
      format: "lrc",
      language: "Luganda",
      content: "[00:01.00] Good morning Kampala",
      status: "draft",
      published: false,
      version: 1,
      source: "bulk_csv",
      rightsStatus: "cleared",
      createdByUid: ADMIN_UID,
      createdByEmail: ADMIN_EMAIL,
      updatedByUid: ADMIN_UID,
      updatedByEmail: ADMIN_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("lyricsRecords").doc("lyr_v3_1").collection("versions").doc("v1").set({
      versionNumber: 1,
      content: "[00:01.00] Good morning Kampala",
      previousContent: "Legacy inline lyrics line",
      format: "lrc",
      status: "draft",
      editedByUid: ADMIN_UID,
      editedByEmail: ADMIN_EMAIL,
      reason: "Initial migration",
      createdAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("deletedRecords").doc("del_v3_1").set({
      deletedCode: "DEL099",
      entityType: "song",
      entityCode: "SNG099",
      entityDocId: "track_v3_1",
      displayName: "Kampala Lights",
      relatedSummary: "Audio: AUD099",
      restorableJson: JSON.stringify({ id: "track_v3_1", songCode: "SNG099", title: "Kampala Lights" }),
      deletedByUid: ADMIN_UID,
      deletedByEmail: ADMIN_EMAIL,
      deletedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("tracks").doc("track_v3_del").set({
      title: "Protected Official Song",
      artistName: "Nile Poet",
      genre: "Afrobeat",
      audioUrl: "https://res.cloudinary.com/demo/video/upload/prot.mp3",
      durationMs: 120000,
      uploaderId: ADMIN_UID,
      ownerType: "admin",
      isAdminUploaded: true,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: true,
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("artists").doc("art_v3_del").set({
      name: "Protected Artist",
      biography: "Bio",
      primaryGenre: "Afrobeat",
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Delegated editor MUST be denied all Super Admin-only resources & permanent deletes
  await assertFails(delegatedDb.collection("idCounters").doc("song").get());
  await assertFails(delegatedDb.collection("idRegistry").doc("SNG001").get());
  await assertFails(delegatedDb.collection("mediaAssets").doc("asset_failed_1").get());
  await assertFails(delegatedDb.collection("lyricsRecords").doc("lyr_v3_1").get());
  await assertFails(delegatedDb.collection("lyricsImportBatches").doc("batch_1").get());
  await assertFails(delegatedDb.collection("deletedRecords").doc("del_v3_1").get());
  await assertFails(delegatedDb.collection("activityLogs").doc("act_rich_1").get());
  await assertFails(delegatedDb.collection("catalogueAuditState").doc("current").get());
  await assertFails(delegatedDb.collection("tracks").doc("track_v3_del").delete());
  await assertFails(delegatedDb.collection("artists").doc("art_v3_del").delete());
  await assertFails(superDb.collection("catalogueAuditState").doc("current").delete());

  // Super Admin can delete official track & artist
  await assertSucceeds(superDb.collection("tracks").doc("track_v3_del").delete());
  await assertSucceeds(superDb.collection("artists").doc("art_v3_del").delete());
});

test("V3 final corrective rules: registry failed/pending_delete, idempotent tombstones, audit rows/queue, separated admin meta, and ID-spoof blocking", async () => {
  const superDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
    admin: true,
    superAdmin: true,
    role: "super_admin",
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const delegatedUid = "delegated_mod_v3";
  const delegatedDb = testEnv.authenticatedContext(delegatedUid, {
    email: "mod@example.com",
    email_verified: true,
  }).firestore();
  const now = pastTime(4000);
  const mid = pastTime(2000);
  const later = pastTime(500);

  await assertSucceeds(
    superDb.collection("admins").doc(delegatedUid).set({
      uid: delegatedUid,
      email: "mod@example.com",
      role: "moderator",
      active: true,
      passcodeVerified: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 1. Ordinary listener cannot spoof internal IDs on track create
  await assertFails(
    aliceDb.collection("tracks").doc("track_spoof_id").set({
      title: "Spoofed ID Song",
      artistName: "Alice",
      genre: "Afrobeat",
      songCode: "SNG999",
      audioUrl: "https://res.cloudinary.com/demo/video/upload/spoof.mp3",
      durationMs: 120000,
      uploaderId: ALICE_UID,
      publicAccess: true,
      instrumental: false,
      featured: false,
      trending: false,
      downloadable: false,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. idRegistry supports 'pending_delete' and 'failed' statuses (Super Admin-only, never deletable)
  await assertSucceeds(
    superDb.collection("idRegistry").doc("AUD055").set({
      code: "AUD055",
      entityType: "audio",
      targetDocId: "asset_55",
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("idRegistry").doc("AUD055").update({
      status: "failed",
      updatedAt: mid,
    })
  );
  await assertSucceeds(
    superDb.collection("idRegistry").doc("AUD055").update({
      status: "pending_delete",
      updatedAt: later,
    })
  );
  await assertFails(
    superDb.collection("idRegistry").doc("AUD055").update({
      status: "bogus_status",
      updatedAt: later,
    })
  );
  await assertFails(delegatedDb.collection("idRegistry").doc("AUD055").get());
  await assertFails(aliceDb.collection("idRegistry").doc("AUD055").get());
  await assertFails(superDb.collection("idRegistry").doc("AUD055").delete());

  // 3. deletedRecords idempotent retry transitions: pending -> failed -> deleted; no downgrade, no identity tamper, no delete
  const opId = "del_song_track_idem_1";
  await assertSucceeds(
    superDb.collection("deletedRecords").doc(opId).set({
      deletedCode: "DEL055",
      operationId: opId,
      entityType: "song",
      entityCode: "SNG055",
      entityDocId: "track_idem_1",
      displayName: "Kampala Echo",
      relatedSummary: "Pending delete",
      restorableJson: JSON.stringify({ id: "track_idem_1", songCode: "SNG055" }),
      deletionState: "pending",
      attemptCount: 1,
      lastError: "",
      deletedByUid: ADMIN_UID,
      deletedByEmail: ADMIN_EMAIL,
      deletedAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("deletedRecords").doc(opId).update({
      deletionState: "failed",
      attemptCount: 2,
      lastError: "Network timeout verifying delete",
      updatedAt: mid,
    })
  );
  // Attempting to tamper with entityCode or decrement attemptCount must fail
  await assertFails(
    superDb.collection("deletedRecords").doc(opId).update({
      entityCode: "SNG888",
      updatedAt: later,
    })
  );
  await assertFails(
    superDb.collection("deletedRecords").doc(opId).update({
      attemptCount: 1,
      updatedAt: later,
    })
  );
  // Finalize to deleted
  await assertSucceeds(
    superDb.collection("deletedRecords").doc(opId).update({
      deletionState: "deleted",
      attemptCount: 3,
      lastError: "",
      relatedSummary: "Retired SNG055, AUD055",
      completedAt: later,
      updatedAt: later,
    })
  );
  // Cannot revert finalized 'deleted' tombstone back to 'failed' or 'pending'
  await assertFails(
    superDb.collection("deletedRecords").doc(opId).update({
      deletionState: "failed",
      attemptCount: 4,
      updatedAt: later,
    })
  );
  await assertFails(superDb.collection("deletedRecords").doc(opId).delete());

  // 4. catalogueAuditState enriched fields
  await assertSucceeds(
    superDb.collection("catalogueAuditState").doc("current").set({
      scannedCount: 5,
      totalCount: 12,
      availableCount: 3,
      missingCount: 1,
      draftCount: 1,
      needsReviewCount: 0,
      instrumentalCount: 1,
      conflictCount: 0,
      pendingQueueCount: 2,
      nextCursorDocId: "track_005",
      isPaused: true,
      status: "paused",
      scanMode: "full",
      lastError: "",
      startedAtMs: Date.now() - 5000,
      lastScanTimestampMs: Date.now() - 1000,
      updatedByUid: ADMIN_UID,
      updatedAt: now,
    })
  );

  // 5. catalogueAuditResults: Super Admin-only, stableKey immutable, never deleted
  await assertSucceeds(
    superDb.collection("catalogueAuditResults").doc("SNG055").set({
      stableKey: "SNG055",
      trackDocId: "track_idem_1",
      songCode: "SNG055",
      title: "Kampala Echo",
      artistName: "Nile Poet",
      lyricsCode: "LYR055",
      lyricsStatus: "missing",
      instrumental: false,
      published: true,
      hasConflict: false,
      conflictNote: "",
      auditSource: "full_scan",
      lastCheckedAtMs: Date.now() - 1000,
      updatedByUid: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("catalogueAuditResults").doc("SNG055").update({
      lyricsStatus: "available",
      auditSource: "incremental",
      updatedAt: later,
    })
  );
  await assertFails(
    superDb.collection("catalogueAuditResults").doc("SNG055").update({
      trackDocId: "other_track_id",
      updatedAt: later,
    })
  );
  await assertFails(delegatedDb.collection("catalogueAuditResults").doc("SNG055").get());
  await assertFails(aliceDb.collection("catalogueAuditResults").doc("SNG055").get());
  await assertFails(superDb.collection("catalogueAuditResults").doc("SNG055").delete());

  // 6. catalogueAuditQueue: Super Admin-only, monotonic attempts, drainable via delete
  await assertSucceeds(
    superDb.collection("catalogueAuditQueue").doc("track_idem_1").set({
      trackDocId: "track_idem_1",
      songCode: "SNG055",
      changeType: "lyrics_published",
      status: "pending",
      attemptCount: 0,
      lastError: "",
      queuedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superDb.collection("catalogueAuditQueue").doc("track_idem_1").update({
      status: "failed",
      attemptCount: 1,
      lastError: "Transient error",
      updatedAt: mid,
    })
  );
  await assertFails(
    superDb.collection("catalogueAuditQueue").doc("track_idem_1").update({
      attemptCount: 0,
      updatedAt: later,
    })
  );
  await assertFails(delegatedDb.collection("catalogueAuditQueue").doc("track_idem_1").get());
  await assertFails(aliceDb.collection("catalogueAuditQueue").doc("track_idem_1").get());
  await assertSucceeds(superDb.collection("catalogueAuditQueue").doc("track_idem_1").delete());

  // 7. trackAdminMeta & artistAdminMeta: Super Admin-only, immutable songCode/artistCode, never deleted
  await assertSucceeds(
    superDb.collection("trackAdminMeta").doc("track_meta_1").set({
      trackDocId: "track_meta_1",
      songCode: "SNG070",
      artistCode: "ART010",
      audioAssetId: "AUD070",
      coverAssetId: "COV070",
      lyricsCode: "LYR070",
      audioPublicId: "vishify/audio/demo",
      coverPublicId: "vishify/covers/demo",
      migrationVersion: 1,
      updatedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    superDb.collection("trackAdminMeta").doc("track_meta_1").update({
      songCode: "SNG999",
      updatedAt: later,
    })
  );
  await assertSucceeds(
    superDb.collection("trackAdminMeta").doc("track_meta_1").update({
      audioAssetId: "AUD071",
      updatedAt: later,
    })
  );
  await assertFails(delegatedDb.collection("trackAdminMeta").doc("track_meta_1").get());
  await assertFails(aliceDb.collection("trackAdminMeta").doc("track_meta_1").get());
  await assertFails(superDb.collection("trackAdminMeta").doc("track_meta_1").delete());

  await assertSucceeds(
    superDb.collection("artistAdminMeta").doc("artist_meta_1").set({
      artistDocId: "artist_meta_1",
      artistCode: "ART010",
      imageAssetId: "IMG010",
      imagePublicId: "vishify/artists/demo",
      migrationVersion: 1,
      updatedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    superDb.collection("artistAdminMeta").doc("artist_meta_1").update({
      artistCode: "ART999",
      updatedAt: later,
    })
  );
  await assertFails(delegatedDb.collection("artistAdminMeta").doc("artist_meta_1").get());
  await assertFails(aliceDb.collection("artistAdminMeta").doc("artist_meta_1").get());
  await assertFails(superDb.collection("artistAdminMeta").doc("artist_meta_1").delete());
});

test("21. catalogueExportHistory is Super Admin-only, immutable, and rejects invalid payloads", async () => {
  const superDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
      admin: true,
      superAdmin: true,
      role: "super_admin",
    })
    .firestore();
  const delegatedDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();

  const now = pastTime(1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      role: "moderator",
      active: true,
      permissions: ["catalogue_edit"],
      createdAt: now,
      updatedAt: now,
    });
  });

  // Super Admin can record and read export history
  await assertSucceeds(
    superDb.collection("catalogueExportHistory").doc("exp_001").set({
      exportCategory: "missing_lyrics",
      exportFormat: "xlsx",
      exportScope: "all_in_category",
      recordCount: 12,
      fileName: "VISHIFY_MISSING_LYRICS_2026-12-19.xlsx",
      exportDate: "2026-12-19",
      status: "success",
      adminUid: ADMIN_UID,
      createdAt: now,
    })
  );
  await assertSucceeds(superDb.collection("catalogueExportHistory").doc("exp_001").get());

  // Delegated admin and listener are denied read and write
  await assertFails(delegatedDb.collection("catalogueExportHistory").doc("exp_001").get());
  await assertFails(aliceDb.collection("catalogueExportHistory").doc("exp_001").get());
  await assertFails(
    delegatedDb.collection("catalogueExportHistory").doc("exp_002").set({
      exportCategory: "missing_covers",
      exportFormat: "csv",
      exportScope: "filtered",
      recordCount: 4,
      fileName: "VISHIFY_MISSING_COVERS_2026-12-19.csv",
      exportDate: "2026-12-19",
      status: "success",
      adminUid: BOB_UID,
      createdAt: now,
    })
  );

  // Forged adminUid, invalid category, update, and delete are denied
  await assertFails(
    superDb.collection("catalogueExportHistory").doc("exp_bad_uid").set({
      exportCategory: "catalogue_audit",
      exportFormat: "json",
      exportScope: "selected",
      recordCount: 1,
      fileName: "VISHIFY_CATALOGUE_AUDIT_2026-12-19.json",
      exportDate: "2026-12-19",
      status: "success",
      adminUid: BOB_UID,
      createdAt: now,
    })
  );
  await assertFails(
    superDb.collection("catalogueExportHistory").doc("exp_bad_cat").set({
      exportCategory: "unknown_category",
      exportFormat: "json",
      exportScope: "selected",
      recordCount: 1,
      fileName: "BAD.json",
      exportDate: "2026-12-19",
      status: "success",
      adminUid: ADMIN_UID,
      createdAt: now,
    })
  );
  await assertFails(
    superDb.collection("catalogueExportHistory").doc("exp_001").update({
      recordCount: 99,
    })
  );
  await assertFails(superDb.collection("catalogueExportHistory").doc("exp_001").delete());
});

