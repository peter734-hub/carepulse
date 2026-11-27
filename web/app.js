import {
  generateRandomMasterKey,
  generateSalt,
  generateRecoveryCode,
  encryptText,
  decryptText,
  wrapMasterKeyWithSecret,
  unwrapMasterKeyWithSecret,
  bytesToBase64,
  base64ToBytes,
  cacheSessionMasterKey,
  loadSessionMasterKey,
  loadSessionRecoveryCode,
  clearSessionVault
} from "./crypto.js";
import {
  observeAuth,
  resolveRedirectSignIn,
  signInWithGoogle,
  signOutUser,
  subscribeVaultConfig,
  subscribeHealthRecords,
  subscribeTrialProgram,
  subscribeOwnedCaregiverShares,
  subscribeAuthorizedCaregiverShares,
  createVaultConfig,
  updateVaultPreferences,
  updateVaultKeyWrapping,
  verifyVaultServerSync,
  upsertHealthRecord,
  deleteHealthRecord,
  createCaregiverShare,
  updateCaregiverShareSettings,
  syncCaregiverSummary,
  deleteCaregiverShare,
  FIREBASE_CONFIG,
  IS_CUSTOM_FIREBASE,
  saveCustomFirebaseSettings,
  clearCustomFirebaseSettings
} from "./firebase-client.js";

// --- CONSTANTS & CATALOGS ---
const TAB_META = {
  SCHEDULE: { title: "Pill Schedule" },
  HISTORY: { title: "Medication History" },
  DOCTOR_NOTES: { title: "Doctor Notes" },
  SOS: { title: "SOS Safety" },
  REPORTS: { title: "Labs & Visits" },
  WOMENS_CARE: { title: "Women's Care" }
};

const SCALE_LABELS = ["Standard", "Large", "Extra Large"];
const INTERVALS = [
  { key: "MORNING", label: "Morning", hour: 8, minute: 0 },
  { key: "AFTERNOON", label: "Afternoon", hour: 13, minute: 0 },
  { key: "EVENING", label: "Evening", hour: 18, minute: 0 },
  { key: "BEDTIME", label: "Bedtime", hour: 21, minute: 30 }
];
const SYMPTOM_OPTIONS = [
  "Cramps",
  "Fatigue",
  "Headache",
  "Mood Shift",
  "Hot Flashes",
  "Backache"
];
const FLOW_OPTIONS = [
  { key: "NONE", label: "None" },
  { key: "LIGHT", label: "Light" },
  { key: "MEDIUM", label: "Medium" },
  { key: "HEAVY", label: "Heavy" }
];
const PLANS = [
  {
    code: "TRIAL_3M",
    title: "3-Month Free Trial",
    price: "₹0 · 3 Months",
    desc: "First 10,000 users: zero card charges and no bank information required."
  },
  {
    code: "MONTHLY_500",
    title: "Monthly Care Plan",
    price: "₹500 / month",
    desc: "Full pill timetable, alarms, low-stock refill notices, SOS GPS & encrypted sync."
  },
  {
    code: "ANNUAL_5000",
    title: "Annual Care Plan",
    price: "₹5,000 / year",
    desc: "Save ₹1,000/yr + 24/7 Priority Family & Caregiver Support included."
  }
];

const DEMO_STORAGE_KEY = "carepulse_offline_demo_v1";

// --- APPLICATION STATE ---
const state = {
  mode: "auth", // 'auth' | 'vault' | 'cloud' | 'demo'
  user: null,
  vaultConfig: null,
  masterKey: null,
  recoveryCode: null,
  trialClaimedCount: 0,
  activeTab: "SCHEDULE",
  fontScaleLevel: 1,
  selectedDateIso: toIsoDate(new Date()),
  scheduleMonth: startOfMonth(new Date()),
  historyMonth: startOfMonth(new Date()),
  cycleMonth: startOfMonth(new Date()),
  medications: [],
  medLogs: [],
  doctorNotes: [],
  sosContacts: [],
  appointments: [],
  labReports: [],
  cycleEntries: [],
  ownedShares: [],
  incomingShares: [],
  rawRecordsCache: new Map(),
  lastFiredMinuteKey: "",
  lastSosMessage: "",
  onModalRefresh: null,
  unsubs: []
};

// --- DOM HELPERS (SAFE, NO RAW USER HTML INTERPOLATION) ---
const $ = (id) => document.getElementById(id);

function el(tag, props = {}, children = []) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(props)) {
    if (v === null || v === undefined) continue;
    if (k === "className") node.className = v;
    else if (k === "textContent") node.textContent = String(v);
    else if (k === "dataset") Object.assign(node.dataset, v);
    else if (k === "checked" || k === "disabled" || k === "required" || k === "selected") {
      node[k] = Boolean(v);
    } else if (k.startsWith("on") && typeof v === "function") {
      node.addEventListener(k.slice(2).toLowerCase(), v);
    } else {
      node.setAttribute(k, String(v));
    }
  }
  const list = Array.isArray(children) ? children : [children];
  for (const child of list) {
    if (child === null || child === undefined || child === false) continue;
    node.appendChild(typeof child === "string" ? document.createTextNode(child) : child);
  }
  return node;
}

function announce(msg) {
  const live = $("sr-live");
  if (live) {
    live.textContent = "";
    setTimeout(() => {
      live.textContent = msg;
    }, 30);
  }
}

// --- DATE HELPERS ---
function pad2(n) {
  return String(n).padStart(2, "0");
}

function toIsoDate(d) {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
}

function parseIsoDate(iso) {
  const [y, m, d] = (iso || "").split("-").map(Number);
  if (!y || !m || !d) return new Date();
  return new Date(y, m - 1, d);
}

function startOfMonth(d) {
  return new Date(d.getFullYear(), d.getMonth(), 1);
}

function addMonths(d, delta) {
  return new Date(d.getFullYear(), d.getMonth() + delta, 1);
}

function formatMonthYear(d) {
  return d.toLocaleDateString(undefined, { month: "long", year: "numeric" });
}

function formatPrettyDate(iso) {
  if (!iso) return "";
  return parseIsoDate(iso).toLocaleDateString(undefined, {
    weekday: "short",
    month: "short",
    day: "numeric",
    year: "numeric"
  });
}

function formatTime12(hour, minute) {
  const h = Number(hour) || 0;
  const m = Number(minute) || 0;
  const suffix = h >= 12 ? "PM" : "AM";
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return `${h12}:${pad2(m)} ${suffix}`;
}

function daysBetweenIso(fromIso, toIso) {
  const a = parseIsoDate(fromIso);
  const b = parseIsoDate(toIso);
  return Math.round((b - a) / 86400000);
}

function uid() {
  return crypto.randomUUID ? crypto.randomUUID().replace(/-/g, "").slice(0, 20) : String(Date.now());
}

// --- AUDIO CHIME & NOTIFICATIONS ---
function playGentleChime() {
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const notes = [523.25, 659.25, 783.99, 1046.5];
    notes.forEach((freq, idx) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "sine";
      osc.frequency.value = freq;
      const start = ctx.currentTime + idx * 0.2;
      gain.gain.setValueAtTime(0.001, start);
      gain.gain.exponentialRampToValueAtTime(0.18, start + 0.04);
      gain.gain.exponentialRampToValueAtTime(0.001, start + 0.45);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(start);
      osc.stop(start + 0.48);
    });
  } catch {
    // Audio playback blocked before user gesture
  }
}

function triggerAlarmAlert(title, body, withChime = true) {
  if (withChime) playGentleChime();
  $("alarm-banner-title").textContent = title;
  $("alarm-banner-body").textContent = body;
  $("alarm-banner").hidden = false;
  announce(`${title}. ${body}`);
  if ("Notification" in window && Notification.permission === "granted") {
    try {
      new Notification(title, { body, icon: "/favicon.svg" });
    } catch {
      // Ignore browser notification failure
    }
  }
}

// --- SYNC INDICATOR & CHECKMARK FEEDBACK ---
let syncToastTimer = null;
function setSyncStatus(kind, label) {
  const pill = $("sync-pill-btn");
  pill.className = `sync-pill ${kind}`;
  $("sync-pill-icon").textContent =
    kind === "sync-ok" ? "✓" : kind === "sync-busy" ? "⟳" : "⚠";
  $("sync-pill-text").textContent = label;
}

function showSyncConfirmation(title, subtitle) {
  const banner = $("sync-toast-banner");
  $("sync-toast-title").textContent = title;
  $("sync-toast-sub").textContent = subtitle;
  // Reset SVG stroke animation cleanly
  const check = banner.querySelector(".checkmark-check");
  if (check) {
    check.style.animation = "none";
    void check.getBoundingClientRect();
    check.style.animation = "";
  }
  banner.hidden = false;
  clearTimeout(syncToastTimer);
  syncToastTimer = setTimeout(() => {
    banner.hidden = true;
  }, 4200);
}

// --- FONT SCALE & TAB SWITCHING ---
function applyFontScale(level) {
  const clamped = Math.min(2, Math.max(0, Number(level) || 0));
  state.fontScaleLevel = clamped;
  document.body.dataset.scale = String(clamped);
  $("font-cycle-label").textContent = SCALE_LABELS[clamped];
  document.querySelectorAll("[data-scale-btn]").forEach((btn) => {
    btn.classList.toggle("is-active", Number(btn.dataset.scaleBtn) === clamped);
  });
}

function switchTab(tabKey) {
  if (!TAB_META[tabKey]) return;
  state.activeTab = tabKey;
  document.body.dataset.tab = tabKey;
  $("active-tab-title").textContent = TAB_META[tabKey].title;
  document.querySelectorAll("[data-tab-btn]").forEach((btn) => {
    btn.classList.toggle("is-active", btn.dataset.tabBtn === tabKey);
  });
  renderActiveTab();
  announce(`Opened ${TAB_META[tabKey].title}`);
}

// --- MODAL MANAGEMENT ---
function openModal(title, contentNode) {
  $("modal-title").textContent = title;
  const body = $("modal-body");
  body.replaceChildren(contentNode);
  $("modal-backdrop").hidden = false;
}

function closeModal() {
  state.onModalRefresh = null;
  $("modal-backdrop").hidden = true;
  $("modal-body").replaceChildren();
}

// --- DERIVED CALCULATIONS ---
function isMedicationScheduledOn(med, dateIso) {
  if (med.startDateIso && dateIso < med.startDateIso) return false;
  if (med.endDateIso && dateIso > med.endDateIso) return false;
  return true;
}

function computeStreakStats() {
  const todayIso = toIsoDate(new Date());
  const todayMeds = state.medications.filter((m) => isMedicationScheduledOn(m, todayIso));
  const logLookup = new Map();
  for (const log of state.medLogs) {
    logLookup.set(`${log.dateIso}|${log.medicationId}`, log.status);
  }
  const takenToday = todayMeds.filter(
    (m) => logLookup.get(`${todayIso}|${m.id}`) === "TAKEN"
  ).length;
  const scheduledToday = todayMeds.length;
  const regimenCompletedToday = scheduledToday > 0 && takenToday === scheduledToday;

  let consecutiveDays = 0;
  if (state.medications.length > 0) {
    const startOffset = regimenCompletedToday ? 0 : 1;
    for (let offset = startOffset; offset < 365; offset++) {
      const d = new Date();
      d.setDate(d.getDate() - offset);
      const iso = toIsoDate(d);
      const due = state.medications.filter((m) => isMedicationScheduledOn(m, iso));
      if (due.length === 0) break;
      const allTaken = due.every((m) => logLookup.get(`${iso}|${m.id}`) === "TAKEN");
      if (allTaken) consecutiveDays++;
      else break;
    }
  }

  return {
    consecutiveDays,
    scheduledToday,
    takenToday,
    regimenCompletedToday,
    progress: scheduledToday > 0 ? Math.min(1, takenToday / scheduledToday) : 0
  };
}

function getLowStockMedications() {
  return state.medications.filter(
    (m) => Number(m.remainingPills ?? 30) <= Number(m.lowStockThreshold ?? 5)
  );
}

