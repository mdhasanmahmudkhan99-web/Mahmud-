const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ADMIN_UID = "wGLIDOmXnpSytEtlqRkvxkoJSHV2";
const ADMIN_PHONE = "+8801700000000";
const PRESIDENT_UID = "pres_uid";
const PRESIDENT_PHONE = "+8801711111111";
const CASHIER_UID = "cashier_uid";
const CASHIER_PHONE = "+8801722222222";
const MEMBER_UID = "member_uid";
const MEMBER_PHONE = "+8801733333333";
const OTHER_MEMBER_PHONE = "+8801744444444";
const STRANGER_UID = "stranger_uid";
const STRANGER_PHONE = "+8801799999999";

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function futureDate() {
  return new Date(Date.now() + 120000);
}

function phoneCtx(uid, phoneNumber) {
  return testEnv
    .authenticatedContext(uid, phoneNumber ? { phone_number: phoneNumber } : {})
    .firestore();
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

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauthDb.collection("somitis").doc("bondhu_mohol").get());
  await assertFails(
    unauthDb.collection("somitis").doc("bondhu_mohol").collection("members").get()
  );
  await assertFails(
    unauthDb.collection("somitis").doc("bondhu_mohol").collection("payments").get()
  );
  await assertFails(
    unauthDb.collection("somitis").doc("bondhu_mohol").collection("notices").get()
  );
});

