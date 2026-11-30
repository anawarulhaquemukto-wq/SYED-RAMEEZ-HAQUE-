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
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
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

// 1. User Profile Tests
test("UserProfile: unauthenticated denied, owner create/update succeeds, cross-user & shadow fields fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const created = pastDate(10000);
  const validProfile = {
    userId: ALICE_UID,
    displayName: "Alice Student",
    gradeLevel: "Grade 11",
    subjects: ["Biology", "Calculus"],
    preferredStudyMode: "spaced_repetition",
    dailyGoalMinutes: 30,
    totalCardsReviewed: 0,
    totalQuizzesCompleted: 0,
    totalStudyMinutes: 0,
    streakDays: 1,
    createdAt: created,
    updatedAt: created,
  };

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile));

  // Owner create succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile));

  // Cross-user read/write fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Owner partial update succeeds including real-time streak tracking fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredStudyMode: "quiz_drill",
      totalCardsReviewed: 5,
      streakDays: 3,
      longestStreakDays: 3,
      lastStudyEpochDay: 20419,
      todayStudyMinutes: 15,
      recentStudyEpochDays: [20417, 20418, 20419],
      updatedAt: pastDate(500),
    })
  );

  // Invalid negative streakDays fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      streakDays: -1,
      updatedAt: pastDate(200),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );

  // Ghost field injection fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(100),
    })
  );
});

// 2. Decks & Cards Tests (No @DocumentId `id` field in payload)
test("Decks & Cards: owner CRUD succeeds, @DocumentId id injection & cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const deckPayload = {
    userId: ALICE_UID,
    title: "Cell Biology",
    subject: "Biology",
    description: "Organelles and mitosis",
    cardCount: 1,
    masteredCount: 0,
    lastAccuracyPercent: 0,
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").set(deckPayload)
  );

  // Reject extra `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_2").set({
      ...deckPayload,
      id: "deck_2",
    })
  );

  // Owner list subcollection succeeds (without existing() check)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").get()
  );

  // Cross-user list/get fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("decks").get()
  );

  // Card create under existing deck succeeds
  const cardPayload = {
    userId: ALICE_UID,
    deckId: "deck_1",
    front: "What is the powerhouse of the cell?",
    back: "Mitochondria",
    hint: "Produces ATP",
    masteryLevel: 0,
    reviewCount: 0,
    correctCount: 0,
    nextReviewAtMillis: Date.now(),
    createdAt: created,
    updatedAt: created,
  };
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").collection("cards").doc("card_1").set(cardPayload)
  );

  // Card partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").collection("cards").doc("card_1").update({
      masteryLevel: 2,
      reviewCount: 1,
      correctCount: 1,
      updatedAt: pastDate(500),
    })
  );

  // Atomic batch creation of deck + initial card + schedule succeeds (matches StudyRepository.createDeckWithCards)
  const batch = aliceDb.batch();
  const batchDeckRef = aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("deck_batch");
  const batchCardRef = batchDeckRef.collection("cards").doc("card_batch_1");
  batch.set(batchDeckRef, {
    ...deckPayload,
    title: "Atomic Batch Deck",
  });
  batch.set(batchCardRef, {
    ...cardPayload,
    deckId: "deck_batch",
  });
  await assertSucceeds(batch.commit());

  // Orphaned card under nonexistent deck fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("decks").doc("missing_deck").collection("cards").doc("card_x").set({
      ...cardPayload,
      deckId: "missing_deck",
    })
  );
});

// 3. QuizResults & TutorMessages Tests
test("QuizResults & TutorMessages: owner create & list succeed, updates & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quizResults").doc("qr_1").set({
      userId: ALICE_UID,
      subject: "Biology",
      topic: "Genetics",
      quizTitle: "Mendelian Genetics Drill",
      correctCount: 4,
      totalQuestions: 5,
      scorePercent: 80,
      durationSeconds: 120,
      weakTopics: ["Punnett Squares"],
      studyMode: "quiz",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid score (> totalQuestions) fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("quizResults").doc("qr_bad").set({
      userId: ALICE_UID,
      subject: "Biology",
      topic: "Genetics",
      quizTitle: "Invalid",
      correctCount: 6,
      totalQuestions: 5,
      scorePercent: 100,
      durationSeconds: 60,
      weakTopics: [],
      studyMode: "quiz",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user access fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("quizResults").get()
  );

  // TutorMessage create & list
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tutorMessages").doc("tm_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Explain mitosis vs meiosis based on my Biology progress.",
      subjectContext: "Biology",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tutorMessages").get()
  );
});

