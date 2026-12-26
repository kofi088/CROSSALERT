const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const PED_UID = "pedestrian_001";
const RIDER_UID = "rider_001";
const OTHER_PED_UID = "pedestrian_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

async function seedUsers() {
  const now = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PED_UID).set({
      uid: PED_UID,
      displayName: "Asha Pedestrian",
      email: "asha@example.com",
      role: "pedestrian",
      createdAt: now,
    });
    await db.collection("users").doc(OTHER_PED_UID).set({
      uid: OTHER_PED_UID,
      displayName: "Ravi Pedestrian",
      email: "ravi@example.com",
      role: "pedestrian",
      createdAt: now,
    });
    await db.collection("users").doc(RIDER_UID).set({
      uid: RIDER_UID,
      displayName: "Vikram Rider",
      email: "vikram@example.com",
      role: "rider",
      createdAt: now,
    });
  });
}

function waitForSnapshot(query, predicate, timeoutMs = 5000) {
  return new Promise((resolve, reject) => {
    let settled = false;
    const timer = setTimeout(() => {
      if (!settled) {
        settled = true;
        unsub();
        reject(new Error(`Timed out waiting for snapshot condition after ${timeoutMs}ms`));
      }
    }, timeoutMs);

    const unsub = query.onSnapshot(
      (snapshot) => {
        if (settled) return;
        try {
          if (predicate(snapshot)) {
            settled = true;
            clearTimeout(timer);
            unsub();
            resolve(snapshot);
          }
        } catch (err) {
          settled = true;
          clearTimeout(timer);
          unsub();
          reject(err);
        }
      },
      (err) => {
        if (!settled) {
          settled = true;
          clearTimeout(timer);
          unsub();
          reject(err);
        }
      }
    );
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(PED_UID).get());
  await assertFails(unauthDb.collection("crossingRequests").get());
  await assertFails(unauthDb.collection("alertEvents").get());
  await assertFails(
    unauthDb.collection("crossingRequests").doc("req_unauth").set({
      pedestrianUid: PED_UID,
      latitude: 12.99,
      longitude: 80.23,
      geohash: "tf34f8x",
      statusGeohash: "active_tf34f8x",
      accuracyMetres: 12.0,
      status: "active",
      createdAt: new Date(Date.now() - 1000),
      expiresAt: new Date(Date.now() + 90000),
    })
  );
});

