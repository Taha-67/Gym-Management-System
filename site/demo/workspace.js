const key = 'gymstack-showcase-demo-v1';

export const CURRENCIES = {
  INR: { decimals: 2, label: 'INR (₹) — Indian Rupee' },
  USD: { decimals: 2, label: 'USD ($) — US Dollar' },
  EUR: { decimals: 2, label: 'EUR (€) — Euro' },
  GBP: { decimals: 2, label: 'GBP (£) — British Pound' },
  JPY: { decimals: 0, label: 'JPY (¥) — Japanese Yen' },
  AUD: { decimals: 2, label: 'AUD (A$) — Australian Dollar' },
  CAD: { decimals: 2, label: 'CAD (CA$) — Canadian Dollar' },
  SGD: { decimals: 2, label: 'SGD (S$) — Singapore Dollar' },
  AED: { decimals: 2, label: 'AED — UAE Dirham' }
};

export const LOCALES = [
  ['en-IN', 'English (India)'],
  ['en-US', 'English (United States)'],
  ['en-GB', 'English (United Kingdom)'],
  ['en-AU', 'English (Australia)'],
  ['en-CA', 'English (Canada)'],
  ['de-DE', 'German (Germany)'],
  ['fr-FR', 'French (France)'],
  ['ja-JP', 'Japanese (Japan)']
];

export const DATE_STYLES = [
  ['MEDIUM_DMY', '14 Dec 2026 (dd MMM yyyy)'],
  ['MEDIUM_MDY', 'Dec 14, 2026 (MMM dd, yyyy)'],
  ['ISO_YMD', '2026-12-14 (yyyy-MM-dd)'],
  ['SLASH_DMY', '14/12/2026 (dd/MM/yyyy)'],
  ['SLASH_MDY', '12/14/2026 (MM/dd/yyyy)']
];

export const TIMEZONES = [
  'Asia/Kolkata', 'UTC', 'America/New_York', 'America/Chicago',
  'America/Los_Angeles', 'Europe/London', 'Europe/Berlin', 'Asia/Dubai', 'Asia/Singapore', 'Asia/Tokyo'
];

export const DEFAULT_SETTINGS = {
  gym: 'GymStack Demo',
  branch: 'Central branch',
  address: '',
  opens: '06:00',
  closes: '22:00',
  days: 'Mon, Tue, Wed, Thu, Fri, Sat',
  method: 'Cash',
  notifications: true,
  locale: 'en-IN',
  currency: 'INR',
  timezone: 'Asia/Kolkata',
  dateStyle: 'MEDIUM_DMY',
  gymPhone: '',
  gymEmail: '',
  taxId: '',
  receiptPrefix: 'GS',
  receiptFooter: 'Thank you for training with GymStack Demo.'
};

export const today = (timezone = DEFAULT_SETTINGS.timezone) => {
  try {
    const parts = new Intl.DateTimeFormat('en-CA', {
      timeZone: timezone,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit'
    }).formatToParts(new Date());
    const y = parts.find(p => p.type === 'year').value;
    const m = parts.find(p => p.type === 'month').value;
    const d = parts.find(p => p.type === 'day').value;
    return `${y}-${m}-${d}`;
  } catch {
    const now = new Date();
    return new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  }
};

export function offset(date, days) {
  const value = new Date(date + 'T00:00:00Z');
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}

function shiftMonths(start, months) {
  const value = new Date(start + 'T00:00:00Z');
  const date = value.getUTCDate();
  value.setUTCDate(1);
  value.setUTCMonth(value.getUTCMonth() + months + 1, 0);
  value.setUTCDate(Math.min(date, value.getUTCDate()));
  return value.toISOString().slice(0, 10);
}

export function expiry(start, months) {
  return offset(shiftMonths(start, months), -1);
}