// 4. Collaborative Group Study Sessions Tests
test("StudySessions: create by 6-char code, join, filtered list, timer update, shared cards/messages, terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = pastDate(10000);

  const sessionCode = "BIO482";
  const sessionPayload = {
    hostId: ALICE_UID,
    hostName: "Alice",
    title: "AP Bio Review Sprint",
    subject: "Biology",
    joinCode: sessionCode,
    focusGoal: "Master photosynthesis & ATP cycle",
    status: "active",
    memberUids: [ALICE_UID],
    memberNames: ["Alice"],
    timerRunning: false,
    timerDurationMinutes: 25,
    timerStartedAtMillis: 0,
    sharedDeckTitle: "Cell Energy",
    createdAt: created,
    updatedAt: created,
  };

  // Host creates session
  await assertSucceeds(
    aliceDb.collection("studySessions").doc(sessionCode).set(sessionPayload)
  );

  // Filtered query matching rule succeeds; unfiltered list fails
  await assertSucceeds(
    aliceDb.collection("studySessions").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("studySessions").get());

  // Bob looks up session by 6-char room code and joins
  await assertSucceeds(bobDb.collection("studySessions").doc(sessionCode).get());
  await assertSucceeds(
    bobDb.collection("studySessions").doc(sessionCode).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: ["Alice", "Bob"],
      updatedAt: pastDate(3000),
    })
  );

  // Charlie (not a member) cannot update timer
  await assertFails(
    charlieDb.collection("studySessions").doc(sessionCode).update({
      timerRunning: true,
      updatedAt: pastDate(2000),
    })
  );

  // Bob (now a member) can start Pomodoro timer
  await assertSucceeds(
    bobDb.collection("studySessions").doc(sessionCode).update({
      timerRunning: true,
      timerStartedAtMillis: Date.now(),
      updatedAt: pastDate(1500),
    })
  );

  // Bob posts message and shared flashcard with denormalized memberUids
  await assertSucceeds(
    bobDb.collection("studySessions").doc(sessionCode).collection("messages").doc("msg_1").set({
      sessionId: sessionCode,
      senderId: BOB_UID,
      senderName: "Bob",
      text: "Let's review the Calvin cycle next!",
      kind: "chat",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(1200),
      updatedAt: pastDate(1200),
    })
  );
  await assertSucceeds(
    aliceDb.collection("studySessions").doc(sessionCode).collection("messages")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("studySessions").doc(sessionCode).collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("studySessions").doc(sessionCode).collection("messages")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Bob posts a shared study note and shared flashcard
  await assertSucceeds(
    bobDb.collection("studySessions").doc(sessionCode).collection("messages").doc("note_1").set({
      sessionId: sessionCode,
      senderId: BOB_UID,
      senderName: "Bob",
      text: "Key summary: Light reactions occur in thylakoids; Calvin cycle in stroma.",
      kind: "note",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(1100),
      updatedAt: pastDate(1100),
    })
  );

  await assertSucceeds(
    aliceDb.collection("studySessions").doc(sessionCode).collection("sharedCards").doc("sc_1").set({
      sessionId: sessionCode,
      authorId: ALICE_UID,
      authorName: "Alice",
      front: "Where does glycolysis occur?",
      back: "Cytoplasm",
      subject: "Biology",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Alice creates a collaborative quiz challenge; Bob answers; Charlie (non-member) is blocked
  await assertSucceeds(
    aliceDb.collection("studySessions").doc(sessionCode).collection("quizChallenges").doc("qc_1").set({
      sessionId: sessionCode,
      authorId: ALICE_UID,
      authorName: "Alice",
      subject: "Biology",
      topic: "Photosynthesis",
      question: "Where does the Calvin cycle take place?",
      options: ["Stroma", "Thylakoid lumen", "Cristae", "Cytoplasm"],
      correctIndex: 0,
      explanation: "The Calvin cycle fixes carbon in the chloroplast stroma.",
      difficulty: 2,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(900),
      updatedAt: pastDate(900),
    })
  );

  await assertSucceeds(
    bobDb.collection("studySessions").doc(sessionCode).collection("quizResponses").doc("qc_1_bob").set({
      sessionId: sessionCode,
      challengeId: "qc_1",
      responderId: BOB_UID,
      responderName: "Bob",
      selectedIndex: 0,
      isCorrect: true,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(800),
      updatedAt: pastDate(800),
    })
  );

  // Spoofed responderId or non-member response fails
  await assertFails(
    charlieDb.collection("studySessions").doc(sessionCode).collection("quizResponses").doc("qc_1_charlie").set({
      sessionId: sessionCode,
      challengeId: "qc_1",
      responderId: CHARLIE_UID,
      responderName: "Charlie",
      selectedIndex: 0,
      isCorrect: true,
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: pastDate(700),
      updatedAt: pastDate(700),
    })
  );
  await assertFails(
    bobDb.collection("studySessions").doc(sessionCode).collection("quizResponses").doc("qc_1_spoof").set({
      sessionId: sessionCode,
      challengeId: "qc_1",
      responderId: ALICE_UID,
      responderName: "Alice",
      selectedIndex: 2,
      isCorrect: false,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(700),
      updatedAt: pastDate(700),
    })
  );

  // Host completes session -> terminal lock prevents further updates
  await assertSucceeds(
    aliceDb.collection("studySessions").doc(sessionCode).update({
      status: "completed",
      timerRunning: false,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("studySessions").doc(sessionCode).update({
      timerRunning: true,
      updatedAt: pastDate(100),
    })
  );
});

// 5. Adaptive Quiz Question Bank Tests
test("QuizBankQuestion: owner create/list/attempt update succeed; invalid bounds & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const validQuestion = {
    userId: ALICE_UID,
    subject: "Biology",
    topic: "Cellular Respiration",
    subtopic: "Glycolysis",
    question: "Where in the cell does glycolysis take place?",
    options: ["Cytoplasm", "Mitochondrial matrix", "Nucleus", "Golgi apparatus"],
    correctIndex: 0,
    explanation: "Glycolysis occurs in the cytoplasm without requiring oxygen.",
    difficulty: 2,
    timesAnswered: 0,
    timesCorrect: 0,
    streak: 0,
    lastAnsweredAtMillis: 0,
    createdAt: created,
    updatedAt: created,
  };

  // Owner create & list succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("questionBank").doc("qb_1").set(validQuestion)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("questionBank").get()
  );

  // Partial update on answer evaluation succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("questionBank").doc("qb_1").update({
      timesAnswered: 1,
      timesCorrect: 1,
      streak: 1,
      lastAnsweredAtMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Invalid correctIndex or difficulty fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("questionBank").doc("qb_bad_idx").set({
      ...validQuestion,
      correctIndex: 4,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("questionBank").doc("qb_bad_diff").set({
      ...validQuestion,
      difficulty: 5,
    })
  );

  // Cross-user read/write fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("questionBank").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("questionBank").doc("qb_1").update({
      timesAnswered: 99,
      updatedAt: pastDate(100),
    })
  );
});

