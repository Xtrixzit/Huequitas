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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validHuecaPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    authorName: "Alice Foodie",
    visibility: "public",
    name: "El Hueco de Don Pepe",
    cuisine: "PARRILLA",
    priceRange: "$",
    neighborhood: "La Floresta",
    address: "Calle Madrid 123 y Toledo",
    description: "Las mejores costillas escondidas de madrugada.",
    hoursText: "18:00 - 03:00",
    open24h: false,
    promoActive: true,
    promoTitle: "2x1 en combo parrillero",
    promoDiscountPercent: 25,
    latitude: -0.205,
    longitude: -78.485,
    ratingSum: 5.0,
    reviewCount: 1,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validReviewPayload(uid, huecaId, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    huecaId,
    authorName: "Bob Explorer",
    visibility: "public",
    rating: 5,
    comment: "Brutal el sabor y súper barato.",
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

test("Unauthenticated user cannot read or write huecas or reviews", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("huecas").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb.collection("huecas").doc("h1").set(validHuecaPayload(ALICE_UID))
  );
});

test("Owner can create, list with visibility filter, update combo promo, and delete own hueca", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("huecas").doc("hueca_1").set(validHuecaPayload(ALICE_UID))
  );

  // Filtered query matching Kotlin repository succeeds
  await assertSucceeds(
    aliceDb.collection("huecas").where("visibility", "==", "public").get()
  );

  // Unfiltered list query fails
  await assertFails(aliceDb.collection("huecas").get());

  // Partial update of allowed fields including promo & promoCode succeeds
  await assertSucceeds(
    aliceDb.collection("huecas").doc("hueca_1").update({
      promoActive: true,
      promoTitle: "Combo 2 tacos + bebida",
      promoDiscountPercent: 30,
      promoCode: "TACOS30",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Background nearby promo query matching Kotlin JobService succeeds
  await assertSucceeds(
    aliceDb
      .collection("huecas")
      .where("visibility", "==", "public")
      .where("promoActive", "==", true)
      .get()
  );

  // Clearing promoCode with empty string succeeds
  await assertSucceeds(
    aliceDb.collection("huecas").doc("hueca_1").update({
      promoCode: "",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Oversized promoCode (> 40 chars) or non-string promoCode fails
  await assertFails(
    aliceDb.collection("huecas").doc("hueca_1").update({
      promoCode: "A".repeat(41),
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    aliceDb.collection("huecas").doc("hueca_1").update({
      promoCode: 12345,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Invalid discount percent (> 90) fails
  await assertFails(
    aliceDb.collection("huecas").doc("hueca_1").update({
      promoDiscountPercent: 120,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field or @DocumentId 'id' field fails
  await assertFails(
    aliceDb.collection("huecas").doc("hueca_2").set(
      validHuecaPayload(ALICE_UID, { id: "hueca_2" })
    )
  );
  await assertFails(
    aliceDb.collection("huecas").doc("hueca_1").update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Another user cannot edit or delete someone else's hueca details, but can post a review and increment rating", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("huecas").doc("hueca_1").set(validHuecaPayload(ALICE_UID))
  );

  // Bob cannot hijack promo or delete Alice's hueca
  await assertFails(
    bobDb.collection("huecas").doc("hueca_1").update({
      promoTitle: "Hijacked Promo",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("huecas").doc("hueca_1").delete());

  // Bob CAN create a review and increment ratingSum / reviewCount
  await assertSucceeds(
    bobDb
      .collection("huecas")
      .doc("hueca_1")
      .collection("reviews")
      .doc("rev_1")
      .set(validReviewPayload(BOB_UID, "hueca_1", { rating: 4 }))
  );
  await assertSucceeds(
    bobDb.collection("huecas").doc("hueca_1").update({
      ratingSum: 9.0,
      reviewCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Favorites are strictly isolated per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("huecas").doc("hueca_1").set(validHuecaPayload(ALICE_UID))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favorites")
      .doc("hueca_1")
      .set({
        userId: ALICE_UID,
        huecaId: "hueca_1",
        createdAt: new Date(Date.now() - 500),
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );

  // Bob cannot read or write Alice's favorites
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );
});

test("Atomic WriteBatch creating hueca and initial review together succeeds, while orphaned review fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const huecaRef = aliceDb.collection("huecas").doc("hueca_batch_1");
  const reviewRef = huecaRef.collection("reviews").doc("rev_batch_1");

  const batch = aliceDb.batch();
  batch.set(
    huecaRef,
    validHuecaPayload(ALICE_UID, {
      promoCode: "BATCH25",
      googleMapsLink: "https://maps.google.com/?q=-0.205,-78.485",
    })
  );
  batch.set(reviewRef, validReviewPayload(ALICE_UID, "hueca_batch_1", { rating: 5 }));

  await assertSucceeds(batch.commit());

  // Orphaned review for non-existent hueca still fails
  await assertFails(
    aliceDb
      .collection("huecas")
      .doc("missing_hueca")
      .collection("reviews")
      .doc("rev_orphan")
      .set(validReviewPayload(ALICE_UID, "missing_hueca"))
  );
});

test("Rejects unsafe googleMapsLink URLs and invalid promoCode characters while accepting valid links and Place IDs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject javascript: / http: / non-Google domains
  await assertFails(
    aliceDb.collection("huecas").doc("h_js").set(
      validHuecaPayload(ALICE_UID, { googleMapsLink: "javascript:alert(1)" })
    )
  );
  await assertFails(
    aliceDb.collection("huecas").doc("h_http").set(
      validHuecaPayload(ALICE_UID, { googleMapsLink: "http://maps.google.com/?q=1,1" })
    )
  );
  await assertFails(
    aliceDb.collection("huecas").doc("h_evil").set(
      validHuecaPayload(ALICE_UID, { googleMapsLink: "https://phishing.example/maps" })
    )
  );
  await assertFails(
    aliceDb.collection("huecas").doc("h_bad_promo").set(
      validHuecaPayload(ALICE_UID, { promoCode: "BAD CODE!" })
    )
  );

  // Accept valid Google Maps HTTPS link & ChIJ Place ID
  await assertSucceeds(
    aliceDb.collection("huecas").doc("h_valid_link").set(
      validHuecaPayload(ALICE_UID, { googleMapsLink: "https://maps.app.goo.gl/AbCdEf12345" })
    )
  );
  await assertSucceeds(
    aliceDb.collection("huecas").doc("h_valid_place").set(
      validHuecaPayload(ALICE_UID, { googleMapsLink: "ChIJN1t_tDeuEmsRUsoyG83frY4" })
    )
  );
});