export function dateText(date, settings = DEFAULT_SETTINGS, format = 'full') {
  if (!date) return '—';
  const style = settings?.dateStyle || 'MEDIUM_DMY';
  const locale = settings?.locale || 'en-IN';
  const d = new Date(date + 'T00:00:00Z');
  if (Number.isNaN(d.getTime())) return String(date);
  const pad = n => String(n).padStart(2, '0');
  const fullYear = d.getUTCFullYear();
  const y = format === 'compact' && style !== 'ISO_YMD' ? String(fullYear).slice(-2) : fullYear;
  const m = pad(d.getUTCMonth() + 1);
  const day = pad(d.getUTCDate());
  if (style === 'ISO_YMD') return `${y}-${m}-${day}`;
  if (style === 'SLASH_DMY') return `${day}/${m}/${y}`;
  if (style === 'SLASH_MDY') return `${m}/${day}/${y}`;
  if (style === 'MEDIUM_MDY') {
    const mon = new Intl.DateTimeFormat(locale, { month: 'short', timeZone: 'UTC' }).format(d);
    return `${mon} ${day}, ${y}`;
  }
  const mon = new Intl.DateTimeFormat(locale, { month: 'short', timeZone: 'UTC' }).format(d);
  return `${day} ${mon} ${y}`;
}

export function money(amount, currencyCode, settings = DEFAULT_SETTINGS) {
  const code = (currencyCode || settings?.currency || 'INR').toUpperCase();
  const decimals = CURRENCIES[code]?.decimals ?? 2;
  const locale = code === 'INR' && (settings?.locale || 'en-IN').startsWith('en-IN')
    ? 'en-IN'
    : (code === 'USD' && (settings?.locale || 'en-IN') === 'en-IN' ? 'en-US' : (settings?.locale || 'en-US'));
  const num = Number(amount || 0);
  const hasFraction = decimals > 0 && Math.abs(num - Math.round(num)) > 0.0001;
  return new Intl.NumberFormat(locale, {
    style: 'currency',
    currency: code,
    minimumFractionDigits: hasFraction ? decimals : 0,
    maximumFractionDigits: decimals
  }).format(num);
}

export function paymentBalance(subscription, payments) {
  const digits = CURRENCIES[subscription.currency]?.decimals ?? 2;
  const units = 10 ** digits;
  const collected = payments.reduce((sum, payment) => payment.subscription === subscription.id
    ? sum + Math.round(Number(payment.amount) * units) : sum, 0);
  return Math.max(0, Math.round(Number(subscription.fee) * units) - collected) / units;
}

export function totalsByCurrency(payments) {
  const map = new Map();
  for (const p of payments) {
    const cur = (p.currency || 'INR').toUpperCase();
    map.set(cur, (map.get(cur) || 0) + Number(p.amount || 0));
  }
  return map;
}

export function moneyTotals(totalsMap, settings = DEFAULT_SETTINGS) {
  if (!totalsMap || !totalsMap.size) return money(0, settings?.currency || 'INR', settings);
  const primary = (settings?.currency || 'INR').toUpperCase();
  const entries = Array.from(totalsMap.entries()).sort(([a], [b]) => {
    if (a === primary && b !== primary) return -1;
    if (b === primary && a !== primary) return 1;
    return a.localeCompare(b);
  });
  return entries.map(([cur, val]) => money(val, cur, settings)).join(' + ');
}

export function nextReceiptCode(payments, settings = DEFAULT_SETTINGS, paidOn = today()) {
  const prefix = (settings?.receiptPrefix || 'GS').toUpperCase().replace(/[^A-Z0-9-]/g, '').slice(0, 8) || 'GS';
  const year = String(paidOn || today()).slice(0, 4);
  const head = `${prefix}-${year}-`;
  let max = 0;
  for (const p of payments) {
    const code = p.receiptCode || p.id || '';
    if (code.startsWith(head)) {
      const num = Number(code.slice(head.length));
      if (Number.isInteger(num) && num > max) max = num;
    }
  }
  return head + String(max + 1).padStart(4, '0');
}

export const methods = ['Cash', 'UPI', 'Card', 'Bank transfer'];
export const statuses = ['Active', 'Expiring', 'Expired', 'Upcoming', 'No membership'];

export function status(subscription, date = today()) {
  if (!subscription) return 'No membership';
  if (subscription.start > date) return 'Upcoming';
  if (subscription.end < date) return 'Expired';
  return subscription.end <= offset(date, 7) ? 'Expiring' : 'Active';
}

export function displaySubscription(state, member, date = today(state.settings?.timezone)) {
  const terms = state.subscriptions.filter(term => term.member === member).sort((a, b) => a.start.localeCompare(b.start));
  return terms.findLast(term => ['Active', 'Expiring'].includes(status(term, date))) ??
    terms.find(term => status(term, date) === 'Upcoming') ?? terms.at(-1);
}