// 6. Per-Subject Streak Tracking Tests
test("SubjectStreak: owner create/update/list succeed; cross-user & negative values fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const validSubjectStreak = {
    userId: ALICE_UID,
    subject: "Mathematics",
    streakDays: 2,
    longestStreakDays: 2,
    lastStudyEpochDay: 20419,
    todayStudyMinutes: 10,
    totalStudyMinutes: 35,
    recentStudyEpochDays: [20418, 20419],
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjectStreaks").doc("mathematics").set(validSubjectStreak)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjectStreaks").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjectStreaks").doc("mathematics").update({
      streakDays: 3,
      longestStreakDays: 3,
      todayStudyMinutes: 15,
      totalStudyMinutes: 40,
      updatedAt: pastDate(500),
    })
  );

  // Negative streak denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjectStreaks").doc("mathematics").update({
      streakDays: -1,
      updatedAt: pastDate(200),
    })
  );

  // Cross-user read/write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("subjectStreaks").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("subjectStreaks").doc("mathematics").set(validSubjectStreak)
  );
});

// 7. Spaced-Repetition ReviewSchedule Collection Tests
test("ReviewSchedule: owner create/list/SM-2 update succeed; invalid bounds & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);
  const nowMs = Date.now();

  const validSchedule = {
    userId: ALICE_UID,
    deckId: "deck_bio_1",
    cardId: "card_1",
    subject: "Biology",
    deckTitle: "Cell Structure",
    easeFactor: 2.5,
    intervalDays: 0,
    intervalMinutes: 1,
    repetitions: 0,
    lapses: 0,
    lastQuality: 2,
    averagePerformance: 0.0,
    totalReviews: 0,
    lastReviewedAtMillis: 0,
    nextReviewAtMillis: nowMs,
    createdAt: created,
    updatedAt: created,
  };

  // Owner create & list succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").doc("card_1").set(validSchedule)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").get()
  );

  // Partial SM-2 review update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").doc("card_1").update({
      easeFactor: 2.6,
      intervalDays: 4,
      intervalMinutes: 5760,
      repetitions: 1,
      lapses: 0,
      lastQuality: 3,
      averagePerformance: 1.0,
      totalReviews: 1,
      lastReviewedAtMillis: nowMs,
      nextReviewAtMillis: nowMs + 4 * 86400000,
      updatedAt: pastDate(500),
    })
  );

  // Invalid easeFactor, quality, averagePerformance, or mismatched cardId fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").doc("card_bad_ef").set({
      ...validSchedule,
      cardId: "card_bad_ef",
      easeFactor: 0.9,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").doc("card_bad_q").set({
      ...validSchedule,
      cardId: "card_bad_q",
      lastQuality: 5,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").doc("card_bad_perf").set({
      ...validSchedule,
      cardId: "card_bad_perf",
      averagePerformance: 1.5,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").doc("card_mismatch").set({
      ...validSchedule,
      cardId: "different_id",
    })
  );

  // Cross-user read/write fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("reviewSchedules").doc("card_1").update({
      repetitions: 99,
      updatedAt: pastDate(100),
    })
  );
});