// --- PERSISTENCE (CLOUD E2EE & OFFLINE DEMO) ---
function clearCloudSubscriptions() {
  while (state.unsubs.length > 0) {
    const fn = state.unsubs.pop();
    try {
      fn?.();
    } catch {
      // Ignore
    }
  }
}

function saveDemoSnapshot() {
  if (state.mode !== "demo") return;
  const payload = {
    fontScaleLevel: state.fontScaleLevel,
    planType: state.vaultConfig?.planType || "TRIAL_3M",
    dailyReminderHour: state.vaultConfig?.dailyReminderHour ?? 20,
    dailyReminderMinute: state.vaultConfig?.dailyReminderMinute ?? 30,
    medications: state.medications,
    medLogs: state.medLogs,
    doctorNotes: state.doctorNotes,
    sosContacts: state.sosContacts,
    appointments: state.appointments,
    labReports: state.labReports,
    cycleEntries: state.cycleEntries,
    ownedShares: state.ownedShares
  };
  localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify(payload));
}

function seedDemoData() {
  const todayIso = toIsoDate(new Date());
  const nextAppt = new Date();
  nextAppt.setDate(nextAppt.getDate() + 5);
  return {
    fontScaleLevel: 1,
    planType: "TRIAL_3M",
    dailyReminderHour: 20,
    dailyReminderMinute: 30,
    medications: [
      {
        id: "demo_med_1",
        name: "Amlodipine",
        dosage: "5 mg · 1 tablet",
        instructions: "Take after breakfast with water",
        interval: "MORNING",
        hour: 8,
        minute: 0,
        alarmEnabled: true,
        startDateIso: todayIso,
        endDateIso: "",
        remainingPills: 4,
        pillsPerDose: 1,
        lowStockThreshold: 5
      },
      {
        id: "demo_med_2",
        name: "Metformin",
        dosage: "500 mg · 1 tablet",
        instructions: "Take with evening meal",
        interval: "EVENING",
        hour: 19,
        minute: 0,
        alarmEnabled: true,
        startDateIso: todayIso,
        endDateIso: "",
        remainingPills: 24,
        pillsPerDose: 1,
        lowStockThreshold: 5
      }
    ],
    medLogs: [],
    doctorNotes: [
      {
        id: "demo_note_1",
        doctorName: "Dr. Meera Nair",
        specialty: "Cardiology & Senior Care",
        visitDateIso: todayIso,
        summary: "Blood pressure steady at 124/78 mmHg.",
        instructions: "Continue morning walk for 20 minutes and keep hydrated."
      }
    ],
    sosContacts: [
      {
        id: "demo_sos_1",
        name: "Rohan Sharma",
        relationship: "Son",
        phoneNumber: "+91 98765 43210",
        primaryContact: true
      }
    ],
    appointments: [
      {
        id: "demo_appt_1",
        doctorName: "Dr. Meera Nair",
        clinic: "Apollo Senior Clinic",
        dateIso: toIsoDate(nextAppt),
        hour: 10,
        minute: 30,
        purpose: "Quarterly BP & lab review",
        alertEnabled: true
      }
    ],
    labReports: [],
    cycleEntries: [],
    ownedShares: []
  };
}

function enterDemoMode() {
  clearCloudSubscriptions();
  state.mode = "demo";
  state.user = { uid: "demo", displayName: "Offline Preview", email: "preview@local" };
  let loaded = null;
  try {
    const raw = localStorage.getItem(DEMO_STORAGE_KEY);
    if (raw) loaded = JSON.parse(raw);
  } catch {
    loaded = null;
  }
  const data = loaded || seedDemoData();
  state.vaultConfig = {
    planType: data.planType || "TRIAL_3M",
    founderSlotNumber: 1,
    trialStartMillis: Date.now(),
    trialEndMillis: Date.now() + 90 * 86400000,
    dailyReminderHour: data.dailyReminderHour ?? 20,
    dailyReminderMinute: data.dailyReminderMinute ?? 30,
    fontScaleLevel: data.fontScaleLevel ?? 1
  };
  state.medications = data.medications || [];
  state.medLogs = data.medLogs || [];
  state.doctorNotes = data.doctorNotes || [];
  state.sosContacts = data.sosContacts || [];
  state.appointments = data.appointments || [];
  state.labReports = data.labReports || [];
  state.cycleEntries = data.cycleEntries || [];
  state.ownedShares = data.ownedShares || [];
  state.incomingShares = [];
  if (!loaded) saveDemoSnapshot();

  applyFontScale(state.vaultConfig.fontScaleLevel);
  $("rail-user-label").textContent = "Offline Preview (Local)";
  setSyncStatus("sync-offline", "Local Preview");
  showScreen("app");
  renderActiveTab();
}

async function saveEncryptedRecord(recordType, recordId, dateKey, obj) {
  if (state.mode === "demo") {
    const id = recordId || uid();
    const entry = { ...obj, id };
    const mapByType = {
      MEDICATION: "medications",
      MED_LOG: "medLogs",
      DOCTOR_NOTE: "doctorNotes",
      SOS_CONTACT: "sosContacts",
      APPOINTMENT: "appointments",
      LAB_REPORT: "labReports",
      CYCLE_ENTRY: "cycleEntries"
    };
    const key = mapByType[recordType];
    const arr = state[key];
    const idx = arr.findIndex((x) => x.id === id);
    if (idx >= 0) arr[idx] = entry;
    else arr.push(entry);
    saveDemoSnapshot();
    renderActiveTab();
    return id;
  }

  setSyncStatus("sync-busy", "Encrypting...");
  const json = JSON.stringify(obj);
  const encryptedPayload = await encryptText(json, state.masterKey);
  const savedId = await upsertHealthRecord(
    state.user.uid,
    recordId,
    recordType,
    dateKey,
    encryptedPayload
  );
  setSyncStatus("sync-ok", "Synced");
  showSyncConfirmation("Encrypted & Saved to Cloud", "Your health record is safely backed up.");
  return savedId;
}

async function removeRecord(recordType, recordId) {
  if (state.mode === "demo") {
    const mapByType = {
      MEDICATION: "medications",
      MED_LOG: "medLogs",
      DOCTOR_NOTE: "doctorNotes",
      SOS_CONTACT: "sosContacts",
      APPOINTMENT: "appointments",
      LAB_REPORT: "labReports",
      CYCLE_ENTRY: "cycleEntries"
    };
    const key = mapByType[recordType];
    state[key] = state[key].filter((x) => x.id !== recordId);
    saveDemoSnapshot();
    renderActiveTab();
    return;
  }

  setSyncStatus("sync-busy", "Syncing...");
  await deleteHealthRecord(state.user.uid, recordId);
  setSyncStatus("sync-ok", "Synced");
  showSyncConfirmation("Cloud Updated", "Record removed across your synced devices.");
}

async function syncCaregiverSummariesNow() {
  if (state.mode !== "cloud" || state.ownedShares.length === 0) return;
  const recentHistory = [...state.medLogs]
    .sort((a, b) => (b.loggedAtMillis || 0) - (a.loggedAtMillis || 0))
    .slice(0, 30)
    .map((l) => `${l.dateIso} · ${l.medicationName} (${l.status})`);
  const todayIso = toIsoDate(new Date());
  const upcomingAppointments = state.appointments
    .filter((a) => a.dateIso >= todayIso)
    .sort((a, b) => a.dateIso.localeCompare(b.dateIso))
    .slice(0, 15)
    .map((a) => `${a.dateIso} ${formatTime12(a.hour, a.minute)} · ${a.doctorName} (${a.clinic})`);
  const ownerName = state.user?.displayName || state.user?.email || "CarePulse Member";

  for (const share of state.ownedShares) {
    try {
      await syncCaregiverSummary(share.id, ownerName, recentHistory, upcomingAppointments);
    } catch {
      // Ignore individual share update failure
    }
  }
}

async function decryptAndApplyHealthRecords(rawDocs) {
  if (!state.masterKey) return;
  const meds = [];
  const logs = [];
  const notes = [];
  const sos = [];
  const appts = [];
  const labs = [];
  const cycles = [];

  for (const docItem of rawDocs) {
    let parsed = null;
    const cached = state.rawRecordsCache.get(docItem.id);
    if (cached && cached.cipher === docItem.encryptedPayload) {
      parsed = cached.parsed;
    } else {
      const plain = await decryptText(docItem.encryptedPayload, state.masterKey);
      if (plain) {
        try {
          parsed = JSON.parse(plain);
          state.rawRecordsCache.set(docItem.id, { cipher: docItem.encryptedPayload, parsed });
        } catch {
          parsed = null;
        }
      }
    }
    if (!parsed) continue;
    const item = { ...parsed, id: docItem.id };
    switch (docItem.recordType) {
      case "MEDICATION":
        meds.push(item);
        break;
      case "MED_LOG":
        logs.push(item);
        break;
      case "DOCTOR_NOTE":
        notes.push(item);
        break;
      case "SOS_CONTACT":
        sos.push(item);
        break;
      case "APPOINTMENT":
        appts.push(item);
        break;
      case "LAB_REPORT":
        labs.push(item);
        break;
      case "CYCLE_ENTRY":
        cycles.push(item);
        break;
    }
  }

  state.medications = meds;
  state.medLogs = logs;
  state.doctorNotes = notes;
  state.sosContacts = sos;
  state.appointments = appts;
  state.labReports = labs;
  state.cycleEntries = cycles;
  renderActiveTab();
}

// --- SCREEN VISIBILITY ---
function showScreen(name) {
  $("auth-screen").hidden = name !== "auth";
  $("vault-screen").hidden = name !== "vault";
  $("app-shell").hidden = name !== "app";
}

function attachCloudSubscriptions(user) {
  clearCloudSubscriptions();
  state.unsubs.push(
    subscribeTrialProgram(
      (docData) => {
        state.trialClaimedCount = Number(docData?.claimedCount || 0);
      },
      () => {}
    )
  );
  state.unsubs.push(
    subscribeVaultConfig(
      user.uid,
      async (cfg) => {
        state.vaultConfig = cfg;
        if (!cfg) {
          // New user: needs to create 6-digit Sync PIN & claim 3-month trial
          state.mode = "vault";
          $("vault-heading").textContent = "Set Up Your Encrypted Vault";
          $("vault-subtitle").textContent =
            "Create a 6-digit Sync PIN to protect your records and claim your 3-month free trial (first 10,000 users, no card required).";
          $("vault-setup-form").hidden = false;
          $("vault-unlock-form").hidden = true;
          $("vault-error-box").hidden = true;
          showScreen("vault");
          return;
        }

        if (cfg.fontScaleLevel !== undefined) {
          applyFontScale(cfg.fontScaleLevel);
        }

        const cachedKey = state.masterKey || loadSessionMasterKey(user.uid);
        if (cachedKey) {
          state.masterKey = cachedKey;
          state.recoveryCode = state.recoveryCode || loadSessionRecoveryCode(user.uid);
          if (state.mode !== "cloud") {
            enterCloudApp(user);
          } else {
            renderActiveTab();
          }
        } else {
          state.mode = "vault";
          $("vault-heading").textContent = "Unlock Your Encrypted Care Vault";
          $("vault-subtitle").textContent =
            "Enter your 6-digit Sync PIN or Recovery Code (CP-XXXX-XXXX) to decrypt your records on this browser.";
          $("vault-setup-form").hidden = true;
          $("vault-unlock-form").hidden = false;
          $("vault-error-box").hidden = true;
          showScreen("vault");
        }
      },
      (err) => {
        setSyncStatus("sync-offline", "Sync Error");
        console.error(err);
      }
    )
  );
}

