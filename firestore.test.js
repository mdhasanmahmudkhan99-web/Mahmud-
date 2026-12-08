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

const SUPER_ADMIN_UID = "wGLIDOmXnpSytEtlqRkvxkoJSHV2";
const REMOVED_LEGACY_UID = "HcGX2zW9ArRZTDjJK6N21smHkrS2";
const SUPER_ADMIN_EMAIL = "mdhasanmahmudkhan99@gmail.com";
const SUPER_ADMIN_PHONE = "+8801700000000";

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

function adminPresidentLists() {
  return {
    adminPresidentPhones: [SUPER_ADMIN_PHONE, PRESIDENT_PHONE],
    officialPhones: [SUPER_ADMIN_PHONE, PRESIDENT_PHONE, CASHIER_PHONE],
    memberPhones: [SUPER_ADMIN_PHONE, PRESIDENT_PHONE, CASHIER_PHONE, MEMBER_PHONE, OTHER_MEMBER_PHONE],
    adminPresidentEmails: [SUPER_ADMIN_EMAIL, PRESIDENT_EMAIL],
    officialEmails: [SUPER_ADMIN_EMAIL, PRESIDENT_EMAIL, CASHIER_EMAIL],
    memberEmails: [SUPER_ADMIN_EMAIL, PRESIDENT_EMAIL, CASHIER_EMAIL, MEMBER_EMAIL, OTHER_MEMBER_EMAIL],
  };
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
  await assertFails(unauthDb.collection("users").doc(SUPER_ADMIN_UID).get());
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

test("UserProfile: Super Admin gets super_admin role; others restricted to member role and bondhu_mohol", async () => {
  const ts = pastDate(10000);
  const superAdminDb = emailCtx(SUPER_ADMIN_UID, SUPER_ADMIN_EMAIL, true);
  const memberDb = emailCtx(MEMBER_UID, MEMBER_EMAIL, true);
  const strangerDb = emailCtx(STRANGER_UID, STRANGER_EMAIL, true);

  await assertSucceeds(
    superAdminDb.collection("users").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      email: SUPER_ADMIN_EMAIL,
      phoneNumber: "",
      displayName: "Md Hasan Mahmud Khan",
      activeSomitiId: "bondhu_mohol",
      role: "super_admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Ordinary member succeeds with role: member and activeSomitiId: bondhu_mohol
  await assertSucceeds(
    memberDb.collection("users").doc(MEMBER_UID).set({
      userId: MEMBER_UID,
      email: MEMBER_EMAIL,
      phoneNumber: "",
      displayName: "Md Saiful Islam",
      activeSomitiId: "bondhu_mohol",
      role: "member",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Ordinary user cannot self-assign role: super_admin or admin
  await assertFails(
    strangerDb.collection("users").doc(STRANGER_UID).set({
      userId: STRANGER_UID,
      email: STRANGER_EMAIL,
      phoneNumber: "",
      displayName: "Stranger",
      activeSomitiId: "bondhu_mohol",
      role: "super_admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    memberDb.collection("users").doc(MEMBER_UID).update({
      role: "super_admin",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    memberDb.collection("users").doc(MEMBER_UID).update({
      role: "admin",
      updatedAt: pastDate(1000),
    })
  );
  // Personal ws_<uid> workspace id blocked in profile
  await assertFails(
    memberDb.collection("users").doc(MEMBER_UID).update({
      activeSomitiId: "ws_" + MEMBER_UID,
      updatedAt: pastDate(1000),
    })
  );
  // Cross-user and ghost field blocked
  await assertFails(strangerDb.collection("users").doc(MEMBER_UID).get());
  await assertFails(
    memberDb.collection("users").doc(MEMBER_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("Sole Super Admin identity requires BOTH exact UID and verified Gmail", async () => {
  const ts = pastDate(15000);
  const superAdminDb = emailCtx(SUPER_ADMIN_UID, "MdHasanMahmudKhan99@gmail.com", true);
  const wrongUidSameEmailDb = emailCtx("wrong_uid", SUPER_ADMIN_EMAIL, true);
  const legacyRemovedUidDb = emailCtx(REMOVED_LEGACY_UID, SUPER_ADMIN_EMAIL, true);
  const rightUidWrongEmailDb = emailCtx(SUPER_ADMIN_UID, STRANGER_EMAIL, true);
  const rightUidUnverifiedDb = emailCtx(SUPER_ADMIN_UID, SUPER_ADMIN_EMAIL, false);
  const rightUidNoEmailDb = emailCtx(SUPER_ADMIN_UID, "");
  const strangerDb = emailCtx(STRANGER_UID, STRANGER_EMAIL, true);
  const acl = adminPresidentLists();

  const somitiPayload = {
    ownerUid: SUPER_ADMIN_UID,
    committeeName: "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
    tagline: "ফুলপুর, ময়মনসিংহ",
    defaultMonthlyFee: 500,
    tickerBanner: "মাসিক সভা শুক্রবার",
    ...acl,
    createdAt: ts,
    updatedAt: ts,
  };

  // All mismatched UID / email / unverified claims cannot create bondhu_mohol
  await assertFails(wrongUidSameEmailDb.collection("somitis").doc("bondhu_mohol").set(somitiPayload));
  await assertFails(legacyRemovedUidDb.collection("somitis").doc("bondhu_mohol").set(somitiPayload));
  await assertFails(rightUidWrongEmailDb.collection("somitis").doc("bondhu_mohol").set(somitiPayload));
  await assertFails(rightUidUnverifiedDb.collection("somitis").doc("bondhu_mohol").set(somitiPayload));
  await assertFails(rightUidNoEmailDb.collection("somitis").doc("bondhu_mohol").set(somitiPayload));

  // Sole Super Admin succeeds
  await assertSucceeds(superAdminDb.collection("somitis").doc("bondhu_mohol").set(somitiPayload));

  // Even after bondhu_mohol exists with superAdminEmail in ACL, mismatched UIDs CANNOT read it
  await assertFails(wrongUidSameEmailDb.collection("somitis").doc("bondhu_mohol").get());
  await assertFails(legacyRemovedUidDb.collection("somitis").doc("bondhu_mohol").get());
  await assertFails(rightUidWrongEmailDb.collection("somitis").doc("bondhu_mohol").get());
  await assertFails(rightUidUnverifiedDb.collection("somitis").doc("bondhu_mohol").get());

  // Stranger cannot read bondhu_mohol or open any personal ws_<uid> somiti
  await assertFails(strangerDb.collection("somitis").doc("bondhu_mohol").get());
  await assertFails(
    strangerDb.collection("somitis").doc("ws_" + STRANGER_UID).set({
      ...somitiPayload,
      ownerUid: STRANGER_UID,
    })
  );
});

test("RBAC, anti-escalation, Super Admin protection, and legacy repair", async () => {
  const ts = pastDate(15000);
  const superAdminDb = emailCtx(SUPER_ADMIN_UID, SUPER_ADMIN_EMAIL, true);
  const presDb = emailCtx(PRESIDENT_UID, PRESIDENT_EMAIL, true);
  const cashierDb = emailCtx(CASHIER_UID, CASHIER_EMAIL, true);
  const memberDb = emailCtx(MEMBER_UID, MEMBER_EMAIL, true);
  const unverifiedMemberDb = emailCtx(MEMBER_UID, MEMBER_EMAIL, false);
  const acl = adminPresidentLists();

  await assertSucceeds(
    superAdminDb.collection("somitis").doc("bondhu_mohol").set({
      ownerUid: SUPER_ADMIN_UID,
      committeeName: "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
      tagline: "ফুলপুর, ময়মনসিংহ",
      defaultMonthlyFee: 500,
      tickerBanner: "মাসিক সভা শুক্রবার",
      ...acl,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Seed a legacy mis-seeded admin doc with wrong ownerUid via rules-disabled admin context
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const rawDb = ctx.firestore();
    await rawDb.collection("somitis").doc("bondhu_mohol").collection("members").doc("M-LEGACY").set({
      ownerUid: REMOVED_LEGACY_UID,
      memberCode: "M-900",
      name: "ভুল অ্যাডমিন",
      phone: "01799999999",
      linkedPhone: "+8801799999999",
      email: "rogue@gmail.com",
      linkedEmail: "rogue@gmail.com",
      role: "admin",
      status: "approved",
      monthlyFee: 500,
      totalExpected: 6000,
      address: "Dhaka",
      adminPresidentPhones: acl.adminPresidentPhones,
      officialPhones: acl.officialPhones,
      adminPresidentEmails: acl.adminPresidentEmails,
      officialEmails: acl.officialEmails,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Super Admin creates own record & members
  await assertSucceeds(
    superAdminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-100")
      .set({
        ownerUid: SUPER_ADMIN_UID,
        memberCode: "ADMIN-01",
        name: "সুপার অ্যাডমিন",
        phone: "01700000000",
        linkedPhone: SUPER_ADMIN_PHONE,
        email: SUPER_ADMIN_EMAIL,
        linkedEmail: SUPER_ADMIN_EMAIL,
        role: "admin",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "ফুলপুর, ময়মনসিংহ",
        adminPresidentPhones: acl.adminPresidentPhones,
        officialPhones: acl.officialPhones,
        adminPresidentEmails: acl.adminPresidentEmails,
        officialEmails: acl.officialEmails,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Even Super Admin cannot assign role: 'admin' to any other email
  await assertFails(
    superAdminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-BAD-ADMIN")
      .set({
        ownerUid: SUPER_ADMIN_UID,
        memberCode: "M-BAD",
        name: "Second Admin",
        phone: "01788888888",
        email: OTHER_MEMBER_EMAIL,
        linkedEmail: OTHER_MEMBER_EMAIL,
        role: "admin",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "Dhaka",
        adminPresidentPhones: acl.adminPresidentPhones,
        officialPhones: acl.officialPhones,
        adminPresidentEmails: acl.adminPresidentEmails,
        officialEmails: acl.officialEmails,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Super Admin repairs legacy mis-assigned admin record -> demotes to member & fixes ownerUid
  await assertSucceeds(
    superAdminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-LEGACY")
      .update({
        ownerUid: SUPER_ADMIN_UID,
        role: "member",
        updatedAt: pastDate(1000),
      })
  );

  // Create regular member & president
  await assertSucceeds(
    superAdminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-103")
      .set({
        ownerUid: SUPER_ADMIN_UID,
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
        adminPresidentPhones: acl.adminPresidentPhones,
        officialPhones: acl.officialPhones,
        adminPresidentEmails: acl.adminPresidentEmails,
        officialEmails: acl.officialEmails,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // President can create a member/cashier, CANNOT create admin or president, CANNOT touch M-100, CANNOT edit committeeName
  await assertSucceeds(
    presDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-105")
      .set({
        ownerUid: SUPER_ADMIN_UID,
        memberCode: "M-105",
        name: "নতুন সদস্য",
        phone: "01755555555",
        email: "newmember@gmail.com",
        linkedEmail: "newmember@gmail.com",
        role: "member",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "ঢাকা",
        adminPresidentPhones: acl.adminPresidentPhones,
        officialPhones: acl.officialPhones,
        adminPresidentEmails: acl.adminPresidentEmails,
        officialEmails: acl.officialEmails,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertFails(
    presDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-106")
      .set({
        ownerUid: SUPER_ADMIN_UID,
        memberCode: "M-106",
        name: "Rogue Admin",
        phone: "01766666666",
        email: "rogue2@gmail.com",
        linkedEmail: "rogue2@gmail.com",
        role: "admin",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "ঢাকা",
        adminPresidentPhones: acl.adminPresidentPhones,
        officialPhones: acl.officialPhones,
        adminPresidentEmails: acl.adminPresidentEmails,
        officialEmails: acl.officialEmails,
        createdAt: ts,
        updatedAt: ts,
      })
  );
  await assertFails(
    presDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-100")
      .update({ status: "inactive", updatedAt: pastDate(1000) })
  );
  await assertFails(
    presDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-100")
      .delete()
  );
  await assertFails(
    presDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .update({ committeeName: "Hijacked", updatedAt: pastDate(1000) })
  );
  await assertFails(
    presDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .update({
        adminPresidentEmails: [PRESIDENT_EMAIL],
        officialEmails: [PRESIDENT_EMAIL],
        memberEmails: [PRESIDENT_EMAIL],
        updatedAt: pastDate(1000),
      })
  );

  // Cashier can record a payment, cannot edit members or delete payments
  await assertSucceeds(
    cashierDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("payments")
      .doc("TRX-8004")
      .set({
        ownerUid: SUPER_ADMIN_UID,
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
        adminPresidentPhones: acl.adminPresidentPhones,
        officialPhones: acl.officialPhones,
        adminPresidentEmails: acl.adminPresidentEmails,
        officialEmails: acl.officialEmails,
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

  // President can publish a notice
  await assertSucceeds(
    presDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("notices")
      .doc("N-101")
      .set({
        ownerUid: SUPER_ADMIN_UID,
        title: "বার্ষিক সাধারণ সভা",
        body: "আগামী শুক্রবার সভা অনুষ্ঠিত হবে।",
        noticeDate: "2026-12-01",
        priority: "urgent",
        author: "সভাপতি",
        adminPresidentPhones: acl.adminPresidentPhones,
        officialPhones: acl.officialPhones,
        audiencePhones: acl.memberPhones,
        adminPresidentEmails: acl.adminPresidentEmails,
        officialEmails: acl.officialEmails,
        audienceEmails: acl.memberEmails,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Ordinary member can read own records, cannot read others, cannot escalate, unverified email denied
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
  await assertFails(
    unverifiedMemberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .where("linkedEmail", "==", MEMBER_EMAIL)
      .get()
  );
  await assertFails(
    memberDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-100")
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
  await assertFails(
    superAdminDb
      .collection("somitis")
      .doc("bondhu_mohol")
      .collection("members")
      .doc("M-998")
      .set({
        ownerUid: SUPER_ADMIN_UID,
        memberCode: "M-998",
        name: "Future",
        phone: "01799999998",
        role: "member",
        status: "approved",
        monthlyFee: 500,
        totalExpected: 6000,
        address: "Dhaka",
        adminPresidentPhones: acl.adminPresidentPhones,
        officialPhones: acl.officialPhones,
        adminPresidentEmails: acl.adminPresidentEmails,
        officialEmails: acl.officialEmails,
        createdAt: futureDate(),
        updatedAt: futureDate(),
      })
  );
});