export function currentMemberStatus(state, member, date = today(state.settings?.timezone)) {
  return status(displaySubscription(state, member, date), date);
}

export const DEMO_FIXTURE_VERSION = 'native-v1.3.0';

function renewalStart(date, daysUntilDue, months) {
  let start = shiftMonths(offset(date, daysUntilDue + 1), -months);
  const lastDue = offset(date, 7);
  // As in DemoData.renewalStart, month-end clamping can shift the due date.
  while (expiry(start, months) < date) start = offset(start, 1);
  while (expiry(start, months) > lastDue) start = offset(start, -1);
  return start;
}

// Browser representation of DemoData.create from the approved native v1.3.0 tag.
export function makeDemo(date = today()) {
  const names = [
    'Aarav Sen', 'Maya Dutta', 'Rohan Das', 'Ishita Roy', 'Kabir Saha', 'Ananya Bose',
    'Vihaan Ghosh', 'Meera Paul', 'Neel Basu', 'Sana Ghosal', 'Arjun Dey', 'Tara Mitra',
    'Kavya Nandi', 'Riya Dhar', 'Rudra Pal', 'Diya Sanyal', 'Nikhil Kar', 'Ira Sethi'
  ];
  const trainers = [
    ['Vikram Rao', 'Strength & conditioning', 5],
    ['Naina Mukherjee', 'Mobility & recovery', 5],
    ['Aditya Mehta', 'Functional fitness', 5],
    ['Leena Iyer', 'Resistance training', 4]
  ].map(([name, specialty, capacity], index) => ({
    id: 'T' + index, name, specialty, capacity, phone: '000000010' + (index + 1)
  }));
  const plans = [
    ['Foundation', 1, 1500], ['Performance', 3, 3900], ['All Access', 12, 13200]
  ].map(([name, months, fee], index) => ({id:'P' + index, name, months, fee, currency:'INR', offered:true}));
  const beginning = shiftMonths(date, -6);
  const members = [], subscriptions = [], payments = [], activity = [];
  const event = (date, view, id, message) => activity.push({date, view, id, message});

  for (const [index, name] of names.entries()) {
    const code = String(index + 1).padStart(3, '0');
    const id = '0000' + code.padStart(4, '0') + '-1300-4000-8000-000000000001';
    const joinedOn = offset(beginning, index * 4);
    const phone = '0000000' + code;
    const member = {
      id, name, joinedOn, phone, contact:phone, email:'member' + code + '@example.invalid',
      trainer:index < 14 ? trainers[index % trainers.length].id : ''
    };
    members.push(member);
    event(joinedOn,'Members',member.id,'Member registered — ' + name);
    if (index >= 17) continue;

    let plan = plans[0];
    let start;
    if (index < 4 || index === 16) {
      start = renewalStart(date, index === 16 ? 6 : index * 2 + 1, plan.months);
    } else if (index < 10) {
      plan = plans[1];
      start = offset(shiftMonths(date, -2), index * 3);
    } else if (index < 13) {
      plan = plans[2];
      start = offset(shiftMonths(date, -(index - 8)), 2);
      if (start < joinedOn) start = joinedOn;
    } else if (index < 15) {
      start = offset(shiftMonths(date, -(index - 10)), 6);
      if (start < joinedOn) start = joinedOn;
    } else {
      start = offset(date, 12);
    }
    const subscription = {
      id:'S' + index, member:member.id, plan:plan.id, start, end:expiry(start, plan.months),
      fee:plan.fee, currency:plan.currency
    };
    subscriptions.push(subscription);
    const booked = start > date ? date : start;
    const detail = name + ' · ' + plan.name;
    event(booked,'Memberships',subscription.id,'Membership created — ' + detail);
    if ([3, 15, 16].includes(index)) continue;

    const payment = {
      id:'R-S' + index, receiptCode:'PAY-0000' + code.padStart(4, '0'), subscription:subscription.id,
      amount:plan.fee, currency:plan.currency, date:index === 0 ? date : booked,
      method:methods[index % methods.length]
    };
    payments.push(payment);
    event(payment.date,'Payments',payment.id,'Payment recorded — ' + detail);
  }
  for (const trainer of trainers) event(beginning,'Trainers',trainer.id,'Trainer added — ' + trainer.name);
  activity.reverse().sort((a,b) => b.date.localeCompare(a.date));
  return {
    fixtureVersion:DEMO_FIXTURE_VERSION, members, trainers, plans, subscriptions, payments,
    activity:activity.slice(0,50), settings:{...DEFAULT_SETTINGS}
  };
}