function enterCloudApp(user) {
  state.mode = "cloud";
  $("rail-user-label").textContent = user.displayName || user.email || "Cloud Synced";
  setSyncStatus("sync-ok", "Synced");
  showScreen("app");

  // Subscribe to encrypted records + caregiver shares once unlocked
  state.unsubs.push(
    subscribeHealthRecords(
      user.uid,
      (docs) => {
        decryptAndApplyHealthRecords(docs);
      },
      (err) => {
        setSyncStatus("sync-offline", "Sync Error");
        console.error(err);
      }
    )
  );
  state.unsubs.push(
    subscribeOwnedCaregiverShares(
      user.uid,
      (shares) => {
        state.ownedShares = shares;
        state.onModalRefresh?.();
      },
      () => {}
    )
  );
  if (user.emailVerified && user.email) {
    state.unsubs.push(
      subscribeAuthorizedCaregiverShares(
        user.email,
        (shares) => {
          state.incomingShares = shares;
          state.onModalRefresh?.();
        },
        () => {}
      )
    );
  }
}

// --- TAB RENDERERS ---
function renderActiveTab() {
  if (state.mode !== "cloud" && state.mode !== "demo") return;
  const container = $("tab-content");
  switch (state.activeTab) {
    case "SCHEDULE":
      container.replaceChildren(renderScheduleTab());
      break;
    case "HISTORY":
      container.replaceChildren(renderHistoryTab());
      break;
    case "DOCTOR_NOTES":
      container.replaceChildren(renderDoctorNotesTab());
      break;
    case "SOS":
      container.replaceChildren(renderSosTab());
      break;
    case "REPORTS":
      container.replaceChildren(renderReportsTab());
      break;
    case "WOMENS_CARE":
      container.replaceChildren(renderWomensCareTab());
      break;
  }
}

function renderScheduleTab() {
  const frag = document.createDocumentFragment();
  const streak = computeStreakStats();
  const lowStock = getLowStockMedications();

  // 1. Health Streak Card
  const radius = 38;
  const circumference = 2 * Math.PI * radius;
  const dashOffset = circumference * (1 - streak.progress);

  const svgNs = "http://www.w3.org/2000/svg";
  const ringSvg = document.createElementNS(svgNs, "svg");
  ringSvg.setAttribute("class", "streak-ring-svg");
  ringSvg.setAttribute("viewBox", "0 0 96 96");
  const track = document.createElementNS(svgNs, "circle");
  track.setAttribute("class", "streak-track");
  track.setAttribute("cx", "48");
  track.setAttribute("cy", "48");
  track.setAttribute("r", String(radius));
  const fill = document.createElementNS(svgNs, "circle");
  fill.setAttribute("class", "streak-fill");
  fill.setAttribute("cx", "48");
  fill.setAttribute("cy", "48");
  fill.setAttribute("r", String(radius));
  fill.setAttribute("stroke-dasharray", String(circumference));
  fill.setAttribute("stroke-dashoffset", String(dashOffset));
  ringSvg.appendChild(track);
  ringSvg.appendChild(fill);

  frag.appendChild(
    el("section", { className: "card card-accent streak-card" }, [
      el("div", { className: "streak-ring-wrap", "aria-hidden": "true" }, [
        ringSvg,
        el("div", { className: "streak-center" }, [
          el("span", { textContent: `${streak.consecutiveDays}d` }),
          el("span", { className: "muted-text", textContent: "Streak" })
        ])
      ]),
      el("div", { className: "stack-sm", style: "flex:1;min-width:220px;" }, [
        el("div", { className: "row-wrap" }, [
          el("span", {
            className: `pill-badge ${streak.regimenCompletedToday ? "badge-emerald" : "badge-clinical"}`,
            textContent: streak.regimenCompletedToday
              ? "Today's Regimen Complete!"
              : "Daily Health Streak"
          })
        ]),
        el("h3", {
          textContent:
            streak.scheduledToday === 0
              ? "Add your daily medicines to start your streak"
              : `${streak.takenToday} of ${streak.scheduledToday} pills taken today`
        }),
        el("p", {
          className: "muted-text",
          textContent: streak.regimenCompletedToday
            ? "Wonderful consistency — every scheduled dose today is logged."
            : "Tap Taken beside each pill below as you take it."
        })
      ]),
      el("div", { className: "row-wrap" }, [
        el("button", {
          type: "button",
          className: "btn btn-outline btn-compact",
          textContent: "🔔 Test Ring Sound",
          onClick: () =>
            triggerAlarmAlert(
              "CarePulse Pill Alarm",
              "This is how your gentle medication alert chime sounds."
            )
        }),
        el("button", {
          type: "button",
          className: "btn btn-primary",
          textContent: "+ Add Medication",
          onClick: () => openMedicationModal(null)
        })
      ])
    ])
  );

  // 2. Low Stock Gentle Banner
  if (lowStock.length > 0) {
    frag.appendChild(
      el("section", { className: "card card-warning", role: "status" }, [
        el("div", { className: "card-header" }, [
          el("h3", { textContent: `Gentle Refill Reminder (${lowStock.length})` }),
          el("span", { className: "pill-badge badge-warning", textContent: "Low Stock" })
        ]),
        el(
          "div",
          { className: "stack-sm" },
          lowStock.map((med) =>
            el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
              el("span", {
                textContent: `${med.name} (${med.dosage}) — ${med.remainingPills} pills remaining`
              }),
              el("button", {
                type: "button",
                className: "btn btn-warning btn-compact",
                textContent: "Refill Stock",
                onClick: () => openRefillModal(med)
              })
            ])
          )
        )
      ])
    );
  }

  // 3. Monthly Timetable Calendar
  frag.appendChild(renderMonthCalendarCard(state.scheduleMonth, (delta) => {
    state.scheduleMonth = addMonths(state.scheduleMonth, delta);
    renderActiveTab();
  }));

  // 4. Selected Day Medication Timetable
  const dayMeds = state.medications
    .filter((m) => isMedicationScheduledOn(m, state.selectedDateIso))
    .sort((a, b) => a.hour * 60 + a.minute - (b.hour * 60 + b.minute));

  const dayLogs = new Map();
  for (const log of state.medLogs) {
    if (log.dateIso === state.selectedDateIso) {
      dayLogs.set(log.medicationId, log);
    }
  }

  const daySection = el("section", { className: "card stack-md" }, [
    el("div", { className: "card-header" }, [
      el("div", {}, [
        el("h3", { textContent: `Pills for ${formatPrettyDate(state.selectedDateIso)}` }),
        el("p", {
          className: "muted-text",
          textContent: `${dayMeds.length} scheduled dose${dayMeds.length === 1 ? "" : "s"}`
        })
      ]),
      el("button", {
        type: "button",
        className: "btn btn-secondary btn-compact",
        textContent: "Jump to Today",
        onClick: () => {
          const now = new Date();
          state.selectedDateIso = toIsoDate(now);
          state.scheduleMonth = startOfMonth(now);
          renderActiveTab();
        }
      })
    ])
  ]);

  if (dayMeds.length === 0) {
    daySection.appendChild(
      el("p", {
        className: "muted-text",
        textContent: "No medications scheduled for this date. Tap '+ Add Medication' above to add one."
      })
    );
  } else {
    for (const med of dayMeds) {
      const log = dayLogs.get(med.id);
      const isLow = Number(med.remainingPills ?? 30) <= Number(med.lowStockThreshold ?? 5);
      const statusBadge = log
        ? el("span", {
            className: `pill-badge ${
              log.status === "TAKEN"
                ? "badge-emerald"
                : log.status === "MISSED"
                  ? "badge-danger"
                  : "badge-clinical"
            }`,
            textContent:
              log.status === "TAKEN"
                ? "✓ Taken"
                : log.status === "MISSED"
                  ? "Missed"
                  : "Skipped"
          })
        : el("span", { className: "pill-badge badge-clinical", textContent: "Due" });

      daySection.appendChild(
        el("article", { className: `med-item ${isLow ? "is-low-stock" : ""}` }, [
          el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
            el("div", {}, [
              el("strong", { textContent: `${med.name} · ${med.dosage}` }),
              el("div", {
                className: "muted-text",
                textContent: `${formatTime12(med.hour, med.minute)} (${med.interval}) · ${
                  med.remainingPills ?? 30
                } pills left`
              }),
              med.instructions
                ? el("div", { className: "muted-text", textContent: med.instructions })
                : null
            ]),
            el("div", { className: "row-wrap" }, [
              statusBadge,
              isLow
                ? el("span", { className: "pill-badge badge-warning", textContent: "Low Stock" })
                : null
            ])
          ]),
          el("div", { className: "row-wrap" }, [
            el("button", {
              type: "button",
              className: "btn btn-success btn-compact",
              textContent: "✓ Mark Taken",
              onClick: () => logMedicationDose(med, "TAKEN")
            }),
            el("button", {
              type: "button",
              className: "btn btn-danger btn-compact",
              textContent: "Missed",
              onClick: () => logMedicationDose(med, "MISSED")
            }),
            el("button", {
              type: "button",
              className: "btn btn-outline btn-compact",
              textContent: "Skip",
              onClick: () => logMedicationDose(med, "SKIPPED")
            }),
            el("button", {
              type: "button",
              className: "btn btn-secondary btn-compact",
              textContent: "Refill",
              onClick: () => openRefillModal(med)
            }),
            el("button", {
              type: "button",
              className: "btn btn-outline btn-compact",
              textContent: "Edit",
              onClick: () => openMedicationModal(med)
            })
          ])
        ])
      );
    }
  }

  frag.appendChild(daySection);
  return frag;
}

function renderMonthCalendarCard(monthDate, onShiftMonth) {
  const year = monthDate.getFullYear();
  const month = monthDate.getMonth();
  const daysInMonth = new Date(year, month + 1, 0).getDate();
  const firstWeekday = new Date(year, month, 1).getDay();
  const todayIso = toIsoDate(new Date());

  // Pre-index logs by dateIso
  const logsByDate = new Map();
  for (const l of state.medLogs) {
    if (!logsByDate.has(l.dateIso)) logsByDate.set(l.dateIso, new Map());
    logsByDate.get(l.dateIso).set(l.medicationId, l.status);
  }

  const grid = el("div", { className: "calendar-grid" });
  for (let i = 0; i < firstWeekday; i++) {
    grid.appendChild(el("div"));
  }

  for (let day = 1; day <= daysInMonth; day++) {
    const iso = `${year}-${pad2(month + 1)}-${pad2(day)}`;
    const dueMeds = state.medications.filter((m) => isMedicationScheduledOn(m, iso));
    const dateLogs = logsByDate.get(iso);
    const hasTaken = dueMeds.some((m) => dateLogs?.get(m.id) === "TAKEN");
    const hasMissed = dueMeds.some((m) => dateLogs?.get(m.id) === "MISSED");
    const hasPending = dueMeds.some((m) => !dateLogs?.has(m.id));

    const dots = el("div", { className: "cal-dots" }, [
      hasTaken ? el("span", { className: "cal-dot dot-taken" }) : null,
      hasMissed ? el("span", { className: "cal-dot dot-missed" }) : null,
      hasPending ? el("span", { className: "cal-dot dot-pending" }) : null
    ]);

    grid.appendChild(
      el(
        "button",
        {
          type: "button",
          className: `cal-day-btn ${iso === state.selectedDateIso ? "is-selected" : ""} ${
            iso === todayIso ? "is-today" : ""
          }`,
          "aria-label": `${formatPrettyDate(iso)}, ${dueMeds.length} pills scheduled`,
          onClick: () => {
            state.selectedDateIso = iso;
            renderActiveTab();
          }
        },
        [el("span", { textContent: String(day) }), dots]
      )
    );
  }

  return el("section", { className: "card stack-sm" }, [
    el("div", { className: "card-header" }, [
      el("h3", { textContent: formatMonthYear(monthDate) }),
      el("div", { className: "row-wrap" }, [
        el("button", {
          type: "button",
          className: "btn btn-outline btn-compact",
          textContent: "‹ Prev",
          onClick: () => onShiftMonth(-1)
        }),
        el("button", {
          type: "button",
          className: "btn btn-outline btn-compact",
          textContent: "Next ›",
          onClick: () => onShiftMonth(1)
        })
      ])
    ]),
    el(
      "div",
      { className: "calendar-weekdays" },
      ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"].map((d) => el("div", { textContent: d }))
    ),
    grid,
    el("div", { className: "row-wrap muted-text", style: "font-size:0.82em;" }, [
      el("span", { textContent: "● Green: Taken" }),
      el("span", { textContent: "● Red: Missed" }),
      el("span", { textContent: "● Blue: Scheduled" })
    ])
  ]);
}

