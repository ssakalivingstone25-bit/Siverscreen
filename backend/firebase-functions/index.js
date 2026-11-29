const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { FieldValue, getFirestore } = require("firebase-admin/firestore");
const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");

initializeApp();

const DATABASE_ID = "ai-studio-android-silversc-8566dd91-e682-4a7a-ba16-998630160504";
const EMAILJS_ENDPOINT = "https://api.emailjs.com/api/v1.0/email/send";

const EMAILJS_SERVICE_ID = defineSecret("EMAILJS_SERVICE_ID");
const EMAILJS_TEMPLATE_ID = defineSecret("EMAILJS_TEMPLATE_ID");
const EMAILJS_PUBLIC_KEY = defineSecret("EMAILJS_PUBLIC_KEY");
const EMAILJS_PRIVATE_KEY = defineSecret("EMAILJS_PRIVATE_KEY");

exports.sendWelcomeEmail = onRequest(
  {
    region: "europe-west2",
    maxInstances: 10,
    secrets: [
      EMAILJS_SERVICE_ID,
      EMAILJS_TEMPLATE_ID,
      EMAILJS_PUBLIC_KEY,
      EMAILJS_PRIVATE_KEY,
    ],
  },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).json({ error: "Method Not Allowed" });
      return;
    }

    const authHeader = req.get("Authorization") || "";
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (!match) {
      res.status(401).json({ error: "Missing Bearer token" });
      return;
    }

    let decodedToken;
    try {
      decodedToken = await getAuth().verifyIdToken(match[1].trim(), true);
    } catch (err) {
      res.status(401).json({ error: "Invalid or expired Firebase ID token" });
      return;
    }

    const uid = decodedToken.uid;
    const recipientEmail = (decodedToken.email || "").trim();
    if (!uid || !recipientEmail) {
      res.status(400).json({ error: "Authenticated account has no email address" });
      return;
    }

    const db = getFirestore(DATABASE_ID);
    const onboardingRef = db
      .collection("users")
      .doc(uid)
      .collection("onboarding")
      .doc("welcome_email");

    const existingDoc = await onboardingRef.get();
    if (existingDoc.exists) {
      res.status(200).json({ status: "already_sent" });
      return;
    }

    const rawDisplayName =
      (req.body && typeof req.body.displayName === "string" ? req.body.displayName : "") ||
      (typeof decodedToken.name === "string" ? decodedToken.name : "");
    const displayName = rawDisplayName.trim() || "SilverScreen Fan";

    const emailResponse = await fetch(EMAILJS_ENDPOINT, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        service_id: EMAILJS_SERVICE_ID.value().trim(),
        template_id: EMAILJS_TEMPLATE_ID.value().trim(),
        user_id: EMAILJS_PUBLIC_KEY.value().trim(),
        accessToken: EMAILJS_PRIVATE_KEY.value().trim(),
        template_params: {
          to_email: recipientEmail,
          user_name: displayName,
          to_name: displayName,
          app_name: "SilverScreen",
          trial_days: "7",
        },
      }),
    });

    if (!emailResponse.ok) {
      const errText = (await emailResponse.text()).slice(0, 300);
      res.status(502).json({
        error: "EmailJS dispatch failed",
        upstreamStatus: emailResponse.status,
        detail: errText,
      });
      return;
    }

    await onboardingRef.set({
      userId: uid,
      recipientEmail,
      status: "sent",
      provider: "backend_proxy",
      sentAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    res.status(200).json({ status: "sent" });
  }
);
