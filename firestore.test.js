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

test("MembershipPassIntent: owner pre-gateway UGX pass requests, validation, cancel-only update, no delete, cross-user isolation", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);
  const unauthDb = dbFor(null);
  const ts = new Date(Date.now() - 5000);

  const validPassRequest = {
    userId: ALICE_UID,
    planCode: "weekend_ugx_4000",
    planLabel: "Weekend Kibanda",
    amountUgx: 4000,
    network: "mtn_momo",
    phoneNumber: "+256772123456",
    status: "pending_gateway",
    createdAt: ts,
    updatedAt: ts,
  };

  const alicePassRef = aliceDb.collection("users").doc(ALICE_UID).collection("passRequests").doc("req_1");

  // Unauthenticated cannot read or write
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("passRequests").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("passRequests").doc("req_1").set(validPassRequest)
  );

  // Reject invalid Ugandan phone format (missing +256), invalid planCode, invalid network, active_paid status, or extra fields
  await assertFails(
    alicePassRef.set({
      ...validPassRequest,
      phoneNumber: "0772123456",
    })
  );
  await assertFails(
    alicePassRef.set({
      ...validPassRequest,
      planCode: "free_forever",
    })
  );
  await assertFails(
    alicePassRef.set({
      ...validPassRequest,
      network: "cash_on_delivery",
    })
  );
  await assertFails(
    alicePassRef.set({
      ...validPassRequest,
      status: "active_paid",
    })
  );
  await assertFails(
    alicePassRef.set({
      ...validPassRequest,
      extraSecret: "tamper",
    })
  );

  // Valid creation succeeds, plus owner list & get
  await assertSucceeds(alicePassRef.set(validPassRequest));
  await assertSucceeds(alicePassRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("passRequests").get());

  // Cross-user isolation: Bob cannot read, create, or update Alice's pass requests
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("passRequests").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("passRequests").doc("req_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("passRequests").doc("req_2").set({
      ...validPassRequest,
      userId: ALICE_UID,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("passRequests").doc("req_1").update({
      status: "cancelled",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot mutate amountUgx or phoneNumber on update
  await assertFails(
    alicePassRef.update({
      status: "cancelled",
      amountUgx: 500,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner can cancel pending_gateway -> cancelled cleanly
  await assertSucceeds(
    alicePassRef.update({
      status: "cancelled",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot cancel twice or delete
  await assertFails(
    alicePassRef.update({
      status: "pending_gateway",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(alicePassRef.delete());
});

test("KibandaRooms: signed-in public room reads, reaction create, +1-only cheers update, owner & admin delete", async () => {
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
  const ts = new Date(Date.now() - 5000);
  const roomId = "match_upl_1";

  const aliceMsg = {
    roomId,
    userId: ALICE_UID,
    senderName: "Alice K.",
    reactionType: "GOAL",
    message: "GOOOAL! KCCA leading at Lugogo!",
    cheersCount: 0,
    isPublic: true,
    createdAt: ts,
    updatedAt: ts,
  };

  const roomCol = aliceDb.collection("kibandaRooms").doc(roomId).collection("messages");

  // Unauthenticated cannot read or write
  await assertFails(unauthDb.collection("kibandaRooms").doc(roomId).collection("messages").where("isPublic", "==", true).get());
  await assertFails(unauthDb.collection("kibandaRooms").doc(roomId).collection("messages").doc("m_1").set(aliceMsg));

  // Signed-in user can query with isPublic == true even when empty
  await assertSucceeds(roomCol.where("isPublic", "==", true).get());

  // Reject initial cheersCount > 0, mismatched userId/roomId, isPublic == false, empty message
  await assertFails(roomCol.doc("bad_cheers").set({ ...aliceMsg, cheersCount: 10 }));
  await assertFails(roomCol.doc("bad_uid").set({ ...aliceMsg, userId: BOB_UID }));
  await assertFails(roomCol.doc("bad_room").set({ ...aliceMsg, roomId: "other_room" }));
  await assertFails(roomCol.doc("bad_public").set({ ...aliceMsg, isPublic: false }));
  await assertFails(roomCol.doc("bad_empty").set({ ...aliceMsg, message: "" }));

  // Valid message creation by Alice succeeds
  const aliceMsgRef = roomCol.doc("msg_alice_1");
  await assertSucceeds(aliceMsgRef.set(aliceMsg));
  await assertSucceeds(aliceMsgRef.get());

  // Unfiltered list fails if ever hidden docs existed? Wait: when only isPublic==true docs exist, filtered query succeeds cleanly
  await assertSucceeds(bobDb.collection("kibandaRooms").doc(roomId).collection("messages").where("isPublic", "==", true).get());

  // Bob can increment cheersCount by exactly +1
  const bobMsgRef = bobDb.collection("kibandaRooms").doc(roomId).collection("messages").doc("msg_alice_1");
  await assertSucceeds(
    bobMsgRef.update({
      cheersCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob CANNOT jump cheersCount by +2, decrement, or edit message text
  await assertFails(
    bobMsgRef.update({
      cheersCount: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobMsgRef.update({
      cheersCount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobMsgRef.update({
      message: "Edited by Bob",
      cheersCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob CANNOT delete Alice's message
  await assertFails(bobMsgRef.delete());

  // Alice can delete her own message; Curator Admin can delete any message
  await assertSucceeds(aliceMsgRef.delete());

  const bobOwnRef = bobDb.collection("kibandaRooms").doc(roomId).collection("messages").doc("msg_bob_1");
  await assertSucceeds(
    bobOwnRef.set({
      ...aliceMsg,
      userId: BOB_UID,
      senderName: "Bob M.",
      reactionType: "FIRE",
      message: "Big second half coming!",
    })
  );
  await assertSucceeds(
    ownerDb.collection("kibandaRooms").doc(roomId).collection("messages").doc("msg_bob_1").delete()
  );
});

test("WelcomeEmailRecord: owner-only create once for 'welcome_email', strict schema, immutable, cross-user isolated", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);
  const unauthDb = dbFor(null);
  const ts = new Date(Date.now() - 5000);

  const validRecord = {
    userId: ALICE_UID,
    recipientEmail: "alice@example.com",
    status: "sent",
    provider: "backend_proxy",
    sentAt: ts,
    updatedAt: ts,
  };

  const aliceWelcomeRef = aliceDb.collection("users").doc(ALICE_UID).collection("onboarding").doc("welcome_email");

  // Unauthenticated cannot read or write
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("onboarding").doc("welcome_email").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("onboarding").doc("welcome_email").set(validRecord)
  );

  // Wrong doc ID, invalid email, wrong status/provider, extra ghost field, and future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("onboarding").doc("other_doc").set(validRecord)
  );
  await assertFails(
    aliceWelcomeRef.set({ ...validRecord, recipientEmail: "not-an-email" })
  );
  await assertFails(
    aliceWelcomeRef.set({ ...validRecord, status: "pending" })
  );
  await assertFails(
    aliceWelcomeRef.set({ ...validRecord, provider: "smtp" })
  );
  await assertFails(
    aliceWelcomeRef.set({ ...validRecord, extraField: "ghost" })
  );
  await assertFails(
    aliceWelcomeRef.set({ ...validRecord, sentAt: new Date(Date.now() + 60000) })
  );

  // Valid create & read succeed
  await assertSucceeds(aliceWelcomeRef.set(validRecord));
  await assertSucceeds(aliceWelcomeRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("onboarding").get());

  // Cross-user isolation: Bob cannot read or write Alice's onboarding doc (PII email protection)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("onboarding").doc("welcome_email").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("onboarding").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("onboarding").doc("welcome_email").set({
      ...validRecord,
      userId: ALICE_UID,
    })
  );

  // Immutability: Alice cannot update or delete once recorded
  await assertFails(
    aliceWelcomeRef.update({
      recipientEmail: "changed@example.com",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceWelcomeRef.delete());
});

test("LiveSessions: authenticated host CRUD, public queries, participant join/leave & host moderation", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);
  const unauthDb = dbFor(null);
  const ts = new Date(Date.now() - 5000);
  const sessionId = "stage_test_001";

  const validSession = {
    hostId: ALICE_UID,
    hostName: "Alice Host",
    hostPhotoUrl: "https://lh3.googleusercontent.com/a/alice",
    title: "Uganda Indie Film Roundtable",
    description: "Weekly cinema talk and live Q&A.",
    format: "podcast_desk",
    qualityPreset: "1080p_fhd",
    streamUrl: "",
    replayUrl: "",
    agendaItems: ["Intro", "Trailer breakdown"],
    activeAgendaIndex: 0,
    speakerIds: [ALICE_UID],
    participantCount: 1,
    status: "live",
    isPublic: true,
    isRecording: false,
    cameraActive: true,
    createdAt: ts,
    updatedAt: ts,
  };

  // Visitors & signed-in users can query public sessions even on an empty collection
  await assertSucceeds(unauthDb.collection("liveSessions").where("isPublic", "==", true).get());
  await assertSucceeds(aliceDb.collection("liveSessions").where("isPublic", "==", true).get());
  await assertSucceeds(aliceDb.collection("liveSessions").where("hostId", "==", ALICE_UID).get());

  // Unauthenticated cannot create a session
  await assertFails(unauthDb.collection("liveSessions").doc(sessionId).set({ ...validSession, hostId: "anon" }));

  // Authenticated cannot spoof hostId or pass extra ghost fields
  await assertFails(bobDb.collection("liveSessions").doc(sessionId).set(validSession));
  await assertFails(aliceDb.collection("liveSessions").doc(sessionId).set({ ...validSession, extraField: true }));

  // Host creates session + host participant doc sequentially
  const sessionRef = aliceDb.collection("liveSessions").doc(sessionId);
  await assertSucceeds(sessionRef.set(validSession));

  const hostParticipant = {
    sessionId,
    userId: ALICE_UID,
    displayName: "Alice Host",
    photoUrl: "https://lh3.googleusercontent.com/a/alice",
    role: "host",
    handRaised: false,
    muted: false,
    speaking: true,
    cameraOn: true,
    joinedAt: ts,
    updatedAt: ts,
  };
  await assertSucceeds(sessionRef.collection("participants").doc(ALICE_UID).set(hostParticipant));

  // Signed-in Bob can list participants and join as a listener (cannot self-assign host!)
  await assertSucceeds(bobDb.collection("liveSessions").doc(sessionId).collection("participants").get());
  await assertFails(
    bobDb.collection("liveSessions").doc(sessionId).collection("participants").doc(BOB_UID).set({
      ...hostParticipant,
      userId: BOB_UID,
      displayName: "Bob Member",
      role: "host",
    })
  );
  await assertSucceeds(
    bobDb.collection("liveSessions").doc(sessionId).collection("participants").doc(BOB_UID).set({
      sessionId,
      userId: BOB_UID,
      displayName: "Bob Member",
      photoUrl: "",
      role: "listener",
      handRaised: false,
      muted: true,
      speaking: false,
      cameraOn: false,
      joinedAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can toggle his handRaised / muted / cameraOn, but cannot promote himself to co_host
  await assertSucceeds(
    bobDb.collection("liveSessions").doc(sessionId).collection("participants").doc(BOB_UID).update({
      handRaised: true,
      muted: true,
      cameraOn: false,
      speaking: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("liveSessions").doc(sessionId).collection("participants").doc(BOB_UID).update({
      role: "co_host",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Host Alice can promote Bob to co_host and advance agenda
  await assertSucceeds(
    sessionRef.collection("participants").doc(BOB_UID).update({
      role: "co_host",
      muted: false,
      handRaised: false,
      speaking: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    sessionRef.update({
      activeAgendaIndex: 1,
      status: "ended",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot delete Alice's session; host Alice can delete
  await assertFails(bobDb.collection("liveSessions").doc(sessionId).delete());
  await assertSucceeds(sessionRef.delete());
});