export function loadWorkspace() {
  try {
    const raw = localStorage.getItem(key);
    if (raw === null) {
      const initial = makeDemo();
      persist(initial);
      return initial;
    }
    const value = JSON.parse(raw);
    if (value && Array.isArray(value.members) && value.settings) {
      value.settings = { ...DEFAULT_SETTINGS, ...value.settings };
      value.activity = Array.isArray(value.activity) ? value.activity : [];
      value.plans = (value.plans || []).map(p => ({ currency: 'INR', ...p }));
      value.subscriptions = (value.subscriptions || []).map(s => ({ currency: 'INR', ...s }));
      value.payments = (value.payments || []).map(p => ({
        currency: 'INR',
        receiptCode: p.receiptCode || p.id,
        ...p
      }));
      return value;
    }
  } catch { /* A fresh Demo is always available. */ }
  return makeDemo();
}

export function persist(state) {
  localStorage.setItem(key, JSON.stringify(state));
}

export function report(payments, period, date = today()) {
  const months = new Map();
  if (period !== 'all') {
    const cursor = new Date(date.slice(0, 7) + '-01T00:00:00Z');
    cursor.setUTCMonth(cursor.getUTCMonth() - Number(period) + 1);
    while (cursor.toISOString().slice(0, 7) <= date.slice(0, 7)) {
      months.set(cursor.toISOString().slice(0, 7), []);
      cursor.setUTCMonth(cursor.getUTCMonth() + 1);
    }
  }
  payments.forEach(payment => {
    const month = payment.date.slice(0, 7);
    if (period === 'all' && !months.has(month)) months.set(month, []);
    months.get(month)?.push(payment);
  });
  return Array.from(months).sort(([a], [b]) => a.localeCompare(b))
    .map(([month, records]) => ({
      month, records,
      total: records.reduce((sum, record) => sum + record.amount, 0),
      totalsByCurrency: totalsByCurrency(records)
    }));
}

// OWASP spreadsheet formula-injection neutralization matching desktop CsvCodec.
export function safeCsvCell(raw) {
  const s = String(raw ?? '').replace(/\0/g, '');
  const trimmed = s.trimStart();
  if (!trimmed) return s;
  const signedDec = /^-[0-9]+(\.[0-9]+)?$/;
  const dangerous = /^[=+@\t\r]/.test(s) || /^[=+@]/.test(trimmed)
    || ((s[0] === '-' || trimmed[0] === '-') && !signedDec.test(s.trim()));
  return dangerous ? "'" + s : s;
}

