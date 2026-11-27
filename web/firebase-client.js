import { initializeApp } from "https://www.gstatic.com/firebasejs/11.1.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signOut,
  onAuthStateChanged
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-auth.js";
import {
  initializeFirestore,
  collection,
  doc,
  onSnapshot,
  runTransaction,
  addDoc,
  updateDoc,
  deleteDoc,
  query,
  where,
  serverTimestamp
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-firestore.js";

export const DEFAULT_FIREBASE_CONFIG = {
  apiKey: "AIzaSyC6A2JkoqsZM-WuC-MWQj71zo-ve8J8tMY",
  authDomain: "gen-lang-client-0519044466.firebaseapp.com",
  projectId: "gen-lang-client-0519044466",
  storageBucket: "gen-lang-client-0519044466.firebasestorage.app",
  messagingSenderId: "362876731963",
  appId: "1:362876731963:web:carepulse"
};

export const DEFAULT_DATABASE_ID =
  "ai-studio-android-carepuls-290dbfff-e3a6-4ae6-bf1c-360f2797ef74";

const CUSTOM_CFG_KEY = "carepulse_custom_firebase_config_v1";

export function loadActiveFirebaseSettings() {
  try {
    const raw = localStorage.getItem(CUSTOM_CFG_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (parsed?.apiKey && parsed?.authDomain && parsed?.projectId) {
        return {
          isCustom: true,
          config: {
            apiKey: String(parsed.apiKey).trim(),
            authDomain: String(parsed.authDomain).trim(),
            projectId: String(parsed.projectId).trim(),
            storageBucket: String(parsed.storageBucket || `${parsed.projectId}.firebasestorage.app`).trim(),
            messagingSenderId: String(parsed.messagingSenderId || "").trim(),
            appId: String(parsed.appId || `1:000000:web:${parsed.projectId}`).trim()
          },
          databaseId: String(parsed.databaseId || "(default)").trim() || "(default)"
        };
      }
    }
  } catch {
    // Ignore malformed local override
  }
  return {
    isCustom: false,
    config: DEFAULT_FIREBASE_CONFIG,
    databaseId: DEFAULT_DATABASE_ID
  };
}

export function saveCustomFirebaseSettings(cfg) {
  localStorage.setItem(CUSTOM_CFG_KEY, JSON.stringify(cfg));
}

export function clearCustomFirebaseSettings() {
  localStorage.removeItem(CUSTOM_CFG_KEY);
}

const activeSettings = loadActiveFirebaseSettings();
export const FIREBASE_CONFIG = activeSettings.config;
export const FIRESTORE_DATABASE_ID = activeSettings.databaseId;
export const IS_CUSTOM_FIREBASE = activeSettings.isCustom;

const app = initializeApp(FIREBASE_CONFIG);
export const auth = getAuth(app);
export const db =
  FIRESTORE_DATABASE_ID === "(default)"
    ? initializeFirestore(app, {})
    : initializeFirestore(app, {}, FIRESTORE_DATABASE_ID);

const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: "select_account" });

export function observeAuth(callback) {
  return onAuthStateChanged(auth, callback);
}

export async function resolveRedirectSignIn() {
  try {
    return await getRedirectResult(auth);
  } catch (err) {
    return null;
  }
}

export async function signInWithGoogle() {
  try {
    const result = await signInWithPopup(auth, googleProvider);
    return { ok: true, user: result.user };
  } catch (err) {
    const code = err?.code || "";
    if (code === "auth/popup-blocked") {
      await signInWithRedirect(auth, googleProvider);
      return { ok: true, redirected: true };
    }
    if (code === "auth/unauthorized-domain") {
      const host = window.location.hostname || "your-site.vercel.app";
      return {
        ok: false,
        code,
        host,
        projectId: FIREBASE_CONFIG.projectId,
        message: `Google Sign-In requires "${host}" in Firebase Authorized Domains.`
      };
    }
    if (code === "auth/popup-closed-by-user") {
      return { ok: false, code, message: "Sign-in window was closed before completing." };
    }
    return {
      ok: false,
      code,
      message: err?.message || "Could not sign in with Google."
    };
  }
}