async function logMedicationDose(med, status) {
  const dateIso = state.selectedDateIso;
  const existing = state.medLogs.find(
    (l) => l.dateIso === dateIso && l.medicationId === med.id
  );
  const prevStatus = existing?.status || null;
  const logPayload = {
    medicationId: med.id,
    medicationName: med.name,
    dosage: med.dosage,
    dateIso,
    scheduledTimeLabel: formatTime12(med.hour, med.minute),
    status,
    loggedAtMillis: Date.now()
  };

  await saveEncryptedRecord("MED_LOG", existing?.id || null, dateIso, logPayload);

  // Automatic pill stock update when transitioning into/out of TAKEN
  const pillsPerDose = Number(med.pillsPerDose ?? 1);
  let nextCount = Number(med.remainingPills ?? 30);
  if (status === "TAKEN" && prevStatus !== "TAKEN") {
    nextCount = Math.max(0, nextCount - pillsPerDose);
  } else if (status !== "TAKEN" && prevStatus === "TAKEN") {
    nextCount = nextCount + pillsPerDose;
  }

  if (nextCount !== Number(med.remainingPills ?? 30)) {
    const updatedMed = { ...med, remainingPills: nextCount };
    await saveEncryptedRecord("MEDICATION", med.id, med.startDateIso || dateIso, updatedMed);
    if (nextCount <= Number(med.lowStockThreshold ?? 5)) {
      triggerAlarmAlert(
        `Low Stock: ${med.name}`,
        `Only ${nextCount} pill${nextCount === 1 ? "" : "s"} remaining. Please refill soon.`,
        false
      );
    }
  }

  if (status === "TAKEN") {
    const streak = computeStreakStats();
    if (streak.regimenCompletedToday) {
      playGentleChime();
      showSyncConfirmation(
        "Daily Regimen Complete!",
        `Great job! Streak: ${streak.consecutiveDays} day(s).`
      );
    }
  } else if (status === "MISSED") {
    const caregivers = state.ownedShares.filter(
      (s) => s.autoSmsOnMissed && s.caregiverPhone
    );
    if (caregivers.length > 0) {
      openCaregiverMissedAlertModal(med, dateIso, caregivers);
    }
  }

  await syncCaregiverSummariesNow();
}

function openCaregiverMissedAlertModal(med, dateIso, caregivers) {
  const msg = `CarePulse Alert: Dose missed on ${dateIso} — ${med.name} (${med.dosage}) scheduled for ${formatTime12(
    med.hour,
    med.minute
  )}. Please check in.`;
  const box = el("div", { className: "stack-md" }, [
    el("p", {
      textContent:
        "You have automatic missed-dose alerts enabled for your family caregivers. Tap below to send the SMS alert right now:"
    }),
    el("div", { className: "alert-banner alert-danger", textContent: msg }),
    el(
      "div",
      { className: "stack-sm" },
      caregivers.map((cg) =>
        el("a", {
          className: "btn btn-danger btn-lg",
          href: `sms:${encodeURIComponent(cg.caregiverPhone)}?body=${encodeURIComponent(msg)}`,
          textContent: `Send SMS to ${cg.caregiverName} (${cg.caregiverPhone})`
        })
      )
    )
  ]);
  openModal("Notify Family Caregiver", box);
}

function openRefillModal(med) {
  const customInput = el("input", {
    type: "number",
    min: "1",
    max: "500",
    value: "30"
  });
  const doRefill = async (amount) => {
    const qty = Math.max(1, Number(amount) || 0);
    const updated = { ...med, remainingPills: Number(med.remainingPills ?? 0) + qty };
    await saveEncryptedRecord("MEDICATION", med.id, med.startDateIso || toIsoDate(new Date()), updated);
    closeModal();
  };

  openModal(
    `Refill ${med.name}`,
    el("div", { className: "stack-md" }, [
      el("p", {
        textContent: `Current count: ${med.remainingPills ?? 30} pills (low-stock alert at ${
          med.lowStockThreshold ?? 5
        } pills).`
      }),
      el("div", { className: "row-wrap" }, [
        el("button", {
          type: "button",
          className: "btn btn-secondary",
          textContent: "+15 Pills",
          onClick: () => doRefill(15)
        }),
        el("button", {
          type: "button",
          className: "btn btn-secondary",
          textContent: "+30 Pills",
          onClick: () => doRefill(30)
        }),
        el("button", {
          type: "button",
          className: "btn btn-secondary",
          textContent: "+60 Pills",
          onClick: () => doRefill(60)
        })
      ]),
      el("label", { className: "field-group" }, [
        el("span", { textContent: "Or enter custom quantity to add:" }),
        customInput
      ]),
      el("button", {
        type: "button",
        className: "btn btn-primary btn-lg",
        textContent: "Add Custom Refill",
        onClick: () => doRefill(customInput.value)
      })
    ])
  );
}

function openMedicationModal(existing) {
  const todayIso = toIsoDate(new Date());
  const nameIn = el("input", {
    type: "text",
    value: existing?.name || "",
    placeholder: "e.g. Amlodipine",
    required: true
  });
  const dosageIn = el("input", {
    type: "text",
    value: existing?.dosage || "",
    placeholder: "e.g. 5 mg · 1 tablet",
    required: true
  });
  const intervalIn = el(
    "select",
    {},
    INTERVALS.map((iv) =>
      el("option", {
        value: iv.key,
        textContent: iv.label,
        selected: (existing?.interval || "MORNING") === iv.key
      })
    )
  );
  const timeVal = `${pad2(existing?.hour ?? 8)}:${pad2(existing?.minute ?? 0)}`;
  const timeIn = el("input", { type: "time", value: timeVal, required: true });
  const startIn = el("input", {
    type: "date",
    value: existing?.startDateIso || state.selectedDateIso || todayIso,
    required: true
  });
  const endIn = el("input", { type: "date", value: existing?.endDateIso || "" });
  const stockIn = el("input", {
    type: "number",
    min: "0",
    max: "1000",
    value: String(existing?.remainingPills ?? 30)
  });
  const perDoseIn = el("input", {
    type: "number",
    min: "1",
    max: "20",
    value: String(existing?.pillsPerDose ?? 1)
  });
  const thresholdIn = el("input", {
    type: "number",
    min: "0",
    max: "100",
    value: String(existing?.lowStockThreshold ?? 5)
  });
  const notesIn = el("input", {
    type: "text",
    value: existing?.instructions || "",
    placeholder: "e.g. Take after breakfast"
  });
  const alarmIn = el("input", {
    type: "checkbox",
    checked: existing ? existing.alarmEnabled !== false : true,
    style: "width:24px;height:24px;"
  });

  intervalIn.addEventListener("change", () => {
    const chosen = INTERVALS.find((x) => x.key === intervalIn.value);
    if (chosen && !existing) {
      timeIn.value = `${pad2(chosen.hour)}:${pad2(chosen.minute)}`;
    }
  });

  const form = el(
    "form",
    {
      className: "stack-md",
      onSubmit: async (e) => {
        e.preventDefault();
        const [hh, mm] = (timeIn.value || "08:00").split(":").map(Number);
        const payload = {
          name: nameIn.value.trim(),
          dosage: dosageIn.value.trim(),
          instructions: notesIn.value.trim(),
          interval: intervalIn.value,
          hour: Number.isFinite(hh) ? hh : 8,
          minute: Number.isFinite(mm) ? mm : 0,
          alarmEnabled: alarmIn.checked,
          startDateIso: startIn.value || todayIso,
          endDateIso: endIn.value || "",
          remainingPills: Math.max(0, Number(stockIn.value) || 0),
          pillsPerDose: Math.max(1, Number(perDoseIn.value) || 1),
          lowStockThreshold: Math.max(0, Number(thresholdIn.value) || 5)
        };
        if (!payload.name || !payload.dosage) return;
        await saveEncryptedRecord("MEDICATION", existing?.id || null, payload.startDateIso, payload);
        closeModal();
      }
    },
    [
      el("label", { className: "field-group" }, [el("span", { textContent: "Medicine Name" }), nameIn]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Dosage" }), dosageIn]),
      el("div", { className: "grid-2" }, [
        el("label", { className: "field-group" }, [el("span", { textContent: "Day Time Slot" }), intervalIn]),
        el("label", { className: "field-group" }, [el("span", { textContent: "Reminder Time" }), timeIn])
      ]),
      el("div", { className: "grid-2" }, [
        el("label", { className: "field-group" }, [el("span", { textContent: "Start Date" }), startIn]),
        el("label", { className: "field-group" }, [el("span", { textContent: "End Date (Optional)" }), endIn])
      ]),
      el("div", { className: "grid-3" }, [
        el("label", { className: "field-group" }, [el("span", { textContent: "Pills in Bottle" }), stockIn]),
        el("label", { className: "field-group" }, [el("span", { textContent: "Pills / Dose" }), perDoseIn]),
        el("label", { className: "field-group" }, [el("span", { textContent: "Low Stock Alert <=" }), thresholdIn])
      ]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Instructions" }), notesIn]),
      el("label", { className: "row-wrap" }, [
        alarmIn,
        el("span", { textContent: "Ring chime & show notification at scheduled time" })
      ]),
      el("div", { className: "row-wrap" }, [
        el("button", {
          type: "submit",
          className: "btn btn-primary btn-lg",
          style: "flex:1;",
          textContent: existing ? "Save Changes" : "Save Medication"
        }),
        existing
          ? el("button", {
              type: "button",
              className: "btn btn-danger",
              textContent: "Delete",
              onClick: async () => {
                await removeRecord("MEDICATION", existing.id);
                closeModal();
              }
            })
          : null
      ])
    ]
  );

  openModal(existing ? "Edit Medication" : "Add Medication", form);
}

// --- HISTORY TAB ---
function renderHistoryTab() {
  const frag = document.createDocumentFragment();
  const y = state.historyMonth.getFullYear();
  const m = state.historyMonth.getMonth() + 1;
  const prefix = `${y}-${pad2(m)}`;

  const monthLogs = state.medLogs
    .filter((l) => (l.dateIso || "").startsWith(prefix))
    .sort((a, b) => (b.loggedAtMillis || 0) - (a.loggedAtMillis || 0));

  const taken = monthLogs.filter((l) => l.status === "TAKEN").length;
  const missed = monthLogs.filter((l) => l.status === "MISSED").length;
  const skipped = monthLogs.filter((l) => l.status === "SKIPPED").length;
  const streak = computeStreakStats();

  frag.appendChild(
    el("section", { className: "card card-accent stack-md" }, [
      el("div", { className: "card-header" }, [
        el("h3", { textContent: `${formatMonthYear(state.historyMonth)} Summary` }),
        el("div", { className: "row-wrap" }, [
          el("button", {
            type: "button",
            className: "btn btn-outline btn-compact",
            textContent: "‹ Prev Month",
            onClick: () => {
              state.historyMonth = addMonths(state.historyMonth, -1);
              renderActiveTab();
            }
          }),
          el("button", {
            type: "button",
            className: "btn btn-outline btn-compact",
            textContent: "Next Month ›",
            onClick: () => {
              state.historyMonth = addMonths(state.historyMonth, 1);
              renderActiveTab();
            }
          })
        ])
      ]),
      el("div", { className: "grid-3" }, [
        el("div", { className: "card", style: "text-align:center;" }, [
          el("strong", { textContent: String(taken), style: "font-size:1.7em;color:#0d7a5f;" }),
          el("div", { className: "muted-text", textContent: "Doses Taken" })
        ]),
        el("div", { className: "card", style: "text-align:center;" }, [
          el("strong", { textContent: String(missed), style: "font-size:1.7em;color:#c81e32;" }),
          el("div", { className: "muted-text", textContent: "Doses Missed" })
        ]),
        el("div", { className: "card", style: "text-align:center;" }, [
          el("strong", {
            textContent: `${streak.consecutiveDays}d`,
            style: "font-size:1.7em;color:#0f5fa8;"
          }),
          el("div", { className: "muted-text", textContent: `Current Streak (${skipped} skipped)` })
        ])
      ])
    ])
  );

  const listCard = el("section", { className: "card stack-md" }, [
    el("h3", { textContent: "Detailed Medication Log" })
  ]);

  if (monthLogs.length === 0) {
    listCard.appendChild(
      el("p", {
        className: "muted-text",
        textContent: "No medication logs recorded for this month yet."
      })
    );
  } else {
    for (const log of monthLogs) {
      listCard.appendChild(
        el("div", { className: "med-item" }, [
          el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
            el("div", {}, [
              el("strong", { textContent: `${log.medicationName} · ${log.dosage}` }),
              el("div", {
                className: "muted-text",
                textContent: `${formatPrettyDate(log.dateIso)} · ${log.scheduledTimeLabel}`
              })
            ]),
            el("span", {
              className: `pill-badge ${
                log.status === "TAKEN"
                  ? "badge-emerald"
                  : log.status === "MISSED"
                    ? "badge-danger"
                    : "badge-clinical"
              }`,
              textContent: log.status
            })
          ])
        ])
      );
    }
  }
  frag.appendChild(listCard);
  return frag;
}

