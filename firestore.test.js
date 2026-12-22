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
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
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

test("Owner can create and partially update UserProfile; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alicia",
      email: "alicia@ejemplo.com",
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

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alicia Pro",
      largeTextEnabled: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Cross-user read/write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hackeado",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Brain conversations and messages enforce owner isolation and schema parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "Física cuántica",
      mode: "profundo",
      lastMessagePreview: "¿Qué es el entrelazamiento?",
      messageCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1")
      .collection("messages").doc("msg_1").set({
        userId: ALICE_UID,
        role: "user",
        text: "¿Qué es el entrelazamiento cuántico?",
        modelUsed: "gemini-4-carbon",
        thinkingMode: true,
        syncedFromDraft: false,
        createdAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );

  // Reject @DocumentId "id" ghost key
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_2").set({
      id: "conv_2",
      userId: ALICE_UID,
      title: "Con ID prohibido",
      mode: "general",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Videos, Voices, and StudySessions enforce bounds and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1").set({
      userId: ALICE_UID,
      prompt: "Un bosque bioluminiscente al amanecer",
      style: "cinematografico",
      aspectRatio: "16:9",
      durationSeconds: 8,
      status: "listo",
      storyboardSummary: "Escena 1: luz suave...",
      sceneCaptions: ["Amanecer azul", "Destellos en hojas"],
      videoSummary: "Video corto contemplativo.",
      qualityMode: "ahorro",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid aspectRatio rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_bad").set({
      userId: ALICE_UID,
      prompt: "Prueba",
      style: "cinematografico",
      aspectRatio: "4:3",
      durationSeconds: 8,
      status: "listo",
      storyboardSummary: "",
      sceneCaptions: [],
      videoSummary: "",
      qualityMode: "ahorro",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("voices").doc("voice_1").set({
      userId: ALICE_UID,
      title: "Resumen de historia",
      transcript: "Hola, aquí tienes tu resumen.",
      voiceProfile: "Clara (Cálida)",
      kind: "tts",
      speechRate: 1.0,
      speechPitch: 1.0,
      localFileName: "lirin_tts_1.wav",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("studySessions").doc("study_1").set({
      userId: ALICE_UID,
      topic: "Fotosíntesis",
      level: "intermedio",
      summary: "Proceso mediante el cual las plantas...",
      stepByStepGuide: "Paso 1: Fase luminosa...",
      flashcards: [{ front: "Clorofila", back: "Pigmento verde" }],
      quizQuestions: [{
        question: "¿Dónde ocurre?",
        options: ["Cloroplasto", "Núcleo"],
        correctIndex: 0,
        explanation: "Ocurre en los cloroplastos.",
        selectedIndex: -1,
      }],
      studyPlanTasks: [{ title: "Repasar fase oscura", completed: false }],
      completedQuizzes: 1,
      bestScorePercent: 100,
      createdAt: now,
      updatedAt: now,
    })
  );
});