export async function signOutUser() {
  await signOut(auth);
}

export function subscribeVaultConfig(uid, onData, onError) {
  const ref = doc(db, "users", uid, "vault", "config");
  return onSnapshot(
    ref,
    (snap) => {
      onData(snap.exists() ? { id: snap.id, ...snap.data() } : null);
    },
    (err) => onError?.(err)
  );
}

export function subscribeHealthRecords(uid, onData, onError) {
  const col = collection(db, "users", uid, "health_records");
  return onSnapshot(
    col,
    (snap) => {
      const list = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      onData(list);
    },
    (err) => onError?.(err)
  );
}

export function subscribeTrialProgram(onData, onError) {
  const ref = doc(db, "trial_program", "founders_10000");
  return onSnapshot(
    ref,
    (snap) => {
      onData(snap.exists() ? snap.data() : null);
    },
    (err) => onError?.(err)
  );
}

export function subscribeOwnedCaregiverShares(uid, onData, onError) {
  const col = collection(db, "caregiver_shares");
  const q = query(col, where("ownerUid", "==", uid));
  return onSnapshot(
    q,
    (snap) => {
      onData(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
    },
    (err) => onError?.(err)
  );
}

export function subscribeAuthorizedCaregiverShares(email, onData, onError) {
  const cleanEmail = (email || "").trim().toLowerCase();
  if (!cleanEmail) {
    onData([]);
    return () => {};
  }
  const col = collection(db, "caregiver_shares");
  const q = query(col, where("caregiverEmail", "==", cleanEmail));
  return onSnapshot(
    q,
    (snap) => {
      onData(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
    },
    (err) => onError?.(err)
  );
}

export async function createVaultConfig({
  userId,
  wrappedKey,
  salt,
  hasCustomPin,
  fontScaleLevel,
  biometricEnabled,
  dailyReminderHour,
  dailyReminderMinute
}) {
  const vaultRef = doc(db, "users", userId, "vault", "config");
  const trialMetaRef = doc(db, "trial_program", "founders_10000");

  return runTransaction(db, async (tx) => {
    const metaSnap = await tx.get(trialMetaRef);
    const nowMillis = Date.now();
    const trialDurationMillis = 90 * 24 * 60 * 60 * 1000;

    let planType = "MONTHLY_500";
    let trialStartMillis = 0;
    let trialEndMillis = 0;
    let founderSlotNumber = 0;

    if (!metaSnap.exists()) {
      tx.set(trialMetaRef, {
        claimedCount: 1,
        maxUsers: 10000,
        updatedAt: serverTimestamp()
      });
      planType = "TRIAL_3M";
      trialStartMillis = nowMillis;
      trialEndMillis = nowMillis + trialDurationMillis;
      founderSlotNumber = 1;
    } else {
      const currentClaimed = Number(metaSnap.data()?.claimedCount ?? 10000);
      if (currentClaimed < 10000) {
        const nextSlot = currentClaimed + 1;
        tx.update(trialMetaRef, {
          claimedCount: nextSlot,
          updatedAt: serverTimestamp()
        });
        planType = "TRIAL_3M";
        trialStartMillis = nowMillis;
        trialEndMillis = nowMillis + trialDurationMillis;
        founderSlotNumber = nextSlot;
      }
    }

    tx.set(vaultRef, {
      userId,
      wrappedKey,
      salt,
      hasCustomPin: Boolean(hasCustomPin),
      planType,
      trialStartMillis,
      trialEndMillis,
      founderSlotNumber,
      fontScaleLevel: Math.min(2, Math.max(0, Number(fontScaleLevel) || 1)),
      biometricEnabled: Boolean(biometricEnabled),
      dailyReminderHour: Math.min(23, Math.max(0, Number(dailyReminderHour) || 20)),
      dailyReminderMinute: Math.min(59, Math.max(0, Number(dailyReminderMinute) || 30)),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    return { planType, founderSlotNumber };
  });
}

export async function updateVaultPreferences(userId, updates) {
  const ref = doc(db, "users", userId, "vault", "config");
  const payload = { updatedAt: serverTimestamp() };
  if (updates.planType !== undefined) payload.planType = updates.planType;
  if (updates.fontScaleLevel !== undefined) {
    payload.fontScaleLevel = Math.min(2, Math.max(0, Number(updates.fontScaleLevel)));
  }
  if (updates.biometricEnabled !== undefined) {
    payload.biometricEnabled = Boolean(updates.biometricEnabled);
  }
  if (updates.dailyReminderHour !== undefined) {
    payload.dailyReminderHour = Math.min(23, Math.max(0, Number(updates.dailyReminderHour)));
  }
  if (updates.dailyReminderMinute !== undefined) {
    payload.dailyReminderMinute = Math.min(59, Math.max(0, Number(updates.dailyReminderMinute)));
  }
  await updateDoc(ref, payload);
}

export async function updateVaultKeyWrapping(userId, wrappedKey, salt, hasCustomPin) {
  const ref = doc(db, "users", userId, "vault", "config");
  await updateDoc(ref, {
    wrappedKey,
    salt,
    hasCustomPin: Boolean(hasCustomPin),
    updatedAt: serverTimestamp()
  });
}

export async function verifyVaultServerSync(userId) {
  const ref = doc(db, "users", userId, "vault", "config");
  await updateDoc(ref, { updatedAt: serverTimestamp() });
}

export async function upsertHealthRecord(userId, recordId, recordType, dateKey, encryptedPayload) {
  const col = collection(db, "users", userId, "health_records");
  const safeDateKey = String(dateKey || "").slice(0, 32);
  if (!recordId) {
    const ref = await addDoc(col, {
      userId,
      recordType,
      dateKey: safeDateKey,
      encryptedPayload,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
    return ref.id;
  } else {
    const ref = doc(db, "users", userId, "health_records", recordId);
    await updateDoc(ref, {
      dateKey: safeDateKey,
      encryptedPayload,
      updatedAt: serverTimestamp()
    });
    return recordId;
  }
}

export async function deleteHealthRecord(userId, recordId) {
  const ref = doc(db, "users", userId, "health_records", recordId);
  await deleteDoc(ref);
}

export async function createCaregiverShare({
  ownerUid,
  ownerName,
  caregiverEmail,
  caregiverName,
  caregiverPhone,
  autoSmsOnMissed,
  recentHistory,
  upcomingAppointments
}) {
  const col = collection(db, "caregiver_shares");
  await addDoc(col, {
    ownerUid,
    ownerName: String(ownerName || "CarePulse Member").trim().slice(0, 100),
    caregiverEmail: String(caregiverEmail || "").trim().toLowerCase().slice(0, 120),
    caregiverName: String(caregiverName || "").trim().slice(0, 80),
    caregiverPhone: String(caregiverPhone || "").trim().slice(0, 30),
    autoSmsOnMissed: Boolean(autoSmsOnMissed),
    recentHistory: (recentHistory || []).slice(0, 60),
    upcomingAppointments: (upcomingAppointments || []).slice(0, 30),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function updateCaregiverShareSettings(shareId, caregiverName, caregiverPhone, autoSmsOnMissed) {
  const ref = doc(db, "caregiver_shares", shareId);
  await updateDoc(ref, {
    caregiverName: String(caregiverName || "").trim().slice(0, 80),
    caregiverPhone: String(caregiverPhone || "").trim().slice(0, 30),
    autoSmsOnMissed: Boolean(autoSmsOnMissed),
    updatedAt: serverTimestamp()
  });
}

export async function syncCaregiverSummary(shareId, ownerName, recentHistory, upcomingAppointments) {
  const ref = doc(db, "caregiver_shares", shareId);
  await updateDoc(ref, {
    ownerName: String(ownerName || "CarePulse Member").trim().slice(0, 100),
    recentHistory: (recentHistory || []).slice(0, 60),
    upcomingAppointments: (upcomingAppointments || []).slice(0, 30),
    updatedAt: serverTimestamp()
  });
}

export async function deleteCaregiverShare(shareId) {
  const ref = doc(db, "caregiver_shares", shareId);
  await deleteDoc(ref);
}