// --- DOCTOR NOTES TAB ---
function renderDoctorNotesTab() {
  const frag = document.createDocumentFragment();

  frag.appendChild(
    el("section", { className: "card card-accent card-header" }, [
      el("div", {}, [
        el("h3", { textContent: "Encrypted Doctor's Notes" }),
        el("p", {
          className: "muted-text",
          textContent: "Keep clear visit summaries, diagnoses, and care instructions."
        })
      ]),
      el("button", {
        type: "button",
        className: "btn btn-primary",
        textContent: "+ Add Doctor Note",
        onClick: () => openDoctorNoteModal()
      })
    ])
  );

  const sorted = [...state.doctorNotes].sort((a, b) =>
    (b.visitDateIso || "").localeCompare(a.visitDateIso || "")
  );

  if (sorted.length === 0) {
    frag.appendChild(
      el("section", { className: "card" }, [
        el("p", {
          className: "muted-text",
          textContent: "No doctor notes saved yet. Tap '+ Add Doctor Note' to record a visit."
        })
      ])
    );
  } else {
    for (const note of sorted) {
      frag.appendChild(
        el("article", { className: "card stack-sm" }, [
          el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
            el("div", {}, [
              el("h3", { textContent: note.doctorName }),
              el("span", {
                className: "pill-badge badge-clinical",
                textContent: `${note.specialty || "General"} · ${formatPrettyDate(note.visitDateIso)}`
              })
            ]),
            el("button", {
              type: "button",
              className: "btn btn-outline btn-compact",
              textContent: "Delete",
              onClick: () => removeRecord("DOCTOR_NOTE", note.id)
            })
          ]),
          el("p", { textContent: note.summary }),
          note.instructions
            ? el("div", { className: "pill-badge badge-emerald", style: "border-radius:12px;padding:0.6em 0.9em;" }, [
                el("span", { textContent: `Instructions: ${note.instructions}` })
              ])
            : null
        ])
      );
    }
  }
  return frag;
}

function openDoctorNoteModal() {
  const docIn = el("input", { type: "text", placeholder: "e.g. Dr. Meera Nair", required: true });
  const specIn = el("input", { type: "text", placeholder: "e.g. Cardiology" });
  const dateIn = el("input", { type: "date", value: toIsoDate(new Date()), required: true });
  const summaryIn = el("textarea", { placeholder: "Visit summary and findings...", required: true });
  const instIn = el("textarea", { placeholder: "Follow-up instructions..." });

  const form = el(
    "form",
    {
      className: "stack-md",
      onSubmit: async (e) => {
        e.preventDefault();
        if (!docIn.value.trim() || !summaryIn.value.trim()) return;
        await saveEncryptedRecord("DOCTOR_NOTE", null, dateIn.value || toIsoDate(new Date()), {
          doctorName: docIn.value.trim(),
          specialty: specIn.value.trim(),
          visitDateIso: dateIn.value || toIsoDate(new Date()),
          summary: summaryIn.value.trim(),
          instructions: instIn.value.trim()
        });
        closeModal();
      }
    },
    [
      el("label", { className: "field-group" }, [el("span", { textContent: "Doctor's Name" }), docIn]),
      el("div", { className: "grid-2" }, [
        el("label", { className: "field-group" }, [el("span", { textContent: "Specialty" }), specIn]),
        el("label", { className: "field-group" }, [el("span", { textContent: "Visit Date" }), dateIn])
      ]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Summary" }), summaryIn]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Instructions" }), instIn]),
      el("button", { type: "submit", className: "btn btn-primary btn-lg", textContent: "Save Note" })
    ]
  );
  openModal("Add Doctor Note", form);
}

// --- SOS SAFETY TAB ---
function renderSosTab() {
  const frag = document.createDocumentFragment();
  const statusBox = el("div", {
    className: "muted-text",
    textContent: state.lastSosMessage || "Tap the red button to fetch live GPS and alert family."
  });

  const triggerSos = () => {
    if (state.sosContacts.length === 0) {
      statusBox.textContent = "Please add at least one family emergency contact below first.";
      return;
    }
    statusBox.textContent = "Getting your live GPS coordinates...";
    const finalize = async (coordsText) => {
      const msg = `EMERGENCY SOS from CarePulse (${
        state.user?.displayName || "Family Member"
      }): I need help right away. ${coordsText}`;
      state.lastSosMessage = msg;
      statusBox.textContent = msg;
      try {
        await navigator.clipboard?.writeText(msg);
      } catch {
        // Ignore clipboard errors
      }
      const primary = state.sosContacts.find((c) => c.primaryContact) || state.sosContacts[0];
      const allPhones = state.sosContacts.map((c) => c.phoneNumber).filter(Boolean).join(",");
      const smsTarget = allPhones || primary.phoneNumber;
      window.location.href = `sms:${encodeURIComponent(smsTarget)}?body=${encodeURIComponent(msg)}`;
    };

    if ("geolocation" in navigator) {
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          const lat = pos.coords.latitude.toFixed(6);
          const lon = pos.coords.longitude.toFixed(6);
          finalize(`Location: https://maps.google.com/?q=${lat},${lon}`);
        },
        () => {
          finalize("GPS unavailable on this browser — please call me immediately.");
        },
        { enableHighAccuracy: true, timeout: 6000 }
      );
    } else {
      finalize("GPS unavailable on this device — please call me immediately.");
    }
  };

  frag.appendChild(
    el("section", { className: "card card-danger stack-md" }, [
      el("h3", { textContent: "Emergency Family Alert" }),
      el(
        "button",
        {
          type: "button",
          className: "sos-hero-btn",
          onClick: triggerSos
        },
        [
          el("span", { textContent: "🆘 SEND SOS ALERT WITH GPS" }),
          el("span", {
            style: "font-size:0.65em;font-weight:600;",
            textContent: "Alerts close family contacts via SMS + live map link"
          })
        ]
      ),
      statusBox
    ])
  );

  const contactsCard = el("section", { className: "card stack-md" }, [
    el("div", { className: "card-header" }, [
      el("h3", { textContent: "Close Family Contacts" }),
      el("button", {
        type: "button",
        className: "btn btn-primary",
        textContent: "+ Add Contact",
        onClick: () => openSosContactModal()
      })
    ])
  ]);

  if (state.sosContacts.length === 0) {
    contactsCard.appendChild(
      el("p", {
        className: "muted-text",
        textContent: "No emergency contacts saved yet. Add your son, daughter, or caregiver."
      })
    );
  } else {
    for (const c of state.sosContacts) {
      contactsCard.appendChild(
        el("div", { className: "med-item" }, [
          el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
            el("div", {}, [
              el("strong", { textContent: `${c.name} (${c.relationship || "Family"})` }),
              el("div", { className: "muted-text", textContent: c.phoneNumber })
            ]),
            el("div", { className: "row-wrap" }, [
              c.primaryContact
                ? el("span", { className: "pill-badge badge-danger", textContent: "Primary" })
                : null,
              el("a", {
                className: "btn btn-secondary btn-compact",
                href: `tel:${encodeURIComponent(c.phoneNumber)}`,
                textContent: "Call"
              }),
              el("button", {
                type: "button",
                className: "btn btn-outline btn-compact",
                textContent: "Remove",
                onClick: () => removeRecord("SOS_CONTACT", c.id)
              })
            ])
          ])
        ])
      );
    }
  }

  frag.appendChild(contactsCard);
  return frag;
}

function openSosContactModal() {
  const nameIn = el("input", { type: "text", placeholder: "e.g. Ananya Sharma", required: true });
  const relIn = el("input", { type: "text", placeholder: "e.g. Daughter" });
  const phoneIn = el("input", { type: "tel", placeholder: "+91 98765 43210", required: true });
  const primIn = el("input", { type: "checkbox", checked: state.sosContacts.length === 0, style: "width:24px;height:24px;" });

  const form = el(
    "form",
    {
      className: "stack-md",
      onSubmit: async (e) => {
        e.preventDefault();
        if (!nameIn.value.trim() || !phoneIn.value.trim()) return;
        await saveEncryptedRecord("SOS_CONTACT", null, toIsoDate(new Date()), {
          name: nameIn.value.trim(),
          relationship: relIn.value.trim(),
          phoneNumber: phoneIn.value.trim(),
          primaryContact: primIn.checked
        });
        closeModal();
      }
    },
    [
      el("label", { className: "field-group" }, [el("span", { textContent: "Full Name" }), nameIn]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Relationship" }), relIn]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Mobile Number" }), phoneIn]),
      el("label", { className: "row-wrap" }, [primIn, el("span", { textContent: "Primary Emergency Contact" })]),
      el("button", { type: "submit", className: "btn btn-primary btn-lg", textContent: "Save Contact" })
    ]
  );
  openModal("Add SOS Family Contact", form);
}