test("UserProfile: owner CRUD succeeds, cross-user and ghost field fail", async () => {
  const ts = pastDate(10000);
  const aliceDb = phoneCtx(MEMBER_UID, MEMBER_PHONE);
  const strangerDb = phoneCtx(STRANGER_UID, STRANGER_PHONE);

  await assertSucceeds(
    aliceDb.collection("users").doc(MEMBER_UID).set({
      userId: MEMBER_UID,
      phoneNumber: MEMBER_PHONE,
      displayName: "Md Saiful Islam",
      activeSomitiId: "ws_" + MEMBER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(MEMBER_UID).update({
      activeSomitiId: "bondhu_mohol",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(strangerDb.collection("users").doc(MEMBER_UID).get());
  await assertFails(
    strangerDb.collection("users").doc(MEMBER_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(MEMBER_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(MEMBER_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Bootstrapped Admin & Phone-Based RBAC (President, Cashier, Ordinary Member)", async () => {
  const ts = pastDate(15000);
  const adminDb = phoneCtx(ADMIN_UID, ADMIN_PHONE);
  const presDb = phoneCtx(PRESIDENT_UID, PRESIDENT_PHONE);
  const cashierDb = phoneCtx(CASHIER_UID, CASHIER_PHONE);
  const memberDb = phoneCtx(MEMBER_UID, MEMBER_PHONE);
  const strangerDb = phoneCtx(STRANGER_UID, STRANGER_PHONE);

  const adminPresidentPhones = [ADMIN_PHONE, PRESIDENT_PHONE];
  const officialPhones = [ADMIN_PHONE, PRESIDENT_PHONE, CASHIER_PHONE];
  const memberPhones = [
    ADMIN_PHONE,
    PRESIDENT_PHONE,
    CASHIER_PHONE,
    MEMBER_PHONE,
    OTHER_MEMBER_PHONE,
  ];

  // 1. Admin creates bondhu_mohol Somiti
  await assertSucceeds(
    adminDb.collection("somitis").doc("bondhu_mohol").set({
      ownerUid: ADMIN_UID,
      committeeName: "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
      tagline: "ফুলপুর, ময়মনসিংহ",
      defaultMonthlyFee: 500,
      tickerBanner: "মাসিক সভা শুক্রবার",
      adminPresidentPhones,
      officialPhones,
      memberPhones,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Admin creates members
  await assertSucceeds(
    adminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-103")
      .set({
        ownerUid: ADMIN_UID,
        memberCode: "M-103",
        name: "মোঃ সাইফুল ইসলাম",
        phone: "01733333333",
        linkedPhone: MEMBER_PHONE,
        role: "member",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "মিরপুর, ঢাকা",
        adminPresidentPhones,
        officialPhones,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    adminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-104")
      .set({
        ownerUid: ADMIN_UID,
        memberCode: "M-104",
        name: "ডাঃ মাহমুদুল হাসান",
        phone: "01744444444",
        linkedPhone: OTHER_MEMBER_PHONE,
        role: "member",
        status: "approved",
        monthlyFee: 1000,
        totalExpected: 12000,
        address: "ধানমন্ডি, ঢাকা",
        adminPresidentPhones,
        officialPhones,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // 3. Reject payload with @DocumentId 'id' or future timestamp
  await assertFails(
    adminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-999")
      .set({
        id: "M-999",
        ownerUid: ADMIN_UID,
        memberCode: "M-999",
        name: "Bad",
        phone: "01799999999",
        role: "member",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "Dhaka",
        adminPresidentPhones,
        officialPhones,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertFails(
    adminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-998")
      .set({
        ownerUid: ADMIN_UID,
        memberCode: "M-998",
        name: "Future",
        phone: "01799999998",
        role: "member",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "Dhaka",
        adminPresidentPhones,
        officialPhones,
        createdAt: futureDate(),
        updatedAt: futureDate(),
      })
  );

  // 4. Cashier can record a payment, cannot edit members or delete payments
  await assertSucceeds(
    cashierDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("payments")
      .doc("TRX-8004")
      .set({
        ownerUid: ADMIN_UID,
        receiptCode: "TRX-8004",
        memberId: "M-103",
        memberName: "মোঃ সাইফুল ইসলাম",
        memberLinkedPhone: MEMBER_PHONE,
        amount: 500,
        monthLabel: "ডিসেম্বর ২০২৬",
        method: "বিকাশ (bKash)",
        paymentDate: "2026-12-05",
        note: "TrxID: BKS9921",
        collector: "মোঃ তানভীর আহমেদ (কোষাধ্যক্ষ)",
        adminPresidentPhones,
        officialPhones,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    adminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("payments")
      .doc("TRX-8005")
      .set({
        ownerUid: ADMIN_UID,
        receiptCode: "TRX-8005",
        memberId: "M-104",
        memberName: "ডাঃ মাহমুদুল হাসান",
        memberLinkedPhone: OTHER_MEMBER_PHONE,
        amount: 1000,
        monthLabel: "ডিসেম্বর ২০২৬",
        method: "ব্যাংক ট্রান্সফার",
        paymentDate: "2026-12-05",
        note: "বার্ষিক চাঁদা",
        collector: "মোঃ রাকিবুল হাসান (অ্যাডমিন)",
        adminPresidentPhones,
        officialPhones,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertFails(
    cashierDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-103")
      .update({ monthlyFee: 2000, updatedAt: pastDate(1000) })
  );
  await assertFails(
    cashierDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("payments")
      .doc("TRX-8004")
      .delete()
  );

  // 5. President can publish a notice
  await assertSucceeds(
    presDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("notices")
      .doc("N-101")
      .set({
        ownerUid: ADMIN_UID,
        title: "বার্ষিক সাধারণ সভা",
        body: "আগামী শুক্রবার সভা অনুষ্ঠিত হবে।",
        noticeDate: "2026-12-01",
        priority: "urgent",
        author: "সভাপতি",
        adminPresidentPhones,
        officialPhones,
        audiencePhones: memberPhones,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // 6. Ordinary Member: PII & query isolation via phone_number
  await assertSucceeds(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .where("linkedPhone", "==", MEMBER_PHONE)
      .get()
  );
  await assertSucceeds(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("payments")
      .where("memberLinkedPhone", "==", MEMBER_PHONE)
      .get()
  );
  await assertSucceeds(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("notices")
      .where("audiencePhones", "array-contains", MEMBER_PHONE)
      .get()
  );

  await assertFails(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-104")
      .get()
  );
  await assertFails(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("payments")
      .doc("TRX-8005")
      .get()
  );
  await assertFails(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .get()
  );
  await assertFails(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-103")
      .update({ role: "admin", updatedAt: pastDate(1000) })
  );

  // 7. Stranger cannot read anything in bondhu_mohol, but can manage own ws_stranger workspace
  await assertFails(strangerDb.collection("somitis").doc("bondhu_mohol").get());
  await assertSucceeds(
    strangerDb.collection("somitis").doc("ws_" + STRANGER_UID).set({
      ownerUid: STRANGER_UID,
      committeeName: "My Somiti",
      tagline: "Dhaka",
      defaultMonthlyFee: 500,
      tickerBanner: "",
      adminPresidentPhones: [STRANGER_PHONE],
      officialPhones: [STRANGER_PHONE],
      memberPhones: [STRANGER_PHONE],
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
