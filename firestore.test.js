const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_123";
const VOTER_UID = "voter_456";
const OTHER_UID = "other_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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
  await assertFails(unauthDb.collection("users").doc(OWNER_UID).get());
  await assertFails(unauthDb.collection("contests").where("status", "==", "ACTIVE").get());
  await assertFails(
    unauthDb.collection("contests").doc("c1").set({
      ownerId: OWNER_UID,
      channelName: "قناة",
      channelUrl: "https://whatsapp.com/channel/abc",
      title: "المسابقة الكبرى",
      announcement: "",
      defaultPostFormat: "NORMAL_EMOJI",
      requireChannelFollow: true,
      maxVotesPerMinute: 10,
      status: "ACTIVE",
      nextNumber: 1,
      winnerContestantName: "",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile PII (ownerPhone) is strictly isolated to owner", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const voterDb = testEnv.authenticatedContext(VOTER_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      displayName: "مالك القناة",
      ownerPhone: "784976292",
      channelName: "محلات بن مالك",
      channelUrl: "https://whatsapp.com/channel/test",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Another user cannot read or update owner's PII profile
  await assertFails(voterDb.collection("users").doc(OWNER_UID).get());
  await assertFails(voterDb.collection("users").doc(OWNER_UID).update({ ownerPhone: "000" }));
});

test("Contest lifecycle, contestant management, and terminal ENDED lock", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Owner creates contest
  await assertSucceeds(
    ownerDb.collection("contests").doc("contest_1").set({
      ownerId: OWNER_UID,
      channelName: "محلات بن مالك",
      channelUrl: "https://whatsapp.com/channel/test",
      title: "المسابقة الكبرى",
      announcement: "تابع القناة أولاً",
      defaultPostFormat: "NORMAL_EMOJI",
      requireChannelFollow: true,
      maxVotesPerMinute: 15,
      status: "ACTIVE",
      nextNumber: 2,
      winnerContestantName: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Other user cannot update contest
  await assertFails(
    otherDb.collection("contests").doc("contest_1").update({
      title: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unfiltered contest list fails; filtered queries succeed
  await assertFails(otherDb.collection("contests").get());
  await assertSucceeds(otherDb.collection("contests").where("status", "==", "ACTIVE").get());
  await assertSucceeds(ownerDb.collection("contests").where("ownerId", "==", OWNER_UID).get());

  // Owner creates contestant
  await assertSucceeds(
    ownerDb.collection("contests").doc("contest_1").collection("contestants").doc("cand_1").set({
      ownerId: OWNER_UID,
      contestId: "contest_1",
      number: 1,
      name: "محمد عبده",
      postFormat: "NORMAL_EMOJI",
      visible: true,
      publishedToChannel: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-owner cannot add contestant
  await assertFails(
    otherDb.collection("contests").doc("contest_1").collection("contestants").doc("cand_2").set({
      ownerId: OTHER_UID,
      contestId: "contest_1",
      number: 2,
      name: "Fake",
      postFormat: "NORMAL_EMOJI",
      visible: true,
      publishedToChannel: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // End contest -> terminal state blocks further edits
  await assertSucceeds(
    ownerDb.collection("contests").doc("contest_1").update({
      status: "ENDED",
      winnerContestantName: "محمد عبده",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    ownerDb.collection("contests").doc("contest_1").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Voting rules: single vote per UID, follow requirement enforced, owner can delete fake votes", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const voterDb = testEnv.authenticatedContext(VOTER_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("contests").doc("c1").set({
      ownerId: OWNER_UID,
      channelName: "محلات بن مالك",
      channelUrl: "https://whatsapp.com/channel/test",
      title: "المسابقة الكبرى",
      announcement: "",
      defaultPostFormat: "NORMAL_EMOJI",
      requireChannelFollow: true,
      maxVotesPerMinute: 10,
      status: "ACTIVE",
      nextNumber: 2,
      winnerContestantName: "",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("contests").doc("c1").collection("contestants").doc("p1").set({
      ownerId: OWNER_UID,
      contestId: "c1",
      number: 1,
      name: "محمد عبده",
      postFormat: "NORMAL_EMOJI",
      visible: true,
      publishedToChannel: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  // 1. Cannot cast APPROVED vote without following channel when requireChannelFollow=true
  await assertFails(
    voterDb.collection("contests").doc("c1").collection("votes").doc(VOTER_UID).set({
      voterUid: VOTER_UID,
      voterName: "أحمد",
      ownerId: OWNER_UID,
      contestId: "c1",
      contestantId: "p1",
      contestantNumber: 1,
      emoji: "❤️",
      followedChannel: false,
      status: "APPROVED",
      flagReason: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Cannot spoof another doc ID
  await assertFails(
    voterDb.collection("contests").doc("c1").collection("votes").doc("fake_doc_id").set({
      voterUid: VOTER_UID,
      voterName: "أحمد",
      ownerId: OWNER_UID,
      contestId: "c1",
      contestantId: "p1",
      contestantNumber: 1,
      emoji: "❤️",
      followedChannel: true,
      status: "APPROVED",
      flagReason: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. Valid vote after following channel succeeds
  await assertSucceeds(
    voterDb.collection("contests").doc("c1").collection("votes").doc(VOTER_UID).set({
      voterUid: VOTER_UID,
      voterName: "أحمد",
      ownerId: OWNER_UID,
      contestId: "c1",
      contestantId: "p1",
      contestantNumber: 1,
      emoji: "❤️",
      followedChannel: true,
      status: "APPROVED",
      flagReason: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 4. Voter cannot update status or tamper with vote
  await assertFails(
    voterDb.collection("contests").doc("c1").collection("votes").doc(VOTER_UID).update({
      status: "REJECTED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 5. Owner can moderate (flag/reject) and delete fake vote
  await assertSucceeds(
    ownerDb.collection("contests").doc("c1").collection("votes").doc(VOTER_UID).update({
      status: "REJECTED",
      flagReason: "اشتباه بتصويت خارجي",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    ownerDb.collection("contests").doc("c1").collection("votes").doc(VOTER_UID).delete()
  );
});

test("AI monitor violation alerts are strictly isolated to owner and allow KEPT/REMOVED decision", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const voterDb = testEnv.authenticatedContext(VOTER_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("contests").doc("c1").set({
      ownerId: OWNER_UID,
      channelName: "محلات بن مالك",
      channelUrl: "https://whatsapp.com/channel/test",
      title: "المسابقة الكبرى",
      announcement: "",
      defaultPostFormat: "NORMAL_EMOJI",
      requireChannelFollow: true,
      maxVotesPerMinute: 10,
      status: "ACTIVE",
      nextNumber: 2,
      winnerContestantName: "",
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertSucceeds(
    ownerDb.collection("contests").doc("c1").collection("alerts").doc("a1").set({
      ownerId: OWNER_UID,
      contestId: "c1",
      contestantId: "p1",
      contestantNumber: 1,
      contestantName: "محمد عبده",
      removedVotesCount: 12,
      attackType: "رشق آلي متسارع",
      aiSummary: "تم رصد 12 صوتاً خلال 20 ثانية وحذفها تلقائياً.",
      decision: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-owner cannot read or modify alerts
  await assertFails(voterDb.collection("contests").doc("c1").collection("alerts").doc("a1").get());
  await assertFails(voterDb.collection("contests").doc("c1").collection("alerts").where("ownerId", "==", OWNER_UID).get());
  await assertFails(
    voterDb.collection("contests").doc("c1").collection("alerts").doc("a1").update({
      decision: "REMOVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner can list and decide KEPT or REMOVED
  await assertSucceeds(ownerDb.collection("contests").doc("c1").collection("alerts").where("ownerId", "==", OWNER_UID).get());
  await assertSucceeds(
    ownerDb.collection("contests").doc("c1").collection("alerts").doc("a1").update({
      decision: "REMOVED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