// --- LABS & VISITS TAB ---
function renderReportsTab() {
  const frag = document.createDocumentFragment();
  const todayIso = toIsoDate(new Date());
  const upcoming = state.appointments
    .filter((a) => a.dateIso >= todayIso)
    .sort((a, b) => a.dateIso.localeCompare(b.dateIso));
  const nextAppt = upcoming[0] || null;

  frag.appendChild(
    el("section", { className: "card card-accent stack-sm" }, [
      el("div", { className: "card-header" }, [
        el("h3", { textContent: "Next Doctor Appointment" }),
        el("button", {
          type: "button",
          className: "btn btn-primary",
          textContent: "+ Add Appointment",
          onClick: () => openAppointmentModal()
        })
      ]),
      nextAppt
        ? el("div", { className: "stack-sm" }, [
            el("strong", {
              textContent: `${nextAppt.doctorName} · ${nextAppt.clinic || "Clinic"}`
            }),
            el("div", {
              textContent: `${formatPrettyDate(nextAppt.dateIso)} at ${formatTime12(
                nextAppt.hour,
                nextAppt.minute
              )} (${daysBetweenIso(todayIso, nextAppt.dateIso)} day(s) away)`
            }),
            nextAppt.purpose ? el("div", { className: "muted-text", textContent: nextAppt.purpose }) : null
          ])
        : el("p", {
            className: "muted-text",
            textContent: "No upcoming doctor visits scheduled. Add one to receive timely alerts."
          })
    ])
  );

  // Appointments list
  const apptCard = el("section", { className: "card stack-md" }, [
    el("h3", { textContent: "All Scheduled Visits" })
  ]);
  if (state.appointments.length === 0) {
    apptCard.appendChild(el("p", { className: "muted-text", textContent: "No appointments recorded." }));
  } else {
    for (const a of [...state.appointments].sort((x, y) => x.dateIso.localeCompare(y.dateIso))) {
      apptCard.appendChild(
        el("div", { className: "med-item" }, [
          el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
            el("div", {}, [
              el("strong", { textContent: `${a.doctorName} (${a.clinic || "Clinic"})` }),
              el("div", {
                className: "muted-text",
                textContent: `${formatPrettyDate(a.dateIso)} · ${formatTime12(a.hour, a.minute)} — ${
                  a.purpose || "Checkup"
                }`
              })
            ]),
            el("button", {
              type: "button",
              className: "btn btn-outline btn-compact",
              textContent: "Remove",
              onClick: () => removeRecord("APPOINTMENT", a.id)
            })
          ])
        ])
      );
    }
  }
  frag.appendChild(apptCard);

  // Lab Reports
  const labsCard = el("section", { className: "card stack-md" }, [
    el("div", { className: "card-header" }, [
      el("div", {}, [
        el("h3", { textContent: "Lab Results & Medical Reports" }),
        el("p", {
          className: "muted-text",
          textContent: "Images are encrypted on your device before cloud backup."
        })
      ]),
      el("button", {
        type: "button",
        className: "btn btn-primary",
        textContent: "+ Upload Lab Report",
        onClick: () => openLabUploadModal()
      })
    ])
  ]);

  if (state.labReports.length === 0) {
    labsCard.appendChild(
      el("p", { className: "muted-text", textContent: "No lab reports uploaded yet." })
    );
  } else {
    for (const r of [...state.labReports].sort((a, b) =>
      (b.reportDateIso || "").localeCompare(a.reportDateIso || "")
    )) {
      labsCard.appendChild(
        el("article", { className: "med-item" }, [
          el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
            el("div", {}, [
              el("strong", { textContent: r.title }),
              el("div", {
                className: "muted-text",
                textContent: `${r.labName || "Medical Lab"} · ${formatPrettyDate(r.reportDateIso)} · ${
                  r.localFileName || ""
                }`
              })
            ]),
            el("button", {
              type: "button",
              className: "btn btn-outline btn-compact",
              textContent: "Delete",
              onClick: () => removeRecord("LAB_REPORT", r.id)
            })
          ]),
          r.notes ? el("p", { textContent: r.notes }) : null,
          r.thumbnailBase64
            ? el("img", {
                className: "report-thumb",
                alt: `${r.title} preview`,
                src: `data:${r.mimeType || "image/jpeg"};base64,${r.thumbnailBase64}`
              })
            : null
        ])
      );
    }
  }
  frag.appendChild(labsCard);
  return frag;
}

function openAppointmentModal() {
  const docIn = el("input", { type: "text", placeholder: "e.g. Dr. Meera Nair", required: true });
  const clinicIn = el("input", { type: "text", placeholder: "e.g. City Heart Clinic" });
  const dateIn = el("input", { type: "date", value: toIsoDate(new Date()), required: true });
  const timeIn = el("input", { type: "time", value: "10:30", required: true });
  const purposeIn = el("input", { type: "text", placeholder: "e.g. Blood sugar checkup" });

  const form = el(
    "form",
    {
      className: "stack-md",
      onSubmit: async (e) => {
        e.preventDefault();
        if (!docIn.value.trim()) return;
        const [hh, mm] = (timeIn.value || "10:00").split(":").map(Number);
        await saveEncryptedRecord("APPOINTMENT", null, dateIn.value || toIsoDate(new Date()), {
          doctorName: docIn.value.trim(),
          clinic: clinicIn.value.trim(),
          dateIso: dateIn.value || toIsoDate(new Date()),
          hour: Number.isFinite(hh) ? hh : 10,
          minute: Number.isFinite(mm) ? mm : 0,
          purpose: purposeIn.value.trim(),
          alertEnabled: true
        });
        await syncCaregiverSummariesNow();
        closeModal();
      }
    },
    [
      el("label", { className: "field-group" }, [el("span", { textContent: "Doctor's Name" }), docIn]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Clinic / Hospital" }), clinicIn]),
      el("div", { className: "grid-2" }, [
        el("label", { className: "field-group" }, [el("span", { textContent: "Date" }), dateIn]),
        el("label", { className: "field-group" }, [el("span", { textContent: "Time" }), timeIn])
      ]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Purpose" }), purposeIn]),
      el("button", { type: "submit", className: "btn btn-primary btn-lg", textContent: "Save Appointment" })
    ]
  );
  openModal("Add Doctor Appointment", form);
}

function compressImageToBase64(file) {
  return new Promise((resolve) => {
    if (!file || !file.type.startsWith("image/")) {
      resolve({ mimeType: file?.type || "application/pdf", base64: "" });
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const maxSide = 720;
        const scale = Math.min(1, maxSide / Math.max(img.width, img.height));
        const canvas = document.createElement("canvas");
        canvas.width = Math.max(1, Math.round(img.width * scale));
        canvas.height = Math.max(1, Math.round(img.height * scale));
        const ctx = canvas.getContext("2d");
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
        const dataUrl = canvas.toDataURL("image/jpeg", 0.68);
        resolve({ mimeType: "image/jpeg", base64: dataUrl.split(",")[1] || "" });
      };
      img.onerror = () => resolve({ mimeType: "image/jpeg", base64: "" });
      img.src = String(reader.result || "");
    };
    reader.onerror = () => resolve({ mimeType: "image/jpeg", base64: "" });
    reader.readAsDataURL(file);
  });
}

function openLabUploadModal() {
  const titleIn = el("input", { type: "text", placeholder: "e.g. Complete Blood Count", required: true });
  const labIn = el("input", { type: "text", placeholder: "e.g. Lal PathLabs" });
  const dateIn = el("input", { type: "date", value: toIsoDate(new Date()), required: true });
  const notesIn = el("textarea", { placeholder: "Key values or doctor remarks..." });
  const fileIn = el("input", { type: "file", accept: "image/*,.pdf" });

  const form = el(
    "form",
    {
      className: "stack-md",
      onSubmit: async (e) => {
        e.preventDefault();
        if (!titleIn.value.trim()) return;
        const file = fileIn.files?.[0] || null;
        const compressed = await compressImageToBase64(file);
        await saveEncryptedRecord("LAB_REPORT", null, dateIn.value || toIsoDate(new Date()), {
          title: titleIn.value.trim(),
          labName: labIn.value.trim(),
          reportDateIso: dateIn.value || toIsoDate(new Date()),
          notes: notesIn.value.trim(),
          mimeType: compressed.mimeType,
          localFileName: file?.name || "Attached Report",
          thumbnailBase64: compressed.base64.slice(0, 95000)
        });
        closeModal();
      }
    },
    [
      el("label", { className: "field-group" }, [el("span", { textContent: "Report Title" }), titleIn]),
      el("div", { className: "grid-2" }, [
        el("label", { className: "field-group" }, [el("span", { textContent: "Lab / Center" }), labIn]),
        el("label", { className: "field-group" }, [el("span", { textContent: "Report Date" }), dateIn])
      ]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Select Photo or PDF" }), fileIn]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Notes" }), notesIn]),
      el("button", { type: "submit", className: "btn btn-primary btn-lg", textContent: "Encrypt & Save Report" })
    ]
  );
  openModal("Upload Lab Report", form);
}

// --- WOMEN'S CARE TAB ---
function renderWomensCareTab() {
  const frag = document.createDocumentFragment();
  const sorted = [...state.cycleEntries]
    .filter((c) => c.flow && c.flow !== "NONE")
    .sort((a, b) => (b.dateIso || "").localeCompare(a.dateIso || ""));
  const lastPeriod = sorted[0] || null;

  frag.appendChild(
    el("section", { className: "card card-accent stack-sm" }, [
      el("h3", { textContent: "Last Cycle Summary" }),
      el("p", {
        textContent: lastPeriod
          ? `Last logged flow: ${formatPrettyDate(lastPeriod.dateIso)} (${lastPeriod.flow})`
          : "No cycle entries logged yet. Select any calendar date below to record flow or symptoms."
      })
    ])
  );

  // Calendar for cycle tracking
  const y = state.cycleMonth.getFullYear();
  const m = state.cycleMonth.getMonth();
  const daysInMonth = new Date(y, m + 1, 0).getDate();
  const firstWeekday = new Date(y, m, 1).getDay();
  const entryMap = new Map(state.cycleEntries.map((c) => [c.dateIso, c]));

  const grid = el("div", { className: "calendar-grid" });
  for (let i = 0; i < firstWeekday; i++) grid.appendChild(el("div"));
  for (let day = 1; day <= daysInMonth; day++) {
    const iso = `${y}-${pad2(m + 1)}-${pad2(day)}`;
    const entry = entryMap.get(iso);
    grid.appendChild(
      el(
        "button",
        {
          type: "button",
          className: `cal-day-btn ${iso === state.selectedDateIso ? "is-selected" : ""}`,
          onClick: () => {
            state.selectedDateIso = iso;
            renderActiveTab();
          }
        },
        [
          el("span", { textContent: String(day) }),
          el("div", { className: "cal-dots" }, [
            entry ? el("span", { className: "cal-dot dot-cycle" }) : null
          ])
        ]
      )
    );
  }

  frag.appendChild(
    el("section", { className: "card stack-sm" }, [
      el("div", { className: "card-header" }, [
        el("h3", { textContent: formatMonthYear(state.cycleMonth) }),
        el("div", { className: "row-wrap" }, [
          el("button", {
            type: "button",
            className: "btn btn-outline btn-compact",
            textContent: "‹ Prev",
            onClick: () => {
              state.cycleMonth = addMonths(state.cycleMonth, -1);
              renderActiveTab();
            }
          }),
          el("button", {
            type: "button",
            className: "btn btn-outline btn-compact",
            textContent: "Next ›",
            onClick: () => {
              state.cycleMonth = addMonths(state.cycleMonth, 1);
              renderActiveTab();
            }
          })
        ])
      ]),
      el(
        "div",
        { className: "calendar-weekdays" },
        ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"].map((d) => el("div", { textContent: d }))
      ),
      grid
    ])
  );

  // Entry Editor for Selected Date
  const current = entryMap.get(state.selectedDateIso);
  let chosenFlow = current?.flow || "NONE";
  const chosenSymptoms = new Set(current?.symptoms || []);
  const notesIn = el("textarea", {
    placeholder: "Comfort notes, temperature, or doctor questions..."
  });
  notesIn.value = current?.notes || "";

  const flowRow = el("div", { className: "row-wrap" });
  const renderFlowBtns = () => {
    flowRow.replaceChildren(
      ...FLOW_OPTIONS.map((opt) =>
        el("button", {
          type: "button",
          className: `chip-btn ${chosenFlow === opt.key ? "is-active" : ""}`,
          textContent: opt.label,
          onClick: () => {
            chosenFlow = opt.key;
            renderFlowBtns();
          }
        })
      )
    );
  };
  renderFlowBtns();

  const symRow = el("div", { className: "row-wrap" });
  const renderSymBtns = () => {
    symRow.replaceChildren(
      ...SYMPTOM_OPTIONS.map((sym) =>
        el("button", {
          type: "button",
          className: `chip-btn ${chosenSymptoms.has(sym) ? "is-active" : ""}`,
          textContent: sym,
          onClick: () => {
            if (chosenSymptoms.has(sym)) chosenSymptoms.delete(sym);
            else chosenSymptoms.add(sym);
            renderSymBtns();
          }
        })
      )
    );
  };
  renderSymBtns();

  frag.appendChild(
    el("section", { className: "card stack-md" }, [
      el("h3", { textContent: `Log for ${formatPrettyDate(state.selectedDateIso)}` }),
      el("div", { className: "field-group" }, [el("span", { textContent: "Flow Intensity" }), flowRow]),
      el("div", { className: "field-group" }, [el("span", { textContent: "Symptoms" }), symRow]),
      el("label", { className: "field-group" }, [el("span", { textContent: "Notes" }), notesIn]),
      el("button", {
        type: "button",
        className: "btn btn-primary btn-lg",
        textContent: "Save Women's Care Entry",
        onClick: async () => {
          await saveEncryptedRecord("CYCLE_ENTRY", current?.id || null, state.selectedDateIso, {
            dateIso: state.selectedDateIso,
            flow: chosenFlow,
            symptoms: [...chosenSymptoms],
            notes: notesIn.value.trim()
          });
          showSyncConfirmation("Women's Care Saved", "Entry encrypted and saved.");
        }
      })
    ])
  );

  return frag;
}

