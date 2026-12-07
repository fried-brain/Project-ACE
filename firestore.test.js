const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_101";
const BOB = "bob_uid_202";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(ms = 2000) {
  return new Date(Date.now() - ms);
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE).get());
  await assertFails(db.collection("users").doc(ALICE).collection("scripts").get());
  await assertFails(
    db.collection("users").doc(ALICE).set({
      userId: ALICE,
      brandName: "Unauth",
      engineState: "IDLE",
      dailyBudgetUsd: 5.0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Owner workspace create, partial update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set({
      userId: ALICE,
      brandName: "Apex Tech Shorts",
      primaryNiche: "AI & Engineering",
      preferredFormat: "YOUTUBE_SHORTS",
      targetDurationSec: 45,
      scheduleTime: "07:30",
      frequency: "DAILY",
      dailyBudgetUsd: 10.0,
      spentTodayUsd: 0.0,
      requireScriptApproval: true,
      requirePublishApproval: true,
      onboardingComplete: true,
      engineState: "IDLE",
      killSwitchActive: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).update({
      engineState: "RUNNING",
      spentTodayUsd: 1.25,
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field & immutable createdAt overwrite
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      isVerifiedAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE).update({
      engineState: "EMERGENCY_SHUTDOWN",
      updatedAt: pastDate(100),
    })
  );
});

test("Subcollections: integrations, workflows, scripts, productions, publications, analytics, learning, audit_logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = pastDate(5000);

  const userRef = aliceDb.collection("users").doc(ALICE);

  // List on empty subcollection must succeed for owner and fail for non-owner
  await assertSucceeds(userRef.collection("scripts").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("scripts").get());

  // Integration
  await assertSucceeds(
    userRef.collection("integrations").doc("youtube_data").set({
      userId: ALICE,
      providerId: "youtube_data",
      providerName: "YouTube Data API v3",
      category: "SOCIAL",
      status: "CONNECTED",
      maskedSuffix: "...9xK2",
      dailyLimitUsd: 0.0,
      spentTodayUsd: 0.0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Workflow Run
  await assertSucceeds(
    userRef.collection("workflows").doc("run_20261206").set({
      userId: ALICE,
      cycleLabel: "Daily Cycle Dec 06",
      currentPhase: 1,
      phaseName: "Scheduled Activation",
      activeAgent: "AGENT_01_ORCHESTRATOR",
      status: "RUNNING",
      estimatedCostUsd: 0.42,
      actualCostUsd: 0.0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Script Document (never include `id` field)
  await assertSucceeds(
    userRef.collection("scripts").doc("scr_01").set({
      userId: ALICE,
      workflowRunId: "run_20261206",
      topic: "Why Rust Memory Safety Matters",
      voiceoverNarration: "Most bugs happen in memory management...",
      format: "YOUTUBE_SHORTS",
      factCheckStatus: "VERIFIED",
      approvalStatus: "AWAITING_APPROVAL",
      estimatedDurationSec: 45,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    userRef.collection("scripts").doc("scr_bad_id").set({
      id: "scr_bad_id",
      userId: ALICE,
      topic: "Bad ID",
      voiceoverNarration: "Body",
      format: "YOUTUBE_SHORTS",
      factCheckStatus: "PENDING",
      approvalStatus: "DRAFT",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Production & Publication
  await assertSucceeds(
    userRef.collection("productions").doc("prod_01").set({
      userId: ALICE,
      scriptId: "scr_01",
      title: "Why Rust Memory Safety Matters",
      format: "YOUTUBE_SHORTS",
      resolution: "1080x1920",
      status: "QA_PASSED",
      qaPassed: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    userRef.collection("publications").doc("pub_01").set({
      userId: ALICE,
      productionId: "prod_01",
      platform: "YOUTUBE",
      title: "Why Rust Memory Safety Matters",
      idempotencyKey: "sha256_run_20261206_yt",
      status: "PUBLISHED",
      visibility: "PRIVATE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Audit logs must be immutable after creation
  await assertSucceeds(
    userRef.collection("audit_logs").doc("log_01").set({
      userId: ALICE,
      agentId: "AGENT_01_ORCHESTRATOR",
      action: "CYCLE_STARTED",
      severity: "INFO",
      detail: "Started daily cycle",
      costUsd: 0.0,
      createdAt: ts,
    })
  );
  await assertFails(
    userRef.collection("audit_logs").doc("log_01").update({ detail: "Tampered" })
  );
  await assertFails(userRef.collection("audit_logs").doc("log_01").delete());

  // Future timestamp tampering must fail
  await assertFails(
    userRef.collection("audit_logs").doc("log_future").set({
      userId: ALICE,
      agentId: "AGENT_01_ORCHESTRATOR",
      action: "FUTURE",
      severity: "WARN",
      detail: "Tampered timestamp",
      createdAt: new Date(Date.now() + 60000),
    })
  );
});