test("User profile: owner create, immutable role on update, no cross-user read or list", async () => {
  const now = new Date(Date.now() - 1000);
  const pedDb = testEnv.authenticatedContext(PED_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();

  await assertSucceeds(
    pedDb.collection("users").doc(PED_UID).set({
      uid: PED_UID,
      displayName: "Kofi Anand",
      email: "kofi@example.com",
      role: "pedestrian",
      createdAt: now,
    })
  );

  // Valid name update
  await assertSucceeds(
    pedDb.collection("users").doc(PED_UID).update({
      displayName: "Kofi Anand N",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Role escalation must be rejected
  await assertFails(
    pedDb.collection("users").doc(PED_UID).update({
      role: "rider",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & listing users must be rejected
  await assertFails(riderDb.collection("users").doc(PED_UID).get());
  await assertFails(pedDb.collection("users").get());
});

test("Crossing requests: pedestrian create/cancel, statusGeohash validation, rider single-field query", async () => {
  await seedUsers();
  const pedDb = testEnv.authenticatedContext(PED_UID).firestore();
  const otherPedDb = testEnv.authenticatedContext(OTHER_PED_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const expires = new Date(Date.now() + 88000);

  // Rider cannot create a crossing request
  await assertFails(
    riderDb.collection("crossingRequests").doc("req_by_rider").set({
      pedestrianUid: RIDER_UID,
      latitude: 12.9915,
      longitude: 80.2337,
      geohash: "tf34f8x",
      statusGeohash: "active_tf34f8x",
      accuracyMetres: 15.0,
      status: "active",
      createdAt: now,
      expiresAt: expires,
    })
  );

  // Mismatched statusGeohash rejected on create
  await assertFails(
    pedDb.collection("crossingRequests").doc("req_bad_status_geohash").set({
      pedestrianUid: PED_UID,
      latitude: 12.9915,
      longitude: 80.2337,
      geohash: "tf34f8x",
      statusGeohash: "cancelled_tf34f8x",
      accuracyMetres: 10.0,
      status: "active",
      createdAt: now,
      expiresAt: expires,
    })
  );

  // Pedestrian cannot create with invalid accuracy > 50m or invalid coordinates
  await assertFails(
    pedDb.collection("crossingRequests").doc("req_bad_acc").set({
      pedestrianUid: PED_UID,
      latitude: 12.9915,
      longitude: 80.2337,
      geohash: "tf34f8x",
      statusGeohash: "active_tf34f8x",
      accuracyMetres: 75.0,
      status: "active",
      createdAt: now,
      expiresAt: expires,
    })
  );
  await assertFails(
    pedDb.collection("crossingRequests").doc("req_bad_lat").set({
      pedestrianUid: PED_UID,
      latitude: 120.0,
      longitude: 80.2337,
      geohash: "tf34f8x",
      statusGeohash: "active_tf34f8x",
      accuracyMetres: 10.0,
      status: "active",
      createdAt: now,
      expiresAt: expires,
    })
  );

  // Valid pedestrian create (no @DocumentId `requestId` field in payload)
  await assertSucceeds(
    pedDb.collection("crossingRequests").doc("req_valid").set({
      pedestrianUid: PED_UID,
      latitude: 12.9915,
      longitude: 80.2337,
      geohash: "tf34f8x",
      statusGeohash: "active_tf34f8x",
      accuracyMetres: 12.5,
      status: "active",
      createdAt: now,
      expiresAt: expires,
    })
  );

  // Shadow update / extra field rejected on create
  await assertFails(
    pedDb.collection("crossingRequests").doc("req_shadow").set({
      pedestrianUid: PED_UID,
      latitude: 12.9915,
      longitude: 80.2337,
      geohash: "tf34f8x",
      statusGeohash: "active_tf34f8x",
      accuracyMetres: 12.5,
      status: "active",
      createdAt: now,
      expiresAt: expires,
      requestId: "req_shadow",
    })
  );

  // Rider single-field statusGeohash range query using where >= / <= (exact Kotlin query)
  await assertSucceeds(
    riderDb
      .collection("crossingRequests")
      .where("statusGeohash", ">=", "active_tf34f8")
      .where("statusGeohash", "<=", "active_tf34f8~")
      .get()
  );

  // Pedestrian-role account running the rider statusGeohash query must fail
  await assertFails(
    otherPedDb
      .collection("crossingRequests")
      .where("statusGeohash", ">=", "active_tf34f8")
      .where("statusGeohash", "<=", "active_tf34f8~")
      .get()
  );

  // Unfiltered query by rider must fail
  await assertFails(riderDb.collection("crossingRequests").get());

  // Rider querying cancelled prefix must fail
  await assertFails(
    riderDb
      .collection("crossingRequests")
      .where("statusGeohash", ">=", "cancelled_tf34f8")
      .where("statusGeohash", "<=", "cancelled_tf34f8~")
      .get()
  );

  // Another pedestrian cannot read or cancel someone else's request
  await assertFails(otherPedDb.collection("crossingRequests").doc("req_valid").get());
  await assertFails(
    otherPedDb.collection("crossingRequests").doc("req_valid").update({
      status: "cancelled",
      statusGeohash: "cancelled_tf34f8x",
      cancelledAt: new Date(Date.now() - 500),
    })
  );

  // Cancel without updating statusGeohash must fail
  await assertFails(
    pedDb.collection("crossingRequests").doc("req_valid").update({
      status: "cancelled",
      cancelledAt: new Date(Date.now() - 500),
    })
  );

  // Cancel changing geohash must fail
  await assertFails(
    pedDb.collection("crossingRequests").doc("req_valid").update({
      status: "cancelled",
      statusGeohash: "cancelled_tf34f9x",
      geohash: "tf34f9x",
      cancelledAt: new Date(Date.now() - 500),
    })
  );

  // Owning pedestrian queries own requests and cancels cleanly
  await assertSucceeds(
    pedDb.collection("crossingRequests").where("pedestrianUid", "==", PED_UID).get()
  );
  await assertSucceeds(
    pedDb.collection("crossingRequests").doc("req_valid").update({
      status: "cancelled",
      statusGeohash: "cancelled_tf34f8x",
      cancelledAt: new Date(Date.now() - 500),
    })
  );

  // Cancelled is terminal; cannot reactivate
  await assertFails(
    pedDb.collection("crossingRequests").doc("req_valid").update({
      status: "active",
      statusGeohash: "active_tf34f8x",
    })
  );
});

test("Alert events: rider creates own event for valid request, flags falseAlert, no cross-user tampering", async () => {
  await seedUsers();
  const pedDb = testEnv.authenticatedContext(PED_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const otherPedDb = testEnv.authenticatedContext(OTHER_PED_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    pedDb.collection("crossingRequests").doc("req_alert").set({
      pedestrianUid: PED_UID,
      latitude: 12.9915,
      longitude: 80.2337,
      geohash: "tf34f8x",
      statusGeohash: "active_tf34f8x",
      accuracyMetres: 10.0,
      status: "active",
      createdAt: created,
      expiresAt: new Date(Date.now() + 85000),
    })
  );

  // Pedestrian cannot create an alert event
  await assertFails(
    pedDb.collection("alertEvents").doc("evt_bad").set({
      requestId: "req_alert",
      riderUid: PED_UID,
      pedestrianUid: PED_UID,
      receivedAt: new Date(Date.now() - 1000),
      approximateDistanceMetres: 45.0,
      headingAvailable: false,
      alertType: "voice_visual",
    })
  );

  // Rider creates alert event with mismatched pedestrianUid -> must fail
  await assertFails(
    riderDb.collection("alertEvents").doc("evt_mismatch").set({
      requestId: "req_alert",
      riderUid: RIDER_UID,
      pedestrianUid: OTHER_PED_UID,
      receivedAt: new Date(Date.now() - 1000),
      approximateDistanceMetres: 45.0,
      headingAvailable: false,
      alertType: "voice_visual",
    })
  );

  // Valid rider alert event creation
  await assertSucceeds(
    riderDb.collection("alertEvents").doc("evt_ok").set({
      requestId: "req_alert",
      riderUid: RIDER_UID,
      pedestrianUid: PED_UID,
      receivedAt: new Date(Date.now() - 1000),
      requestCreatedAt: created,
      approximateDistanceMetres: 42.5,
      gpsAccuracyMetres: 14.0,
      headingAvailable: true,
      alertType: "full",
      falseAlert: false,
    })
  );

  // Rider can toggle falseAlert only
  await assertSucceeds(
    riderDb.collection("alertEvents").doc("evt_ok").update({
      falseAlert: true,
    })
  );

  // Rider cannot tamper with approximateDistanceMetres
  await assertFails(
    riderDb.collection("alertEvents").doc("evt_ok").update({
      approximateDistanceMetres: 10.0,
    })
  );

  // Owning rider and owning pedestrian can query; unrelated pedestrian cannot
  await assertSucceeds(
    riderDb.collection("alertEvents").where("riderUid", "==", RIDER_UID).get()
  );
  await assertSucceeds(
    pedDb.collection("alertEvents").where("pedestrianUid", "==", PED_UID).get()
  );
  await assertFails(otherPedDb.collection("alertEvents").doc("evt_ok").get());
  await assertFails(
    pedDb.collection("alertEvents").doc("evt_ok").update({ falseAlert: false })
  );
});

test("Real-time two-account snapshot flow: pedestrian creates -> rider receives -> rider acks -> pedestrian receives -> cancel removes", async () => {
  await seedUsers();
  const pedDb = testEnv.authenticatedContext(PED_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();

  const riderQuery = riderDb
    .collection("crossingRequests")
    .where("statusGeohash", ">=", "active_tf34f8")
    .where("statusGeohash", "<=", "active_tf34f8~");

  const pedAckQuery = pedDb
    .collection("alertEvents")
    .where("pedestrianUid", "==", PED_UID);

  // Track real-time events on both sides simultaneously
  const riderSnapshots = [];
  const pedAckSnapshots = [];
  let riderError = null;
  let pedAckError = null;

  const unsubRider = riderQuery.onSnapshot(
    (snap) => riderSnapshots.push(snap),
    (err) => {
      riderError = err;
    }
  );
  const unsubPedAck = pedAckQuery.onSnapshot(
    (snap) => pedAckSnapshots.push(snap),
    (err) => {
      pedAckError = err;
    }
  );

  try {
    // 1. Wait for initial empty snapshot on rider listener
    await waitForSnapshot(riderQuery, (s) => s.docs.length === 0);

    // 2. Pedestrian writes a real crossing request (exact Kotlin payload)
    const createdAt = new Date(Date.now() - 1000);
    const expiresAt = new Date(Date.now() + 89000);
    await assertSucceeds(
      pedDb.collection("crossingRequests").doc("req_live_01").set({
        pedestrianUid: PED_UID,
        latitude: 12.99152,
        longitude: 80.23371,
        geohash: "tf34f8x",
        statusGeohash: "active_tf34f8x",
        accuracyMetres: 8.5,
        status: "active",
        createdAt,
        expiresAt,
      })
    );

    // 3. Verify rider's live onSnapshot listener receives the document
    const arrivalStart = Date.now();
    while (
      !riderError &&
      Date.now() - arrivalStart < 5000 &&
      !riderSnapshots.some((s) => s.docs.some((d) => d.id === "req_live_01"))
    ) {
      await new Promise((r) => setTimeout(r, 25));
    }
    assert.equal(riderError, null, `Rider listener errored: ${riderError}`);
    const deliveredSnap = riderSnapshots.find((s) =>
      s.docs.some((d) => d.id === "req_live_01")
    );
    assert.ok(deliveredSnap, "Rider onSnapshot did not receive pedestrian request");
    const deliveredData = deliveredSnap.docs.find((d) => d.id === "req_live_01").data();
    assert.equal(deliveredData.pedestrianUid, PED_UID);
    assert.equal(deliveredData.latitude, 12.99152);
    assert.equal(deliveredData.longitude, 80.23371);
    assert.equal(deliveredData.geohash, "tf34f8x");
    assert.equal(deliveredData.statusGeohash, "active_tf34f8x");
    assert.equal(deliveredData.accuracyMetres, 8.5);

    // 4. Rider writes a real alertEvents acknowledgement
    await assertSucceeds(
      riderDb.collection("alertEvents").doc("evt_live_01").set({
        requestId: "req_live_01",
        riderUid: RIDER_UID,
        pedestrianUid: PED_UID,
        receivedAt: new Date(Date.now() - 500),
        requestCreatedAt: createdAt,
        approximateDistanceMetres: 38.2,
        gpsAccuracyMetres: 9.0,
        headingAvailable: true,
        alertType: "full",
        falseAlert: false,
      })
    );

    // 5. Verify pedestrian's live onSnapshot listener receives the acknowledgement
    const ackStart = Date.now();
    while (
      !pedAckError &&
      Date.now() - ackStart < 5000 &&
      !pedAckSnapshots.some((s) => s.docs.some((d) => d.id === "evt_live_01"))
    ) {
      await new Promise((r) => setTimeout(r, 25));
    }
    assert.equal(pedAckError, null, `Pedestrian ack listener errored: ${pedAckError}`);
    const ackSnap = pedAckSnapshots.find((s) =>
      s.docs.some((d) => d.id === "evt_live_01")
    );
    assert.ok(ackSnap, "Pedestrian onSnapshot did not receive rider acknowledgement");
    const ackData = ackSnap.docs.find((d) => d.id === "evt_live_01").data();
    assert.equal(ackData.riderUid, RIDER_UID);
    assert.equal(ackData.requestId, "req_live_01");
    assert.equal(ackData.approximateDistanceMetres, 38.2);

    // 6. Pedestrian cancels the request
    await assertSucceeds(
      pedDb.collection("crossingRequests").doc("req_live_01").update({
        status: "cancelled",
        statusGeohash: "cancelled_tf34f8x",
        cancelledAt: new Date(Date.now() - 200),
      })
    );

    // 7. Verify rider's live onSnapshot drops the cancelled document
    const cancelStart = Date.now();
    while (
      !riderError &&
      Date.now() - cancelStart < 5000 &&
      riderSnapshots[riderSnapshots.length - 1]?.docs.some(
        (d) => d.id === "req_live_01"
      )
    ) {
      await new Promise((r) => setTimeout(r, 25));
    }
    assert.equal(riderError, null, `Rider listener errored on cancel: ${riderError}`);
    const finalDocs = riderSnapshots[riderSnapshots.length - 1].docs;
    assert.equal(
      finalDocs.some((d) => d.id === "req_live_01"),
      false,
      "Cancelled request should be removed from rider onSnapshot"
    );
  } finally {
    unsubRider();
    unsubPedAck();
  }
});
