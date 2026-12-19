(() => {
  'use strict';

  const STORAGE_KEY = 'hajiri_pwa_state_v1';
  const BANNER_DISMISS_KEY = 'hajiri_ios_install_dismissed_at';
  const IDB_NAME = 'HajiriOfflineDB';
  const IDB_STORE = 'state';
  const IDB_KEY = 'primary';

  const FIREBASE_DEFAULTS = {
    apiKey: 'AIzaSyAlxOtJ7yEZ7SUOPNv0Jjzu8wUiPQl_D_c',
    appId: '1:478230294415:web:8b9f8e97f1c9b84cb7a5fa',
    projectId: 'my-project-1561995505669',
    authDomain: 'my-project-1561995505669.firebaseapp.com',
    storageBucket: 'my-project-1561995505669.firebasestorage.app',
    messagingSenderId: '478230294415',
    databaseId: 'ai-studio-android-hajiriap-1cd30778-e1e8-4a2b-919b-0ee291516345'
  };

  function getEffectiveFirebaseConfig() {
    return {
      apiKey: (state.firebaseWebConfig?.apiKey || '').trim() || FIREBASE_DEFAULTS.apiKey,
      appId: (state.firebaseWebConfig?.appId || '').trim() || FIREBASE_DEFAULTS.appId
    };
  }

  const HINDI_MONTHS = [
    'जनवरी', 'फ़रवरी', 'मार्च', 'अप्रैल', 'मई', 'जून',
    'जुलाई', 'अगस्त', 'सितंबर', 'अक्टूबर', 'नवंबर', 'दिसंबर'
  ];
  const HINDI_WEEKDAYS = ['रवि', 'सोम', 'मंगल', 'बुध', 'गुरु', 'शुक्र', 'शनि'];
  const SITE_COLORS = ['#047857', '#1D4ED8', '#6D28D9', '#C2410C', '#BE185D', '#0E7490'];

  const THEMES = [
    { id: 'oled_black', label: 'OLED Black', emoji: '🖤', metaColor: '#000000' },
    { id: 'liquid_dark', label: 'लिक्विड डार्क', emoji: '🌙', metaColor: '#050915' },
    { id: 'liquid_light', label: 'लिक्विड लाइट', emoji: '🤍', metaColor: '#e4ecfa' },
    { id: 'ocean_glass', label: 'ओशन ब्लू', emoji: '🌊', metaColor: '#def2ff' },
    { id: 'rose_gold', label: 'रोज़ गोल्ड', emoji: '🌸', metaColor: '#ffe6ee' }
  ];

  const ATTENDANCE_STATUSES = [
    { id: 'present', label: 'हाजिर', short: 'P', color: '#10b981', bg: 'rgba(16,185,129,0.22)' },
    { id: 'absent', label: 'गैरहाजिर', short: 'A', color: '#f87171', bg: 'rgba(239,68,68,0.22)' },
    { id: 'half', label: 'आधा दिन', short: '½', color: '#fbbf24', bg: 'rgba(245,158,11,0.22)' },
    { id: 'leave', label: 'छुट्टी', short: 'L', color: '#38bdf8', bg: 'rgba(56,189,248,0.22)' }
  ];

  const EXPENSE_CATEGORIES = [
    { id: 'food', label: 'खाना / चाय', emoji: '🍔', color: '#f59e0b' },
    { id: 'transport', label: 'पेट्रोल / किराया', emoji: '⛽', color: '#0ea5e9' },
    { id: 'tools', label: 'सामान / औजार', emoji: '🛠️', color: '#8b5cf6' },
    { id: 'grocery', label: 'राशन / कमरा', emoji: '🏠', color: '#10b981' },
    { id: 'recharge', label: 'रिचार्ज / अन्य', emoji: '📱', color: '#ec4899' }
  ];

  function escapeHtml(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function todayKey() {
    const d = new Date();
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  }

  function monthKeyFromDate(d = new Date()) {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    return `${y}-${m}`;
  }

  function shiftMonthKey(monthKey, delta) {
    const [y, m] = monthKey.split('-').map(Number);
    const dt = new Date(y, (m - 1) + delta, 1);
    return monthKeyFromDate(dt);
  }

  function daysInMonthKey(monthKey) {
    const [y, m] = monthKey.split('-').map(Number);
    return new Date(y, m, 0).getDate();
  }

  function formatHindiMonthYear(monthKey) {
    const [y, m] = monthKey.split('-').map(Number);
    return `${HINDI_MONTHS[(m - 1 + 12) % 12]} ${y}`;
  }

  function formatHindiDate(dateKey) {
    const parts = (dateKey || '').split('-').map(Number);
    if (parts.length !== 3 || parts.some(Number.isNaN)) return dateKey;
    const [y, m, day] = parts;
    return `${day} ${HINDI_MONTHS[(m - 1 + 12) % 12]} ${y}`;
  }

  function formatInr(val) {
    const num = Math.round(Number(val) || 0);
    return num.toLocaleString('en-IN');
  }

  function makeId(prefix = 'id') {
    return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`;
  }

  function defaultState() {
    const nowMonth = monthKeyFromDate();
    return {
      version: 1,
      updatedAtMs: Date.now(),
      settings: {
        salary: 0,
        dailyWage: 0,
        wageMode: 'monthly',
        otRate: 50,
        workDays: 26,
        themeStyle: 'oled_black',
        settledMonths: [],
        monthPayments: {},
        activeSiteId: 'default',
        sites: [
          {
            id: 'default',
            name: 'मुख्य काम',
            wageMode: 'monthly',
            salary: 0,
            dailyWage: 0,
            otRate: 50,
            workDays: 26
          }
        ]
      },
      attendance: {},
      overtime: {},
      advances: [],
      expenses: [],
      transactions: [],
      firebaseWebConfig: {
        apiKey: '',
        appId: ''
      },
      ui: {
        tab: 'home',
        calendarMonth: nowMonth,
        expenseMonth: nowMonth,
        reportMonth: nowMonth,
        txFilter: 'all',
        txFormOpen: false
      }
    };
  }

  function sanitizeState(raw) {
    const base = defaultState();
    if (!raw || typeof raw !== 'object') return base;
    const sett = { ...base.settings, ...(raw.settings || {}) };
    if (!Array.isArray(sett.sites) || sett.sites.length === 0) {
      sett.sites = [{
        id: 'default',
        name: 'मुख्य काम',
        wageMode: sett.wageMode || 'monthly',
        salary: Number(sett.salary) || 0,
        dailyWage: Number(sett.dailyWage) || 0,
        otRate: Number(sett.otRate) || 50,
        workDays: Number(sett.workDays) || 26
      }];
    }
    if (!sett.sites.some((s) => s.id === sett.activeSiteId)) {
      sett.activeSiteId = sett.sites[0].id;
    }
    return {
      ...base,
      ...raw,
      settings: {
        ...sett,
        settledMonths: Array.isArray(sett.settledMonths) ? sett.settledMonths : [],
        monthPayments: sett.monthPayments && typeof sett.monthPayments === 'object' ? sett.monthPayments : {}
      },
      attendance: raw.attendance && typeof raw.attendance === 'object' ? raw.attendance : {},
      overtime: raw.overtime && typeof raw.overtime === 'object' ? raw.overtime : {},
      advances: Array.isArray(raw.advances) ? raw.advances : [],
      expenses: Array.isArray(raw.expenses) ? raw.expenses : [],
      transactions: Array.isArray(raw.transactions) ? raw.transactions : [],
      firebaseWebConfig: {
        apiKey: raw.firebaseWebConfig?.apiKey || '',
        appId: raw.firebaseWebConfig?.appId || ''
      },
      ui: {
        ...base.ui,
        ...(raw.ui || {})
      }
    };
  }

  // IndexedDB + localStorage Dual Persistence
  function openDb() {
    return new Promise((resolve) => {
      if (!('indexedDB' in window)) return resolve(null);
      try {
        const req = indexedDB.open(IDB_NAME, 1);
        req.onupgradeneeded = () => {
          const db = req.result;
          if (!db.objectStoreNames.contains(IDB_STORE)) {
            db.createObjectStore(IDB_STORE);
          }
        };
        req.onsuccess = () => resolve(req.result);
        req.onerror = () => resolve(null);
      } catch (_) {
        resolve(null);
      }
    });
  }

  async function loadInitialState() {
    let fromLs = null;
    try {
      const txt = localStorage.getItem(STORAGE_KEY);
      if (txt) fromLs = JSON.parse(txt);
    } catch (_) {}

    const db = await openDb();
    let fromIdb = null;
    if (db) {
      fromIdb = await new Promise((resolve) => {
        try {
          const tx = db.transaction(IDB_STORE, 'readonly');
          const req = tx.objectStore(IDB_STORE).get(IDB_KEY);
          req.onsuccess = () => resolve(req.result || null);
          req.onerror = () => resolve(null);
        } catch (_) {
          resolve(null);
        }
      });
    }

    if (fromIdb && fromLs) {
      return sanitizeState((fromIdb.updatedAtMs || 0) >= (fromLs.updatedAtMs || 0) ? fromIdb : fromLs);
    }
    return sanitizeState(fromIdb || fromLs || null);
  }

  async function persistState(nextState) {
    nextState.updatedAtMs = Date.now();
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(nextState));
    } catch (_) {}

    const db = await openDb();
    if (db) {
      try {
        const tx = db.transaction(IDB_STORE, 'readwrite');
        tx.objectStore(IDB_STORE).put(nextState, IDB_KEY);
      } catch (_) {}
    }
  }

  // Global App State
  let state = defaultState();
  let isOnline = navigator.onLine;
  let firebaseRuntime = {
    connected: false,
    user: null,
    syncStatus: 'ऑफ़लाइन लोकल मोड',
    db: null,
    auth: null,
    unsubs: []
  };

  // Site Helpers & Salary Calculations (1:1 parity with HajiriViewModel.kt)
  function resolveSitesList(sett = state.settings) {
    return Array.isArray(sett.sites) && sett.sites.length > 0 ? sett.sites : defaultState().settings.sites;
  }

  function getActiveSite(sett = state.settings) {
    const list = resolveSitesList(sett);
    return list.find((s) => s.id === sett.activeSiteId) || list[0];
  }

  function siteColorIndex(siteId, list = resolveSitesList()) {
    const idx = list.findIndex((s) => s.id === siteId);
    return idx >= 0 ? idx : 0;
  }

  function siteColor(idx) {
    return SITE_COLORS[(idx % SITE_COLORS.length + SITE_COLORS.length) % SITE_COLORS.length];
  }

  function matchSite(siteId, sett) {
    const list = resolveSitesList(sett);
    if (siteId) {
      const found = list.find((s) => s.id === siteId);
      if (found) return found;
    }
    return list.find((s) => s.id === 'default') || list[0];
  }

  function effectiveWorkDaysFor(monthKey, siteId, sett) {
    const dim = daysInMonthKey(monthKey);
    const matched = matchSite(siteId, sett);
    const cfg = Number(matched?.workDays ?? sett.workDays) || 26;
    return cfg >= 1 && cfg <= 31 && cfg !== 26 ? cfg : dim;
  }

  function perDayForSite(monthKey, siteId, sett) {
    const matched = matchSite(siteId, sett);
    const wd = effectiveWorkDaysFor(monthKey, siteId, sett);
    const mode = matched?.wageMode || sett.wageMode || 'monthly';
    if (mode === 'daily') return Number(matched?.dailyWage ?? sett.dailyWage) || 0;
    const monthly = Number(matched?.salary ?? sett.salary) || 0;
    return monthly > 0 ? monthly / wd : 0;
  }

  function otRateForSite(siteId, sett) {
    const matched = matchSite(siteId, sett);
    return Number(matched?.otRate ?? sett.otRate) || 0;
  }

  function calculateSingleMonthRawNet(monthKey) {
    const sett = state.settings;
    let base = 0;
    let otEarn = 0;
    let adv = 0;

    Object.entries(state.attendance).forEach(([k, v]) => {
      if (k.startsWith(monthKey)) {
        const rate = perDayForSite(monthKey, v.siteId, sett);
        if (v.status === 'present') base += rate;
        else if (v.status === 'half') base += rate / 2;
      }
    });

    Object.entries(state.overtime).forEach(([k, rec]) => {
      if (k.startsWith(monthKey)) {
        otEarn += (Number(rec.hours) || 0) * otRateForSite(rec.siteId, sett);
      }
    });

    state.advances.forEach((a) => {
      if ((a.dateKey || '').startsWith(monthKey)) {
        adv += Number(a.amount) || 0;
      }
    });

    return Math.max(0, base + otEarn - adv);
  }

  function extractMonthKeyFromPaymentKey(key) {
    if (!key || typeof key !== 'string') return null;
    if (key.startsWith('due@')) {
      const m = key.slice(4, 11);
      return /^\d{4}-\d{2}$/.test(m) ? m : null;
    }
    const m = key.slice(0, 7);
    if (/^\d{4}-\d{2}$/.test(m) && (key.length === 7 || key[7] === '@')) return m;
    return null;
  }

  function computePreviousMonthBreakdown(monthKey) {
    const sett = state.settings;
    const sitesList = resolveSitesList(sett);
    const defaultSiteId = (sitesList.find((s) => s.id === 'default') || sitesList[0]).id;
    const resolveSid = (rawId) => (rawId && sitesList.some((s) => s.id === rawId) ? rawId : defaultSiteId);

    const siteBase = new Map();
    const siteOt = new Map();
    const siteAdv = new Map();
    const manualDue = new Map();
    sitesList.forEach((s) => {
      siteBase.set(s.id, 0);
      siteOt.set(s.id, 0);
      siteAdv.set(s.id, 0);
      manualDue.set(s.id, 0);
    });

    Object.entries(state.attendance).forEach(([k, v]) => {
      if (!k.startsWith(monthKey)) return;
      const sid = resolveSid(v.siteId);
      const rate = perDayForSite(monthKey, sid, sett);
      if (v.status === 'present') siteBase.set(sid, siteBase.get(sid) + rate);
      else if (v.status === 'half') siteBase.set(sid, siteBase.get(sid) + rate / 2);
    });

    Object.entries(state.overtime).forEach(([k, rec]) => {
      if (!k.startsWith(monthKey)) return;
      const sid = resolveSid(rec.siteId);
      siteOt.set(sid, siteOt.get(sid) + (Number(rec.hours) || 0) * otRateForSite(sid, sett));
    });

    state.advances.forEach((a) => {
      if (!(a.dateKey || '').startsWith(monthKey)) return;
      const sid = resolveSid(a.siteId);
      siteAdv.set(sid, siteAdv.get(sid) + (Number(a.amount) || 0));
    });

    Object.entries(sett.monthPayments || {}).forEach(([k, val]) => {
      if (k.startsWith(`due@${monthKey}@`) && Number(val) > 0) {
        const sid = resolveSid(k.slice(`due@${monthKey}@`.length));
        manualDue.set(sid, manualDue.get(sid) + Number(val));
      }
    });

    let sumBase = 0, sumOt = 0, sumAdv = 0, sumManual = 0;
    const siteAuto = new Map();
    const siteTotals = new Map();
    sitesList.forEach((s) => {
      const b = siteBase.get(s.id) || 0;
      const o = siteOt.get(s.id) || 0;
      const ad = siteAdv.get(s.id) || 0;
      const man = manualDue.get(s.id) || 0;
      sumBase += b; sumOt += o; sumAdv += ad; sumManual += man;
      const autoNet = Math.max(0, b + o - ad);
      siteAuto.set(s.id, autoNet);
      siteTotals.set(s.id, autoNet + man);
    });

    const totalEarned = Math.max(0, sumBase + sumOt - sumAdv) + sumManual;
    const isMonthSettled = (sett.settledMonths || []).includes(monthKey);
    const hasPerSiteOverrides = !isMonthSettled && (
      (sett.settledMonths || []).some((k) => k.startsWith(`${monthKey}@`)) ||
      Object.keys(sett.monthPayments || {}).some((k) => k.startsWith(`${monthKey}@`))
    );

    if (isMonthSettled) {
      const siteBalances = sitesList.map((s, idx) => {
        const autoEarnings = siteAuto.get(s.id) || 0;
        const manualPendingAmount = manualDue.get(s.id) || 0;
        const totalAmount = autoEarnings + manualPendingAmount;
        if (totalAmount <= 0) return null;
        return {
          siteId: s.id, siteName: s.name, colorIndex: idx,
          autoEarnings, manualPendingAmount, totalAmount,
          paidAmount: totalAmount, remainingAmount: 0, isSettled: true
        };
      }).filter(Boolean);
      return {
        earned: totalEarned,
        paid: totalEarned,
        remaining: 0,
        isSettled: totalEarned > 0,
        siteBalances
      };
    }

    if (hasPerSiteOverrides) {
      let sumEarned = 0, sumPaid = 0, sumRem = 0;
      const siteBalances = sitesList.map((s, idx) => {
        const autoEarnings = siteAuto.get(s.id) || 0;
        const manualPendingAmount = manualDue.get(s.id) || 0;
        const totalAmount = autoEarnings + manualPendingAmount;
        if (totalAmount <= 0) return null;
        const spKey = `${monthKey}@${s.id}`;
        const siteSettled = (sett.settledMonths || []).includes(spKey);
        const paidAmount = siteSettled
          ? totalAmount
          : Math.max(0, Math.min(totalAmount, Number(sett.monthPayments[spKey] || 0)));
        const remainingAmount = Math.max(0, totalAmount - paidAmount);
        sumEarned += totalAmount; sumPaid += paidAmount; sumRem += remainingAmount;
        return {
          siteId: s.id, siteName: s.name, colorIndex: idx,
          autoEarnings, manualPendingAmount, totalAmount,
          paidAmount, remainingAmount,
          isSettled: totalAmount > 0 && remainingAmount <= 0.01
        };
      }).filter(Boolean);
      return {
        earned: sumEarned,
        paid: sumPaid,
        remaining: sumRem,
        isSettled: sumEarned > 0 && sumRem <= 0.01,
        siteBalances
      };
    }

    const monthPaid = Math.max(0, Math.min(totalEarned, Number((sett.monthPayments || {})[monthKey] || 0)));
    const monthRem = Math.max(0, totalEarned - monthPaid);
    let sumSiteTotals = 0;
    siteTotals.forEach((v) => { sumSiteTotals += v; });

    const siteBalances = sitesList.map((s, idx) => {
      const autoEarnings = siteAuto.get(s.id) || 0;
      const manualPendingAmount = manualDue.get(s.id) || 0;
      const totalAmount = autoEarnings + manualPendingAmount;
      if (totalAmount <= 0) return null;
      const paidAmount = (sumSiteTotals > 0 && monthPaid > 0)
        ? Math.max(0, Math.min(totalAmount, (totalAmount / sumSiteTotals) * monthPaid))
        : 0;
      const remainingAmount = Math.max(0, totalAmount - paidAmount);
      return {
        siteId: s.id, siteName: s.name, colorIndex: idx,
        autoEarnings, manualPendingAmount, totalAmount,
        paidAmount, remainingAmount,
        isSettled: totalAmount > 0 && remainingAmount <= 0.01
      };
    }).filter(Boolean);

    return {
      earned: totalEarned,
      paid: monthPaid,
      remaining: monthRem,
      isSettled: totalEarned > 0 && monthRem <= 0.01,
      siteBalances
    };
  }

  function calculateMonthlyStats(monthKey) {
    const sett = state.settings;
    const sitesList = resolveSitesList(sett);
    const defaultSiteId = (sitesList.find((s) => s.id === 'default') || sitesList[0]).id;

    const siteMap = new Map();
    sitesList.forEach((s, idx) => {
      siteMap.set(s.id, {
        siteId: s.id,
        siteName: s.name,
        colorIndex: idx,
        presentDays: 0,
        absentDays: 0,
        halfDays: 0,
        leaveDays: 0,
        otHours: 0,
        baseEarnings: 0,
        otEarnings: 0,
        advanceAmount: 0
      });
    });

    function accFor(rawSiteId) {
      const id = rawSiteId && siteMap.has(rawSiteId) ? rawSiteId : defaultSiteId;
      return [id, siteMap.get(id)];
    }

    let p = 0, a = 0, h = 0, l = 0;
    let baseEarnings = 0, totalOt = 0, otEarnings = 0, totalAdvance = 0;

    Object.entries(state.attendance).forEach(([k, v]) => {
      if (!k.startsWith(monthKey)) return;
      const [sid, acc] = accFor(v.siteId);
      const rate = perDayForSite(monthKey, sid, sett);
      if (v.status === 'present') {
        p++; acc.presentDays++; baseEarnings += rate; acc.baseEarnings += rate;
      } else if (v.status === 'absent') {
        a++; acc.absentDays++;
      } else if (v.status === 'half') {
        h++; acc.halfDays++; baseEarnings += rate / 2; acc.baseEarnings += rate / 2;
      } else if (v.status === 'leave') {
        l++; acc.leaveDays++;
      }
    });

    Object.entries(state.overtime).forEach(([k, rec]) => {
      if (!k.startsWith(monthKey)) return;
      const [sid, acc] = accFor(rec.siteId);
      const hrs = Number(rec.hours) || 0;
      const earned = hrs * otRateForSite(sid, sett);
      totalOt += hrs;
      otEarnings += earned;
      acc.otHours += hrs;
      acc.otEarnings += earned;
    });

    state.advances.forEach((item) => {
      if ((item.dateKey || '').startsWith(monthKey)) {
        const amt = Number(item.amount) || 0;
        totalAdvance += amt;
        const [, acc] = accFor(item.siteId);
        acc.advanceAmount += amt;
      }
    });

    const candidateMonths = new Set();
    for (let offset = 1; offset <= 24; offset++) {
      candidateMonths.add(shiftMonthKey(monthKey, -offset));
    }
    Object.keys(state.attendance).forEach((k) => {
      if (k.length >= 7 && k.slice(0, 7) < monthKey) candidateMonths.add(k.slice(0, 7));
    });
    Object.keys(state.overtime).forEach((k) => {
      if (k.length >= 7 && k.slice(0, 7) < monthKey) candidateMonths.add(k.slice(0, 7));
    });
    state.advances.forEach((item) => {
      const m = (item.dateKey || '').slice(0, 7);
      if (m.length === 7 && m < monthKey) candidateMonths.add(m);
    });
    Object.keys(sett.monthPayments || {}).forEach((k) => {
      const m = extractMonthKeyFromPaymentKey(k);
      if (m && m < monthKey) candidateMonths.add(m);
    });

    let carryForwardAdded = 0;
    let pendingMonthsCount = 0;
    const pendingBySite = new Map();
    candidateMonths.forEach((pm) => {
      const bd = computePreviousMonthBreakdown(pm);
      if (bd.remaining > 0.01) {
        carryForwardAdded += bd.remaining;
        pendingMonthsCount++;
        bd.siteBalances.forEach((sb) => {
          if (sb.remainingAmount > 0.01) {
            pendingBySite.set(sb.siteId, (pendingBySite.get(sb.siteId) || 0) + sb.remainingAmount);
          }
        });
      }
    });

    const siteBreakdowns = Array.from(siteMap.values()).map((acc) => {
      const gross = acc.baseEarnings + acc.otEarnings;
      const sitePrevPending = pendingBySite.get(acc.siteId) || 0;
      return {
        ...acc,
        totalEarnings: gross,
        advanceAmount: acc.advanceAmount,
        previousPendingAmount: sitePrevPending,
        netEarnings: Math.max(0, gross - acc.advanceAmount + sitePrevPending),
        workedDays: acc.presentDays + acc.halfDays * 0.5
      };
    });

    const previousPendingSiteBalances = sitesList.map((s, idx) => {
      const rem = pendingBySite.get(s.id) || 0;
      return rem > 0.01
        ? { siteId: s.id, siteName: s.name, colorIndex: idx, remainingAmount: rem }
        : null;
    }).filter(Boolean);

    const prevMonthKey = shiftMonthKey(monthKey, -1);
    const prevMonthTitle = formatHindiMonthYear(prevMonthKey);
    const prevBd = computePreviousMonthBreakdown(prevMonthKey);
    const prevEarned = prevBd.earned;
    const prevPaid = prevBd.paid;
    const prevRemaining = prevBd.remaining;
    const isPrevReceived = prevBd.isSettled;

    const workedDays = p + h * 0.5;
    const effectiveWd = effectiveWorkDaysFor(monthKey, sett.activeSiteId, sett);
    const attendancePercentage = effectiveWd > 0
      ? Math.max(0, Math.min(100, Math.round((workedDays / effectiveWd) * 100)))
      : 0;

    return {
      yearMonth: monthKey,
      presentDays: p,
      absentDays: a,
      halfDays: h,
      leaveDays: l,
      totalOtHours: totalOt,
      totalAdvance,
      baseEarnings,
      otEarnings,
      perDayRate: perDayForSite(monthKey, sett.activeSiteId, sett),
      previousMonthKey: prevMonthKey,
      previousMonthTitle: prevMonthTitle,
      previousMonthRawBalance: prevRemaining,
      previousMonthPaidAmount: prevPaid,
      previousMonthsPendingCount: pendingMonthsCount,
      isPreviousMonthReceived: prevEarned > 0 ? isPrevReceived : carryForwardAdded <= 0.01,
      carryForwardAdded,
      netTakeHome: Math.max(0, baseEarnings + otEarnings - totalAdvance + carryForwardAdded),
      attendancePercentage,
      workedDays,
      siteBreakdowns,
      previousPendingSiteBalances
    };
  }

  function getPreviousMonthsSummary(currentMonthKey, includeEmptyForPicker = false) {
    const months = new Set();
    for (let i = 1; i <= 12; i++) months.add(shiftMonthKey(currentMonthKey, -i));
    Object.keys(state.attendance).forEach((k) => {
      const m = k.slice(0, 7);
      if (m < currentMonthKey) months.add(m);
    });
    Object.keys(state.overtime).forEach((k) => {
      const m = k.slice(0, 7);
      if (m < currentMonthKey) months.add(m);
    });
    state.advances.forEach((item) => {
      const m = (item.dateKey || '').slice(0, 7);
      if (m.length === 7 && m < currentMonthKey) months.add(m);
    });
    Object.keys(state.settings.monthPayments || {}).forEach((k) => {
      const m = extractMonthKeyFromPaymentKey(k);
      if (m && m < currentMonthKey) months.add(m);
    });
    return Array.from(months)
      .sort()
      .reverse()
      .map((mKey) => {
        const bd = computePreviousMonthBreakdown(mKey);
        return {
          mKey,
          title: formatHindiMonthYear(mKey),
          earned: bd.earned,
          paid: bd.paid,
          remaining: bd.remaining,
          isSettled: bd.isSettled,
          siteBalances: bd.siteBalances
        };
      })
      .filter((x) => includeEmptyForPicker || x.earned > 0 || x.paid > 0);
  }

  // iOS Safari Detection & Install Guide
  function isIosSafariNotStandalone() {
    const ua = window.navigator.userAgent || '';
    const isIos = /iPad|iPhone|iPod/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
    const isStandalone = window.navigator.standalone === true || window.matchMedia('(display-mode: standalone)').matches;
    return isIos && !isStandalone;
  }

  function shouldShowIosBanner() {
    if (!isIosSafariNotStandalone()) return false;
    try {
      const dismissedAt = Number(localStorage.getItem(BANNER_DISMISS_KEY) || 0);
      return Date.now() - dismissedAt > 3 * 24 * 60 * 60 * 1000;
    } catch (_) {
      return true;
    }
  }

  // Toast Helper
  let toastTimer = null;
  function showToast(msg) {
    const root = document.getElementById('toast-root');
    if (!root) return;
    root.innerHTML = `<div class="toast-pill">${escapeHtml(msg)}</div>`;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
      root.innerHTML = '';
    }, 2600);
  }

  // Theme Application
  function applyTheme(themeId) {
    const chosen = THEMES.find((t) => t.id === themeId) || THEMES[0];
    document.documentElement.setAttribute('data-theme', chosen.id);
    const meta = document.getElementById('theme-color-meta');
    if (meta) meta.setAttribute('content', chosen.metaColor);
  }

  // Commit state change + optional Firestore sync
  function commit(mutator, syncAction) {
    mutator(state);
    applyTheme(state.settings.themeStyle);
    persistState(state);
    render();
    if (syncAction && firebaseRuntime.connected) {
      syncAction().catch((err) => console.warn('Cloud sync deferred:', err));
    }
  }

  // Modal System
  function openModal(title, bodyHtml, onMount) {
    const root = document.getElementById('modal-root');
    root.classList.add('open');
    root.setAttribute('aria-hidden', 'false');
    root.innerHTML = `
      <div class="modal-card" role="dialog" aria-modal="true">
        <div class="modal-header">
          <h2 class="modal-title">${escapeHtml(title)}</h2>
          <button type="button" class="mini-icon-btn" id="modal-close-btn" aria-label="बंद करें">✕</button>
        </div>
        <div id="modal-body">${bodyHtml}</div>
      </div>
    `;
    root.onclick = (e) => {
      if (e.target === root) closeModal();
    };
    document.getElementById('modal-close-btn').onclick = closeModal;
    if (onMount) onMount(root);
  }

  function closeModal() {
    const root = document.getElementById('modal-root');
    root.classList.remove('open');
    root.setAttribute('aria-hidden', 'true');
    root.innerHTML = '';
  }

  // Modals: Day Attendance + OT + Note
  function openDayModal(dateKey) {
    const sites = resolveSitesList();
    const activeSite = getActiveSite();
    const rec = state.attendance[dateKey] || null;
    const ot = state.overtime[dateKey] || null;
    let selectedStatus = rec ? rec.status : 'present';
    let selectedSiteId = rec?.siteId && sites.some((s) => s.id === rec.siteId) ? rec.siteId : activeSite.id;
    let otHours = ot ? Number(ot.hours) : 0;
    const initialNote = rec?.note || '';

    const statusBtns = ATTENDANCE_STATUSES.map((st) => `
      <button type="button" class="status-choice" data-status="${st.id}">
        <span>${st.short}</span>
        <span>${st.label}</span>
      </button>
    `).join('');

    const siteOptions = sites.map((s) => `
      <option value="${escapeHtml(s.id)}" ${s.id === selectedSiteId ? 'selected' : ''}>${escapeHtml(s.name)}</option>
    `).join('');

    openModal(`📅 ${formatHindiDate(dateKey)}`, `
      <div class="status-grid-4" id="day-status-grid">${statusBtns}</div>
      ${sites.length > 1 ? `
        <div class="field-group">
          <label class="field-label" for="day-site-select">साइट चुनें</label>
          <select id="day-site-select" class="field-select">${siteOptions}</select>
        </div>
      ` : ''}
      <div class="field-group">
        <label class="field-label">ओवरटाइम (घंटे)</label>
        <div class="row-actions" style="justify-content:space-between;background:var(--field-bg);padding:8px 12px;border-radius:13px;border:1px solid var(--divider);">
          <button type="button" class="mini-icon-btn" id="ot-minus">−</button>
          <strong id="ot-val-lbl" style="font-size:16px;">${otHours} घंटे</strong>
          <button type="button" class="mini-icon-btn" id="ot-plus">+</button>
        </div>
      </div>
      <div class="field-group">
        <label class="field-label" for="day-note-input">नोट / विवरण (वैकल्पिक)</label>
        <input id="day-note-input" class="field-input" type="text" maxlength="200" placeholder="जैसे: सीमेंट का काम, डबल शिफ्ट..." value="${escapeHtml(initialNote)}">
      </div>
      <div style="display:flex;gap:8px;margin-top:10px;">
        ${rec || ot ? `<button type="button" class="btn-danger" id="day-clear-btn" style="flex:1;">हटाएं</button>` : ''}
        <button type="button" class="btn-primary" id="day-save-btn" style="flex:2;">सेव करें</button>
      </div>
    `, () => {
      const refreshChoices = () => {
        document.querySelectorAll('#day-status-grid .status-choice').forEach((btn) => {
          const st = ATTENDANCE_STATUSES.find((x) => x.id === btn.dataset.status);
          const active = btn.dataset.status === selectedStatus;
          btn.style.borderColor = active ? st.color : 'var(--divider)';
          btn.style.background = active ? st.bg : 'var(--field-bg)';
          btn.style.color = active ? st.color : 'var(--text-primary)';
        });
      };
      refreshChoices();

      document.querySelectorAll('#day-status-grid .status-choice').forEach((btn) => {
        btn.onclick = () => {
          selectedStatus = btn.dataset.status;
          refreshChoices();
        };
      });

      const siteEl = document.getElementById('day-site-select');
      if (siteEl) siteEl.onchange = () => { selectedSiteId = siteEl.value; };

      const otLbl = document.getElementById('ot-val-lbl');
      document.getElementById('ot-minus').onclick = () => {
        otHours = Math.max(0, Math.round((otHours - 0.5) * 10) / 10);
        otLbl.textContent = `${otHours} घंटे`;
      };
      document.getElementById('ot-plus').onclick = () => {
        otHours = Math.min(24, Math.round((otHours + 0.5) * 10) / 10);
        otLbl.textContent = `${otHours} घंटे`;
      };

      const clearBtn = document.getElementById('day-clear-btn');
      if (clearBtn) {
        clearBtn.onclick = () => {
          commit((s) => {
            delete s.attendance[dateKey];
            delete s.overtime[dateKey];
          }, () => syncDeleteDay(dateKey));
          closeModal();
          showToast('हाजिरी हटाई गई');
        };
      }

      document.getElementById('day-save-btn').onclick = () => {
        const note = document.getElementById('day-note-input').value.trim();
        const nowIso = Date.now();
        commit((s) => {
          s.attendance[dateKey] = {
            status: selectedStatus,
            note,
            siteId: selectedSiteId,
            createdAtMs: rec?.createdAtMs || nowIso,
            updatedAtMs: nowIso
          };
          if (otHours > 0) {
            s.overtime[dateKey] = {
              dateKey,
              hours: otHours,
              siteId: selectedSiteId,
              createdAtMs: ot?.createdAtMs || nowIso,
              updatedAtMs: nowIso
            };
          } else {
            delete s.overtime[dateKey];
          }
        }, () => syncSaveDay(dateKey));
        closeModal();
        showToast('✅ हाजिरी सेव हो गई');
      };
    });
  }

  // Modal: Add Advance (with site selection for per-site deduction)
  function openAddAdvanceModal() {
    const sites = resolveSitesList();
    let selectedSiteId = getActiveSite().id;
    const siteOptions = sites.map((s) => `
      <option value="${escapeHtml(s.id)}" ${s.id === selectedSiteId ? 'selected' : ''}>${escapeHtml(s.name)}</option>
    `).join('');

    openModal('💳 दिए गए पैसे जोड़ें', `
      ${sites.length > 1 ? `
        <div class="field-group">
          <label class="field-label" for="adv-site">🏗️ किस साइट से पैसे लिए?</label>
          <select id="adv-site" class="field-select">${siteOptions}</select>
        </div>
      ` : ''}
      <div class="field-group">
        <label class="field-label" for="adv-amt">राशि (₹) *</label>
        <input id="adv-amt" class="field-input" type="number" inputmode="decimal" placeholder="जैसे: 500">
      </div>
      <div class="field-group">
        <label class="field-label" for="adv-date">तारीख</label>
        <input id="adv-date" class="field-input" type="date" value="${todayKey()}" max="${todayKey()}">
      </div>
      <div class="field-group">
        <label class="field-label" for="adv-reason">कारण / नोट</label>
        <input id="adv-reason" class="field-input" type="text" maxlength="180" placeholder="जैसे: घर खर्च, किराया...">
      </div>
      <button type="button" class="btn-primary" id="adv-save-btn">एडवांस सेव करें</button>
    `, () => {
      const advSiteEl = document.getElementById('adv-site');
      if (advSiteEl) advSiteEl.onchange = () => { selectedSiteId = advSiteEl.value; };

      document.getElementById('adv-save-btn').onclick = () => {
        const amount = Number(document.getElementById('adv-amt').value);
        const dateKey = document.getElementById('adv-date').value || todayKey();
        const reason = document.getElementById('adv-reason').value.trim() || 'एडवांस';
        if (!amount || amount <= 0) {
          showToast('सही राशि दर्ज करें');
          return;
        }
        const matched = matchSite(selectedSiteId, state.settings);
        const item = {
          id: makeId('adv'),
          amount,
          reason,
          dateKey,
          siteId: matched.id,
          createdAtMs: Date.now()
        };
        commit((s) => {
          s.advances.unshift(item);
        }, () => syncSaveAdvance(item));
        closeModal();
        showToast(sites.length > 1
          ? `💳 ₹${formatInr(amount)} (${matched.name}) एडवांस सेव ✓`
          : '✅ एडवांस सेव हो गया');
      };
    });
  }

  function clearPerSiteSettlementOverrides(sett, mk) {
    sett.settledMonths = (sett.settledMonths || []).filter((x) => x !== mk && !x.startsWith(`${mk}@`));
    Object.keys(sett.monthPayments || {}).forEach((k) => {
      if (k === mk || k.startsWith(`${mk}@`)) {
        delete sett.monthPayments[k];
      }
    });
  }

  // Modal: Previous Months Settlement (with per-site pending tagging & payment)
  function openPrevBalanceModal(initialShowAdd = false) {
    const curMk = monthKeyFromDate();
    const months = getPreviousMonthsSummary(curMk, false);
    const pickerMonths = getPreviousMonthsSummary(curMk, true);
    const sites = resolveSitesList();

    const monthOptions = pickerMonths.map((m) => `
      <option value="${escapeHtml(m.mKey)}">${escapeHtml(m.title)}</option>
    `).join('');
    const siteOptions = sites.map((s) => `
      <option value="${escapeHtml(s.id)}">${escapeHtml(s.name)}</option>
    `).join('');

    const addPanelHtml = `
      <div class="glass-subcard" style="margin-bottom:12px;border:1px solid rgba(99,102,241,0.35);">
        <button type="button" id="toggle-prev-due-form-btn" style="width:100%;display:flex;justify-content:space-between;align-items:center;font-weight:800;font-size:12.5px;color:var(--accent);">
          <span>➕ किस साइट पर बाकी है? (नया बाकी जोड़ें)</span>
          <span>${initialShowAdd ? '▲' : '▼'}</span>
        </button>
        <div id="prev-due-add-panel" style="display:${initialShowAdd ? 'block' : 'none'};margin-top:10px;">
          <div class="field-group" style="margin-bottom:8px;">
            <label class="field-label" for="prev-due-month">📅 किस महीने का बाकी है?</label>
            <select id="prev-due-month" class="field-select">${monthOptions}</select>
          </div>
          <div class="field-group" style="margin-bottom:8px;">
            <label class="field-label" for="prev-due-site">🏗️ किस साइट पर पैसा बाकी है?</label>
            <select id="prev-due-site" class="field-select">${siteOptions}</select>
          </div>
          <div style="display:flex;gap:6px;align-items:center;">
            <input type="number" inputmode="decimal" id="prev-due-amt" class="field-input" style="min-height:42px;padding:6px 10px;font-size:13px;" placeholder="बाकी राशि (₹) जैसे: 2500">
            <button type="button" class="btn-primary btn-sm" id="prev-due-save-btn" style="width:auto;white-space:nowrap;">सेव ✓</button>
          </div>
        </div>
      </div>
    `;

    const rows = months.length === 0
      ? `<p class="section-sub">पिछले महीनों का कोई बकाया डेटा नहीं मिला। ऊपर से किसी साइट का पिछला बाकी जोड़ें।</p>`
      : months.map((m) => `
        <div class="glass-subcard" style="margin-bottom:10px;">
          <div class="section-row">
            <strong>${escapeHtml(m.title)}</strong>
            <strong style="color:${m.remaining > 0 ? 'var(--amber)' : 'var(--green)'}">
              ${m.remaining > 0 ? `बाकी: ₹${formatInr(m.remaining)}` : '✅ चुकता'}
            </strong>
          </div>
          <div class="row-meta" style="margin:4px 0 8px;">कुल कमाई: ₹${formatInr(m.earned)} • मिला: ₹${formatInr(m.paid)}</div>
          ${m.siteBalances.length > 0 ? `
            <div style="background:var(--bg-soft, rgba(148,163,184,0.1));border-radius:10px;padding:8px;margin-bottom:8px;display:grid;gap:8px;">
              <div style="font-size:10.5px;font-weight:800;color:var(--text-secondary);">🏗️ साइट के अनुसार बाकी:</div>
              ${m.siteBalances.map((sb) => {
                const sCol = siteColor(sb.colorIndex);
                return `
                  <div style="display:grid;gap:5px;">
                    <div class="section-row" style="gap:6px;">
                      <div style="display:flex;align-items:center;gap:6px;min-width:0;flex:1;">
                        <span class="site-dot" style="background:${sCol};"></span>
                        <div style="min-width:0;">
                          <div style="font-size:12px;font-weight:800;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">
                            ${escapeHtml(sb.siteName)}${sb.manualPendingAmount > 0 ? ` (दर्ज ₹${formatInr(sb.manualPendingAmount)})` : ''}
                          </div>
                          <div class="row-meta">कुल ₹${formatInr(sb.totalAmount)} • मिला ₹${formatInr(sb.paidAmount)}</div>
                        </div>
                      </div>
                      <strong style="font-size:12px;color:${sb.remainingAmount > 0.01 ? sCol : 'var(--green)'};white-space:nowrap;">
                        ${sb.remainingAmount > 0.01 ? `बाकी ₹${formatInr(sb.remainingAmount)}` : '✅ चुकता'}
                      </strong>
                    </div>
                    <div style="display:flex;gap:5px;align-items:center;">
                      <input type="number" inputmode="decimal" class="field-input" style="min-height:36px;padding:5px 8px;font-size:12px;" data-ps-inp="${escapeHtml(m.mKey)}@${escapeHtml(sb.siteId)}" placeholder="मिला ₹" value="${sb.paidAmount > 0 ? sb.paidAmount : ''}">
                      <button type="button" class="btn-secondary btn-sm" data-ps-save="${escapeHtml(m.mKey)}@${escapeHtml(sb.siteId)}">सेव</button>
                      <button type="button" class="btn-secondary btn-sm" data-ps-toggle="${escapeHtml(m.mKey)}@${escapeHtml(sb.siteId)}" data-settled="${sb.isSettled ? '1' : '0'}">${sb.isSettled ? 'बाकी' : '✓ मिला'}</button>
                      ${sb.manualPendingAmount > 0 ? `<button type="button" class="mini-icon-btn" data-ps-del="${escapeHtml(m.mKey)}@${escapeHtml(sb.siteId)}" aria-label="हटाएं">🗑️</button>` : ''}
                    </div>
                  </div>
                `;
              }).join('')}
            </div>
          ` : ''}
          <div style="display:flex;gap:6px;">
            <input type="number" inputmode="decimal" class="field-input" style="min-height:38px;padding:6px 10px;font-size:13px;" id="pm-inp-${m.mKey}" placeholder="पूरे माह की मिली राशि ₹" value="${m.paid > 0 ? m.paid : ''}">
            <button type="button" class="btn-secondary btn-sm" data-pm-save="${m.mKey}">सेव</button>
            <button type="button" class="btn-secondary btn-sm" data-pm-toggle="${m.mKey}" data-settled="${m.isSettled ? '1' : '0'}">${m.isSettled ? 'बाकी करें' : 'पूरा मिला'}</button>
          </div>
        </div>
      `).join('');

    openModal('💼 पिछले महीनों का हिसाब', addPanelHtml + rows, () => {
      const toggleBtn = document.getElementById('toggle-prev-due-form-btn');
      const panel = document.getElementById('prev-due-add-panel');
      if (toggleBtn && panel) {
        toggleBtn.onclick = () => {
          const isOpen = panel.style.display !== 'none';
          panel.style.display = isOpen ? 'none' : 'block';
        };
      }
      const addSaveBtn = document.getElementById('prev-due-save-btn');
      if (addSaveBtn) {
        addSaveBtn.onclick = () => {
          const mk = document.getElementById('prev-due-month').value;
          const sid = document.getElementById('prev-due-site').value || 'default';
          const amt = Number(document.getElementById('prev-due-amt').value) || 0;
          if (amt <= 0) {
            showToast('⚠️ सही बाकी राशि डालें');
            return;
          }
          const matched = matchSite(sid, state.settings);
          commit((s) => {
            if (!s.settings.monthPayments) s.settings.monthPayments = {};
            s.settings.monthPayments[`due@${mk}@${matched.id}`] = amt;
          }, syncSaveSettings);
          openPrevBalanceModal(false);
          showToast(`💼 ${formatHindiMonthYear(mk)} • ${matched.name}: ₹${formatInr(amt)} बाकी सेव ✓`);
        };
      }
      document.querySelectorAll('[data-ps-save]').forEach((btn) => {
        btn.onclick = () => {
          const spKey = btn.dataset.psSave;
          const inp = document.querySelector(`[data-ps-inp="${CSS.escape(spKey)}"]`);
          const val = Math.max(0, Number(inp ? inp.value : 0) || 0);
          const mk = spKey.split('@')[0];
          const bd = computePreviousMonthBreakdown(mk);
          const sid = spKey.slice(mk.length + 1);
          const siteRow = bd.siteBalances.find((x) => x.siteId === sid);
          const sTotal = siteRow ? siteRow.totalAmount : val;
          const isFull = sTotal > 0 && val >= sTotal;
          commit((s) => {
            s.settings.settledMonths = (s.settings.settledMonths || []).filter((x) => x !== mk && x !== spKey);
            if (!s.settings.monthPayments) s.settings.monthPayments = {};
            delete s.settings.monthPayments[mk];
            if (isFull) {
              s.settings.settledMonths.push(spKey);
              delete s.settings.monthPayments[spKey];
            } else if (val > 0) {
              s.settings.monthPayments[spKey] = val;
            } else {
              delete s.settings.monthPayments[spKey];
            }
          }, syncSaveSettings);
          openPrevBalanceModal(false);
          showToast('साइट का पिछला हिसाब अपडेट हुआ ✓');
        };
      });
      document.querySelectorAll('[data-ps-toggle]').forEach((btn) => {
        btn.onclick = () => {
          const spKey = btn.dataset.psToggle;
          const currentlySettled = btn.dataset.settled === '1';
          const mk = spKey.split('@')[0];
          commit((s) => {
            s.settings.settledMonths = (s.settings.settledMonths || []).filter((x) => x !== mk && x !== spKey);
            if (!s.settings.monthPayments) s.settings.monthPayments = {};
            delete s.settings.monthPayments[mk];
            if (currentlySettled) {
              delete s.settings.monthPayments[spKey];
            } else {
              s.settings.settledMonths.push(spKey);
              delete s.settings.monthPayments[spKey];
            }
          }, syncSaveSettings);
          openPrevBalanceModal(false);
        };
      });
      document.querySelectorAll('[data-ps-del]').forEach((btn) => {
        btn.onclick = () => {
          const spKey = btn.dataset.psDel;
          commit((s) => {
            if (s.settings.monthPayments) delete s.settings.monthPayments[`due@${spKey}`];
            s.settings.settledMonths = (s.settings.settledMonths || []).filter((x) => x !== spKey);
            if (s.settings.monthPayments) delete s.settings.monthPayments[spKey];
          }, syncSaveSettings);
          openPrevBalanceModal(false);
          showToast('🗑️ अतिरिक्त बाकी हटाया गया');
        };
      });
      document.querySelectorAll('[data-pm-save]').forEach((btn) => {
        btn.onclick = () => {
          const mk = btn.dataset.pmSave;
          const val = Math.max(0, Number(document.getElementById(`pm-inp-${mk}`).value) || 0);
          commit((s) => {
            clearPerSiteSettlementOverrides(s.settings, mk);
            s.settings.monthPayments[mk] = val;
          }, syncSaveSettings);
          openPrevBalanceModal(false);
          showToast('हिसाब अपडेट हुआ');
        };
      });
      document.querySelectorAll('[data-pm-toggle]').forEach((btn) => {
        btn.onclick = () => {
          const mk = btn.dataset.pmToggle;
          const currentlySettled = btn.dataset.settled === '1';
          commit((s) => {
            clearPerSiteSettlementOverrides(s.settings, mk);
            if (!currentlySettled) {
              s.settings.settledMonths.push(mk);
            }
          }, syncSaveSettings);
          openPrevBalanceModal(false);
        };
      });
    });
  }

  // Modal: Manage Work Sites
  function openSitesModal() {
    const sites = resolveSitesList();
    const activeId = getActiveSite().id;

    const listHtml = sites.map((s, idx) => `
      <div class="list-row" style="border-left:4px solid ${siteColor(idx)};">
        <div class="row-main" data-pick-site="${escapeHtml(s.id)}" style="cursor:pointer;">
          <div class="row-title">${s.id === activeId ? '✓ ' : ''}${escapeHtml(s.name)}</div>
          <div class="row-meta">${s.wageMode === 'daily' ? `₹${formatInr(s.dailyWage)}/दिन` : `₹${formatInr(s.salary)}/माह`} • OT ₹${formatInr(s.otRate)}/hr</div>
        </div>
        <div class="row-actions">
          <button type="button" class="mini-icon-btn" data-edit-site="${escapeHtml(s.id)}" aria-label="एडिट करें">✏️</button>
          ${sites.length > 1 ? `<button type="button" class="mini-icon-btn" data-del-site="${escapeHtml(s.id)}" aria-label="हटाएं">🗑️</button>` : ''}
        </div>
      </div>
    `).join('');

    openModal('🏗️ काम की साइट्स', `
      <div class="item-list" style="margin-bottom:14px;">${listHtml}</div>
      <button type="button" class="btn-primary" id="new-site-btn">+ नई साइट जोड़ें</button>
    `, () => {
      document.querySelectorAll('[data-pick-site]').forEach((el) => {
        el.onclick = () => {
          commit((s) => { s.settings.activeSiteId = el.dataset.pickSite; }, syncSaveSettings);
          closeModal();
        };
      });
      document.querySelectorAll('[data-edit-site]').forEach((btn) => {
        btn.onclick = () => openSiteFormModal(sites.find((x) => x.id === btn.dataset.editSite));
      });
      document.querySelectorAll('[data-del-site]').forEach((btn) => {
        btn.onclick = () => {
          const sid = btn.dataset.delSite;
          commit((s) => {
            s.settings.sites = s.settings.sites.filter((x) => x.id !== sid);
            if (s.settings.activeSiteId === sid && s.settings.sites.length > 0) {
              s.settings.activeSiteId = s.settings.sites[0].id;
            }
          }, syncSaveSettings);
          openSitesModal();
          showToast('साइट हटाई गई');
        };
      });
      document.getElementById('new-site-btn').onclick = () => openSiteFormModal(null);
    });
  }

  function openSiteFormModal(existing) {
    let mode = existing?.wageMode || 'monthly';
    openModal(existing ? '✏️ साइट एडिट करें' : '➕ नई साइट जोड़ें', `
      <div class="field-group">
        <label class="field-label" for="sf-name">साइट / ठेकेदार का नाम *</label>
        <input id="sf-name" class="field-input" type="text" maxlength="60" value="${escapeHtml(existing?.name || '')}" placeholder="जैसे: संजय भाटी / सेक्टर 5">
      </div>
      <div class="field-group">
        <label class="field-label">वेतन का प्रकार</label>
        <div class="segment-row">
          <button type="button" class="segment-btn ${mode === 'monthly' ? 'active' : ''}" id="sf-mode-monthly">मासिक वेतन</button>
          <button type="button" class="segment-btn ${mode === 'daily' ? 'active' : ''}" id="sf-mode-daily">दिन की हाजिरी</button>
        </div>
      </div>
      <div class="field-group" id="sf-sal-wrap" style="${mode === 'monthly' ? '' : 'display:none;'}">
        <label class="field-label" for="sf-salary">मासिक वेतन (₹)</label>
        <input id="sf-salary" class="field-input" type="number" inputmode="decimal" value="${existing?.salary ?? 0}">
      </div>
      <div class="field-group" id="sf-daily-wrap" style="${mode === 'daily' ? '' : 'display:none;'}">
        <label class="field-label" for="sf-daily">रोज़ाना दिहाड़ी (₹)</label>
        <input id="sf-daily" class="field-input" type="number" inputmode="decimal" value="${existing?.dailyWage ?? 0}">
      </div>
      <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;">
        <div class="field-group">
          <label class="field-label" for="sf-ot">ओवरटाइम ₹/घंटा</label>
          <input id="sf-ot" class="field-input" type="number" inputmode="decimal" value="${existing?.otRate ?? 50}">
        </div>
        <div class="field-group">
          <label class="field-label" for="sf-wd">महीने के दिन</label>
          <input id="sf-wd" class="field-input" type="number" inputmode="numeric" min="1" max="31" value="${existing?.workDays ?? 26}">
        </div>
      </div>
      <button type="button" class="btn-primary" id="sf-save-btn">सेव करें</button>
    `, () => {
      const mBtn = document.getElementById('sf-mode-monthly');
      const dBtn = document.getElementById('sf-mode-daily');
      const sw = document.getElementById('sf-sal-wrap');
      const dw = document.getElementById('sf-daily-wrap');
      mBtn.onclick = () => {
        mode = 'monthly';
        mBtn.classList.add('active'); dBtn.classList.remove('active');
        sw.style.display = ''; dw.style.display = 'none';
      };
      dBtn.onclick = () => {
        mode = 'daily';
        dBtn.classList.add('active'); mBtn.classList.remove('active');
        dw.style.display = ''; sw.style.display = 'none';
      };
      document.getElementById('sf-save-btn').onclick = () => {
        const name = document.getElementById('sf-name').value.trim();
        if (!name) { showToast('साइट का नाम लिखें'); return; }
        const salary = Math.max(0, Number(document.getElementById('sf-salary').value) || 0);
        const dailyWage = Math.max(0, Number(document.getElementById('sf-daily').value) || 0);
        const otRate = Math.max(0, Number(document.getElementById('sf-ot').value) || 0);
        const workDays = Math.min(31, Math.max(1, Number(document.getElementById('sf-wd').value) || 26));
        const siteObj = {
          id: existing?.id || makeId('site'),
          name,
          wageMode: mode,
          salary,
          dailyWage,
          otRate,
          workDays
        };
        commit((s) => {
          if (existing) {
            s.settings.sites = s.settings.sites.map((x) => (x.id === existing.id ? siteObj : x));
          } else {
            s.settings.sites.push(siteObj);
            s.settings.activeSiteId = siteObj.id;
          }
          if (s.settings.activeSiteId === siteObj.id) {
            s.settings.wageMode = mode;
            s.settings.salary = salary;
            s.settings.dailyWage = dailyWage;
            s.settings.otRate = otRate;
            s.settings.workDays = workDays;
          }
        }, syncSaveSettings);
        closeModal();
        showToast('✅ साइट सेव हो गई');
      };
    });
  }

  // Modal: Full Attendance History
  function openFullHistoryModal() {
    const sites = resolveSitesList();
    const entries = Object.entries(state.attendance).sort((a, b) => b[0].localeCompare(a[0]));
    const html = entries.length === 0
      ? `<p class="section-sub">अभी कोई हाजिरी दर्ज नहीं है।</p>`
      : entries.map(([dk, rec]) => {
          const st = ATTENDANCE_STATUSES.find((x) => x.id === rec.status) || ATTENDANCE_STATUSES[0];
          const site = matchSite(rec.siteId, state.settings);
          const sColor = siteColor(siteColorIndex(site.id, sites));
          const ot = state.overtime[dk]?.hours || 0;
          return `
            <div class="list-row" data-hist-date="${dk}" style="cursor:pointer;margin-bottom:8px;">
              <div style="display:flex;align-items:center;gap:10px;flex:1;min-width:0;">
                <span class="site-dot" style="background:${sites.length > 1 ? sColor : st.color};"></span>
                <div class="row-main">
                  <div class="row-title">${formatHindiDate(dk)} ${sites.length > 1 ? `• ${escapeHtml(site.name)}` : ''}</div>
                  <div class="row-meta">${ot > 0 ? `${ot}h OT ` : ''}${rec.note ? `📝 ${escapeHtml(rec.note)}` : ''}</div>
                </div>
              </div>
              <span class="cal-badge" style="color:${st.color};background:${st.bg};">${st.label}</span>
            </div>
          `;
        }).join('');

    openModal('📜 पूरी हाजिरी इतिहास', html, () => {
      document.querySelectorAll('[data-hist-date]').forEach((el) => {
        el.onclick = () => openDayModal(el.dataset.histDate);
      });
    });
  }

  // Modal: iOS Home Screen Setup Guide
  function openIosGuideModal() {
    openModal('📱 iPhone पर ऐप इंस्टॉल करें', `
      <div class="glass-subcard" style="margin-bottom:12px;">
        <p style="margin:0 0 8px;font-size:13px;line-height:1.5;color:var(--text-secondary);">
          यह ऐप बिना Mac या App Store के सीधे आपके iPhone की होम स्क्रीन पर नेटिव ऐप की तरह चलता है और ऑफ़लाइन भी काम करता है:
        </p>
        <ol style="margin:0;padding-left:18px;font-size:13px;line-height:1.7;color:var(--text-primary);">
          <li>इस पेज को <strong>Safari</strong> ब्राउज़र में खोलें।</li>
          <li>नीचे (या ऊपर) दिए गए <strong>Share (⬆️)</strong> आइकन पर टैप करें।</li>
          <li>नीचे स्क्रॉल करके <strong>"Add to Home Screen"</strong> चुनें।</li>
          <li>दाईं ओर ऊपर <strong>"Add"</strong> पर टैप करें — होम स्क्रीन पर हाजिरी का आइकन आ जाएगा!</li>
        </ol>
      </div>
      <button type="button" class="btn-primary" id="ios-guide-ok">समझ गया</button>
    `, () => {
      document.getElementById('ios-guide-ok').onclick = closeModal;
    });
  }

  // Screen Renderers
  function renderHeader() {
    const header = document.getElementById('app-header');
    const syncLabel = firebaseRuntime.connected
      ? '☁️ सिंक चालू'
      : (isOnline ? '🔵 Google सिंक' : 'ऑफ़लाइन मोड');
    header.innerHTML = `
      <div class="brand-row">
        <div class="brand-icon"><img src="./icons/apple-touch-icon.png" alt="Hajiri"></div>
        <h1 class="brand-title">हाजिरी</h1>
      </div>
      <div class="header-actions" style="display:flex;align-items:center;gap:6px;">
        <button type="button" class="pill-btn" id="header-refresh-btn" aria-label="ऐप रिफ्रेश करें" title="ऐप रिफ्रेश करें" style="padding:6px 10px;">
          <span>🔄</span>
        </button>
        <button type="button" class="pill-btn" id="header-sync-pill" aria-label="सिंक स्थिति">
          <span class="status-dot ${firebaseRuntime.connected ? '' : 'offline'}"></span>
          <span>${syncLabel}</span>
        </button>
      </div>
    `;
    document.getElementById('header-refresh-btn').onclick = async () => {
      showToast('🔄 ऐप रिफ्रेश हो रहा है...');
      try {
        if ('caches' in window) {
          const keys = await caches.keys();
          await Promise.all(keys.map((k) => caches.delete(k)));
        }
        if ('serviceWorker' in navigator) {
          const regs = await navigator.serviceWorker.getRegistrations();
          await Promise.all(regs.map((r) => r.update().catch(() => {})));
        }
      } catch (_) {}
      window.location.reload();
    };
    document.getElementById('header-sync-pill').onclick = () => {
      if (!firebaseRuntime.connected && isOnline) {
        const cfg = getEffectiveFirebaseConfig();
        connectFirebaseWeb(cfg.apiKey, cfg.appId, true);
      } else {
        commit((s) => { s.ui.tab = 'settings'; });
      }
    };
  }

  function renderDock() {
    const dock = document.getElementById('floating-dock');
    const tabs = [
      { id: 'home', icon: '🏠', label: 'होम' },
      { id: 'expense', icon: '💸', label: 'खर्च' },
      { id: 'transactions', icon: '🤝', label: 'लेनदेन' },
      { id: 'reports', icon: '📊', label: 'रिपोर्ट' },
      { id: 'settings', icon: '⚙️', label: 'सेटिंग्स' }
    ];
    dock.innerHTML = tabs.map((t) => `
      <button type="button" class="dock-item ${state.ui.tab === t.id ? 'active' : ''}" data-tab="${t.id}">
        <span class="dock-icon">${t.icon}</span>
        <span>${t.label}</span>
      </button>
    `).join('');
    dock.querySelectorAll('.dock-item').forEach((btn) => {
      btn.onclick = () => {
        if (state.ui.tab !== btn.dataset.tab) {
          commit((s) => { s.ui.tab = btn.dataset.tab; });
        }
      };
    });
  }

  function renderHome(container) {
    const sites = resolveSitesList();
    const activeSite = getActiveSite();
    const isMultiSite = sites.length > 1;
    const calMonth = state.ui.calendarMonth || monthKeyFromDate();
    const homeStats = calculateMonthlyStats(calMonth);
    const today = todayKey();

    let html = '';

    // 0. iOS Safari Install Guide Banner (only when running inside iOS Safari browser, not standalone)
    if (shouldShowIosBanner()) {
      html += `
        <div class="ios-install-banner">
          <div class="ios-banner-top">
            <span class="ios-banner-title">📲 iPhone होम स्क्रीन पर जोड़ें</span>
            <button type="button" class="mini-icon-btn" id="dismiss-ios-banner" style="width:30px;height:30px;font-size:13px;" aria-label="बंद करें">✕</button>
          </div>
          <div class="ios-banner-steps">
            iPhone पर फुल-स्क्रीन ऐप की तरह चलाने के लिए नीचे <span class="ios-share-badge">⬆️ Share</span> दबाएं और <strong>"Add to Home Screen"</strong> चुनें।
          </div>
        </div>
      `;
    }

    // 1. Work Site Switcher
    html += `
      <div class="glass-card" style="padding:12px 14px;">
        <div class="section-row" style="margin-bottom:8px;">
          <span class="section-title">🏗️ काम की साइट</span>
          <button type="button" class="badge-accent" id="home-manage-sites-btn">${isMultiSite ? 'प्रबंधित करें ›' : '+ साइट जोड़ें'}</button>
        </div>
        <div class="chips-scroll">
          ${sites.map((site, idx) => {
            const col = siteColor(idx);
            const selected = site.id === activeSite.id;
            return `
              <button type="button" class="site-chip" data-switch-site="${escapeHtml(site.id)}"
                style="background:${selected ? col : `${col}22`};border-color:${col};color:${selected ? '#ffffff' : 'var(--text-primary)'};">
                <span class="site-dot" style="background:${selected ? '#ffffff' : col};"></span>
                <span>${selected ? '✓ ' : ''}${escapeHtml(site.name)}</span>
              </button>
            `;
          }).join('')}
        </div>
      </div>
    `;

    // 2. Interactive Calendar Card
    const [y, m] = calMonth.split('-').map(Number);
    const dim = daysInMonthKey(calMonth);
    const firstDow = new Date(y, m - 1, 1).getDay(); // 0 = Sun
    let calCells = '';
    for (let i = 0; i < firstDow; i++) calCells += `<div class="cal-cell empty"></div>`;
    for (let d = 1; d <= dim; d++) {
      const dk = `${calMonth}-${String(d).padStart(2, '0')}`;
      const isFuture = dk > today;
      const isToday = dk === today;
      const rec = state.attendance[dk];
      const ot = state.overtime[dk];
      const st = rec ? ATTENDANCE_STATUSES.find((x) => x.id === rec.status) : null;
      const sIdx = rec ? siteColorIndex(rec.siteId, sites) : 0;
      const cellBg = rec
        ? (isMultiSite ? `${siteColor(sIdx)}D9` : st.bg)
        : 'var(--field-bg)';
      const cellBorder = rec
        ? (isMultiSite ? siteColor(sIdx) : st.color)
        : 'var(--divider)';
      const textCol = rec && isMultiSite ? '#ffffff' : (rec ? st.color : 'var(--text-primary)');

      calCells += `
        <button type="button" class="cal-cell ${isFuture ? 'future' : ''} ${isToday ? 'today' : ''}"
          data-cal-day="${dk}" ${isFuture ? 'disabled' : ''}
          style="background:${cellBg};border-color:${cellBorder};color:${textCol};">
          <span class="cal-day-num">${d}</span>
          ${(ot?.hours > 0 || rec?.note) ? `
            <span class="cal-meta-dots">
              ${ot?.hours > 0 ? `<span class="cal-meta-dot" style="background:#fbbf24;"></span>` : ''}
              ${rec?.note ? `<span class="cal-meta-dot" style="background:#ffffff;"></span>` : ''}
            </span>` : ''}
          ${st ? `<span class="cal-badge" style="background:${isMultiSite ? 'rgba(0,0,0,0.34)' : 'transparent'};color:${textCol};">${st.short}</span>` : `<span style="height:12px;"></span>`}
        </button>
      `;
    }

    html += `
      <div class="glass-card">
        <div class="cal-header">
          <div>
            <h2 class="section-title" style="font-size:17px;">📅 ${formatHindiMonthYear(calMonth)}</h2>
            <div class="section-sub">${isMultiSite ? 'सभी साइट की हाजिरी एक साथ • तारीख पर टैप करें' : 'तारीख पर टैप करके P / A / HD और OT लगाएं'}</div>
          </div>
          <div class="cal-nav-group">
            <button type="button" class="circle-icon-btn" id="cal-prev-btn" aria-label="पिछला महीना">‹</button>
            <button type="button" class="circle-icon-btn" id="cal-next-btn" aria-label="अगला महीना">›</button>
          </div>
        </div>
        <div class="cal-weekdays">
          ${HINDI_WEEKDAYS.map((w, i) => `<div class="cal-weekday ${i === 0 ? 'sun' : ''}">${w}</div>`).join('')}
        </div>
        <div class="cal-grid">${calCells}</div>
      </div>
    `;

    // 3. Combined Total Present / Absent / Half Day Cards (automatic across all sites)
    html += `
      <div>
        ${isMultiSite ? `
          <div class="section-row" style="padding:0 4px 8px;">
            <span class="section-title" style="font-size:12.5px;">कुल हाजिरी व गैरहाजिरी</span>
            <span class="badge-accent">सभी ${sites.length} साइट जोड़कर</span>
          </div>` : ''}
        <div class="stats-grid-3">
          <div class="stat-card">
            <div class="stat-bar" style="background:var(--green);"></div>
            <div class="stat-val" style="color:var(--green);">${homeStats.presentDays}</div>
            <div class="stat-label">हाजिरी</div>
          </div>
          <div class="stat-card">
            <div class="stat-bar" style="background:var(--red);"></div>
            <div class="stat-val" style="color:var(--red);">${homeStats.absentDays}</div>
            <div class="stat-label">गैरहाजिरी</div>
          </div>
          <div class="stat-card">
            <div class="stat-bar" style="background:var(--yellow);"></div>
            <div class="stat-val" style="color:var(--yellow);">${homeStats.halfDays}</div>
            <div class="stat-label">आधा दिन</div>
          </div>
        </div>
      </div>
    `;

    // 4. Monthly Earnings Card + Per-Site Breakdown
    const grossEarnings = homeStats.baseEarnings + homeStats.otEarnings;
    const activeWd = effectiveWorkDaysFor(calMonth, activeSite.id, state.settings);
    const targetMonthly = activeSite.wageMode === 'daily' ? activeSite.dailyWage * activeWd : activeSite.salary;
    const pct = targetMonthly > 0 ? Math.min(100, Math.round((grossEarnings / targetMonthly) * 100)) : 0;

    html += `
      <div class="glass-card">
        <div class="section-row">
          <span class="section-title">💰 इस महीने की कमाई</span>
          ${isMultiSite ? `<span class="badge-accent">सभी ${sites.length} साइट जोड़कर</span>` : ''}
        </div>
        <div class="earnings-split">
          <div>
            <div class="section-sub">${isMultiSite ? 'कुल कमाई (सभी साइट)' : 'कुल कमाई'}</div>
            <div class="hero-money" style="color:var(--green);">₹${formatInr(grossEarnings)}</div>
          </div>
          <div style="text-align:right;">
            <div class="section-sub">हाथ में आएगा</div>
            <div class="hero-money" style="color:var(--accent);">₹${formatInr(homeStats.netTakeHome)}</div>
          </div>
        </div>
        ${isMultiSite ? `
          <div class="glass-subcard" style="margin-bottom:10px;">
            <div class="section-sub" style="margin-bottom:6px;font-weight:800;">साइटवार कमाई और हाजिरी</div>
            <div class="item-list" style="gap:8px;">
              ${homeStats.siteBreakdowns.map((sb) => {
                const col = siteColor(sb.colorIndex);
                const tags = [
                  sb.presentDays ? `${sb.presentDays}P` : '',
                  sb.absentDays ? `${sb.absentDays}A` : '',
                  sb.halfDays ? `${sb.halfDays}½` : ''
                ].filter(Boolean).join(' • ') || '0 दिन';
                const advSubtitle = sb.advanceAmount > 0
                  ? `<div class="row-meta" style="color:var(--expense-red);">कमाई ₹${formatInr(sb.totalEarnings)} • एडवांस -₹${formatInr(sb.advanceAmount)}</div>`
                  : '';
                const prevSubtitle = sb.previousPendingAmount > 0
                  ? `<div class="row-meta" style="color:var(--amber);font-weight:700;">${sb.advanceAmount <= 0 && sb.totalEarnings > 0 ? `कमाई ₹${formatInr(sb.totalEarnings)} • पिछला बाकी +₹${formatInr(sb.previousPendingAmount)}` : `💼 पिछला बाकी +₹${formatInr(sb.previousPendingAmount)} जुड़ा`}</div>`
                  : '';
                return `
                  <div class="section-row">
                    <div style="display:flex;align-items:center;gap:7px;min-width:0;flex:1;">
                      <span class="site-dot" style="background:${col};flex-shrink:0;"></span>
                      <div style="min-width:0;">
                        <div style="display:flex;align-items:center;gap:5px;flex-wrap:wrap;">
                          <span style="font-size:12.5px;font-weight:800;">${escapeHtml(sb.siteName)}</span>
                          <span class="section-sub">(${tags})</span>
                        </div>
                        ${advSubtitle}
                        ${prevSubtitle}
                      </div>
                    </div>
                    <div style="text-align:right;">
                      <strong style="font-size:13.5px;color:${col};">₹${formatInr(sb.netEarnings)}</strong>
                      ${(sb.advanceAmount > 0 || sb.previousPendingAmount > 0) ? '<div class="row-meta">बाकी हिसाब</div>' : ''}
                    </div>
                  </div>
                `;
              }).join('')}
            </div>
          </div>
        ` : ''}
        <div class="divider"></div>
        <div class="section-row">
          <span class="section-sub">एडवांस कटेगा</span>
          <strong style="color:var(--expense-red);">-₹${formatInr(homeStats.totalAdvance)}</strong>
        </div>
        ${homeStats.carryForwardAdded > 0 ? `
          <div class="section-row" style="margin-top:6px;">
            <span class="section-sub">${homeStats.previousMonthsPendingCount > 1 ? `💼 पिछला बाकी (${homeStats.previousMonthsPendingCount} माह)` : `💼 पिछला बाकी (${escapeHtml(homeStats.previousMonthTitle)})`}</span>
            <strong style="color:var(--amber);">+₹${formatInr(homeStats.carryForwardAdded)}</strong>
          </div>
        ` : ''}
        <div class="progress-track"><div class="progress-fill" style="width:${pct}%;"></div></div>
      </div>
    `;

    // 5. Carry-Forward / Previous Month Balance Card
    const displayPending = Math.max(homeStats.carryForwardAdded, homeStats.previousMonthRawBalance);
    html += `
      <div class="glass-card">
        <div class="section-row">
          <div>
            <div class="section-title">💼 पिछले महीने का बाकी</div>
            <div class="section-sub">${homeStats.previousMonthsPendingCount > 1 ? `${homeStats.previousMonthsPendingCount} महीनों का संचयी बकाया जुड़ा है` : `${homeStats.previousMonthTitle} का बचा हिसाब`}</div>
          </div>
          <button type="button" class="badge-accent" id="open-prev-bal-btn">सभी महीने ›</button>
        </div>
        <div class="section-row" style="margin-top:10px;">
          <strong style="font-size:22px;color:${displayPending > 0 ? 'var(--amber)' : (homeStats.isPreviousMonthReceived ? 'var(--green)' : 'var(--text-muted)')};">
            ₹${formatInr(displayPending)}
          </strong>
          <span style="font-size:12px;font-weight:700;color:${displayPending <= 0.01 ? 'var(--green)' : 'var(--amber)'};">
            ${displayPending <= 0.01 ? (homeStats.previousMonthPaidAmount > 0 ? '✅ पूरा ले लिया गया' : 'कोई बाकी नहीं') : '➕ कुल सैलरी में जुड़ा है'}
          </span>
        </div>
        ${homeStats.previousPendingSiteBalances.length > 0 ? `
          <div style="margin-top:8px;">
            <div style="font-size:11px;font-weight:700;color:var(--text-secondary);margin-bottom:5px;">🏗️ किस साइट पर बाकी है:</div>
            <div class="site-pills-row" style="padding:0;">
              ${homeStats.previousPendingSiteBalances.map((sb) => {
                const sCol = siteColor(sb.colorIndex);
                return `
                  <button type="button" class="site-pill" data-open-prev-bal style="border-color:${sCol}66;background:${sCol}1A;color:${sCol};">
                    <span class="site-dot" style="background:${sCol};"></span>
                    <span>${escapeHtml(sb.siteName)}: ₹${formatInr(sb.remainingAmount)}</span>
                  </button>
                `;
              }).join('')}
            </div>
          </div>
        ` : ''}
        <button type="button" class="btn-secondary btn-sm" id="home-add-prev-site-btn" style="width:100%;margin-top:8px;color:var(--accent);border-color:rgba(99,102,241,0.3);">➕ साइट के हिसाब से पिछला बाकी जोड़ें / बदलें</button>
        ${(homeStats.previousMonthRawBalance > 0 || homeStats.previousMonthPaidAmount > 0) ? `
          <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:6px;margin-top:10px;">
            <button type="button" class="btn-secondary btn-sm" id="prev-unpaid-btn">बाकी जोड़ें</button>
            <button type="button" class="btn-secondary btn-sm" id="prev-partial-btn">💵 आंशिक</button>
            <button type="button" class="btn-secondary btn-sm" id="prev-paid-btn">पूरा मिला</button>
          </div>
        ` : ''}
      </div>
    `;

    // 6. Advance / Loan Card
    const monthAdvances = state.advances.filter((a) => (a.dateKey || '').startsWith(calMonth));
    html += `
      <div class="glass-card">
        <div class="section-row" style="margin-bottom:10px;">
          <div>
            <div class="section-title">💳 दिए गए पैसे</div>
            <strong style="font-size:21px;color:var(--expense-red);">₹${formatInr(homeStats.totalAdvance)}</strong>
          </div>
          <button type="button" class="btn-primary btn-sm" id="open-adv-btn" style="width:auto;background:var(--expense-red);">+ दिए गए पैसे जोड़ें</button>
        </div>
        ${monthAdvances.length === 0 ? `<div class="section-sub">इस महीने कोई एडवांस दर्ज नहीं है</div>` : `
          <div class="item-list">
            ${monthAdvances.slice(0, 6).map((adv) => {
              const advSite = matchSite(adv.siteId, state.settings);
              const advCol = siteColor(siteColorIndex(advSite.id, sites));
              return `
                <div class="list-row">
                  <div class="row-main">
                    <div class="row-title">${escapeHtml(adv.reason || 'एडवांस')}</div>
                    <div class="row-meta" style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;">
                      <span>${formatHindiDate(adv.dateKey)}</span>
                      ${isMultiSite ? `<span class="badge-accent" style="color:${advCol};background:${advCol}22;padding:2px 7px;font-size:10.5px;">🏗️ ${escapeHtml(advSite.name)}</span>` : ''}
                    </div>
                  </div>
                  <div class="row-actions">
                    <strong style="color:var(--expense-red);">-₹${formatInr(adv.amount)}</strong>
                    <button type="button" class="mini-icon-btn" data-del-adv="${escapeHtml(adv.id)}" aria-label="हटाएं">🗑️</button>
                  </div>
                </div>
              `;
            }).join('')}
          </div>
        `}
      </div>
    `;

    // 7. Recent Attendance
    const recent = Object.entries(state.attendance).sort((a, b) => b[0].localeCompare(a[0])).slice(0, 6);
    html += `
      <div class="section-row" style="padding:2px 4px;">
        <span class="section-title">हालिया हाजिरी</span>
        <button type="button" style="color:var(--accent);font-size:12.5px;font-weight:800;" id="see-all-hist-btn">सभी देखें →</button>
      </div>
      ${recent.length === 0 ? `
        <div class="glass-card"><div class="section-sub">ऊपर कैलेंडर में किसी तारीख पर टैप करके हाजिरी दर्ज करें।</div></div>
      ` : `
        <div class="item-list">
          ${recent.map(([dk, rec]) => {
            const st = ATTENDANCE_STATUSES.find((x) => x.id === rec.status) || ATTENDANCE_STATUSES[0];
            const site = matchSite(rec.siteId, state.settings);
            const sCol = siteColor(siteColorIndex(site.id, sites));
            const ot = state.overtime[dk]?.hours || 0;
            return `
              <div class="list-row" data-recent-day="${dk}" style="cursor:pointer;">
                <div style="display:flex;align-items:center;gap:10px;min-width:0;flex:1;">
                  <span class="site-dot" style="background:${isMultiSite ? sCol : st.color};"></span>
                  <div class="row-main">
                    <div class="row-title">${formatHindiDate(dk)} ${isMultiSite ? `• ${escapeHtml(site.name)}` : ''}</div>
                    <div class="row-meta">${ot > 0 ? `${ot}h OT ` : ''}${rec.note ? `📝 ${escapeHtml(rec.note)}` : ''}</div>
                  </div>
                </div>
                <span class="cal-badge" style="color:${st.color};background:${st.bg};padding:4px 8px;">${st.label}</span>
              </div>
            `;
          }).join('')}
        </div>
      `}
    `;

    container.innerHTML = html;

    // Bind Home Events
    const dismissBtn = document.getElementById('dismiss-ios-banner');
    if (dismissBtn) {
      dismissBtn.onclick = () => {
        try { localStorage.setItem(BANNER_DISMISS_KEY, String(Date.now())); } catch (_) {}
        render();
      };
    }
    document.getElementById('home-manage-sites-btn').onclick = openSitesModal;
    document.querySelectorAll('[data-switch-site]').forEach((el) => {
      el.onclick = () => {
        commit((s) => { s.settings.activeSiteId = el.dataset.switchSite; }, syncSaveSettings);
      };
    });
    document.getElementById('cal-prev-btn').onclick = () => {
      commit((s) => { s.ui.calendarMonth = shiftMonthKey(calMonth, -1); });
    };
    document.getElementById('cal-next-btn').onclick = () => {
      commit((s) => { s.ui.calendarMonth = shiftMonthKey(calMonth, 1); });
    };
    document.querySelectorAll('[data-cal-day]').forEach((el) => {
      el.onclick = () => openDayModal(el.dataset.calDay);
    });
    document.getElementById('open-prev-bal-btn').onclick = () => openPrevBalanceModal(false);
    document.querySelectorAll('[data-open-prev-bal]').forEach((el) => {
      el.onclick = () => openPrevBalanceModal(false);
    });
    const addPrevSiteBtn = document.getElementById('home-add-prev-site-btn');
    if (addPrevSiteBtn) addPrevSiteBtn.onclick = () => openPrevBalanceModal(true);
    const prevUnpaid = document.getElementById('prev-unpaid-btn');
    if (prevUnpaid) {
      prevUnpaid.onclick = () => commit((s) => {
        clearPerSiteSettlementOverrides(s.settings, homeStats.previousMonthKey);
      }, syncSaveSettings);
    }
    const prevPartial = document.getElementById('prev-partial-btn');
    if (prevPartial) prevPartial.onclick = () => openPrevBalanceModal(false);
    const prevPaid = document.getElementById('prev-paid-btn');
    if (prevPaid) {
      prevPaid.onclick = () => commit((s) => {
        clearPerSiteSettlementOverrides(s.settings, homeStats.previousMonthKey);
        s.settings.settledMonths.push(homeStats.previousMonthKey);
      }, syncSaveSettings);
    }
    document.getElementById('open-adv-btn').onclick = openAddAdvanceModal;
    document.querySelectorAll('[data-del-adv]').forEach((btn) => {
      btn.onclick = () => {
        const id = btn.dataset.delAdv;
        commit((s) => { s.advances = s.advances.filter((x) => x.id !== id); }, () => syncDeleteDoc('advances', id));
        showToast('एडवांस हटाया गया');
      };
    });
    document.getElementById('see-all-hist-btn').onclick = openFullHistoryModal;
    document.querySelectorAll('[data-recent-day]').forEach((el) => {
      el.onclick = () => openDayModal(el.dataset.recentDay);
    });
  }

  // Tab 2: Expenses (Food, Transport, Material/Tools, Grocery, Recharge)
  function renderExpense(container) {
    const mKey = state.ui.expenseMonth || monthKeyFromDate();
    const monthStats = calculateMonthlyStats(mKey);
    const monthlyIncome = monthStats.baseEarnings + monthStats.otEarnings;
    const entries = state.expenses
      .filter((e) => (e.dateKey || '').startsWith(mKey))
      .sort((a, b) => (b.dateKey || '').localeCompare(a.dateKey || ''));
    const totalExpense = entries.reduce((sum, e) => sum + (Number(e.amount) || 0), 0);
    const netSavings = monthlyIncome - totalExpense;

    const catTotals = EXPENSE_CATEGORIES.map((cat) => {
      const catEntries = entries.filter((e) => e.category === cat.id);
      const amt = catEntries.reduce((s, e) => s + (Number(e.amount) || 0), 0);
      return { ...cat, total: amt, count: catEntries.length };
    }).filter((c) => c.total > 0).sort((a, b) => b.total - a.total);

    const user = firebaseRuntime.user;
    container.innerHTML = `
      ${firebaseRuntime.connected && user ? `
        <div class="glass-card" style="margin-bottom:12px;">
          <div class="section-row" style="align-items:flex-start;margin-bottom:8px;">
            <div>
              <div style="font-size:17px;font-weight:900;color:var(--text-primary);">${escapeHtml(user.displayName || 'हाजिरी यूजर')}</div>
              <div style="font-size:12.5px;color:var(--text-secondary);margin-top:2px;">${escapeHtml(user.email || '')}</div>
            </div>
            <span class="badge-accent" style="background:rgba(16,185,129,0.16);color:#047857;border-color:rgba(16,185,129,0.35);">● क्लाउड सिंक ✓</span>
          </div>
          <div style="font-size:12px;color:var(--text-secondary);line-height:1.45;margin-bottom:10px;">
            आपकी सभी हाजिरी, खर्च और लेनदेन Firebase क्लाउड में सुरक्षित हैं।
          </div>
          <button type="button" class="btn-secondary" id="top-signout-btn" style="color:var(--expense-red);border-color:rgba(239,68,68,0.28);">🚪 लॉगआउट</button>
        </div>
      ` : ''}
      <div class="glass-card">
        <div class="section-row">
          <div>
            <div class="section-title">💸 महीने का खर्च (${formatHindiMonthYear(mKey)})</div>
            <div class="section-sub">${entries.length} प्रविष्टियां</div>
          </div>
          <div class="cal-nav-group">
            <button type="button" class="circle-icon-btn" id="exp-prev">‹</button>
            <button type="button" class="circle-icon-btn" id="exp-next">›</button>
          </div>
        </div>
        <div class="earnings-split">
          <div>
            <div class="section-sub">कुल खर्च</div>
            <div class="hero-money" style="color:var(--expense-red);">₹${formatInr(totalExpense)}</div>
          </div>
          <div style="text-align:right;">
            <div class="section-sub">शुद्ध बचत</div>
            <div class="hero-money" style="color:${netSavings >= 0 ? 'var(--green)' : 'var(--red)'};">₹${formatInr(netSavings)}</div>
          </div>
        </div>
        <button type="button" class="btn-primary" id="add-exp-btn">+ नया खर्च / सामान जोड़ें</button>
      </div>

      ${catTotals.length > 0 ? `
        <div class="glass-card">
          <div class="section-title" style="margin-bottom:10px;">कैटेगरी अनुसार खर्च</div>
          <div class="item-list">
            ${catTotals.map((c) => {
              const w = totalExpense > 0 ? Math.round((c.total / totalExpense) * 100) : 0;
              return `
                <div>
                  <div class="section-row" style="font-size:12.5px;">
                    <span>${c.emoji} <strong>${c.label}</strong> (${c.count})</span>
                    <strong>₹${formatInr(c.total)} (${w}%)</strong>
                  </div>
                  <div class="progress-track" style="height:6px;margin-top:5px;">
                    <div class="progress-fill" style="width:${w}%;background:${c.color};"></div>
                  </div>
                </div>
              `;
            }).join('')}
          </div>
        </div>
      ` : ''}

      <div class="glass-card">
        <div class="section-title" style="margin-bottom:10px;">खर्च सूची</div>
        ${entries.length === 0 ? `<div class="section-sub">इस महीने कोई खर्च दर्ज नहीं है।</div>` : `
          <div class="item-list">
            ${entries.map((e) => {
              const cat = EXPENSE_CATEGORIES.find((x) => x.id === e.category) || EXPENSE_CATEGORIES[4];
              return `
                <div class="list-row">
                  <div style="display:flex;align-items:center;gap:10px;min-width:0;flex:1;">
                    <span style="font-size:20px;">${cat.emoji}</span>
                    <div class="row-main">
                      <div class="row-title">${escapeHtml(e.note || cat.label)}</div>
                      <div class="row-meta">${cat.label} • ${formatHindiDate(e.dateKey)}</div>
                    </div>
                  </div>
                  <div class="row-actions">
                    <strong style="color:var(--expense-red);">₹${formatInr(e.amount)}</strong>
                    <button type="button" class="mini-icon-btn" data-del-exp="${escapeHtml(e.id)}" aria-label="हटाएं">🗑️</button>
                  </div>
                </div>
              `;
            }).join('')}
          </div>
        `}
      </div>
    `;

    document.getElementById('exp-prev').onclick = () => commit((s) => { s.ui.expenseMonth = shiftMonthKey(mKey, -1); });
    document.getElementById('exp-next').onclick = () => commit((s) => { s.ui.expenseMonth = shiftMonthKey(mKey, 1); });
    document.getElementById('add-exp-btn').onclick = () => {
      let chosenCat = 'tools';
      openModal('💸 नया खर्च जोड़ें', `
        <div class="field-group">
          <label class="field-label" for="exp-amt">राशि (₹) *</label>
          <input id="exp-amt" class="field-input" type="number" inputmode="decimal" placeholder="जैसे: 250">
        </div>
        <div class="field-group">
          <label class="field-label" for="exp-date">तारीख</label>
          <input id="exp-date" class="field-input" type="date" value="${todayKey()}" max="${todayKey()}">
        </div>
        <div class="field-group">
          <label class="field-label" for="exp-note">विवरण / सामान का नाम</label>
          <input id="exp-note" class="field-input" type="text" maxlength="160" placeholder="जैसे: चाय, पेट्रोल, नट-बोल्ट...">
        </div>
        <button type="button" class="btn-primary" id="exp-save-btn">खर्च सेव करें</button>
      `, () => {
        document.querySelectorAll('#exp-cats [data-ecat]').forEach((btn) => {
          btn.onclick = () => {
            chosenCat = btn.dataset.ecat;
            document.querySelectorAll('#exp-cats [data-ecat]').forEach((b) => {
              const cat = EXPENSE_CATEGORIES.find((x) => x.id === b.dataset.ecat);
              const act = b.dataset.ecat === chosenCat;
              b.style.borderColor = act ? cat.color : 'var(--divider)';
              b.style.background = act ? `${cat.color}28` : 'var(--field-bg)';
            });
          };
        });
        document.getElementById('exp-save-btn').onclick = () => {
          const amount = Number(document.getElementById('exp-amt').value);
          const dateKey = document.getElementById('exp-date').value || todayKey();
          const note = document.getElementById('exp-note').value.trim();
          if (!amount || amount <= 0) { showToast('सही राशि लिखें'); return; }
          const item = {
            id: makeId('exp'),
            amount,
            category: chosenCat,
            note,
            dateKey,
            siteId: getActiveSite().id,
            createdAtMs: Date.now()
          };
          commit((s) => { s.expenses.unshift(item); }, () => syncSaveExpense(item));
          closeModal();
          showToast('✅ खर्च सेव हो गया');
        };
      });
    };
    document.querySelectorAll('[data-del-exp]').forEach((btn) => {
      btn.onclick = () => {
        const id = btn.dataset.delExp;
        commit((s) => { s.expenses = s.expenses.filter((x) => x.id !== id); }, () => syncDeleteDoc('expenses', id));
        showToast('खर्च हटाया गया');
      };
    });
  }

  // Tab 3: Transactions / Personal Khata (Given vs Received)
  function renderTransactions(container) {
    const filter = state.ui.txFilter || 'all';
    const sorted = [...state.transactions].sort((a, b) => (b.dateKey || '').localeCompare(a.dateKey || ''));
    let totalGiven = 0, totalReceived = 0;
    const personMap = new Map();
    sorted.forEach((tx) => {
      const amt = Number(tx.amount) || 0;
      if (tx.type === 'given') totalGiven += amt;
      else totalReceived += amt;
      const key = (tx.personName || '').trim().toLowerCase();
      if (!key) return;
      const cur = personMap.get(key) || { name: tx.personName.trim(), given: 0, received: 0 };
      if (tx.type === 'given') cur.given += amt;
      else cur.received += amt;
      personMap.set(key, cur);
    });
    const personList = Array.from(personMap.values());
    const visibleEntries = filter === 'all' ? sorted : sorted.filter((x) => x.type === filter);

    const user = firebaseRuntime.user;
    container.innerHTML = `
      ${firebaseRuntime.connected && user ? `
        <div class="glass-card" style="margin-bottom:12px;">
          <div class="section-row" style="align-items:flex-start;margin-bottom:8px;">
            <div>
              <div style="font-size:17px;font-weight:900;color:var(--text-primary);">${escapeHtml(user.displayName || 'हाजिरी यूजर')}</div>
              <div style="font-size:12.5px;color:var(--text-secondary);margin-top:2px;">${escapeHtml(user.email || '')}</div>
            </div>
            <span class="badge-accent" style="background:rgba(16,185,129,0.16);color:#047857;border-color:rgba(16,185,129,0.35);">● क्लाउड सिंक ✓</span>
          </div>
          <div style="font-size:12px;color:var(--text-secondary);line-height:1.45;margin-bottom:10px;">
            आपकी सभी हाजिरी, खर्च और लेनदेन Firebase क्लाउड में सुरक्षित हैं।
          </div>
          <button type="button" class="btn-secondary" id="top-signout-btn" style="color:var(--expense-red);border-color:rgba(239,68,68,0.28);">🚪 लॉगआउट</button>
        </div>
      ` : ''}
      <div class="glass-card">
        <div class="section-row" style="margin-bottom:8px;">
          <span class="section-title">🤝 लेनदेन खाता</span>
          <button type="button" class="btn-primary btn-sm" id="add-tx-btn" style="width:auto;">+ नया लेनदेन</button>
        </div>
        <div class="earnings-split" style="margin:6px 0 0;">
          <div>
            <div class="section-sub">कुल दिए / उधार</div>
            <div class="hero-money" style="font-size:22px;color:var(--expense-red);">₹${formatInr(totalGiven)}</div>
          </div>
          <div style="text-align:right;">
            <div class="section-sub">कुल लिए / जमा</div>
            <div class="hero-money" style="font-size:22px;color:var(--green);">₹${formatInr(totalReceived)}</div>
          </div>
        </div>
      </div>

      ${personList.length > 0 ? `
        <div class="glass-card">
          <div class="section-title" style="margin-bottom:10px;">व्यक्ति-वार हिसाब</div>
          <div class="item-list">
            ${personList.map((p) => {
              const net = p.given - p.received;
              return `
                <div class="list-row">
                  <div class="row-main">
                    <div class="row-title">${escapeHtml(p.name)}</div>
                    <div class="row-meta">दिए: ₹${formatInr(p.given)} • लिए: ₹${formatInr(p.received)}</div>
                  </div>
                  <div style="text-align:right;">
                    <strong style="color:${net >= 0 ? 'var(--green)' : 'var(--expense-red)'};">₹${formatInr(Math.abs(net))}</strong>
                    <div class="row-meta">${net > 0 ? 'लेना बाकी' : (net < 0 ? 'देना बाकी' : 'बराबर')}</div>
                  </div>
                </div>
              `;
            }).join('')}
          </div>
        </div>
      ` : ''}

      <div class="glass-card">
        <div class="section-row" style="margin-bottom:10px;">
          <span class="section-title">लेनदेन विवरण</span>
          <span class="section-sub">${visibleEntries.length} प्रविष्टियां</span>
        </div>
        <div class="segment-row" style="margin-bottom:10px;">
          <button type="button" class="segment-btn ${filter === 'all' ? 'active' : ''}" data-txf="all">सभी</button>
          <button type="button" class="segment-btn ${filter === 'given' ? 'active' : ''}" data-txf="given">दिए</button>
          <button type="button" class="segment-btn ${filter === 'received' ? 'active' : ''}" data-txf="received">लिए</button>
        </div>
        ${visibleEntries.length === 0 ? `<div class="section-sub">कोई लेनदेन दर्ज नहीं है।</div>` : `
          <div class="item-list">
            ${visibleEntries.map((tx) => `
              <div class="list-row">
                <div class="row-main">
                  <div class="row-title">${escapeHtml(tx.personName)} • <span style="color:${tx.type === 'given' ? 'var(--expense-red)' : 'var(--green)'};">${tx.type === 'given' ? 'दिए' : 'लिए'}</span></div>
                  <div class="row-meta">${formatHindiDate(tx.dateKey)}${tx.note ? ` • ${escapeHtml(tx.note)}` : ''}</div>
                </div>
                <div class="row-actions">
                  <strong style="color:${tx.type === 'given' ? 'var(--expense-red)' : 'var(--green)'};">${tx.type === 'given' ? '-' : '+'}₹${formatInr(tx.amount)}</strong>
                  <button type="button" class="mini-icon-btn" data-del-tx="${escapeHtml(tx.id)}" aria-label="हटाएं">🗑️</button>
                </div>
              </div>
            `).join('')}
          </div>
        `}
      </div>
    `;

    document.querySelectorAll('[data-txf]').forEach((b) => {
      b.onclick = () => commit((s) => { s.ui.txFilter = b.dataset.txf; });
    });
    document.getElementById('add-tx-btn').onclick = () => {
      let type = 'given';
      openModal('🤝 नया लेनदेन जोड़ें', `
        <div class="segment-row" style="margin-bottom:12px;display:none;">
          <button type="button" class="segment-btn active" id="tx-type-given">दिए / उधार दिए</button>
          <button type="button" class="segment-btn" id="tx-type-received">लिए / जमा किए</button>
        </div>
        <div class="field-group">
          <label class="field-label" for="tx-person">व्यक्ति का नाम *</label>
          <input id="tx-person" class="field-input" type="text" maxlength="80" placeholder="जैसे: रमेश जी">
        </div>
        <div class="field-group">
          <label class="field-label" for="tx-amt">राशि (₹) *</label>
          <input id="tx-amt" class="field-input" type="number" inputmode="decimal" placeholder="जैसे: 1000">
        </div>
        <div class="field-group">
          <label class="field-label" for="tx-date">तारीख</label>
          <input id="tx-date" class="field-input" type="date" value="${todayKey()}" max="${todayKey()}">
        </div>
        <div class="field-group">
          <label class="field-label" for="tx-note">नोट्स (वैकल्पिक)</label>
          <input id="tx-note" class="field-input" type="text" maxlength="200" placeholder="विवरण...">
        </div>
        <button type="button" class="btn-primary" id="tx-save-btn">सेव करें</button>
      `, () => {
        const gBtn = document.getElementById('tx-type-given');
        const rBtn = document.getElementById('tx-type-received');
        gBtn.onclick = () => { type = 'given'; gBtn.classList.add('active'); rBtn.classList.remove('active'); };
        rBtn.onclick = () => { type = 'received'; rBtn.classList.add('active'); gBtn.classList.remove('active'); };
        document.getElementById('tx-save-btn').onclick = () => {
          const personName = document.getElementById('tx-person').value.trim();
          const amount = Number(document.getElementById('tx-amt').value);
          const dateKey = document.getElementById('tx-date').value || todayKey();
          const note = document.getElementById('tx-note').value.trim();
          if (!personName || !amount || amount <= 0) { showToast('नाम और सही राशि लिखें'); return; }
          const item = { id: makeId('tx'), personName, amount, type, dateKey, note, createdAtMs: Date.now() };
          commit((s) => { s.transactions.unshift(item); }, () => syncSaveTransaction(item));
          closeModal();
          showToast('✅ लेनदेन सेव हो गया');
        };
      });
    };
    document.querySelectorAll('[data-del-tx]').forEach((btn) => {
      btn.onclick = () => {
        const id = btn.dataset.delTx;
        commit((s) => { s.transactions = s.transactions.filter((x) => x.id !== id); }, () => syncDeleteDoc('transactions', id));
        showToast('लेनदेन हटाया गया');
      };
    });
  }

  // Tab 4: Reports & Share
  function renderReports(container) {
    const mKey = state.ui.reportMonth || monthKeyFromDate();
    const st = calculateMonthlyStats(mKey);
    const trends = [];
    for (let i = 5; i >= 0; i--) {
      const ym = shiftMonthKey(mKey, -i);
      const ms = calculateMonthlyStats(ym);
      const mIdx = Number(ym.split('-')[1]) - 1;
      trends.push({ label: HINDI_MONTHS[mIdx].slice(0, 3), days: ms.workedDays });
    }
    const maxTrend = Math.max(1, ...trends.map((t) => t.days));

    const siteReportLines = st.siteBreakdowns.length > 1
      ? [
          '━━━━━━━━━━━━━━━━━',
          '🏗️ साइटवार हिसाब:',
          ...st.siteBreakdowns.map((sb) => {
            const parts = [];
            if (sb.advanceAmount > 0 || sb.previousPendingAmount > 0) {
              parts.push(`कमाई ₹${formatInr(sb.totalEarnings)}`);
            }
            if (sb.advanceAmount > 0) {
              parts.push(`-₹${formatInr(sb.advanceAmount)} एडवांस`);
            }
            if (sb.previousPendingAmount > 0) {
              parts.push(`+₹${formatInr(sb.previousPendingAmount)} पिछला बाकी`);
            }
            const advTxt = parts.length > 0 ? ` (${parts.join(' • ')})` : '';
            return `• ${sb.siteName}: ${sb.workedDays} दिन — ₹${formatInr(sb.netEarnings)}${advTxt}`;
          })
        ]
      : [];

    const prevSiteLines = st.previousPendingSiteBalances.map(
      (psb) => `   • ${psb.siteName}: ₹${formatInr(psb.remainingAmount)} बाकी`
    );

    const summaryText = [
      `📋 हाजिरी रिपोर्ट — ${formatHindiMonthYear(mKey)}`,
      `हाजिर: ${st.presentDays} | गैरहाजिर: ${st.absentDays} | आधा दिन: ${st.halfDays}`,
      `कुल काम: ${st.workedDays} दिन | OT: ${st.totalOtHours} घंटे`,
      `कुल कमाई: ₹${formatInr(st.baseEarnings + st.otEarnings)}`,
      `एडवांस कटौती: -₹${formatInr(st.totalAdvance)}`,
      st.carryForwardAdded > 0 ? `पिछला बाकी: +₹${formatInr(st.carryForwardAdded)}` : null,
      ...prevSiteLines,
      ...siteReportLines,
      `हाथ में आएगा: ₹${formatInr(st.netTakeHome)}`
    ].filter(Boolean).join('\n');

    const user = firebaseRuntime.user;
    container.innerHTML = `
      ${firebaseRuntime.connected && user ? `
        <div class="glass-card" style="margin-bottom:12px;">
          <div class="section-row" style="align-items:flex-start;margin-bottom:8px;">
            <div>
              <div style="font-size:17px;font-weight:900;color:var(--text-primary);">${escapeHtml(user.displayName || 'हाजिरी यूजर')}</div>
              <div style="font-size:12.5px;color:var(--text-secondary);margin-top:2px;">${escapeHtml(user.email || '')}</div>
            </div>
            <span class="badge-accent" style="background:rgba(16,185,129,0.16);color:#047857;border-color:rgba(16,185,129,0.35);">● क्लाउड सिंक ✓</span>
          </div>
          <div style="font-size:12px;color:var(--text-secondary);line-height:1.45;margin-bottom:10px;">
            आपकी सभी हाजिरी, खर्च और लेनदेन Firebase क्लाउड में सुरक्षित हैं।
          </div>
          <button type="button" class="btn-secondary" id="top-signout-btn" style="color:var(--expense-red);border-color:rgba(239,68,68,0.28);">🚪 लॉगआउट</button>
        </div>
      ` : ''}
      <div class="glass-card">
        <div class="section-row">
          <div>
            <div class="section-title">📊 मासिक रिपोर्ट</div>
            <div class="section-sub">${formatHindiMonthYear(mKey)} • उपस्थिति ${st.attendancePercentage}%</div>
          </div>
          <div class="cal-nav-group">
            <button type="button" class="circle-icon-btn" id="rep-prev">‹</button>
            <button type="button" class="circle-icon-btn" id="rep-next">›</button>
          </div>
        </div>
        <div class="stats-grid-3" style="margin-top:12px;">
          <div class="stat-card">
            <div class="stat-bar" style="background:var(--green);"></div>
            <div class="stat-val" style="color:var(--green);">${st.workedDays}</div>
            <div class="stat-label">कुल दिन</div>
          </div>
          <div class="stat-card">
            <div class="stat-bar" style="background:var(--amber);"></div>
            <div class="stat-val" style="color:var(--amber);">${st.totalOtHours}h</div>
            <div class="stat-label">ओवरटाइम</div>
          </div>
          <div class="stat-card">
            <div class="stat-bar" style="background:var(--accent);"></div>
            <div class="stat-val" style="color:var(--accent);">${st.attendancePercentage}%</div>
            <div class="stat-label">उपस्थिति</div>
          </div>
        </div>
        ${st.siteBreakdowns.length > 1 ? `
          <div class="glass-subcard" style="margin-top:12px;">
            <div class="section-sub" style="margin-bottom:6px;font-weight:800;">🏗️ साइटवार कमाई (एडवांस व पिछला बाकी सहित)</div>
            <div class="item-list" style="gap:6px;">
              ${st.siteBreakdowns.map((sb) => {
                const col = siteColor(sb.colorIndex);
                return `
                  <div class="section-row">
                    <div>
                      <strong style="font-size:12.5px;color:${col};">${escapeHtml(sb.siteName)}</strong>
                      <span class="section-sub"> • ${sb.workedDays} दिन${sb.advanceAmount > 0 ? ` • -₹${formatInr(sb.advanceAmount)} एडवांस` : ''}${sb.previousPendingAmount > 0 ? ` • +₹${formatInr(sb.previousPendingAmount)} पिछला बाकी` : ''}</span>
                    </div>
                    <strong style="font-size:13px;">₹${formatInr(sb.netEarnings)}</strong>
                  </div>
                `;
              }).join('')}
            </div>
          </div>
        ` : ''}
        ${st.previousPendingSiteBalances.length > 0 ? `
          <div class="glass-subcard" style="margin-top:10px;">
            <div class="section-sub" style="margin-bottom:6px;font-weight:800;">💼 पिछला बाकी (साइट के अनुसार): +₹${formatInr(st.carryForwardAdded)}</div>
            <div class="item-list" style="gap:5px;">
              ${st.previousPendingSiteBalances.map((psb) => {
                const col = siteColor(psb.colorIndex);
                return `
                  <div class="section-row">
                    <div style="display:flex;align-items:center;gap:6px;">
                      <span class="site-dot" style="background:${col};"></span>
                      <strong style="font-size:12px;color:${col};">${escapeHtml(psb.siteName)}</strong>
                    </div>
                    <strong style="font-size:12.5px;color:var(--amber);">₹${formatInr(psb.remainingAmount)} बाकी</strong>
                  </div>
                `;
              }).join('')}
            </div>
          </div>
        ` : ''}
        <div class="divider"></div>
        <div class="section-row">
          <span class="section-sub">हाथ में कुल सैलरी</span>
          <strong style="font-size:22px;color:var(--green);">₹${formatInr(st.netTakeHome)}</strong>
        </div>
        <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:12px;">
          <button type="button" class="btn-secondary" id="copy-report-btn">📋 कॉपी करें</button>
          <button type="button" class="btn-primary" id="share-report-btn">📤 शेयर / WhatsApp</button>
        </div>
      </div>

      <div class="glass-card">
        <div class="section-title">पिछले 6 महीने (काम के दिन)</div>
        <div class="trend-bars">
          ${trends.map((t) => `
            <div class="trend-col">
              <span class="trend-val">${t.days}</span>
              <div class="trend-bar-track">
                <div class="trend-bar-fill" style="height:${Math.round((t.days / maxTrend) * 100)}%;"></div>
              </div>
              <span class="trend-lbl">${t.label}</span>
            </div>
          `).join('')}
        </div>
      </div>
    `;

    document.getElementById('rep-prev').onclick = () => commit((s) => { s.ui.reportMonth = shiftMonthKey(mKey, -1); });
    document.getElementById('rep-next').onclick = () => commit((s) => { s.ui.reportMonth = shiftMonthKey(mKey, 1); });
    document.getElementById('copy-report-btn').onclick = async () => {
      try {
        await navigator.clipboard.writeText(summaryText);
        showToast('✅ रिपोर्ट कॉपी हो गई');
      } catch (_) {
        showToast('कॉपी करने की अनुमति नहीं मिली');
      }
    };
    document.getElementById('share-report-btn').onclick = async () => {
      if (navigator.share) {
        try {
          await navigator.share({ title: 'हाजिरी रिपोर्ट', text: summaryText });
          return;
        } catch (_) {}
      }
      window.open(`https://wa.me/?text=${encodeURIComponent(summaryText)}`, '_blank', 'noopener');
    };
  }

  // Tab 5: Settings, Themes, Offline Backup & Optional Android Cloud Sync
  function renderSettings(container) {
    const activeSite = getActiveSite();
    const currentTheme = state.settings.themeStyle;

    const user = firebaseRuntime.user;
    container.innerHTML = `
      ${firebaseRuntime.connected && user ? `
        <div class="glass-card" style="margin-bottom:12px;">
          <div class="section-row" style="align-items:flex-start;margin-bottom:8px;">
            <div>
              <div style="font-size:17px;font-weight:900;color:var(--text-primary);">${escapeHtml(user.displayName || 'हाजिरी यूजर')}</div>
              <div style="font-size:12.5px;color:var(--text-secondary);margin-top:2px;">${escapeHtml(user.email || '')}</div>
            </div>
            <span class="badge-accent" style="background:rgba(16,185,129,0.16);color:#047857;border-color:rgba(16,185,129,0.35);">● क्लाउड सिंक ✓</span>
          </div>
          <div style="font-size:12px;color:var(--text-secondary);line-height:1.45;margin-bottom:10px;">
            आपकी सभी हाजिरी, खर्च और लेनदेन Firebase क्लाउड में सुरक्षित हैं।
          </div>
          <button type="button" class="btn-secondary" id="top-signout-btn" style="color:var(--expense-red);border-color:rgba(239,68,68,0.28);">🚪 लॉगआउट</button>
        </div>
      ` : ''}
      <div class="glass-card">
        <div class="section-row" style="margin-bottom:10px;">
          <span class="section-title">💼 वेतन सेटिंग (${escapeHtml(activeSite.name)})</span>
          <button type="button" class="badge-accent" id="set-sites-btn">साइट्स बदलें ›</button>
        </div>
        <div class="segment-row" style="margin-bottom:12px;display:none;">
          <button type="button" class="segment-btn ${activeSite.wageMode === 'monthly' ? 'active' : ''}" id="set-mode-m">मासिक वेतन</button>
          <button type="button" class="segment-btn ${activeSite.wageMode === 'daily' ? 'active' : ''}" id="set-mode-d">दिन की हाजिरी</button>
        </div>
        <div class="field-group" style="${activeSite.wageMode === 'monthly' ? '' : 'display:none;'}">
          <label class="field-label" for="set-salary">मासिक सैलरी (₹)</label>
          <input id="set-salary" class="field-input" type="number" inputmode="decimal" value="${activeSite.salary}">
        </div>
        <div class="field-group" style="${activeSite.wageMode === 'daily' ? '' : 'display:none;'}">
          <label class="field-label" for="set-daily">प्रति दिन मजदूरी (₹)</label>
          <input id="set-daily" class="field-input" type="number" inputmode="decimal" value="${activeSite.dailyWage}">
        </div>
        <div style="display:grid;grid-template-columns:1fr;gap:10px;">
          <div class="field-group">
            <label class="field-label" for="set-ot">ओवरटाइम ₹/घंटा</label>
            <input id="set-ot" class="field-input" type="number" inputmode="decimal" value="${activeSite.otRate}">
          </div>
          <div class="field-group" style="display:none;">
            <label class="field-label" for="set-wd">कार्यदिवस (1–31)</label>
            <input id="set-wd" class="field-input" type="number" inputmode="numeric" min="1" max="31" value="${activeSite.workDays}">
          </div>
        </div>
        <button type="button" class="btn-primary" id="save-wage-btn">वेतन सेटिंग सेव करें</button>
      </div>

      <div class="glass-card">
        <div class="section-title" style="margin-bottom:10px;">🎨 ऐप थीम</div>
        <div class="item-list">
          ${THEMES.map((t) => `
            <button type="button" class="list-row" data-pick-theme="${t.id}" style="width:100%;text-align:left;border-color:${currentTheme === t.id ? 'var(--accent)' : 'var(--glass-border)'};">
              <span style="font-weight:800;font-size:13.5px;">${t.emoji} ${t.label}</span>
              <span style="color:var(--accent);font-weight:900;">${currentTheme === t.id ? '✓ सक्रिय' : 'चुनें'}</span>
            </button>
          `).join('')}
        </div>
      </div>

      <div class="glass-card">
        <div class="section-title" style="margin-bottom:6px;">📱 iPhone होम स्क्रीन & ऑफ़लाइन बैकअप</div>
        <div class="section-sub" style="margin-bottom:10px;">आपका पूरा डेटा iPhone पर सुरक्षित रूप से सेव है (IndexedDB + LocalStorage)।</div>
        <div style="display:flex;flex-direction:column;gap:8px;">
          <button type="button" class="btn-secondary" id="open-ios-guide-btn">📲 Safari से Home Screen पर कैसे जोड़ें</button>
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;">
            <button type="button" class="btn-secondary" id="export-json-btn">⬇️ बैकअप डाउनलोड</button>
            <button type="button" class="btn-secondary" id="import-json-btn">⬆️ बैकअप रीस्टोर</button>
          </div>
          <input type="file" id="import-json-file" accept=".json,application/json" style="display:none;">
        </div>
      </div>

      <div class="glass-card">
        <div class="section-row" style="margin-bottom:6px;">
          <span class="section-title">☁️ Android & Web/iOS लाइव सिंक</span>
          <span class="badge-accent">${firebaseRuntime.connected ? '✅ जुड़ा हुआ' : '1-Tap सिंक'}</span>
        </div>
        <div class="section-sub" style="margin-bottom:10px;">
          ${firebaseRuntime.user
            ? `अकाउंट: <strong>${escapeHtml(firebaseRuntime.user.email || firebaseRuntime.user.displayName || 'Google')}</strong><br>Android और Web/iOS डेटा अब अपने आप एक जैसा रहेगा।`
            : 'Android ऐप वाला ही Google अकाउंट चुनकर लॉगिन करें — दोनों का पूरा डेटा (हाजिरी, साइट, एडवांस, खर्च, लेनदेन) तुरंत एक हो जाएगा।'}
        </div>
        <div style="display:flex;gap:8px;margin-bottom:8px;">
          <button type="button" class="btn-primary" id="fb-connect-btn" style="flex:2;">
            ${firebaseRuntime.user ? `साइन आउट (${escapeHtml(firebaseRuntime.user.email || 'Google')})` : '🔵 Google से लॉगिन व सिंक करें'}
          </button>
          ${firebaseRuntime.user ? `<button type="button" class="btn-secondary" id="fb-push-local-btn" style="flex:1;">⬆️ बैकअप भेजें</button>` : ''}
        </div>
        <details>
          <summary style="font-size:12px;color:var(--text-secondary);cursor:pointer;padding:4px 0;">उन्नत Firebase सेटिंग (स्वयं प्रोजेक्ट हेतु)</summary>
          <div style="margin-top:8px;">
            <div class="field-group">
              <label class="field-label" for="fb-apikey">Firebase Web API Key</label>
              <input id="fb-apikey" class="field-input" type="text" placeholder="AIza..." value="${escapeHtml(state.firebaseWebConfig.apiKey || FIREBASE_DEFAULTS.apiKey)}">
            </div>
            <div class="field-group" style="margin-bottom:0;">
              <label class="field-label" for="fb-appid">Firebase Web App ID</label>
              <input id="fb-appid" class="field-input" type="text" placeholder="1:478230294415:web:..." value="${escapeHtml(state.firebaseWebConfig.appId || FIREBASE_DEFAULTS.appId)}">
            </div>
          </div>
        </details>
      </div>
    `;

    document.getElementById('set-sites-btn').onclick = openSitesModal;
    const topSignoutBtn = document.getElementById('top-signout-btn');
    if (topSignoutBtn) {
      topSignoutBtn.onclick = async () => {
        if (firebaseRuntime.signOut) {
          await firebaseRuntime.signOut();
          showToast('साइन आउट हो गया');
          render();
        }
      };
    }
    document.getElementById('set-mode-m').onclick = () => {
      commit((s) => {
        const site = getActiveSite(s.settings);
        site.wageMode = 'monthly';
        s.settings.wageMode = 'monthly';
      }, syncSaveSettings);
    };
    document.getElementById('set-mode-d').onclick = () => {
      commit((s) => {
        const site = getActiveSite(s.settings);
        site.wageMode = 'daily';
        s.settings.wageMode = 'daily';
      }, syncSaveSettings);
    };
    document.getElementById('save-wage-btn').onclick = () => {
      const salary = Math.max(0, Number(document.getElementById('set-salary').value) || 0);
      const dailyWage = Math.max(0, Number(document.getElementById('set-daily').value) || 0);
      const otRate = Math.max(0, Number(document.getElementById('set-ot').value) || 0);
      const workDays = Math.min(31, Math.max(1, Number(document.getElementById('set-wd').value) || 26));
      commit((s) => {
        const site = getActiveSite(s.settings);
        site.salary = salary;
        site.dailyWage = dailyWage;
        site.otRate = otRate;
        site.workDays = workDays;
        s.settings.salary = salary;
        s.settings.dailyWage = dailyWage;
        s.settings.otRate = otRate;
        s.settings.workDays = workDays;
      }, syncSaveSettings);
      showToast('✅ वेतन सेटिंग सेव हो गई');
    };
    document.querySelectorAll('[data-pick-theme]').forEach((el) => {
      el.onclick = () => {
        commit((s) => { s.settings.themeStyle = el.dataset.pickTheme; }, syncSaveSettings);
      };
    });
    document.getElementById('open-ios-guide-btn').onclick = openIosGuideModal;
    document.getElementById('export-json-btn').onclick = () => {
      const payload = buildExportBackupPayload();
      const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `hajiri-backup-${todayKey()}.json`;
      a.click();
      URL.revokeObjectURL(url);
      showToast('✅ बैकअप फाइल डाउनलोड हो गई');
    };
    const fileInp = document.getElementById('import-json-file');
    document.getElementById('import-json-btn').onclick = () => fileInp.click();
    fileInp.onchange = async () => {
      const file = fileInp.files && fileInp.files[0];
      if (!file) return;
      try {
        const text = await file.text();
        const parsed = sanitizeState(JSON.parse(text));
        state = parsed;
        applyTheme(state.settings.themeStyle);
        await persistState(state);
        render();
        if (firebaseRuntime.connected) {
          await syncRestoreAllToCloud();
        }
        showToast('✅ बैकअप रीस्टोर हो गया');
      } catch (_) {
        showToast('⚠️ बैकअप फाइल सही नहीं है');
      }
    };
    const pushBtn = document.getElementById('fb-push-local-btn');
    if (pushBtn) {
      pushBtn.onclick = async () => {
        try {
          await syncRestoreAllToCloud();
          showToast('☁️ लोकल डेटा क्लाउड में भेज दिया गया ✓');
        } catch (err) {
          console.error(err);
          showToast('⚠️ क्लाउड अपलोड नहीं हो सका');
        }
      };
    }
    document.getElementById('fb-connect-btn').onclick = async () => {
      if (firebaseRuntime.user && firebaseRuntime.auth) {
        await firebaseRuntime.signOut();
        showToast('साइन आउट हो गया');
        render();
        return;
      }
      const apiKey = (document.getElementById('fb-apikey')?.value || '').trim() || FIREBASE_DEFAULTS.apiKey;
      const appId = (document.getElementById('fb-appid')?.value || '').trim() || FIREBASE_DEFAULTS.appId;
      commit((s) => { s.firebaseWebConfig = { apiKey, appId }; });
      await connectFirebaseWeb(apiKey, appId, true);
    };
  }

  function buildExportBackupPayload() {
    return {
      version: 1,
      exportedAtMs: Date.now(),
      settings: state.settings,
      attendance: state.attendance,
      overtime: state.overtime,
      advances: state.advances,
      expenses: state.expenses,
      transactions: state.transactions
    };
  }

  // Firebase Web SDK Sync (matches Android HajiriRepository.kt & firestore.rules 1:1)
  async function connectFirebaseWeb(apiKey, appId, interactive = false) {
    if (!navigator.onLine) {
      if (interactive) showToast('ऑफ़लाइन होने के कारण सिंक बाद में होगा');
      return;
    }
    try {
      const [
        { initializeApp, getApps },
        {
          getAuth, GoogleAuthProvider, signInWithPopup, signInWithRedirect,
          getRedirectResult, signOut, onAuthStateChanged,
          setPersistence, browserLocalPersistence
        },
        {
          initializeFirestore, persistentLocalCache, doc, collection,
          onSnapshot, setDoc, deleteDoc, serverTimestamp, getDoc
        }
      ] = await Promise.all([
        import('https://www.gstatic.com/firebasejs/11.0.2/firebase-app.js'),
        import('https://www.gstatic.com/firebasejs/11.0.2/firebase-auth.js'),
        import('https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js')
      ]);

      const app = getApps().length ? getApps()[0] : initializeApp({
        apiKey,
        appId,
        projectId: FIREBASE_DEFAULTS.projectId,
        authDomain: FIREBASE_DEFAULTS.authDomain,
        storageBucket: FIREBASE_DEFAULTS.storageBucket,
        messagingSenderId: FIREBASE_DEFAULTS.messagingSenderId
      });

      const auth = getAuth(app);
      await setPersistence(auth, browserLocalPersistence).catch(() => {});
      let db = firebaseRuntime.db;
      if (!db) {
        try {
          db = initializeFirestore(
            app,
            { localCache: persistentLocalCache() },
            FIREBASE_DEFAULTS.databaseId
          );
        } catch (_) {
          const { getFirestore } = await import('https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js');
          db = getFirestore(app, FIREBASE_DEFAULTS.databaseId);
        }
      }

      firebaseRuntime.auth = auth;
      firebaseRuntime.db = db;
      firebaseRuntime.signOut = async () => {
        firebaseRuntime.unsubs.forEach((u) => u());
        firebaseRuntime.unsubs = [];
        firebaseRuntime.connected = false;
        firebaseRuntime.user = null;
        await signOut(auth);
      };
      firebaseRuntime.helpers = { doc, collection, setDoc, deleteDoc, serverTimestamp, getDoc };

      if (!firebaseRuntime.authListenerAttached) {
        firebaseRuntime.authListenerAttached = true;
        onAuthStateChanged(auth, async (user) => {
          firebaseRuntime.user = user;
          firebaseRuntime.connected = !!user;
          if (user) {
            await ensureUserProfileAndSeed(user).catch(() => {});
            startFirestoreListeners(user.uid);
          } else {
            firebaseRuntime.unsubs.forEach((u) => u());
            firebaseRuntime.unsubs = [];
          }
          render();
        });
      }

      try {
        await getRedirectResult(auth);
      } catch (redirErr) {
        if (redirErr?.code === 'auth/unauthorized-domain') {
          showToast('⚠️ Firebase Console में revantram.github.io को Authorized Domain में जोड़ें');
        } else if (redirErr?.code) {
          showToast(`⚠️ लॉगिन त्रुटि: ${redirErr.code}`);
        }
      }

      if (interactive && !auth.currentUser) {
        const provider = new GoogleAuthProvider();
        provider.setCustomParameters({ prompt: 'select_account' });
        try {
          await signInWithPopup(auth, provider);
          showToast('✅ Google क्लाउड सिंक चालू हो गया');
        } catch (authErr) {
          const code = authErr?.code || '';
          if (
            code === 'auth/popup-blocked' ||
            code === 'auth/operation-not-supported-in-this-environment' ||
            code === 'auth/cancelled-popup-request'
          ) {
            await signInWithRedirect(auth, provider);
            return;
          }
          if (code === 'auth/unauthorized-domain') {
            showToast('⚠️ Firebase Console में revantram.github.io को Authorized Domain में जोड़ें');
            return;
          }
          showToast(`⚠️ लॉगिन त्रुटि: ${code || authErr?.message || 'अज्ञात त्रुटि'}`);
          return;
        }
      }
    } catch (err) {
      console.error(err);
      if (interactive) {
        showToast('⚠️ Firebase सिंक शुरू नहीं हो सका — ऑफ़लाइन डेटा सुरक्षित है');
      }
    }
  }

  async function ensureUserProfileAndSeed(user) {
    if (!user || !firebaseRuntime.db || !firebaseRuntime.helpers) return;
    const { db, helpers } = firebaseRuntime;
    const profileRef = helpers.doc(db, 'users', user.uid);
    const profileSnap = await helpers.getDoc(profileRef);
    if (!profileSnap.exists()) {
      await helpers.setDoc(profileRef, {
        userId: user.uid,
        name: (user.displayName || 'हाजिरी यूजर').slice(0, 100),
        email: (user.email || '').slice(0, 150),
        phone: '',
        createdAt: helpers.serverTimestamp(),
        updatedAt: helpers.serverTimestamp()
      });
    }
    const settingsSnap = await helpers.getDoc(helpers.doc(db, 'users', user.uid, 'settings', 'default'));
    if (!settingsSnap.exists()) {
      const hasOfflineData =
        Object.keys(state.attendance).length > 0 ||
        Object.keys(state.overtime).length > 0 ||
        state.advances.length > 0 ||
        state.expenses.length > 0 ||
        state.transactions.length > 0 ||
        (state.settings.sites && state.settings.sites.length > 1) ||
        state.settings.salary > 0 ||
        state.settings.dailyWage > 0;
      if (hasOfflineData) {
        await syncRestoreAllToCloud();
      }
    }
  }

  function startFirestoreListeners(uid) {
    const { db, helpers } = firebaseRuntime;
    const { doc, collection, onSnapshot } = helpers;
    firebaseRuntime.unsubs.forEach((u) => u());
    firebaseRuntime.unsubs = [];

    const onSnapErr = (err) => {
      console.error('Firestore listener error:', err);
      showToast(`⚠️ डेटा लोड त्रुटि: ${err?.code || err?.message || 'अज्ञात'}`);
    };

    const uSett = onSnapshot(doc(db, 'users', uid, 'settings', 'default'), (snap) => {
      if (!snap.exists()) return;
      const d = snap.data();
      state.settings = sanitizeState({ settings: d }).settings;
      applyTheme(state.settings.themeStyle);
      persistState(state);
      render();
    }, onSnapErr);

    const uAtt = onSnapshot(collection(db, 'users', uid, 'attendance'), (snap) => {
      const next = {};
      snap.forEach((d) => { next[d.id] = d.data(); });
      state.attendance = next;
      persistState(state);
      render();
    });

    const uOt = onSnapshot(collection(db, 'users', uid, 'overtime'), (snap) => {
      const next = {};
      snap.forEach((d) => { next[d.id] = { dateKey: d.id, ...d.data() }; });
      state.overtime = next;
      persistState(state);
      render();
    });

    const sortByDateDesc = (a, b) => {
      const cmp = (b.dateKey || '').localeCompare(a.dateKey || '');
      if (cmp !== 0) return cmp;
      const bSec = b.createdAt?.seconds ?? Math.floor((b.createdAtMs || 0) / 1000);
      const aSec = a.createdAt?.seconds ?? Math.floor((a.createdAtMs || 0) / 1000);
      return bSec - aSec;
    };

    const uAdv = onSnapshot(collection(db, 'users', uid, 'advances'), (snap) => {
      state.advances = snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort(sortByDateDesc);
      persistState(state);
      render();
    });

    const uExp = onSnapshot(collection(db, 'users', uid, 'expenses'), (snap) => {
      state.expenses = snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort(sortByDateDesc);
      persistState(state);
      render();
    });

    const uTx = onSnapshot(collection(db, 'users', uid, 'transactions'), (snap) => {
      state.transactions = snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort(sortByDateDesc);
      persistState(state);
      render();
    });

    firebaseRuntime.unsubs.push(uSett, uAtt, uOt, uAdv, uExp, uTx);
  }

  async function syncRestoreAllToCloud() {
    if (!firebaseRuntime.connected || !firebaseRuntime.user) return;
    const { db, user, helpers } = firebaseRuntime;
    const settSnap = await helpers.getDoc(helpers.doc(db, 'users', user.uid, 'settings', 'default')).catch(() => null);
    if (!settSnap || !settSnap.exists()) {
      await syncSaveSettings();
    }
    const tasks = [];
    Object.keys(state.attendance).forEach((dk) => tasks.push(syncSaveDay(dk)));
    state.advances.forEach((adv) => tasks.push(syncSaveAdvance(adv)));
    state.expenses.forEach((exp) => tasks.push(syncSaveExpense(exp)));
    state.transactions.forEach((tx) => tasks.push(syncSaveTransaction(tx)));
    await Promise.all(tasks);
  }

  async function upsertWithCreatedAt(ref, payload) {
    const { setDoc, getDoc, serverTimestamp } = firebaseRuntime.helpers;
    const existing = await getDoc(ref);
    const createdAt = existing.exists() && existing.data().createdAt
      ? existing.data().createdAt
      : serverTimestamp();
    await setDoc(ref, { ...payload, createdAt, updatedAt: serverTimestamp() }, { merge: true });
  }

  async function syncSaveSettings() {
    if (!firebaseRuntime.connected || !firebaseRuntime.user) return;
    const { db, user, helpers } = firebaseRuntime;
    const ref = helpers.doc(db, 'users', user.uid, 'settings', 'default');
    const s = state.settings;
    await upsertWithCreatedAt(ref, {
      salary: Number(s.salary) || 0,
      dailyWage: Number(s.dailyWage) || 0,
      wageMode: s.wageMode || 'monthly',
      otRate: Number(s.otRate) || 0,
      workDays: Math.min(31, Math.max(1, Math.round(Number(s.workDays) || 26))),
      themeStyle: s.themeStyle || 'oled_black',
      settledMonths: Array.isArray(s.settledMonths) ? s.settledMonths : [],
      monthPayments: s.monthPayments || {},
      activeSiteId: s.activeSiteId || 'default',
      sites: resolveSitesList(s)
    });
  }

  async function syncSaveDay(dateKey) {
    if (!firebaseRuntime.connected || !firebaseRuntime.user) return;
    const { db, user, helpers } = firebaseRuntime;
    const att = state.attendance[dateKey];
    if (att) {
      await upsertWithCreatedAt(helpers.doc(db, 'users', user.uid, 'attendance', dateKey), {
        status: att.status,
        note: att.note || '',
        siteId: att.siteId || 'default'
      });
    }
    const ot = state.overtime[dateKey];
    const otRef = helpers.doc(db, 'users', user.uid, 'overtime', dateKey);
    if (ot && ot.hours > 0) {
      await upsertWithCreatedAt(otRef, { hours: Number(ot.hours), siteId: ot.siteId || 'default' });
    } else {
      await helpers.deleteDoc(otRef).catch(() => {});
    }
  }

  async function syncDeleteDay(dateKey) {
    if (!firebaseRuntime.connected || !firebaseRuntime.user) return;
    const { db, user, helpers } = firebaseRuntime;
    await Promise.all([
      helpers.deleteDoc(helpers.doc(db, 'users', user.uid, 'attendance', dateKey)).catch(() => {}),
      helpers.deleteDoc(helpers.doc(db, 'users', user.uid, 'overtime', dateKey)).catch(() => {})
    ]);
  }

  async function syncSaveAdvance(item) {
    if (!firebaseRuntime.connected || !firebaseRuntime.user) return;
    const { db, user, helpers } = firebaseRuntime;
    await upsertWithCreatedAt(helpers.doc(db, 'users', user.uid, 'advances', item.id), {
      amount: Number(item.amount),
      reason: item.reason || 'एडवांस',
      dateKey: item.dateKey,
      siteId: item.siteId || 'default'
    });
  }

  async function syncSaveExpense(item) {
    if (!firebaseRuntime.connected || !firebaseRuntime.user) return;
    const { db, user, helpers } = firebaseRuntime;
    await upsertWithCreatedAt(helpers.doc(db, 'users', user.uid, 'expenses', item.id), {
      amount: Number(item.amount),
      category: item.category,
      note: item.note || '',
      dateKey: item.dateKey,
      siteId: item.siteId || 'default'
    });
  }

  async function syncSaveTransaction(item) {
    if (!firebaseRuntime.connected || !firebaseRuntime.user) return;
    const { db, user, helpers } = firebaseRuntime;
    await upsertWithCreatedAt(helpers.doc(db, 'users', user.uid, 'transactions', item.id), {
      personName: item.personName,
      amount: Number(item.amount),
      type: item.type,
      dateKey: item.dateKey,
      note: item.note || ''
    });
  }

  async function syncDeleteDoc(col, id) {
    if (!firebaseRuntime.connected || !firebaseRuntime.user) return;
    const { db, user, helpers } = firebaseRuntime;
    await helpers.deleteDoc(helpers.doc(db, 'users', user.uid, col, id)).catch(() => {});
  }

  // Main Render Loop
  function render() {
    renderHeader();
    renderDock();
    const scrollEl = document.getElementById('app-scroll');
    const prevScrollTop = scrollEl.scrollTop;
    if (state.ui.tab === 'home') renderHome(scrollEl);
    else if (state.ui.tab === 'expense') renderExpense(scrollEl);
    else if (state.ui.tab === 'transactions') renderTransactions(scrollEl);
    else if (state.ui.tab === 'reports') renderReports(scrollEl);
    else renderSettings(scrollEl);
    scrollEl.scrollTop = prevScrollTop;
  }

  // Boot Sequence
  async function boot() {
    state = await loadInitialState();
    applyTheme(state.settings.themeStyle);
    render();

    if ('serviceWorker' in navigator) {
      window.addEventListener('load', () => {
        navigator.serviceWorker.register('./sw.js').catch((err) => {
          console.warn('ServiceWorker registration failed:', err);
        });
      });
    }

    window.addEventListener('online', () => {
      isOnline = true;
      renderHeader();
      if (!firebaseRuntime.connected) {
        const cfg = getEffectiveFirebaseConfig();
        connectFirebaseWeb(cfg.apiKey, cfg.appId, false);
      }
    });
    window.addEventListener('offline', () => { isOnline = false; renderHeader(); });

    if (navigator.onLine) {
      const cfg = getEffectiveFirebaseConfig();
      connectFirebaseWeb(cfg.apiKey, cfg.appId, false);
    }
  }

  boot();
})();
