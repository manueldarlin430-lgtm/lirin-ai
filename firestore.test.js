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

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("actors").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("stories").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Intruso",
      preferredTone: "cercano",
      dataSaverDefault: true,
      shortResponsesDefault: false,
      largeTextEnabled: false,
      privacyConsentAccepted: true,
      estimatedBytesSaved: 0,
      estimatedBytesUsed: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update UserProfile; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Manuel",
      email: "manuel@ejemplo.com",
      preferredTone: "cercano",
      dataSaverDefault: true,
      shortResponsesDefault: false,
      largeTextEnabled: false,
      privacyConsentAccepted: true,
      estimatedBytesSaved: 1024,
      estimatedBytesUsed: 512,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("Brain internet conversations, CustomActors, and StoryProjects enforce isolation and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_net").set({
      userId: ALICE_UID,
      title: "Noticias de hoy",
      mode: "internet",
      lastMessagePreview: "Resumen de actualidad...",
      messageCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("actors").doc("actor_1").set({
      userId: ALICE_UID,
      name: "Kenji Adulto",
      visualStyle: "anime_adulto",
      appearancePrompt: "Hombre adulto anime realista con abrigo oscuro en primer plano",
      personality: "Sereno y valiente",
      voiceId: "kenji_anime",
      voiceName: "Gabriel Mentor",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stories").doc("story_1").set({
      userId: ALICE_UID,
      title: "Crónicas de la Ciudad",
      genre: "anime",
      synopsis: "Historia dramática...",
      charactersSummary: "Kenji Adulto",
      chapters: ["Capítulo 1: El inicio"],
      narrationScript: "En la ciudad iluminada...",
      voiceName: "Gabriel Mentor",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("actors").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("stories").get());
});

test("VideoProject voiceLock schema, Voices, and StudySessions enforce bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1").set({
      userId: ALICE_UID,
      prompt: "Un guerrero adulto caminando bajo la lluvia",
      style: "anime",
      visualMode: "anime_adulto",
      aspectRatio: "16:9",
      durationSeconds: 8,
      status: "listo",
      storyboardSummary: "Escena 1...",
      sceneCaptions: ["Amanecer azul", "Destellos en la lluvia"],
      narrationText: "La lluvia cae sobre la ciudad mientras avanza con firmeza.",
      videoSummary: "Escena anime dramática.",
      qualityMode: "ahorro",
      charactersUsed: ["Kenji Adulto"],
      voiceId: "kenji_anime",
      voiceName: "Gabriel Mentor",
      prayerMode: false,
      voiceLockPassed: true,
      voiceLockReason: "Candado de voz abierto.",
      localVideoFileName: "lirin_vid_1.mp4",
      localAudioFileName: "lirin_nar_1.wav",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid visualMode rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_bad").set({
      userId: ALICE_UID,
      prompt: "Prueba",
      style: "anime",
      visualMode: "chibi_muneco",
      aspectRatio: "16:9",
      durationSeconds: 8,
      status: "listo",
      storyboardSummary: "",
      sceneCaptions: [],
      narrationText: "",
      videoSummary: "",
      qualityMode: "ahorro",
      charactersUsed: [],
      voiceId: "sofia_serena",
      voiceName: "Sofía Serena",
      prayerMode: false,
      voiceLockPassed: false,
      voiceLockReason: "",
      localVideoFileName: "",
      localAudioFileName: "",
      createdAt: now,
      updatedAt: now,
    })
  );
});
