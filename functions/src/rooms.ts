import {randomBytes} from "node:crypto";
import {getDatabase} from "firebase-admin/database";
import {CallableRequest, HttpsError, onCall} from "firebase-functions/v2/https";
import {
  DISCOVERY_RADIUS_M,
  haversineMeters,
  isHostFixValid,
  StoredLocationFix,
  validateEntrantFix,
  validateFirstJoinProximity,
} from "./lib/geo";

const VALID_ENTRY_MODES = new Set([
  "APPROVAL_REQUIRED",
  "ANYONE_WITH_LINK",
  "LINK_DISABLED",
]);
const VALID_JOIN_VIAS = new Set(["DISCOVERY", "CODE", "LINK"]);
const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const APP_LINKS_BASE_URL = "https://jalanterus.example/r/";

interface RoomMetaRecord {
  roomId: string;
  name: string;
  code: string;
  hostUid: string;
  hostDisplayName: string;
  entryMode: string;
  inviteToken: string | null;
  inviteLink: string | null;
  status: string;
  createdAtMs: number;
  lastActivityAtMs: number;
}

function requireAuth(request: CallableRequest<unknown>): {uid: string; displayName: string} {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign in before calling room commands.", {
      reason: "AUTH_REQUIRED",
    });
  }
  const uid = request.auth.uid;
  const tokenName = request.auth.token.name;
  const displayName =
    typeof tokenName === "string" && tokenName.trim().length > 0 ? tokenName.trim() : uid;
  return {uid, displayName};
}

function reject(
  code: "invalid-argument" | "permission-denied" | "not-found" | "failed-precondition" | "internal",
  reason: string,
  message: string,
): never {
  throw new HttpsError(code, message, {reason});
}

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

async function getActiveRoomMeta(roomId: string): Promise<RoomMetaRecord> {
  const snap = await getDatabase().ref(`rooms/${roomId}/meta`).get();
  if (!snap.exists()) {
    reject("not-found", "ROOM_NOT_FOUND", "Room does not exist or has ended.");
  }
  const meta = snap.val() as RoomMetaRecord;
  if (meta.status !== "ACTIVE") {
    reject("failed-precondition", "ROOM_NOT_FOUND", "This room has ended.");
  }
  return meta;
}

