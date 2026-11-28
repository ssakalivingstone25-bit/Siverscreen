const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-silversc-8566dd91-e682-4a7a-ba16-998630160504";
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

function dbFor(uid) {
  return uid
    ? testEnv.authenticatedContext(uid).firestore(DATABASE_ID)
    : testEnv.unauthenticatedContext().firestore(DATABASE_ID);
}

test("Unauthenticated user: cannot read or write watchlist, followedVjs, or preferences", async () => {
  const unauthDb = dbFor(null);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("550").set({
      userId: ALICE_UID,
      movieId: 550,
      title: "Fight Club",
      posterPath: "/poster.jpg",
      backdropPath: "/backdrop.jpg",
      overview: "An insomniac office worker...",
      releaseYear: "1999",
      voteAverage: 8.4,
      genreIds: [18, 53],
      status: "want_to_watch",
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("followedVjs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("taste_profile").get());
});

test("Authenticated owner: valid Kotlin watchlist create, partial update, and delete succeed", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const created = new Date(Date.now() - 10000);
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("550");

  await assertSucceeds(
    docRef.set({
      userId: ALICE_UID,
      movieId: 550,
      title: "Fight Club",
      posterPath: "/poster.jpg",
      backdropPath: "/backdrop.jpg",
      overview: "An insomniac office worker forms an underground club.",
      releaseYear: "1999",
      voteAverage: 8.4,
      genreIds: [18, 53],
      status: "want_to_watch",
      vjId: "vj_junior",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List empty or populated subcollection succeeds for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get());

  // Partial update of status & userRating succeeds while preserving createdAt
  await assertSucceeds(
    docRef.update({
      status: "watched",
      userRating: 9.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field ("Shadow Update Test")
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("603").set({
      id: "603",
      userId: ALICE_UID,
      movieId: 603,
      title: "The Matrix",
      posterPath: "/m.jpg",
      backdropPath: "/mb.jpg",
      overview: "Neo wakes up.",
      releaseYear: "1999",
      voteAverage: 8.7,
      genreIds: [28, 878],
      status: "want_to_watch",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid status enum
  await assertFails(
    docRef.update({
      status: "invalid_status",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete succeeds for owner
  await assertSucceeds(docRef.delete());
});

test("Cross-user isolation: Alice cannot read or write Bob's watchlist, followedVjs, or preferences", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore(DATABASE_ID);
    const ts = new Date(Date.now() - 10000);
    await adminDb.collection("users").doc(BOB_UID).collection("watchlist").doc("550").set({
      userId: BOB_UID,
      movieId: 550,
      title: "Fight Club",
      posterPath: "/p.jpg",
      backdropPath: "/b.jpg",
      overview: "Overview",
      releaseYear: "1999",
      voteAverage: 8.4,
      genreIds: [18],
      status: "want_to_watch",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("users").doc(BOB_UID).collection("followedVjs").doc("vj_junior").set({
      userId: BOB_UID,
      vjId: "vj_junior",
      vjName: "VJ Junior",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = dbFor(ALICE_UID);
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("watchlist").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("watchlist").doc("550").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("watchlist").doc("550").delete());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("followedVjs").doc("vj_junior").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("preferences").doc("taste_profile").set({
      userId: BOB_UID,
      selectedMood: "ADRENALINE",
      preferredGenreIds: [28],
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: followedVjs & taste_profile CRUD and validation bounds", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("followedVjs").doc("vj_maya").set({
      userId: ALICE_UID,
      vjId: "vj_maya",
      vjName: "VJ Maya",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mismatched vjId vs document path fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("followedVjs").doc("vj_maya").set({
      userId: ALICE_UID,
      vjId: "vj_junior",
      vjName: "VJ Junior",
      createdAt: created,
      updatedAt: created,
    })
  );

  const prefRef = aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("taste_profile");
  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      selectedMood: "MIND_BENDER",
      preferredGenreIds: [878, 9648],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    prefRef.update({
      selectedMood: "ADRENALINE",
      preferredGenreIds: [28, 53],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    prefRef.update({
      selectedMood: "CHILL_NIGHT",
      preferredGenreIds: [35],
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("PublishedMovies: curator admin can publish/update/delete; regular & spoofed users blocked from writes and drafts", async () => {
  const OWNER_UID = "owner_curator";
  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, {
      email: "ssakalivingstone25@gmail.com",
      email_verified: true,
    })
    .firestore(DATABASE_ID);

  const spoofedDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: "ssakalivingstone25@gmail.com",
      email_verified: false,
    })
    .firestore(DATABASE_ID);

  const aliceDb = dbFor(ALICE_UID);
  const ts = new Date(Date.now() - 10000);

  const validMovie = {
    publisherId: OWNER_UID,
    title: "Neon Horizon",
    overview: "A late-night cyberpunk feature film.",
    streamUrl: "https://cdn.example.com/films/neon-horizon.m3u8",
    posterUrl: "https://image.tmdb.org/t/p/w500/poster.jpg",
    backdropUrl: "https://image.tmdb.org/t/p/w780/backdrop.jpg",
    releaseYear: "2026",
    runtimeMinutes: 112,
    genreIds: [878, 53],
    vjName: "VJ Nova",
    vjNote: "Watch with headphones for the synth score.",
    tmdbId: 0,
    isPublished: true,
    createdAt: ts,
    updatedAt: ts,
  };

  // Spoofed unverified email cannot create
  await assertFails(
    spoofedDb.collection("publishedMovies").doc("neon_1").set({ ...validMovie, publisherId: "spoof_uid" })
  );

  // Regular user cannot create
  await assertFails(
    aliceDb.collection("publishedMovies").doc("neon_1").set({ ...validMovie, publisherId: ALICE_UID })
  );

  // Non-HTTPS streamUrl rejected even for owner
  await assertFails(
    ownerDb.collection("publishedMovies").doc("neon_bad").set({
      ...validMovie,
      streamUrl: "http://insecure.example.com/movie.mp4",
    })
  );

  // Owner creates live published movie and a hidden draft
  await assertSucceeds(ownerDb.collection("publishedMovies").doc("neon_1").set(validMovie));
  await assertSucceeds(
    ownerDb.collection("publishedMovies").doc("draft_1").set({
      ...validMovie,
      title: "Secret Draft",
      isPublished: false,
    })
  );

  // Unauthenticated visitor CAN query live published movies and get a live doc
  const unauthDb = dbFor(null);
  await assertSucceeds(
    unauthDb.collection("publishedMovies").where("isPublished", "==", true).get()
  );
  await assertSucceeds(unauthDb.collection("publishedMovies").doc("neon_1").get());

  // Unauthenticated visitor CANNOT run unfiltered list, read drafts, or write/delete movies
  await assertFails(unauthDb.collection("publishedMovies").get());
  await assertFails(unauthDb.collection("publishedMovies").doc("draft_1").get());
  await assertFails(
    unauthDb.collection("publishedMovies").doc("neon_unauth").set({ ...validMovie, publisherId: "anon" })
  );

  // Regular signed-in user CAN query published movies with whereEqualTo("isPublished", true)
  await assertSucceeds(
    aliceDb.collection("publishedMovies").where("isPublished", "==", true).get()
  );

  // Regular signed-in user CANNOT run unfiltered list (would expose draft_1) or read draft_1 directly
  await assertFails(aliceDb.collection("publishedMovies").get());
  await assertFails(aliceDb.collection("publishedMovies").doc("draft_1").get());

  // Regular user cannot update or delete live movie
  await assertFails(
    aliceDb.collection("publishedMovies").doc("neon_1").update({
      title: "Hacked Title",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("publishedMovies").doc("neon_1").delete());

  // Owner updates and deletes cleanly
  await assertSucceeds(
    ownerDb.collection("publishedMovies").doc("neon_1").update({
      title: "Neon Horizon: Director's Cut",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(ownerDb.collection("publishedMovies").doc("draft_1").delete());
});

test("MovieRatings: public read with isPublic filter, owner create/update/delete, validation & orphan guards", async () => {
  const OWNER_UID = "owner_curator";
  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, {
      email: "ssakalivingstone25@gmail.com",
      email_verified: true,
    })
    .firestore(DATABASE_ID);

  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);
  const unauthDb = dbFor(null);
  const ts = new Date(Date.now() - 10000);

  await assertSucceeds(
    ownerDb.collection("publishedMovies").doc("neon_1").set({
      publisherId: OWNER_UID,
      title: "Neon Horizon",
      overview: "Feature",
      streamUrl: "https://cdn.example.com/neon.mp4",
      posterUrl: "",
      backdropUrl: "",
      releaseYear: "2026",
      runtimeMinutes: 100,
      genreIds: [878],
      vjName: "VJ Nova",
      vjNote: "",
      tmdbId: 0,
      isPublished: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Visitors & signed-in users can query public ratings even when empty
  await assertSucceeds(unauthDb.collection("movieRatings").where("isPublic", "==", true).get());
  await assertSucceeds(aliceDb.collection("movieRatings").where("isPublic", "==", true).get());

  // Unauthenticated user cannot rate
  await assertFails(
    unauthDb.collection("movieRatings").doc("neon_1_anon").set({
      movieId: "neon_1",
      userId: "anon",
      rating: 5,
      isPublic: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Rating non-existent movie fails (Global Consistency Invariant)
  await assertFails(
    aliceDb.collection("movieRatings").doc(`missing_movie_${ALICE_UID}`).set({
      movieId: "missing_movie",
      userId: ALICE_UID,
      rating: 5,
      isPublic: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Rating out of bounds (0 or 6) fails
  await assertFails(
    aliceDb.collection("movieRatings").doc(`neon_1_${ALICE_UID}`).set({
      movieId: "neon_1",
      userId: ALICE_UID,
      rating: 6,
      isPublic: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Mismatched doc ID fails
  await assertFails(
    aliceDb.collection("movieRatings").doc("wrong_doc_id").set({
      movieId: "neon_1",
      userId: ALICE_UID,
      rating: 5,
      isPublic: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid get (non-existent doc check), create & update by Alice (mirrors MovieRatingsRepository.submitRating)
  const aliceRatingRef = aliceDb.collection("movieRatings").doc(`neon_1_${ALICE_UID}`);
  await assertSucceeds(aliceRatingRef.get());
  await assertSucceeds(
    aliceRatingRef.set({
      movieId: "neon_1",
      userId: ALICE_UID,
      rating: 4,
      isPublic: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceRatingRef.get());
  await assertSucceeds(
    aliceRatingRef.update({
      rating: 5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot overwrite or delete Alice's rating
  await assertFails(
    bobDb.collection("movieRatings").doc(`neon_1_${ALICE_UID}`).update({
      rating: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("movieRatings").doc(`neon_1_${ALICE_UID}`).delete());

  // Unfiltered scraping fails
  await assertFails(unauthDb.collection("movieRatings").get());

  // Alice can delete her own rating
  await assertSucceeds(aliceRatingRef.delete());
});

test("Favorites: owner-scoped real-time favorites CRUD and cross-user isolation", async () => {
  const OWNER_UID = "owner_curator";
  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, {
      email: "ssakalivingstone25@gmail.com",
      email_verified: true,
    })
    .firestore(DATABASE_ID);

  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);
  const unauthDb = dbFor(null);
  const ts = new Date(Date.now() - 10000);

  await assertSucceeds(
    ownerDb.collection("publishedMovies").doc("neon_1").set({
      publisherId: OWNER_UID,
      title: "Neon Horizon",
      overview: "Feature",
      streamUrl: "https://cdn.example.com/neon.mp4",
      posterUrl: "https://cdn.example.com/poster.jpg",
      backdropUrl: "",
      releaseYear: "2026",
      runtimeMinutes: 100,
      genreIds: [878],
      vjName: "VJ Nova",
      vjNote: "",
      tmdbId: 0,
      isPublished: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unauthenticated cannot list or write favorites
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("favorites").get());

  // Cannot favorite non-existent published movie
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("non_existent").set({
      userId: ALICE_UID,
      movieId: "non_existent",
      title: "Fake",
      posterUrl: "",
      backdropUrl: "",
      streamUrl: "https://cdn.example.com/fake.mp4",
      overview: "",
      releaseYear: "2026",
      runtimeMinutes: 90,
      genreIds: [],
      vjName: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates & lists her favorite cleanly
  const favRef = aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("neon_1");
  await assertSucceeds(
    favRef.set({
      userId: ALICE_UID,
      movieId: "neon_1",
      title: "Neon Horizon",
      posterUrl: "https://cdn.example.com/poster.jpg",
      backdropUrl: "",
      streamUrl: "https://cdn.example.com/neon.mp4",
      overview: "Feature",
      releaseYear: "2026",
      runtimeMinutes: 100,
      genreIds: [878],
      vjName: "VJ Nova",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get());

  // Cross-user isolation: Bob cannot read or delete Alice's favorites
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").doc("neon_1").delete());

  // Alice deletes her favorite cleanly
  await assertSucceeds(favRef.delete());
});

test("LiveMatchChannels: curator admin CRUD, active-only public reads, HTTPS & shadow update guards", async () => {
  const OWNER_UID = "owner_curator";
  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, {
      email: "ssakalivingstone25@gmail.com",
      email_verified: true,
    })
    .firestore(DATABASE_ID);

  const aliceDb = dbFor(ALICE_UID);
  const unauthDb = dbFor(null);
  const ts = new Date(Date.now() - 10000);

  const validChannel = {
    publisherId: OWNER_UID,
    matchTitle: "KCCA FC vs Vipers SC",
    competition: "Uganda Premier League",
    homeTeam: "KCCA FC",
    awayTeam: "Vipers SC",
    streamUrl: "https://cdn.example.com/live/upl-match.m3u8",
    qualityLabel: "HD Live",
    kickoffInfo: "LIVE NOW",
    liveNow: true,
    active: true,
    createdAt: ts,
    updatedAt: ts,
  };

  // Regular & unauth users cannot create
  await assertFails(
    aliceDb.collection("liveMatchChannels").doc("upl_1").set({ ...validChannel, publisherId: ALICE_UID })
  );
  await assertFails(
    unauthDb.collection("liveMatchChannels").doc("upl_1").set({ ...validChannel, publisherId: "anon" })
  );

  // Non-HTTPS streamUrl rejected
  await assertFails(
    ownerDb.collection("liveMatchChannels").doc("bad_url").set({
      ...validChannel,
      streamUrl: "http://insecure.example.com/live.m3u8",
    })
  );

  // Shadow ghost field rejected
  await assertFails(
    ownerDb.collection("liveMatchChannels").doc("ghost").set({
      ...validChannel,
      id: "ghost",
    })
  );

  // Owner creates active and inactive channels
  await assertSucceeds(ownerDb.collection("liveMatchChannels").doc("upl_1").set(validChannel));
  await assertSucceeds(
    ownerDb.collection("liveMatchChannels").doc("upl_draft").set({
      ...validChannel,
      matchTitle: "Upcoming Fixture",
      liveNow: false,
      active: false,
    })
  );

  // Visitors & regular users CAN list active channels and get active channel
  await assertSucceeds(unauthDb.collection("liveMatchChannels").where("active", "==", true).get());
  await assertSucceeds(aliceDb.collection("liveMatchChannels").where("active", "==", true).get());
  await assertSucceeds(unauthDb.collection("liveMatchChannels").doc("upl_1").get());

  // Visitors & regular users CANNOT run unfiltered list or read inactive channels
  await assertFails(unauthDb.collection("liveMatchChannels").get());
  await assertFails(aliceDb.collection("liveMatchChannels").get());
  await assertFails(unauthDb.collection("liveMatchChannels").doc("upl_draft").get());

  // Curator updates active channel and deletes draft
  await assertSucceeds(
    ownerDb.collection("liveMatchChannels").doc("upl_1").update({
      kickoffInfo: "HT 1-0",
      liveNow: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("liveMatchChannels").doc("upl_1").update({
      matchTitle: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(ownerDb.collection("liveMatchChannels").doc("upl_draft").delete());
});

test("MembershipStatus: owner can create 'status' once as trial, cannot tamper, update, delete, or read others", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);
  const unauthDb = dbFor(null);
  const ts = new Date(Date.now() - 5000);

  const aliceStatusRef = aliceDb.collection("users").doc(ALICE_UID).collection("membership").doc("status");

  // Unauthenticated cannot read or create
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("membership").doc("status").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("membership").doc("status").set({
      userId: ALICE_UID,
      planStatus: "trial",
      trialStartedAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot create with wrong doc ID or self-granted active_paid or extra paidUntil field or future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("membership").doc("second_trial").set({
      userId: ALICE_UID,
      planStatus: "trial",
      trialStartedAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceStatusRef.set({
      userId: ALICE_UID,
      planStatus: "active_paid",
      trialStartedAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceStatusRef.set({
      userId: ALICE_UID,
      planStatus: "trial",
      trialStartedAt: ts,
      updatedAt: ts,
      paidUntil: new Date(Date.now() + 86400000),
    })
  );
  await assertFails(
    aliceStatusRef.set({
      userId: ALICE_UID,
      planStatus: "trial",
      trialStartedAt: new Date(Date.now() + 60000),
      updatedAt: ts,
    })
  );

  // Valid creation matching MembershipStatusDocument.createTrialPayload
  await assertSucceeds(
    aliceStatusRef.set({
      userId: ALICE_UID,
      planStatus: "trial",
      trialStartedAt: ts,
      updatedAt: ts,
    })
  );

  // Owner can read/list own membership
  await assertSucceeds(aliceStatusRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("membership").get());

  // Cross-user isolation: Bob cannot read or write Alice's membership
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("membership").doc("status").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("membership").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("membership").doc("status").set({
      userId: ALICE_UID,
      planStatus: "trial",
      trialStartedAt: ts,
      updatedAt: ts,
    })
  );

  // Immutability: Alice CANNOT update trialStartedAt, upgrade to active_paid, or delete to reset clock
  await assertFails(
    aliceStatusRef.update({
      trialStartedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceStatusRef.update({
      planStatus: "active_paid",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceStatusRef.delete());
});


