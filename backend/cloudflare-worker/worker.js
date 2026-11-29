const EMAILJS_ENDPOINT = "https://api.emailjs.com/api/v1.0/email/send";
const GOOGLE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

let cachedJwks = null;
let cachedJwksExpiresAt = 0;

function base64UrlToUint8Array(input) {
  const normalized = input.replace(/-/g, "+").replace(/_/g, "/");
  const padded = normalized + "=".repeat((4 - (normalized.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function decodeJwtPart(part) {
  const bytes = base64UrlToUint8Array(part);
  return JSON.parse(new TextDecoder().decode(bytes));
}

async function fetchGoogleJwks() {
  const now = Date.now();
  if (cachedJwks && now < cachedJwksExpiresAt) {
    return cachedJwks;
  }
  const resp = await fetch(GOOGLE_JWKS_URL);
  if (!resp.ok) {
    throw new Error(`Failed to fetch Google JWKS: HTTP ${resp.status}`);
  }
  const cacheControl = resp.headers.get("cache-control") || "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const maxAgeSeconds = maxAgeMatch ? parseInt(maxAgeMatch[1], 10) : 300;
  cachedJwks = await resp.json();
  cachedJwksExpiresAt = now + maxAgeSeconds * 1000;
  return cachedJwks;
}

async function verifyFirebaseIdToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) {
    throw new Error("Malformed JWT");
  }

  const header = decodeJwtPart(parts[0]);
  const payload = decodeJwtPart(parts[1]);

  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Unsupported JWT algorithm or missing kid");
  }

  const nowSeconds = Math.floor(Date.now() / 1000);
  if (typeof payload.exp !== "number" || payload.exp <= nowSeconds) {
    throw new Error("Token expired");
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSeconds + 300) {
    throw new Error("Invalid iat claim");
  }
  if (payload.aud !== projectId) {
    throw new Error("Token audience mismatch");
  }
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) {
    throw new Error("Token issuer mismatch");
  }
  if (typeof payload.sub !== "string" || !payload.sub) {
    throw new Error("Missing subject");
  }

  const jwks = await fetchGoogleJwks();
  const jwk = (jwks.keys || []).find((k) => k.kid === header.kid);
  if (!jwk) {
    throw new Error("Signing key not found");
  }

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );

  const signingInput = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const signature = base64UrlToUint8Array(parts[2]);
  const verified = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    signature,
    signingInput
  );
  if (!verified) {
    throw new Error("Invalid token signature");
  }

  return payload;
}

export default {
  async fetch(request, env) {
    if (request.method !== "POST") {
      return Response.json({ error: "Method Not Allowed" }, { status: 405 });
    }

    const authHeader = request.headers.get("Authorization") || "";
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (!match) {
      return Response.json({ error: "Missing Bearer token" }, { status: 401 });
    }

    let claims;
    try {
      claims = await verifyFirebaseIdToken(
        match[1].trim(),
        env.FIREBASE_PROJECT_ID || "filmox-6620b"
      );
    } catch (err) {
      return Response.json(
        { error: err.message || "Invalid Firebase ID token" },
        { status: 401 }
      );
    }

    const recipientEmail = (claims.email || "").trim();
    if (!recipientEmail) {
      return Response.json(
        { error: "Authenticated account has no email address" },
        { status: 400 }
      );
    }

    let body = {};
    try {
      body = await request.json();
    } catch {
      body = {};
    }

    const rawDisplayName =
      (typeof body.displayName === "string" ? body.displayName : "") ||
      (typeof claims.name === "string" ? claims.name : "");
    const displayName = rawDisplayName.trim() || "SilverScreen Fan";

    const serviceId = (env.EMAILJS_SERVICE_ID || "").trim();
    const templateId = (env.EMAILJS_TEMPLATE_ID || "").trim();
    const publicKey = (env.EMAILJS_PUBLIC_KEY || "").trim();
    const privateKey = (env.EMAILJS_PRIVATE_KEY || "").trim();
    if (!serviceId || !templateId || !publicKey || !privateKey) {
      return Response.json(
        { error: "Missing EmailJS secrets in Cloudflare Worker Variables and Secrets" },
        { status: 500 }
      );
    }

    const emailResp = await fetch(EMAILJS_ENDPOINT, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "User-Agent": "SilverScreen-Worker/1.0",
      },
      body: JSON.stringify({
        service_id: serviceId,
        template_id: templateId,
        user_id: publicKey,
        accessToken: privateKey,
        template_params: {
          to_email: recipientEmail,
          user_name: displayName,
          to_name: displayName,
          app_name: "SilverScreen",
          trial_days: "7",
        },
      }),
    });

    if (!emailResp.ok) {
      const detail = (await emailResp.text()).slice(0, 300);
      return Response.json(
        { error: "EmailJS dispatch failed", upstreamStatus: emailResp.status, detail },
        { status: 502 }
      );
    }

    return Response.json({ status: "sent" }, { status: 200 });
  },
};