export function serializeCsv(headers, rows) {
  const encodeRow = cells => cells.map(c => {
    const safe = safeCsvCell(c);
    return /[",\r\n]/.test(safe) ? `"${safe.replace(/"/g, '""')}"` : safe;
  }).join(',');
  return '\uFEFF' + [headers, ...rows].map(encodeRow).join('\r\n') + '\r\n';
}

export function parseCsv(raw) {
  const text = String(raw || '').replace(/^\uFEFF/, '');
  if (!text.trim()) throw Error('CSV file is empty.');
  const rows = [];
  let row = [], cell = '', inQuotes = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (inQuotes) {
      if (c === '"') {
        if (text[i + 1] === '"') { cell += '"'; i++; }
        else inQuotes = false;
      } else cell += c;
    } else if (c === '"') {
      if (cell.length) throw Error('Malformed quote in CSV.');
      inQuotes = true;
    } else if (c === ',') {
      row.push(cell); cell = '';
    } else if (c === '\r' || c === '\n') {
      if (c === '\r' && text[i + 1] === '\n') i++;
      row.push(cell); cell = '';
      if (row.some(v => v.trim())) rows.push(row);
      row = [];
    } else cell += c;
  }
  if (inQuotes) throw Error('Unterminated quote in CSV.');
  if (cell.length || row.length) {
    row.push(cell);
    if (row.some(v => v.trim())) rows.push(row);
  }
  if (!rows.length) throw Error('CSV file contains no header row.');
  const headers = rows[0].map(h => h.trim());
  const data = rows.slice(1).map(r => headers.map((_, idx) => r[idx] ?? ''));
  return { headers, rows: data };
}

export function previewCsvMembers(table, state, mapping) {
  const seenPhones = new Set(state.members.map(m => (m.phone || m.contact || '').replace(/\D/g, '')).filter(Boolean));
  const results = [];
  for (let i = 0; i < table.rows.length; i++) {
    const row = table.rows[i];
    const name = (row[mapping.name] ?? '').trim().replace(/\s+/g, ' ');
    const phoneRaw = (row[mapping.phone] ?? '').trim();
    const cleanPhone = phoneRaw.replace(/[()\s-]/g, '').replace(/^\+91(?=\d{10}$)/, '');
    const trainerName = mapping.trainer >= 0 ? (row[mapping.trainer] ?? '').trim() : '';
    const contact = mapping.contact >= 0 ? (row[mapping.contact] ?? '').trim() : '';
    if (!name || name.length > 60) {
      results.push({ row: i + 2, status: 'Error', summary: name || '(empty)', message: 'Member name is required (1–60 chars).' });
    } else if (!/^\d{10}$/.test(cleanPhone) && !/^\+[1-9]\d{6,14}$/.test(cleanPhone)) {
      results.push({ row: i + 2, status: 'Error', summary: name, message: 'Enter a 10-digit or +country phone number.' });
    } else if (seenPhones.has(cleanPhone)) {
      results.push({ row: i + 2, status: 'Duplicate', summary: `${name} · ${cleanPhone}`, message: 'Phone already exists in workspace or batch.' });
    } else {
      const coach = trainerName ? state.trainers.find(t => t.name.toLowerCase() === trainerName.toLowerCase()) : null;
      if (trainerName && !coach) {
        results.push({ row: i + 2, status: 'Error', summary: name, message: `Trainer not found: ${trainerName}` });
      } else {
        seenPhones.add(cleanPhone);
        results.push({
          row: i + 2, status: 'Ready', summary: `${name} · ${cleanPhone}`, message: 'Valid new member',
          record: { id: crypto.randomUUID(), name, phone: cleanPhone, contact, trainer: coach?.id ?? '' }
        });
      }
    }
  }
  return results;
}

export function businessReport(state, from, through, refToday) {
  const due = subscription => paymentBalance(subscription, state.payments) > 0;
  const filteredPayments = state.payments
    .filter(p => (!from || p.date >= from) && (!through || p.date <= through))
    .sort((a, b) => b.date.localeCompare(a.date));
  const collected = totalsByCurrency(filteredPayments);
  const methodBreakdown = methods.map(m => {
    const slice = filteredPayments.filter(p => p.method === m);
    return {
      method: m, count: slice.length,
      share: filteredPayments.length ? (100 * slice.length / filteredPayments.length).toFixed(1) + '%' : '0.0%',
      totals: totalsByCurrency(slice)
    };
  });
  const planBreakdown = state.plans.map(plan => {
    const starts = state.subscriptions.filter(s => s.plan === plan.id && (!from || s.start >= from) && (!through || s.start <= through)).length;
    const activeSubs = state.subscriptions.filter(s => s.plan === plan.id && ['Active', 'Expiring'].includes(status(s, refToday))).length;
    const unpaid = state.subscriptions.filter(s => s.plan === plan.id && due(s)).length;
    const planPayments = filteredPayments.filter(p => state.subscriptions.find(s => s.id === p.subscription)?.plan === plan.id);
    return { plan, starts, activeSubs, unpaid, collected: totalsByCurrency(planPayments) };
  });
  const openUnpaid = state.subscriptions.filter(s => due(s) && state.members.some(m => m.id === s.member));
  const renewals = state.members.map(m => displaySubscription(state,m.id,refToday))
    .filter(s => s && (['Expiring', 'Expired'].includes(status(s, refToday)) || due(s)))
    .sort((a, b) => a.end.localeCompare(b.end));
  return {
    filteredPayments, collected, methodBreakdown, planBreakdown, renewals,
    unpaidCount: openUnpaid.length,
    unpaidTotals: totalsByCurrency(openUnpaid.map(s => ({amount:paymentBalance(s, state.payments),currency:s.currency})))
  };
}