// --- FAMILY CAREGIVER MODAL ---
function openCaregiverModal() {
  let subTab = "MANAGE";
  const wrapper = el("div", { className: "stack-md" });

  const renderContent = () => {
    const switcher = el("div", { className: "row-wrap" }, [
      el("button", {
        type: "button",
        className: `chip-btn ${subTab === "MANAGE" ? "is-active" : ""}`,
        textContent: "My Caregivers",
        onClick: () => {
          subTab = "MANAGE";
          renderContent();
        }
      }),
      el("button", {
        type: "button",
        className: `chip-btn ${subTab === "VIEW" ? "is-active" : ""}`,
        textContent: `Caregiver View (${state.incomingShares.length})`,
        onClick: () => {
          subTab = "VIEW";
          renderContent();
        }
      })
    ]);

    if (subTab === "MANAGE") {
      const nameIn = el("input", { type: "text", placeholder: "Caregiver Name", required: true });
      const emailIn = el("input", { type: "email", placeholder: "Google Email", required: true });
      const phoneIn = el("input", { type: "tel", placeholder: "+91 98765 43210" });
      const autoSmsIn = el("input", { type: "checkbox", checked: true, style: "width:24px;height:24px;" });

      const addForm = el(
        "form",
        {
          className: "card stack-sm",
          onSubmit: async (e) => {
            e.preventDefault();
            if (!nameIn.value.trim() || !emailIn.value.trim()) return;
            if (state.mode === "demo") {
              state.ownedShares.push({
                id: uid(),
                caregiverName: nameIn.value.trim(),
                caregiverEmail: emailIn.value.trim().toLowerCase(),
                caregiverPhone: phoneIn.value.trim(),
                autoSmsOnMissed: autoSmsIn.checked
              });
              saveDemoSnapshot();
              renderContent();
              return;
            }
            const todayIso = toIsoDate(new Date());
            await createCaregiverShare({
              ownerUid: state.user.uid,
              ownerName: state.user.displayName || state.user.email || "CarePulse Member",
              caregiverEmail: emailIn.value.trim().toLowerCase(),
              caregiverName: nameIn.value.trim(),
              caregiverPhone: phoneIn.value.trim(),
              autoSmsOnMissed: autoSmsIn.checked,
              recentHistory: state.medLogs
                .slice(0, 30)
                .map((l) => `${l.dateIso} · ${l.medicationName} (${l.status})`),
              upcomingAppointments: state.appointments
                .filter((a) => a.dateIso >= todayIso)
                .slice(0, 15)
                .map((a) => `${a.dateIso} ${formatTime12(a.hour, a.minute)} · ${a.doctorName}`)
            });
            showSyncConfirmation("Caregiver Authorized", "Family member added safely.");
            renderContent();
          }
        },
        [
          el("strong", { textContent: "Authorize a Family Caregiver" }),
          nameIn,
          emailIn,
          phoneIn,
          el("label", { className: "row-wrap" }, [
            autoSmsIn,
            el("span", { textContent: "Alert via SMS when a dose is marked Missed" })
          ]),
          el("button", { type: "submit", className: "btn btn-primary", textContent: "Add Family Caregiver" })
        ]
      );

      const list = el(
        "div",
        { className: "stack-sm" },
        state.ownedShares.length === 0
          ? [el("p", { className: "muted-text", textContent: "No authorized family caregivers yet." })]
          : state.ownedShares.map((s) =>
              el("div", { className: "med-item" }, [
                el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
                  el("div", {}, [
                    el("strong", { textContent: s.caregiverName }),
                    el("div", {
                      className: "muted-text",
                      textContent: `${s.caregiverEmail} · ${s.caregiverPhone || "No phone"}`
                    })
                  ]),
                  el("div", { className: "row-wrap" }, [
                    el("button", {
                      type: "button",
                      className: `chip-btn ${s.autoSmsOnMissed ? "is-active" : ""}`,
                      textContent: s.autoSmsOnMissed ? "Missed SMS: ON" : "Missed SMS: OFF",
                      onClick: async () => {
                        if (state.mode === "demo") {
                          s.autoSmsOnMissed = !s.autoSmsOnMissed;
                          saveDemoSnapshot();
                          renderContent();
                        } else {
                          await updateCaregiverShareSettings(
                            s.id,
                            s.caregiverName,
                            s.caregiverPhone,
                            !s.autoSmsOnMissed
                          );
                        }
                      }
                    }),
                    el("button", {
                      type: "button",
                      className: "btn btn-outline btn-compact",
                      textContent: "Revoke",
                      onClick: async () => {
                        if (state.mode === "demo") {
                          state.ownedShares = state.ownedShares.filter((x) => x.id !== s.id);
                          saveDemoSnapshot();
                          renderContent();
                        } else {
                          await deleteCaregiverShare(s.id);
                        }
                      }
                    })
                  ])
                ])
              ])
            )
      );

      wrapper.replaceChildren(switcher, addForm, list);
    } else {
      const incomingList =
        state.incomingShares.length === 0
          ? [
              el("p", {
                className: "muted-text",
                textContent:
                  "No loved ones have shared their CarePulse schedule with your verified Google email yet."
              })
            ]
          : state.incomingShares.map((share) =>
              el("div", { className: "card stack-sm" }, [
                el("h4", { textContent: `${share.ownerName || "Family Member"}'s Care Summary` }),
                el("strong", { textContent: "Recent Medication History:" }),
                ...(share.recentHistory?.length
                  ? share.recentHistory.slice(0, 8).map((line) => el("div", { textContent: `• ${line}` }))
                  : [el("div", { className: "muted-text", textContent: "No recent logs" })]),
                el("strong", { textContent: "Upcoming Appointments:" }),
                ...(share.upcomingAppointments?.length
                  ? share.upcomingAppointments
                      .slice(0, 6)
                      .map((line) => el("div", { textContent: `• ${line}` }))
                  : [el("div", { className: "muted-text", textContent: "None scheduled" })])
              ])
            );

      wrapper.replaceChildren(switcher, ...incomingList);
    }
  };

  renderContent();
  state.onModalRefresh = renderContent;
  openModal("Family Caregiver Hub", wrapper);
}

// --- SETTINGS & PLAN MODAL ---
function openSettingsModal() {
  const currentPlan = state.vaultConfig?.planType || "TRIAL_3M";
  const slot = state.vaultConfig?.founderSlotNumber || 0;
  const remTime = `${pad2(state.vaultConfig?.dailyReminderHour ?? 20)}:${pad2(
    state.vaultConfig?.dailyReminderMinute ?? 30
  )}`;
  const timeInput = el("input", { type: "time", value: remTime });

  const container = el("div", { className: "stack-md" }, [
    // Trial counter banner
    el("div", { className: "trial-spotlight" }, [
      el("strong", {
        textContent:
          slot > 0
            ? `Founder Member #${slot} of 10,000 · 3-Month Free Trial Active`
            : `Founders Trial: ${state.trialClaimedCount} / 10,000 spots claimed`
      }),
      el("div", {
        className: "muted-text",
        textContent: "No card charges or bank information required during trial."
      })
    ]),

    // Plan selection
    el("div", { className: "stack-sm" }, [
      el("strong", { textContent: "Subscription Plan" }),
      ...PLANS.map((p) =>
        el("button", {
          type: "button",
          className: `med-item ${currentPlan === p.code ? "is-low-stock" : ""}`,
          style: "text-align:left;cursor:pointer;",
          onClick: async () => {
            if (state.mode === "demo") {
              state.vaultConfig.planType = p.code;
              saveDemoSnapshot();
            } else {
              await updateVaultPreferences(state.user.uid, { planType: p.code });
            }
            showSyncConfirmation("Plan Updated", `${p.title} (${p.price}) selected.`);
            closeModal();
          }
        }, [
          el("div", { className: "row-wrap", style: "justify-content:space-between;" }, [
            el("strong", { textContent: `${p.title} — ${p.price}` }),
            currentPlan === p.code
              ? el("span", { className: "pill-badge badge-emerald", textContent: "Active" })
              : null
          ]),
          el("div", { className: "muted-text", textContent: p.desc })
        ])
      )
    ]),

    // Font Size
    el("div", { className: "stack-sm" }, [
      el("strong", { textContent: "Text Size for Easy Reading" }),
      el(
        "div",
        { className: "row-wrap" },
        SCALE_LABELS.map((lbl, idx) =>
          el("button", {
            type: "button",
            className: `chip-btn ${state.fontScaleLevel === idx ? "is-active" : ""}`,
            textContent: lbl,
            onClick: async () => {
              applyFontScale(idx);
              if (state.mode === "demo") saveDemoSnapshot();
              else await updateVaultPreferences(state.user.uid, { fontScaleLevel: idx });
              openSettingsModal();
            }
          })
        )
      )
    ]),

    // Daily Reminder & Browser Notifications
    el("div", { className: "stack-sm" }, [
      el("strong", { textContent: "Daily Adherence Reminder & Browser Alerts" }),
      el("div", { className: "row-wrap" }, [
        el("div", { style: "flex:1;" }, [timeInput]),
        el("button", {
          type: "button",
          className: "btn btn-secondary",
          textContent: "Save Time",
          onClick: async () => {
            const [hh, mm] = (timeInput.value || "20:30").split(":").map(Number);
            if (state.mode === "demo") {
              state.vaultConfig.dailyReminderHour = hh;
              state.vaultConfig.dailyReminderMinute = mm;
              saveDemoSnapshot();
            } else {
              await updateVaultPreferences(state.user.uid, {
                dailyReminderHour: hh,
                dailyReminderMinute: mm
              });
            }
            showSyncConfirmation("Daily Reminder Updated", `Set for ${formatTime12(hh, mm)}.`);
          }
        })
      ]),
      "Notification" in window
        ? el("button", {
            type: "button",
            className: "btn btn-outline",
            textContent:
              Notification.permission === "granted"
                ? "✓ Browser Notifications Enabled"
                : "Enable Browser Pill Notifications",
            onClick: async () => {
              await Notification.requestPermission();
              openSettingsModal();
            }
          })
        : null
    ]),

    // E2EE Recovery / Change Sync PIN & Cloud Sync Test
    state.mode === "cloud"
      ? el("div", { className: "card stack-sm" }, [
          el("strong", { textContent: "Encryption Sync Key" }),
          el("div", {
            className: "muted-text",
            textContent: state.vaultConfig?.hasCustomPin
              ? "Your vault is protected by your 6-digit Sync PIN (same PIN unlocks Android & Web)."
              : state.recoveryCode
                ? `Recovery Code: ${state.recoveryCode}`
                : "Protected by your personal encryption key."
          }),
          el("button", {
            type: "button",
            className: "btn btn-outline btn-compact",
            textContent: "Change 6-Digit Sync PIN",
            onClick: () => {
              const newPinIn = el("input", {
                type: "password",
                inputmode: "numeric",
                pattern: "[0-9]{6}",
                maxlength: "6",
                placeholder: "New 6-digit PIN",
                required: true
              });
              openModal(
                "Update 6-Digit Sync PIN",
                el(
                  "form",
                  {
                    className: "stack-md",
                    onSubmit: async (e) => {
                      e.preventDefault();
                      const pin = newPinIn.value.trim();
                      if (!/^\d{6}$/.test(pin)) return;
                      const newSalt = generateSalt();
                      const wrapped = await wrapMasterKeyWithSecret(state.masterKey, pin, newSalt);
                      await updateVaultKeyWrapping(
                        state.user.uid,
                        wrapped,
                        bytesToBase64(newSalt),
                        true
                      );
                      showSyncConfirmation(
                        "Sync PIN Updated",
                        "Use your new 6-digit PIN when signing in on new devices."
                      );
                      closeModal();
                    }
                  },
                  [
                    el("label", { className: "field-group" }, [
                      el("span", { textContent: "Enter New 6-Digit Sync PIN" }),
                      newPinIn
                    ]),
                    el("button", {
                      type: "submit",
                      className: "btn btn-primary btn-lg",
                      textContent: "Save New PIN"
                    })
                  ]
                )
              );
            }
          })
        ])
      : null,

    el("div", { className: "row-wrap" }, [
      state.mode === "cloud"
        ? el("button", {
            type: "button",
            className: "btn btn-secondary",
            style: "flex:1;",
            textContent: "Verify Cloud Backup Now",
            onClick: async () => {
              setSyncStatus("sync-busy", "Checking...");
              await verifyVaultServerSync(state.user.uid);
              setSyncStatus("sync-ok", "Synced");
              showSyncConfirmation(
                "Cloud Backup Verified",
                "All encrypted data matches the Firebase cloud vault."
              );
              closeModal();
            }
          })
        : null,
      el("button", {
        type: "button",
        className: "btn btn-danger",
        style: "flex:1;",
        textContent: state.mode === "demo" ? "Exit Offline Preview" : "Sign Out",
        onClick: async () => {
          closeModal();
          clearCloudSubscriptions();
          clearSessionVault(state.user?.uid);
          state.masterKey = null;
          state.recoveryCode = null;
          if (state.mode === "cloud") await signOutUser();
          state.mode = "auth";
          showScreen("auth");
        }
      })
    ])
  ]);

  openModal("Plan, Security & Accessibility", container);
}

