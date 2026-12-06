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
const GMAIL_ADMIN_UID = "HcGX2zW9ArRZTDjJK6N21smHkrS2";
const ADMIN_EMAIL = "mdhasanmahmudkhan99@gmail.com";
const ADMIN_PHONE = "+8801700000000";

const PRESIDENT_UID = "pres_uid";
const PRESIDENT_EMAIL = "president@gmail.com";
const PRESIDENT_PHONE = "+8801711111111";

const CASHIER_UID = "cashier_uid";
const CASHIER_EMAIL = "cashier@gmail.com";
const CASHIER_PHONE = "+8801722222222";

const MEMBER_UID = "member_uid";
const MEMBER_EMAIL = "member@gmail.com";
const MEMBER_PHONE = "+8801733333333";

const OTHER_MEMBER_EMAIL = "other@gmail.com";
const OTHER_MEMBER_PHONE = "+8801744444444";

const STRANGER_UID = "stranger_uid";
const STRANGER_EMAIL = "stranger@gmail.com";

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function futureDate() {
  return new Date(Date.now() + 120000);
}

function emailCtx(uid, email, emailVerified = true) {
  return testEnv
    .authenticatedContext(uid, email ? { email, email_verified: emailVerified } : {})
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
  const aliceDb = emailCtx(MEMBER_UID, MEMBER_EMAIL);
  const strangerDb = emailCtx(STRANGER_UID, STRANGER_EMAIL);

  await assertSucceeds(
    aliceDb.collection("users").doc(MEMBER_UID).set({
      userId: MEMBER_UID,
      email: MEMBER_EMAIL,
      phoneNumber: "",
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

test("Google Account Email-Based RBAC (Admin, President, Cashier, Member, Stranger)", async () => {
  const ts = pastDate(15000);
  const adminDb = emailCtx(ADMIN_UID, ADMIN_EMAIL);
  const adminByEmailDb = emailCtx("alt_admin_uid", "MdHasanMahmudKhan99@gmail.com");
  const presDb = emailCtx(PRESIDENT_UID, PRESIDENT_EMAIL);
  const cashierDb = emailCtx(CASHIER_UID, CASHIER_EMAIL);
  const memberDb = emailCtx(MEMBER_UID, MEMBER_EMAIL);
  const unverifiedDb = emailCtx(MEMBER_UID, MEMBER_EMAIL, false);
  const strangerDb = emailCtx(STRANGER_UID, STRANGER_EMAIL);

  const adminPresidentPhones = [ADMIN_PHONE, PRESIDENT_PHONE];
  const officialPhones = [ADMIN_PHONE, PRESIDENT_PHONE, CASHIER_PHONE];
  const memberPhones = [ADMIN_PHONE, PRESIDENT_PHONE, CASHIER_PHONE, MEMBER_PHONE, OTHER_MEMBER_PHONE];

  const adminPresidentEmails = [ADMIN_EMAIL, PRESIDENT_EMAIL];
  const officialEmails = [ADMIN_EMAIL, PRESIDENT_EMAIL, CASHIER_EMAIL];
  const memberEmails = [ADMIN_EMAIL, PRESIDENT_EMAIL, CASHIER_EMAIL, MEMBER_EMAIL, OTHER_MEMBER_EMAIL];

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
      adminPresidentEmails,
      officialEmails,
      memberEmails,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bootstrapped admin email (case-insensitive) and new Gmail UID can also read/update bondhu_mohol
  await assertSucceeds(adminByEmailDb.collection("somitis").doc("bondhu_mohol").get());
  const gmailAdminUidDb = emailCtx(GMAIL_ADMIN_UID, "");
  await assertSucceeds(gmailAdminUidDb.collection("somitis").doc("bondhu_mohol").get());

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
        email: MEMBER_EMAIL,
        linkedEmail: MEMBER_EMAIL,
        role: "member",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "মিরপুর, ঢাকা",
        adminPresidentPhones,
        officialPhones,
        adminPresidentEmails,
        officialEmails,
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
        email: OTHER_MEMBER_EMAIL,
        linkedEmail: OTHER_MEMBER_EMAIL,
        role: "member",
        status: "approved",
        monthlyFee: 1000,
        totalExpected: 12000,
        address: "ধানমন্ডি, ঢাকা",
        adminPresidentPhones,
        officialPhones,
        adminPresidentEmails,
        officialEmails,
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
        adminPresidentEmails,
        officialEmails,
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
        adminPresidentEmails,
        officialEmails,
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
        memberLinkedEmail: MEMBER_EMAIL,
        amount: 500,
        monthLabel: "ডিসেম্বর ২০২৬",
        method: "বিকাশ (bKash)",
        paymentDate: "2026-12-05",
        note: "TrxID: BKS9921",
        collector: "মোঃ তানভীর আহমেদ (কোষাধ্যক্ষ)",
        adminPresidentPhones,
        officialPhones,
        adminPresidentEmails,
        officialEmails,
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
        memberLinkedEmail: OTHER_MEMBER_EMAIL,
        amount: 1000,
        monthLabel: "ডিসেম্বর ২০২৬",
        method: "ব্যাংক ট্রান্সফার",
        paymentDate: "2026-12-05",
        note: "বার্ষিক চাঁদা",
        collector: "মোঃ রাকিবুল হাসান (অ্যাডমিন)",
        adminPresidentPhones,
        officialPhones,
        adminPresidentEmails,
        officialEmails,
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
        adminPresidentEmails,
        officialEmails,
        audienceEmails: memberEmails,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // 6. Ordinary Member: PII & query isolation via verified Google email
  await assertSucceeds(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .where("linkedEmail", "==", MEMBER_EMAIL)
      .get()
  );
  await assertSucceeds(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("payments")
      .where("memberLinkedEmail", "==", MEMBER_EMAIL)
      .get()
  );
  await assertSucceeds(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("notices")
      .where("audienceEmails", "array-contains", MEMBER_EMAIL)
      .get()
  );

  // Unverified email claim must be denied
  await assertFails(
    unverifiedDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .where("linkedEmail", "==", MEMBER_EMAIL)
      .get()
  );

  // Cross-member isolation & privilege escalation blocked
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

  // 7. Stranger cannot read bondhu_mohol, but can open their own personal workspace
  await assertFails(strangerDb.collection("somitis").doc("bondhu_mohol").get());
  await assertSucceeds(
    strangerDb.collection("somitis").doc("ws_" + STRANGER_UID).set({
      ownerUid: STRANGER_UID,
      committeeName: "My Somiti",
      tagline: "Dhaka",
      defaultMonthlyFee: 500,
      tickerBanner: "",
      adminPresidentPhones: [],
      officialPhones: [],
      memberPhones: [],
      adminPresidentEmails: [STRANGER_EMAIL],
      officialEmails: [STRANGER_EMAIL],
      memberEmails: [STRANGER_EMAIL],
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
