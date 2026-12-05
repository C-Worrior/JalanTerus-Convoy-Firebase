export const MAX_FIX_AGE_MS = 30_000;
export const MAX_ACCURACY_M = 50;
export const MAX_JOIN_DISTANCE_M = 100;
export const DISCOVERY_RADIUS_M = 200;

export interface EntrantFixInput {
  lat: number;
  lng: number;
  accuracyM: number;
  ageMs: number;
  isMock: boolean;
}

export interface StoredLocationFix {
  lat: number;
  lng: number;
  accuracyM: number;
  tsMs: number;
  isMock: boolean;
}

export type ValidationResult<T> =
  | {ok: true; value: T}
  | {ok: false; reason: string; message: string};

const EARTH_RADIUS_M = 6_371_000;

export function isValidCoord(lat: number, lng: number): boolean {
  return (
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    lat >= -90 &&
    lat <= 90 &&
    lng >= -180 &&
    lng <= 180
  );
}

export function haversineMeters(
  lat1: number,
  lng1: number,
  lat2: number,
  lng2: number,
): number {
  const toRad = (deg: number): number => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export function validateEntrantFix(fix: unknown): ValidationResult<EntrantFixInput> {
  if (!fix || typeof fix !== "object") {
    return {ok: false, reason: "INVALID_INPUT", message: "Location fix is required."};
  }
  const f = fix as Partial<EntrantFixInput>;
  if (
    typeof f.lat !== "number" ||
    typeof f.lng !== "number" ||
    typeof f.accuracyM !== "number" ||
    typeof f.ageMs !== "number" ||
    typeof f.isMock !== "boolean" ||
    !isValidCoord(f.lat, f.lng) ||
    !Number.isFinite(f.accuracyM) ||
    f.accuracyM < 0 ||
    !Number.isFinite(f.ageMs) ||
    f.ageMs < 0
  ) {
    return {ok: false, reason: "INVALID_INPUT", message: "Invalid location fix."};
  }
  if (f.isMock) {
    return {
      ok: false,
      reason: "LOCATION_MOCK",
      message: "Turn off mock location apps to join or create a convoy room.",
    };
  }
  if (f.ageMs > MAX_FIX_AGE_MS) {
    return {
      ok: false,
      reason: "LOCATION_STALE",
      message: "Your GPS fix is too old. Wait for a fresh signal and retry.",
    };
  }
  if (f.accuracyM > MAX_ACCURACY_M) {
    return {
      ok: false,
      reason: "LOCATION_INACCURATE",
      message: "GPS accuracy is too low. Move to an open area and retry.",
    };
  }
  return {
    ok: true,
    value: {
      lat: f.lat,
      lng: f.lng,
      accuracyM: f.accuracyM,
      ageMs: f.ageMs,
      isMock: f.isMock,
    },
  };
}

export function isHostFixValid(
  hostFix: StoredLocationFix | null | undefined,
  nowMs: number,
): hostFix is StoredLocationFix {
  if (!hostFix) return false;
  if (hostFix.isMock) return false;
  if (!isValidCoord(hostFix.lat, hostFix.lng)) return false;
  if (hostFix.accuracyM < 0 || hostFix.accuracyM > MAX_ACCURACY_M) return false;
  const ageMs = nowMs - hostFix.tsMs;
  return ageMs >= 0 && ageMs <= MAX_FIX_AGE_MS;
}

export function validateFirstJoinProximity(
  entrantFix: unknown,
  hostFix: StoredLocationFix | null | undefined,
  nowMs: number,
): ValidationResult<number> {
  const entrantCheck = validateEntrantFix(entrantFix);
  if (!entrantCheck.ok) return entrantCheck;

  if (!isHostFixValid(hostFix, nowMs)) {
    return {
      ok: false,
      reason: "HOST_LOCATION_UNAVAILABLE",
      message: "Host location is currently unavailable. Ask the host to refresh GPS.",
    };
  }

  const dist = haversineMeters(
    entrantCheck.value.lat,
    entrantCheck.value.lng,
    hostFix.lat,
    hostFix.lng,
  );
  if (dist > MAX_JOIN_DISTANCE_M) {
    return {
      ok: false,
      reason: "TOO_FAR",
      message: "Move closer to the host to join this convoy room.",
    };
  }
  return {ok: true, value: dist};
}