// --- ROOM-01: Create Room ---
export const createRoom = onCall(async (request) => {
  const {uid, displayName: hostDisplayName} = requireAuth(request);
  const data = (request.data ?? {}) as {
    name?: unknown;
    entryMode?: unknown;
    fix?: unknown;
    requestId?: unknown;
  };

  const name = typeof data.name === "string" ? data.name.trim() : "";
  if (!name) reject("invalid-argument", "INVALID_INPUT", "Room name cannot be blank.");

  const entryMode = typeof data.entryMode === "string" ? data.entryMode : "";
  if (!VALID_ENTRY_MODES.has(entryMode)) {
    reject("invalid-argument", "INVALID_INPUT", "Invalid room entry mode.");
  }

  const fixCheck = validateEntrantFix(data.fix);
  if (!fixCheck.ok) reject("failed-precondition", fixCheck.reason, fixCheck.message);

  const db = getDatabase();
  const requestId =
    typeof data.requestId === "string" && data.requestId.trim().length > 0
      ? sanitizeKey(data.requestId.trim())
      : null;

  if (requestId) {
    const existing = await db.ref(`createRequestIds/${uid}/${requestId}`).get();
    if (existing.exists()) return existing.val();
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
  if (!code) reject("internal", "PROVIDER_UNAVAILABLE", "Could not allocate a unique room code.");

  const roomId = db.ref("rooms").push().key;
  if (!roomId) reject("internal", "PROVIDER_UNAVAILABLE", "Could not generate room ID.");

  const nowMs = Date.now();
  const inviteToken = entryMode === "LINK_DISABLED" ? null : generateInviteToken();
  const inviteLink = inviteToken ? `${APP_LINKS_BASE_URL}${inviteToken}` : null;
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
    [`rooms/${roomId}/presence/${uid}`]: {state: "CONNECTED", lastChangedMs: nowMs},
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
  if (inviteToken) updates[`roomInvites/${inviteToken}`] = roomId;
  if (requestId) updates[`createRequestIds/${uid}/${requestId}`] = created;

  await db.ref().update(updates);
  return created;
});

// --- ROOM-07: Nearby Discovery (<= 200 m, omits host coords & distance) ---
export const findNearbyRooms = onCall(async (request) => {
  requireAuth(request);
  const data = (request.data ?? {}) as {fix?: unknown};
  const fixCheck = validateEntrantFix(data.fix);
  if (!fixCheck.ok) reject("failed-precondition", fixCheck.reason, fixCheck.message);

  const db = getDatabase();
  const indexSnap = await db.ref("discoveryIndex").get();
  if (!indexSnap.exists()) return {rooms: []};

  const nowMs = Date.now();
  const entries = indexSnap.val() as Record<string, {lat: number; lng: number}>;
  const results: Array<{roomId: string; name: string; code: string; hostDisplayName: string}> = [];

  for (const [roomId, indexed] of Object.entries(entries)) {
    if (!indexed || typeof indexed.lat !== "number" || typeof indexed.lng !== "number") continue;
    const coarseDist = haversineMeters(
      fixCheck.value.lat,
      fixCheck.value.lng,
      indexed.lat,
      indexed.lng,
    );
    if (coarseDist > DISCOVERY_RADIUS_M * 2) continue;

    const metaSnap = await db.ref(`rooms/${roomId}/meta`).get();
    if (!metaSnap.exists()) continue;
    const meta = metaSnap.val() as RoomMetaRecord;
    if (meta.status !== "ACTIVE") continue;

    const hostFixSnap = await db.ref(`rooms/${roomId}/locations/${meta.hostUid}`).get();
    const hostFix = hostFixSnap.exists() ? (hostFixSnap.val() as StoredLocationFix) : null;
    if (!isHostFixValid(hostFix, nowMs)) continue;

    const liveDist = haversineMeters(
      fixCheck.value.lat,
      fixCheck.value.lng,
      hostFix.lat,
      hostFix.lng,
    );
    if (liveDist <= DISCOVERY_RADIUS_M) {
      results.push({
        roomId: meta.roomId,
        name: meta.name,
        code: meta.code,
        hostDisplayName: meta.hostDisplayName,
      });
    }
  }

  return {rooms: results};
});

// --- ROOM-02, 03, 04, 05, 10: Request Join ---
export const requestJoin = onCall(async (request) => {
  const {uid, displayName} = requireAuth(request);
  const data = (request.data ?? {}) as {
    refType?: unknown;
    refValue?: unknown;
    via?: unknown;
    fix?: unknown;
  };

  const refType = typeof data.refType === "string" ? data.refType : "";
  const refValue = typeof data.refValue === "string" ? data.refValue.trim() : "";
  const via = typeof data.via === "string" ? data.via : "";
  if (!refValue || !VALID_JOIN_VIAS.has(via)) {
    reject("invalid-argument", "INVALID_INPUT", "Invalid room reference or join channel.");
  }

  const db = getDatabase();
  let roomId: string | null = null;

  if (refType === "ROOM_ID") {
    roomId = refValue;
  } else if (refType === "CODE") {
    const codeSnap = await db.ref(`roomCodes/${refValue.toUpperCase()}`).get();
    if (codeSnap.exists()) roomId = codeSnap.val() as string;
  } else if (refType === "INVITE_TOKEN") {
    const tokenSnap = await db.ref(`roomInvites/${refValue}`).get();
    if (tokenSnap.exists()) {
      roomId = tokenSnap.val() as string;
    } else {
      const revokedSnap = await db.ref(`revokedInvites/${refValue}`).get();
      if (revokedSnap.exists()) {
        reject("failed-precondition", "LINKS_DISABLED", "This invite link has been disabled.");
      }
    }
  } else {
    reject("invalid-argument", "INVALID_INPUT", "Unsupported room reference type.");
  }

  if (!roomId) reject("not-found", "ROOM_NOT_FOUND", "Room not found.");
  const meta = await getActiveRoomMeta(roomId);
  const nowMs = Date.now();

  // ROOM-05: Already-verified members restore immediately without proximity or approval
  const verifiedSnap = await db.ref(`rooms/${roomId}/verifiedMembers/${uid}`).get();
  if (verifiedSnap.exists()) {
    const verifiedAtMs = (verifiedSnap.val() as number) || nowMs;
    const role = uid === meta.hostUid ? "HOST" : "MEMBER";
    await db.ref().update({
      [`rooms/${roomId}/participants/${uid}`]: {
        uid,
        displayName,
        role,
        participation: "ACTIVE",
      },
      [`rooms/${roomId}/presence/${uid}`]: {state: "CONNECTED", lastChangedMs: nowMs},
      [`rooms/${roomId}/meta/lastActivityAtMs`]: nowMs,
      [`userRooms/${uid}/${roomId}`]: {
        roomId,
        name: meta.name,
        verifiedAtMs,
        participation: "ACTIVE",
      },
    });
    return {roomId, status: "ALREADY_VERIFIED"};
  }

  if (via === "LINK" && meta.entryMode === "LINK_DISABLED") {
    reject("failed-precondition", "LINKS_DISABLED", "Invite links are disabled for this room.");
  }

  const hostFixSnap = await db.ref(`rooms/${roomId}/locations/${meta.hostUid}`).get();
  const hostFix = hostFixSnap.exists() ? (hostFixSnap.val() as StoredLocationFix) : null;
  const proxCheck = validateFirstJoinProximity(data.fix, hostFix, nowMs);
  if (!proxCheck.ok) {
    reject("failed-precondition", proxCheck.reason, proxCheck.message);
  }

  if (meta.entryMode === "ANYONE_WITH_LINK") {
    await db.ref().update({
      [`rooms/${roomId}/verifiedMembers/${uid}`]: nowMs,
      [`rooms/${roomId}/participants/${uid}`]: {
        uid,
        displayName,
        role: "MEMBER",
        participation: "ACTIVE",
      },
      [`rooms/${roomId}/presence/${uid}`]: {state: "CONNECTED", lastChangedMs: nowMs},
      [`rooms/${roomId}/joinRequests/${uid}`]: null,
      [`rooms/${roomId}/meta/lastActivityAtMs`]: nowMs,
      [`userRooms/${uid}/${roomId}`]: {
        roomId,
        name: meta.name,
        verifiedAtMs: nowMs,
        participation: "ACTIVE",
      },
    });
    return {roomId, status: "VERIFIED"};
  }

  await db.ref().update({
    [`rooms/${roomId}/joinRequests/${uid}`]: {
      uid,
      displayName,
      via,
      status: "PENDING",
      requestedAtMs: nowMs,
      distanceM: proxCheck.value,
    },
    [`rooms/${roomId}/meta/lastActivityAtMs`]: nowMs,
  });
  return {roomId, status: "PENDING"};
});

// --- ROOM-03: Approve Single Pending Join Request ---
export const approveJoin = onCall(async (request) => {
  const {uid} = requireAuth(request);
  const data = (request.data ?? {}) as {roomId?: unknown; targetUid?: unknown};
  const roomId = typeof data.roomId === "string" ? data.roomId : "";
  const targetUid = typeof data.targetUid === "string" ? data.targetUid : "";
  if (!roomId || !targetUid) reject("invalid-argument", "INVALID_INPUT", "roomId and targetUid required.");

  const meta = await getActiveRoomMeta(roomId);
  if (meta.hostUid !== uid) reject("permission-denied", "NOT_HOST", "Only the host can approve requests.");

  const db = getDatabase();
  const reqSnap = await db.ref(`rooms/${roomId}/joinRequests/${targetUid}`).get();
  if (!reqSnap.exists()) {
    reject("not-found", "REQUEST_NOT_FOUND", "Pending join request not found.");
  }
  const req = reqSnap.val() as {displayName?: string};
  const nowMs = Date.now();

  await db.ref().update({
    [`rooms/${roomId}/verifiedMembers/${targetUid}`]: nowMs,
    [`rooms/${roomId}/participants/${targetUid}`]: {
      uid: targetUid,
      displayName: req.displayName ?? targetUid,
      role: "MEMBER",
      participation: "ACTIVE",
    },
    [`rooms/${roomId}/presence/${targetUid}`]: {state: "CONNECTED", lastChangedMs: nowMs},
    [`rooms/${roomId}/joinRequests/${targetUid}`]: null,
    [`rooms/${roomId}/meta/lastActivityAtMs`]: nowMs,
    [`userRooms/${targetUid}/${roomId}`]: {
      roomId,
      name: meta.name,
      verifiedAtMs: nowMs,
      participation: "ACTIVE",
    },
  });

  return {approved: true};
});

// --- ROOM-03: Accept All Pending Requests ---
export const acceptAll = onCall(async (request) => {
  const {uid} = requireAuth(request);
  const data = (request.data ?? {}) as {roomId?: unknown};
  const roomId = typeof data.roomId === "string" ? data.roomId : "";
  if (!roomId) reject("invalid-argument", "INVALID_INPUT", "roomId is required.");

  const meta = await getActiveRoomMeta(roomId);
  if (meta.hostUid !== uid) reject("permission-denied", "NOT_HOST", "Only the host can approve requests.");

  const db = getDatabase();
  const reqsSnap = await db.ref(`rooms/${roomId}/joinRequests`).get();
  if (!reqsSnap.exists()) return {approvedUids: []};

  const nowMs = Date.now();
  const updates: Record<string, unknown> = {
    [`rooms/${roomId}/meta/lastActivityAtMs`]: nowMs,
  };
  const approvedUids: string[] = [];

  const reqs = reqsSnap.val() as Record<string, {displayName?: string; status?: string}>;
  for (const [targetUid, req] of Object.entries(reqs)) {
    if (req?.status !== "PENDING") continue;
    approvedUids.push(targetUid);
    updates[`rooms/${roomId}/verifiedMembers/${targetUid}`] = nowMs;
    updates[`rooms/${roomId}/participants/${targetUid}`] = {
      uid: targetUid,
      displayName: req.displayName ?? targetUid,
      role: "MEMBER",
      participation: "ACTIVE",
    };
    updates[`rooms/${roomId}/presence/${targetUid}`] = {state: "CONNECTED", lastChangedMs: nowMs};
    updates[`rooms/${roomId}/joinRequests/${targetUid}`] = null;
    updates[`userRooms/${targetUid}/${roomId}`] = {
      roomId,
      name: meta.name,
      verifiedAtMs: nowMs,
      participation: "ACTIVE",
    };
  }

  if (approvedUids.length > 0) await db.ref().update(updates);
  return {approvedUids};
});

// --- ROOM-04: Update Room Entry Settings / Host Fix ---
export const updateRoomSettings = onCall(async (request) => {
  const {uid} = requireAuth(request);
  const data = (request.data ?? {}) as {
    roomId?: unknown;
    entryMode?: unknown;
    fix?: unknown;
  };
  const roomId = typeof data.roomId === "string" ? data.roomId : "";
  if (!roomId) reject("invalid-argument", "INVALID_INPUT", "roomId is required.");

  const meta = await getActiveRoomMeta(roomId);
  if (meta.hostUid !== uid) reject("permission-denied", "NOT_HOST", "Only the host can update settings.");

  const nowMs = Date.now();
  const updatedMeta: RoomMetaRecord = {...meta, lastActivityAtMs: nowMs};
  const updates: Record<string, unknown> = {};

  if (data.entryMode !== undefined && data.entryMode !== null) {
    if (typeof data.entryMode !== "string" || !VALID_ENTRY_MODES.has(data.entryMode)) {
      reject("invalid-argument", "INVALID_INPUT", "Invalid entry mode.");
    }
    updatedMeta.entryMode = data.entryMode;
    if (data.entryMode === "LINK_DISABLED") {
      if (meta.inviteToken) {
        updates[`roomInvites/${meta.inviteToken}`] = null;
        updates[`revokedInvites/${meta.inviteToken}`] = roomId;
      }
      updatedMeta.inviteToken = null;
      updatedMeta.inviteLink = null;
    } else if (!meta.inviteToken) {
      const newToken = generateInviteToken();
      updatedMeta.inviteToken = newToken;
      updatedMeta.inviteLink = `${APP_LINKS_BASE_URL}${newToken}`;
      updates[`roomInvites/${newToken}`] = roomId;
    }
  }

  if (data.fix !== undefined && data.fix !== null) {
    const fixCheck = validateEntrantFix(data.fix);
    if (!fixCheck.ok) reject("failed-precondition", fixCheck.reason, fixCheck.message);
    updates[`rooms/${roomId}/locations/${uid}`] = {
      lat: fixCheck.value.lat,
      lng: fixCheck.value.lng,
      accuracyM: fixCheck.value.accuracyM,
      tsMs: nowMs,
      isMock: false,
    };
    updates[`discoveryIndex/${roomId}`] = {
      lat: fixCheck.value.lat,
      lng: fixCheck.value.lng,
      updatedAtMs: nowMs,
    };
  }

  updates[`rooms/${roomId}/meta`] = updatedMeta;
  await getDatabase().ref().update(updates);
  return updatedMeta;
});

// --- ROOM-12 & ADR-07: Leave Room (revokes reads & deletes live location) ---
export const leaveRoom = onCall(async (request) => {
  const {uid} = requireAuth(request);
  const data = (request.data ?? {}) as {roomId?: unknown};
  const roomId = typeof data.roomId === "string" ? data.roomId : "";
  if (!roomId) reject("invalid-argument", "INVALID_INPUT", "roomId is required.");

  await getActiveRoomMeta(roomId);
  const db = getDatabase();
  const partSnap = await db.ref(`rooms/${roomId}/participants/${uid}`).get();
  if (!partSnap.exists()) {
    reject("failed-precondition", "NOT_MEMBER", "You are not a member of this room.");
  }

  const nowMs = Date.now();
  await db.ref().update({
    [`rooms/${roomId}/participants/${uid}/participation`]: "LEFT",
    [`rooms/${roomId}/presence/${uid}`]: {state: "DISCONNECTED", lastChangedMs: nowMs},
    [`rooms/${roomId}/locations/${uid}`]: null,
    [`rooms/${roomId}/meta/lastActivityAtMs`]: nowMs,
    [`userRooms/${uid}/${roomId}/participation`]: "LEFT",
  });
  return {left: true};
});

// --- ROOM-05: Verified Rejoin (no proximity or approval checks) ---
export const rejoinRoom = onCall(async (request) => {
  const {uid, displayName} = requireAuth(request);
  const data = (request.data ?? {}) as {roomId?: unknown};
  const roomId = typeof data.roomId === "string" ? data.roomId : "";
  if (!roomId) reject("invalid-argument", "INVALID_INPUT", "roomId is required.");

  const meta = await getActiveRoomMeta(roomId);
  const db = getDatabase();
  const verifiedSnap = await db.ref(`rooms/${roomId}/verifiedMembers/${uid}`).get();
  if (!verifiedSnap.exists()) {
    reject("permission-denied", "NOT_VERIFIED", "Only verified members can rejoin this room.");
  }

  const nowMs = Date.now();
  const verifiedAtMs = (verifiedSnap.val() as number) || nowMs;
  const role = uid === meta.hostUid ? "HOST" : "MEMBER";
  const updatedMeta: RoomMetaRecord = {...meta, lastActivityAtMs: nowMs};

  await db.ref().update({
    [`rooms/${roomId}/participants/${uid}`]: {
      uid,
      displayName,
      role,
      participation: "ACTIVE",
    },
    [`rooms/${roomId}/presence/${uid}`]: {state: "CONNECTED", lastChangedMs: nowMs},
    [`rooms/${roomId}/meta/lastActivityAtMs`]: nowMs,
    [`userRooms/${uid}/${roomId}`]: {
      roomId,
      name: meta.name,
      verifiedAtMs,
      participation: "ACTIVE",
    },
  });
  return updatedMeta;
});

// --- ROOM-08: End Room & Delete All Shared Data ---
export const endRoom = onCall(async (request) => {
  const {uid} = requireAuth(request);
  const data = (request.data ?? {}) as {roomId?: unknown};
  const roomId = typeof data.roomId === "string" ? data.roomId : "";
  if (!roomId) reject("invalid-argument", "INVALID_INPUT", "roomId is required.");

  const meta = await getActiveRoomMeta(roomId);
  if (meta.hostUid !== uid) reject("permission-denied", "NOT_HOST", "Only the host can end the room.");

  const db = getDatabase();
  const [verifiedSnap, partSnap] = await Promise.all([
    db.ref(`rooms/${roomId}/verifiedMembers`).get(),
    db.ref(`rooms/${roomId}/participants`).get(),
  ]);

  const memberUids = new Set<string>();
  if (verifiedSnap.exists()) {
    Object.keys(verifiedSnap.val() as Record<string, unknown>).forEach((k) => memberUids.add(k));
  }
  if (partSnap.exists()) {
    Object.keys(partSnap.val() as Record<string, unknown>).forEach((k) => memberUids.add(k));
  }

  const updates: Record<string, unknown> = {
    [`rooms/${roomId}`]: null,
    [`roomCodes/${meta.code}`]: null,
    [`discoveryIndex/${roomId}`]: null,
  };
  if (meta.inviteToken) updates[`roomInvites/${meta.inviteToken}`] = null;
  for (const memberUid of memberUids) {
    updates[`userRooms/${memberUid}/${roomId}`] = null;
  }

  await db.ref().update(updates);
  return {ended: true};
});