// --- BACKGROUND MINUTE TICKER FOR PILL ALARMS & DAILY REMINDER ---
function startAlarmTicker() {
  setInterval(() => {
    if (state.mode !== "cloud" && state.mode !== "demo") return;
    const now = new Date();
    const todayIso = toIsoDate(now);
    const hh = now.getHours();
    const mm = now.getMinutes();
    const minuteKey = `${todayIso}|${hh}:${mm}`;
    if (state.lastFiredMinuteKey === minuteKey) return;
    state.lastFiredMinuteKey = minuteKey;

    const dueNow = state.medications.filter(
      (m) => m.alarmEnabled && isMedicationScheduledOn(m, todayIso) && m.hour === hh && m.minute === mm
    );
    if (dueNow.length > 0) {
      const names = dueNow.map((m) => `${m.name} (${m.dosage})`).join(", ");
      triggerAlarmAlert("Medication Time", `Please take: ${names}`, true);
      return;
    }

    const rH = Number(state.vaultConfig?.dailyReminderHour ?? 20);
    const rM = Number(state.vaultConfig?.dailyReminderMinute ?? 30);
    if (hh === rH && mm === rM) {
      const streak = computeStreakStats();
      if (streak.scheduledToday > 0 && !streak.regimenCompletedToday) {
        triggerAlarmAlert(
          "Daily Health Check-In",
          `You have logged ${streak.takenToday} of ${streak.scheduledToday} pills today.`,
          true
        );
      }
    }
  }, 15000);
}

// --- INITIALIZATION & EVENT WIRING ---
function wireStaticEvents() {
  document.querySelectorAll("[data-scale-btn]").forEach((btn) => {
    btn.addEventListener("click", () => applyFontScale(Number(btn.dataset.scaleBtn)));
  });

  document.querySelectorAll("[data-tab-btn]").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tabBtn));
  });

  $("btn-font-cycle").addEventListener("click", async () => {
    const next = (state.fontScaleLevel + 1) % 3;
    applyFontScale(next);
    if (state.mode === "demo") saveDemoSnapshot();
    else if (state.mode === "cloud" && state.user) {
      await updateVaultPreferences(state.user.uid, { fontScaleLevel: next });
    }
  });

  let lastBlockedHost = window.location.hostname || "your-site.vercel.app";

  $("btn-google-signin").addEventListener("click", async () => {
    $("auth-error-box").hidden = true;
    $("auth-domain-helper").hidden = true;
    const res = await signInWithGoogle();
    if (!res.ok) {
      if (res.code === "auth/unauthorized-domain") {
        lastBlockedHost = res.host || lastBlockedHost;
        $("domain-helper-text").textContent =
          `To enable Google Cloud Sync on "${lastBlockedHost}", add this domain once in Firebase Console → Authentication → Settings → Authorized domains, then click Sign in again.`;
        $("link-firebase-domains").href =
          `https://console.firebase.google.com/project/${encodeURIComponent(
            res.projectId || FIREBASE_CONFIG.projectId
          )}/authentication/settings`;
        $("btn-copy-domain").textContent = `Copy "${lastBlockedHost}"`;
        $("auth-domain-helper").hidden = false;
      } else if (res.message) {
        $("auth-error-box").textContent = res.message;
        $("auth-error-box").hidden = false;
      }
    }
  });

  $("btn-copy-domain").addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(lastBlockedHost);
      $("btn-copy-domain").textContent = "Copied!";
    } catch {
      $("btn-copy-domain").textContent = lastBlockedHost;
    }
  });

  $("btn-helper-use-now").addEventListener("click", () => enterDemoMode());
  $("btn-offline-demo").addEventListener("click", () => enterDemoMode());

  $("btn-custom-firebase").addEventListener("click", () => {
    const apiKeyIn = el("input", { type: "text", placeholder: "AIzaSy...", required: true });
    const authDomainIn = el("input", {
      type: "text",
      placeholder: "your-project.firebaseapp.com",
      required: true
    });
    const projectIdIn = el("input", { type: "text", placeholder: "your-project-id", required: true });
    const appIdIn = el("input", { type: "text", placeholder: "1:123456:web:abcdef" });
    const dbIdIn = el("input", { type: "text", value: "(default)", placeholder: "(default)" });

    const form = el(
      "form",
      {
        className: "stack-md",
        onSubmit: (e) => {
          e.preventDefault();
          if (!apiKeyIn.value.trim() || !authDomainIn.value.trim() || !projectIdIn.value.trim()) {
            return;
          }
          saveCustomFirebaseSettings({
            apiKey: apiKeyIn.value.trim(),
            authDomain: authDomainIn.value.trim(),
            projectId: projectIdIn.value.trim(),
            appId: appIdIn.value.trim(),
            databaseId: dbIdIn.value.trim() || "(default)"
          });
          window.location.reload();
        }
      },
      [
        el("p", {
          className: "muted-text",
          textContent:
            "If you do not have Firebase Console access to the default project, paste your own Firebase Web App settings here and authorize your Vercel domain there."
        }),
        el("label", { className: "field-group" }, [el("span", { textContent: "apiKey" }), apiKeyIn]),
        el("label", { className: "field-group" }, [
          el("span", { textContent: "authDomain" }),
          authDomainIn
        ]),
        el("label", { className: "field-group" }, [
          el("span", { textContent: "projectId" }),
          projectIdIn
        ]),
        el("label", { className: "field-group" }, [
          el("span", { textContent: "appId (Optional)" }),
          appIdIn
        ]),
        el("label", { className: "field-group" }, [
          el("span", { textContent: "Firestore Database ID" }),
          dbIdIn
        ]),
        el("div", { className: "row-wrap" }, [
          el("button", {
            type: "submit",
            className: "btn btn-primary btn-lg",
            style: "flex:1;",
            textContent: "Save & Reload"
          }),
          IS_CUSTOM_FIREBASE
            ? el("button", {
                type: "button",
                className: "btn btn-outline",
                textContent: "Reset Default",
                onClick: () => {
                  clearCustomFirebaseSettings();
                  window.location.reload();
                }
              })
            : null
        ])
      ]
    );
    openModal("Connect Custom Firebase Project", form);
  });

  $("vault-setup-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const p1 = $("setup-pin-input").value.trim();
    const p2 = $("setup-pin-confirm").value.trim();
    const errBox = $("vault-error-box");
    errBox.hidden = true;

    if (!/^\d{6}$/.test(p1)) {
      errBox.textContent = "Please enter an exact 6-digit numeric PIN.";
      errBox.hidden = false;
      return;
    }
    if (p1 !== p2) {
      errBox.textContent = "The two PINs do not match.";
      errBox.hidden = false;
      return;
    }
    try {
      const masterKey = generateRandomMasterKey();
      const salt = generateSalt();
      const recoveryCode = generateRecoveryCode();
      const wrappedKey = await wrapMasterKeyWithSecret(masterKey, p1, salt);
      await createVaultConfig({
        userId: state.user.uid,
        wrappedKey,
        salt: bytesToBase64(salt),
        hasCustomPin: true,
        fontScaleLevel: state.fontScaleLevel,
        biometricEnabled: false,
        dailyReminderHour: 20,
        dailyReminderMinute: 30
      });
      state.masterKey = masterKey;
      state.recoveryCode = recoveryCode;
      cacheSessionMasterKey(state.user.uid, masterKey, recoveryCode);
      enterCloudApp(state.user);
      showSyncConfirmation(
        "Encrypted Vault Created",
        "Your 3-month free founders trial is active with E2EE enabled."
      );
    } catch (err) {
      errBox.textContent = err?.message || "Could not create cloud vault.";
      errBox.hidden = false;
    }
  });

  $("vault-unlock-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const secret = $("unlock-secret-input").value.trim();
    const errBox = $("vault-error-box");
    errBox.hidden = true;
    if (!state.vaultConfig) return;

    try {
      const saltBytes = base64ToBytes(state.vaultConfig.salt);
      const unwrapped = await unwrapMasterKeyWithSecret(
        state.vaultConfig.wrappedKey,
        secret,
        saltBytes
      );
      if (!unwrapped) {
        errBox.textContent = "Incorrect Sync PIN or Recovery Code. Please try again.";
        errBox.hidden = false;
        return;
      }
      state.masterKey = unwrapped;
      cacheSessionMasterKey(state.user.uid, unwrapped);
      $("unlock-secret-input").value = "";
      enterCloudApp(state.user);
    } catch {
      errBox.textContent = "Could not unwrap encryption key.";
      errBox.hidden = false;
    }
  });

  $("btn-vault-signout").addEventListener("click", async () => {
    clearCloudSubscriptions();
    await signOutUser();
    showScreen("auth");
  });

  $("btn-open-caregiver-rail").addEventListener("click", openCaregiverModal);
  $("btn-open-caregiver-top").addEventListener("click", openCaregiverModal);
  $("btn-open-settings-rail").addEventListener("click", openSettingsModal);
  $("btn-open-settings-top").addEventListener("click", openSettingsModal);

  $("sync-pill-btn").addEventListener("click", async () => {
    if (state.mode === "demo") {
      showSyncConfirmation(
        "Local Browser Preview",
        "Sign in with Google for encrypted multi-device cloud backup."
      );
      return;
    }
    setSyncStatus("sync-busy", "Syncing...");
    await verifyVaultServerSync(state.user.uid);
    setSyncStatus("sync-ok", "Synced");
    showSyncConfirmation(
      "Cloud Backup Verified",
      "Your encrypted data matches your Android & web vault."
    );
  });

  $("btn-dismiss-alarm").addEventListener("click", () => {
    $("alarm-banner").hidden = true;
  });

  $("btn-close-modal").addEventListener("click", closeModal);
  $("modal-backdrop").addEventListener("click", (e) => {
    if (e.target === $("modal-backdrop")) closeModal();
  });
}

async function init() {
  applyFontScale(1);
  wireStaticEvents();
  startAlarmTicker();
  await resolveRedirectSignIn();

  observeAuth((user) => {
    if (!user) {
      if (state.mode === "demo") return;
      clearCloudSubscriptions();
      state.user = null;
      state.vaultConfig = null;
      state.masterKey = null;
      showScreen("auth");
      return;
    }
    state.user = user;
    attachCloudSubscriptions(user);
  });
}

init();
