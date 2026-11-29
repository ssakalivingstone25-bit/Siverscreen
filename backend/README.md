# SilverScreen Welcome Email Backend Proxy

All EmailJS credentials (`EMAILJS_SERVICE_ID`, `EMAILJS_TEMPLATE_ID`, `EMAILJS_PUBLIC_KEY`, `EMAILJS_PRIVATE_KEY`) stay **strictly on the server** and are never bundled into the Android APK.

Choose **either** Option A (Firebase Cloud Functions) or Option B (Cloudflare Workers).

---

## Option A: Firebase Cloud Functions (Recommended)

1. Install dependencies:
   ```bash
   cd backend/firebase-functions
   npm install
   ```
2. Save your EmailJS keys into Google Cloud Secret Manager (no secrets in code):
   ```bash
   firebase functions:secrets:set EMAILJS_SERVICE_ID
   firebase functions:secrets:set EMAILJS_TEMPLATE_ID
   firebase functions:secrets:set EMAILJS_PUBLIC_KEY
   firebase functions:secrets:set EMAILJS_PRIVATE_KEY
   ```
   > Find `EMAILJS_PRIVATE_KEY` in **EmailJS Dashboard → Account → API Keys**.
3. Deploy the function to project `filmox-6620b`:
   ```bash
   firebase deploy --only functions:sendWelcomeEmail --project filmox-6620b
   ```
4. Copy the deployed HTTPS URL printed by Firebase (e.g. `https://sendwelcomeemail-...a.run.app`).

---

## Option B: Cloudflare Worker (Free Tier, No Firebase Blaze Plan Required)

1. Set secrets in Cloudflare (`backend/cloudflare-worker`):
   ```bash
   cd backend/cloudflare-worker
   npx wrangler secret put EMAILJS_SERVICE_ID
   npx wrangler secret put EMAILJS_TEMPLATE_ID
   npx wrangler secret put EMAILJS_PUBLIC_KEY
   npx wrangler secret put EMAILJS_PRIVATE_KEY
   ```
2. Deploy:
   ```bash
   npx wrangler deploy
   ```
3. Copy your `https://silverscreen-welcome-email.<subdomain>.workers.dev` URL.

---

## Connect the Deployed URL to the Android App

Use **either** method below (the HTTPS URL is public, not a secret):

1. **Without rebuilding the APK (via Firestore Console):**
   Create document `appConfig/welcomeEmail` in Firestore database `ai-studio-android-silversc-8566dd91-e682-4a7a-ba16-998630160504`:
   ```json
   {
     "endpointUrl": "https://your-deployed-endpoint-url",
     "enabled": true
   }
   ```
2. **Or compile it into the APK:**
   Set `WELCOME_EMAIL_BACKEND_URL` in `app/build.gradle.kts`:
   ```kotlin
   buildConfigField("String", "WELCOME_EMAIL_BACKEND_URL", "\"https://your-deployed-endpoint-url\"")
   ```

## EmailJS Template Setup

- In **EmailJS Dashboard → Email Templates**, set **To Email** to `{{to_email}}`.
- Available template variables: `{{to_email}}`, `{{user_name}}`, `{{app_name}}`, `{{trial_days}}`.
- In **EmailJS Dashboard → Account → Security**, turn **ON** *"Allow EmailJS API for non-browser applications"* (both Firebase Functions and Cloudflare Workers send server-to-server requests with `accessToken`).
