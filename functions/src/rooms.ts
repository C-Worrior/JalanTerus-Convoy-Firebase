import {randomBytes} from "node:crypto";
import {getDatabase} from "firebase-admin/database";
import {HttpsError, onCall} from "firebase-functions/v2/https";
import {validateEntrantFix} from "./lib/geo";

const VALID_ENTRY_MODES = new Set([
  "APPROVAL_REQUIRED",
  "ANYONE_WITH_LINK",
  "LINK_DISABLED",
]);
const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const APP_LINKS_BASE_URL = "https://jalanterus.example/r/";

function generateRoomCode(): string {
  const bytes = randomBytes(6);
  let code = "";
  for (let i = 0; i < 6; i++) {
    code += CODE_ALPHABET[bytes[i] % CODE_ALPHABET.length];
  }
  return code;
}

function generateInviteToken(): string {
  return randomBytes(16).toString("hex");
}

function sanitizeKey(raw: string): string {
  return raw.replace(/[.#$/[\]]/g, "_");
}

export const createRoom = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign in before creating a room.", {
      reason: "AUTH_REQUIRED",
    });
  }

  const uid = request.auth.uid;
  const data = (request.data ?? {}) as {
    name?: unknown;
    entryMode?: unknown;
    fix?: unknown;
    requestId?: unknown;
  };

  const name = typeof data.name === "string" ? data.name.trim() : "";
  if (!name) {
    throw new HttpsError("invalid-argument", "Room name cannot be blank.", {
      reason: "INVALID_INPUT",
    });
  }

  const entryMode = typeof data.entryMode === "string" ? data.entryMode : "";
  if (!VALID_ENTRY_MODES.has(entryMode)) {
    throw new HttpsError("invalid-argument", "Invalid room entry mode.", {
      reason: "INVALID_INPUT",
    });
  }

  const fixCheck = validateEntrantFix(data.fix);
  if (!fixCheck.ok) {
    throw new HttpsError("failed-precondition", fixCheck.message, {
      reason: fixCheck.reason,
    });
  }

  const db = getDatabase();
  const requestId =
    typeof data.requestId === "string" && data.requestId.trim().length > 0
      ? sanitizeKey(data.requestId.trim())
      : null;

  if (requestId) {
    const existing = await db.ref(`createRequestIds/${uid}/${requestId}`).get();
    if (existing.exists()) {
      return existing.val();
    }
  }

  let code = "";
  for (let attempt = 0; attempt < 20; attempt++) {
    const candidate = generateRoomCode();
    const snap = await db.ref(`roomCodes/${candidate}`).get();
    if (!snap.exists()) {
      code = candidate;
      break;
    }
  }
  if (!code) {
    throw new HttpsError("internal", "Could not allocate a unique room code.", {
      reason: "PROVIDER_UNAVAILABLE",
    });
  }

  const roomRef = db.ref("rooms").push();
  const roomId = roomRef.key;
  if (!roomId) {
    throw new HttpsError("internal", "Could not generate room ID.", {
      reason: "PROVIDER_UNAVAILABLE",
    });
  }

  const nowMs = Date.now();
  const inviteToken = entryMode === "LINK_DISABLED" ? null : generateInviteToken();
  const inviteLink = inviteToken ? `${APP_LINKS_BASE_URL}${inviteToken}` : null;
  const tokenName = request.auth.token.name;
  const hostDisplayName =
    typeof tokenName === "string" && tokenName.trim().length > 0 ? tokenName.trim() : uid;

  const created = {roomId, code, inviteToken, inviteLink};

  const updates: Record<string, unknown> = {
    [`rooms/${roomId}/meta`]: {
      roomId,
      name,
      code,
      hostUid: uid,
      hostDisplayName,
      entryMode,
      inviteToken,
      inviteLink,
      status: "ACTIVE",
      createdAtMs: nowMs,
      lastActivityAtMs: nowMs,
    },
    [`rooms/${roomId}/verifiedMembers/${uid}`]: nowMs,
    [`rooms/${roomId}/participants/${uid}`]: {
      uid,
      displayName: hostDisplayName,
      role: "HOST",
      participation: "ACTIVE",
    },
    [`rooms/${roomId}/presence/${uid}`]: {
      state: "CONNECTED",
      lastChangedMs: nowMs,
    },
    [`rooms/${roomId}/locations/${uid}`]: {
      lat: fixCheck.value.lat,
      lng: fixCheck.value.lng,
      accuracyM: fixCheck.value.accuracyM,
      tsMs: nowMs,
      isMock: false,
    },
    [`userRooms/${uid}/${roomId}`]: {
      roomId,
      name,
      verifiedAtMs: nowMs,
      participation: "ACTIVE",
    },
    [`roomCodes/${code}`]: roomId,
    [`discoveryIndex/${roomId}`]: {
      lat: fixCheck.value.lat,
      lng: fixCheck.value.lng,
      updatedAtMs: nowMs,
    },
  };

  if (inviteToken) {
    updates[`roomInvites/${inviteToken}`] = roomId;
  }
  if (requestId) {
    updates[`createRequestIds/${uid}/${requestId}`] = created;
  }

  await db.ref().update(updates);
  return created;
});