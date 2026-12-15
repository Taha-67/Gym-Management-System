import { table, number, badge, actionColumn } from './tables.js';
import { createOperations } from './operations.js';
import { icon } from './glyphs.js';
import {
  CURRENCIES, LOCALES, DATE_STYLES, TIMEZONES, DEFAULT_SETTINGS, DEMO_FIXTURE_VERSION,
  today, offset, expiry, dateText, money, totalsByCurrency, moneyTotals, nextReceiptCode,
  methods, statuses, status, currentMemberStatus, displaySubscription, makeDemo, loadWorkspace, persist, report,
  serializeCsv, parseCsv, previewCsvMembers, businessReport, paymentBalance
} from './workspace.js';

const $ = selector => document.querySelector(selector);
const screen = $('#screen');
const dialog = $('#dialog');
const body = $('#dialog-body');
const links = ['Dashboard', 'Members', 'Trainers', 'Memberships', 'Payments', 'Plans', 'Reports', 'Operations'];
const navGlyphs = ['DASHBOARD', 'MEMBERS', 'TRAINERS', 'PLANS', 'PAYMENTS', 'LAYERS', 'CHART', 'SETTINGS'];
let state = loadWorkspace();
let route = { view: 'Dashboard', filter: '' };
let back = [], forward = [], period = '6';
let reportState = { preset: '6', from: '', through: today(state.settings.timezone), tab: 'revenue' };

const esc = value => String(value ?? '').replace(/[&<>"']/g, ch => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
})[ch]);
const byId = (collection, id, workspace = state) => workspace[collection].find(record => record.id === id);
const name = id => byId('members', id)?.name ?? 'Archived member';
const plan = id => byId('plans', id)?.name ?? 'Archived plan';
const balance = subscription => paymentBalance(subscription, state.payments);
const paymentStatus = subscription => balance(subscription) === 0 ? 'Paid'
  : balance(subscription) < Number(subscription.fee) ? 'Part paid' : 'Unpaid';
const activeToday = () => today(state.settings?.timezone);
const shortDate = date => {
  if (date === activeToday()) return 'Today';
  if (date === offset(activeToday(), -1)) return 'Yesterday';
  const formatted = dateText(date, state.settings);
  return formatted.split(/[ ,]/).filter(Boolean).slice(0, 2).join(' ');
};
const btn = (label, action, id = '', classes = '') => '<button type="button" class="' + classes +
  '" data-action="' + action + '" data-id="' + esc(id) + '">' + (classes.includes('view-link') ? '' : ['export-report-csv','download-receipt'].includes(action) ? icon('EXPORT') : action === 'print-report' ? icon(label === 'Print' ? 'PLANS' : 'PAYMENTS') : action === 'apply-report' ? icon('CHECK') : ['allocate','trainer-allocate'].includes(action) ? icon('ALLOCATION') : classes.includes('calendar-action') ? icon('PLANS') : ['new-member', 'new-trainer', 'new-subscription', 'new-plan'].includes(action) ? icon('PLUS') : action === 'pick-payment' ? icon('PLUS') : '') + esc(label) + (classes.includes('view-link') ? icon('ARROW') : '') + '</button>';
const options = (items, value) => items.map(([key, label]) => '<option value="' + esc(key) + '"' +
  (String(key) === String(value) ? ' selected' : '') + '>' + esc(label) + '</option>').join('');
const select = (field, title, items, value, placeholder = '') => {
  const id = 'dialog-field-' + field;
  return '<div class="field"><label for="' + id + '">' + title + '</label><select id="' + id + '" name="' + field + '"' +
    (placeholder ? ' required><option value="" disabled' + (value ? '' : ' selected') + '>' + placeholder + '</option>' : '>') +
    options(items, value) + '</select></div>';
};
const input = (field, title, value = '', type = 'text', attrs = '') => '<label>' + title + '<input name="' + field +
  '" type="' + type + '" value="' + esc(value) + '" ' + attrs + '></label>';
const hero = (title, description, actions) => '<div class="hero-layout"><header class="banner"><div class="banner-copy"><h1>' + esc(title) +
  '</h1><p>' + description.split('\n').map(esc).join('<br>') + '</p></div></header><div class="banner-actions">' + actions + '</div></div>';
const show = (title, html) => {
  $('#dialog-title').textContent = title;
  body.innerHTML = html;
  if (!dialog.open) dialog.showModal();
  (body.querySelector('input, select, button') ?? $('#close')).focus();
};

function downloadFile(filename, mime, content) {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

function navigate(view, filter = '') {
  if (route.view === view && route.filter === filter) return;
  back.push(route);
  forward = [];
  route = { view, filter };
  render();
  screen.focus();
}

function travel(from, to) {
  if (!from.length) return;
  to.push(route);
  route = from.pop();
  render();
  screen.focus();
}

function change(message, view, id, operation) {
  const draft = structuredClone(state);
  operation(draft);
  draft.activity.unshift({ message, date: activeToday(), view, id });
  persist(draft);
  state = draft;
  dialog.close();
  render();
  screen.focus();
  $('#announcement').textContent = message;
}

function form(title, fields, submit, operation, description = '') {
  show(title, (description ? '<p class="form-description">' + esc(description) + '</p>' : '') + '<form><div class="fields">' + fields + '</div><p role="alert" hidden></p><footer>' +
    btn('Cancel', 'close') + '<button class="primary" type="submit">' + submit + '</button></footer></form>');
  body.querySelector('form').addEventListener('submit', event => {
    event.preventDefault();
    try { operation(new FormData(event.currentTarget)); }
    catch (error) {
      const message = body.querySelector('[role=alert]');
      message.hidden = false;
      message.textContent = error instanceof DOMException ? 'Browser storage is unavailable. Allow local storage and try again.' : error.message;
    }
  });
}

const panel = (title, content) => '<section class="panel"><h2>' + title + '</h2>' + content + '</section>';
const reportPeriods = [['30d','Last 30 days'],['month','This month'],['3','Last 3 months'],['6','Last 6 months'],['ytd','Year to date'],['all','All history'],['custom','Custom range']];
const heading = (title, glyph) => '<h2>' + icon(glyph) + title + '</h2>';
const metric = (title, value, note) => panel(title, '<p class="metric">' + value + '</p><small>' + note + '</small>');
const assigned = id => state.members.filter(m => m.trainer === id).length;
const activityRow = (item, index) => '<button class="activity-row" data-action="activity-record" data-id="' + index + '"><span class="activity-icon">' + icon(({Payments:'PAYMENTS',Memberships:'PLANS',Trainers:'TRAINERS',Members:'MEMBERS'})[item.view] || 'ACTIVITY') + '</span><span class="activity-description">' + esc(item.message) + '</span><time datetime="' + item.date + '">' + shortDate(item.date) + '</time></button>';

function dashboard() {
  const date = activeToday();
  const s = state.settings;
  const statusTone = kind => ({ Active: 'active', Expiring: 'expiring', Expired: 'expired', Upcoming: 'upcoming', 'No membership': 'none' })[kind] || 'none';
  const statusesHtml = statuses.map(kind => {
    const count = state.members.filter(m => currentMemberStatus(state, m.id, date) === kind).length;
    const share = state.members.length ? Math.round(count / state.members.length * 100) : 0;
    return '<button data-action="filter-members" data-id="' + kind + '"><span class="status-dot dot-' + statusTone(kind) + '" aria-hidden="true"></span><span class="status-name">' + kind + '</span><span class="status-count">' + count + '</span><span class="status-pct">' + share + '%</span></button>';
  }).join('');
  const groups = report(state.payments, period, date);
  const periodTotals = new Map();
  groups.forEach(g => g.totalsByCurrency.forEach((v, k) => periodTotals.set(k, (periodTotals.get(k) || 0) + v)));
  const highest = Math.max(1, ...groups.map(m => m.total));
  const step = 10 ** Math.floor(Math.log10(highest));
  const ceiling = Math.ceil(highest / step) * step;
  const compactBar = n => n === 0 ? '0' : n >= 100000 ? (n / 100000).toFixed(1).replace(/\.0$/, '') + 'L' : n >= 1000 ? (n / 1000).toFixed(1).replace(/\.0$/, '') + 'k' : String(Math.round(n));
  const chart = groups.map((group, index) => {
    const label = new Intl.DateTimeFormat(s.locale || 'en-IN', { month: 'short', timeZone: 'UTC' }).format(new Date(group.month + '-01T00:00:00Z'));
    return '<button type="button" data-action="month" data-id="' + group.month + '" aria-label="' + label + ' ' + group.month.slice(0, 4) + ', ' + moneyTotals(group.totalsByCurrency, s) + ', ' +
      group.records.length + ' payments"' + (index === groups.length - 1 ? ' class="current-month"' : '') + '><span class="bar-track"><span class="bar' + (group.total === 0 ? ' zero' : '') + '" data-val="' + compactBar(group.total) + '" style="--bar-height:' + group.total / ceiling * 100 + '%"></span></span><span class="month-label">' + label + '</span></button>';
  }).join('');
  const currentTerms = state.members.map(member => displaySubscription(state, member.id, date)).filter(Boolean);
  const queue = currentTerms.filter(sub => status(sub, date) === 'Expiring').sort((a, b) => a.end.localeCompare(b.end));
  const later = currentTerms.filter(sub => sub.end > offset(date, 7)).sort((a, b) => a.end.localeCompare(b.end))[0];
  const queueRows = queue.slice(0, 5).map(sub => {
    const settled = balance(sub) === 0;
    const remaining = Math.round((Date.parse(sub.end) - Date.parse(date)) / 86400000);
    return '<div class="renewal-row"><div class="queue-person">' + memberIdentity(name(sub.member)) + '<small>' + esc(plan(sub.plan)) + ' · ' + shortDate(sub.end) + '</small></div>' +
      (settled ? '<span class="paid" title="Fee recorded">Paid</span>' : btn('Pay', 'pay', sub.id, 'pay')) +
      '<span class="days">' + (remaining === 0 ? 'Today' : remaining + ' ' + (remaining === 1 ? 'day' : 'days')) + '</span>' + btn('Renew', 'renew', sub.id) + '</div>';
  }).join('');
  const unpaid = state.subscriptions.filter(sub => balance(sub) > 0).length;
  const allTimeTotals = totalsByCurrency(state.payments);
  const matchesAllTime = allTimeTotals.size === periodTotals.size
    && [...allTimeTotals.entries()].every(([cur, val]) => Math.abs((periodTotals.get(cur) || 0) - val) < 0.005);
  const periodNote = period === 'all' ? ''
    : '<div class="revenue-period"><small>Selected period</small><strong class="amount">' +
      (matchesAllTime ? 'Matches all-time' : moneyTotals(periodTotals, s)) + '</strong></div>';
  return hero('Gym overview', 'Your gym at a glance.',
    btn(new Intl.DateTimeFormat(s.locale || 'en', {weekday:'short',timeZone:'UTC'}).format(new Date(date + 'T00:00:00Z')) + ', ' + dateText(date,s), 'calendar', '', 'calendar-action') +
    '<select id="quick" aria-label="Quick actions"><option value="">Quick actions</option><option value="new-member">Register member</option><option value="new-subscription">Add subscription</option><option value="pick-payment">Record fee</option><option value="import-csv">Import CSV</option></select>') +
    '<div class="dashboard-grid"><div class="dashboard-main"><div class="summary-row">' + metric(icon('MEMBERS') + 'Members', state.members.length, state.members.filter(m => m.trainer).length + ' with a trainer') +
    metric(icon('TRAINERS') + 'Trainers', state.trainers.length, state.trainers.filter(t => assigned(t.id)).length + ' with assignments') +
    '<section class="panel membership-card"><div class="membership-total">' + heading('Memberships', 'LAYERS') + '<p class="metric">' + state.subscriptions.length + '</p><small>Subscriptions</small></div>' +
    '<div class="membership-statuses"><p class="status-heading">Member status</p><div class="statuses">' + statusesHtml + '</div></div></section>' +
    '</div><section class="panel"><div class="panel-head revenue-head"><div>' + heading('Revenue overview', 'CHART') + '' +
    '<p class="metric">' + moneyTotals(allTimeTotals, s) + ' <small>All-time revenue</small></p></div>' +
    '<div class="revenue-controls">' + periodNote + '<select id="period" aria-label="Revenue period">' +
    options([['3', 'Last 3 months'], ['6', 'Last 6 months'], ['12', 'Last 12 months'], ['all', 'All history']], period) + '</select>' +
    '<button type="button" data-action="expand-revenue" aria-label="Expand revenue overview">' + icon('ARROW_UP_RIGHT') + '</button></div></div>' +
    '<div class="chart"><div class="axis" aria-hidden="true">' + Array.from({length:6}, (_, i) => '<span>' + compactBar(ceiling * (5 - i) / 5) + '</span>').join('') + '</div><div class="plot">' + chart + '</div></div></section></div>' +
    '<section class="panel queue"><div class="panel-head">' + heading('Renewal queue', 'PLANS') + '<span title="All unpaid subscriptions in this workspace">' + btn('Unpaid (' + unpaid + ')', 'filter-subscriptions', 'Unpaid') + '</span>' +
    btn('View all (' + queue.length + ')', 'filter-subscriptions', 'Expiring', 'view-link') + '</div>' + queueRows +
    (queue.length < 5 ? '<p class="muted">Renewal outlook · ' + (later ? 'Next after the queue ' + dateText(later.end, s) : 'No later expirations scheduled') + '</p>' : '') +
    '<div class="renewal-foot"><span>' + icon('CLOCK') + ' ' + queue.length + ' renewals pending</span><span>Next due: ' + (queue.length ? shortDate(queue[0].end) : '—') + '</span></div></section></div>' +
    '<section class="panel activity"><div class="panel-head">' + heading('Recent activity', 'ACTIVITY') + '' + btn('View all', 'activity', '', 'view-link') + '</div>' +
    state.activity.slice(0, 4).map(activityRow).join('') + '</section>';
}

function memberIdentity(memberName) {
  const words = memberName.trim().split(/\s+/);
  const initials = words[0][0] + (words.length > 1 ? words.at(-1)[0] : '');
  return '<span class="record-identity"><span class="record-avatar" aria-hidden="true">' + esc(initials) +
    '</span><span>' + esc(memberName) + '</span></span>';
}

function trainerLoad(trainer) {
  const used = assigned(trainer.id);
  const scaled = Math.min(1, used / trainer.capacity) * 5;
  const bars = Array.from({ length: 5 }, (_, index) => {
    const part = scaled - index;
    const tone = part >= .85 ? 'filled' : part > .15 ? 'partial' : 'empty';
    return '<span class="' + tone + '"></span>';
  }).join('');
  return '<span class="record-load"><span class="load-meter" aria-hidden="true">' + bars + '</span>' +
    '<span class="load-ratio"><span>' + used + '</span> / <span>' + trainer.capacity + '</span></span></span>';
}

const termName = months => ({1:'Monthly',3:'Quarterly',6:'Half-yearly',12:'Annual'})[months] || months + ' months';
const chip = label => '<span class="record-chip ' + label.toLowerCase().replaceAll(' ', '-') + '">' + esc(label) + '</span>';
const sections = view => '<div class="segments" aria-label="Membership views">' +
  [['Memberships','Subscriptions'],['Plans','Plans']].map(([key,label]) => btn(label, 'navigate', key, view === key ? 'selected' : '')).join('') + '</div>';
const byName = key => (a,b) => a[key].localeCompare(b[key]);
const directory = (label, filters, columns, list, row, footer = '') =>
  '<section class="panel directory"><div class="tools record-tools"><label class="record-search">' + icon('SEARCH') +
  '<input type="search" id="record-search" aria-label="Search ' + label + '" placeholder="Search ' + label + '"></label>' +
  (filters ? '<select id="filter" aria-label="' + filters.label + '">' + options(filters.options, route.filter) + '</select>' : '') +
  '</div>' + table(columns, list.map(row)) +
  '<footer class="record-foot"><span><span data-record-count>' + list.length + '</span> ' + label +
  '</span><span>' + footer + '</span></footer></section>';

function records() {
  const s = state.settings;
  const refDate = activeToday();
  const filter = (label, all, values) => ({label, options:[['',all],...values.map(value => [value,value])]});
  switch (route.view) {
    case 'Members': {
      const list = state.members.filter(m => !route.filter || currentMemberStatus(state, m.id, refDate) === route.filter).sort(byName('name'));
      const current = state.members.filter(m => ['Active','Expiring'].includes(currentMemberStatus(state,m.id,refDate))).length;
      return hero('Members', state.members.length + ' registered members\n' + current + ' current memberships', btn('New member','new-member')) +
        directory('members', filter('Member status filter','All statuses',statuses),
          ['Member','Member ID','Phone','Plan','Trainer',badge('Status'),actionColumn('Actions')], list, m => {
            const relevant = displaySubscription(state,m.id,refDate);
            return [memberIdentity(m.name),esc(m.id.startsWith('M') ? m.id : 'MBR-' + m.id.slice(0,8).toUpperCase()),esc(m.phone || '—'),
              relevant ? esc(plan(relevant.plan)) : '—',esc(byId('trainers',m.trainer)?.name ?? 'Unassigned'),chip(currentMemberStatus(state,m.id,refDate)),
              btn('Details','member-details',m.id) + btn('Edit','edit-member',m.id) + btn('Allocate','allocate',m.id)];
          }, 'Enter to open · Shift+F10 for actions');
    }
    case 'Trainers': {
      const availability = t => assigned(t.id) < t.capacity ? 'Available' : 'At capacity';
      const list = state.trainers.filter(t => !route.filter || availability(t) === route.filter).sort(byName('name'));
      return hero('Trainers','Manage trainer capacity\nand see who is assigned to each coach.',btn('New trainer','new-trainer')) +
        directory('trainers',filter('Trainer availability','All trainers',['Available','At capacity']),
          ['Trainer','Specialty','Phone',number('Load'),badge('Availability'),actionColumn('Actions')],list,t =>
            [esc(t.name),esc(t.specialty),esc(t.phone || '—'),trainerLoad(t),chip(availability(t)),
              btn('Roster','roster',t.id) + btn('Edit','edit-trainer',t.id) + btn('Allocate','trainer-allocate',t.id)],
          state.trainers.reduce((n,t) => n + assigned(t.id),0) + ' of ' + state.trainers.reduce((n,t) => n + t.capacity,0) + ' spots allocated');
    }
    case 'Memberships': {
      const values = ['Active','Expiring','Expired','Upcoming','Unpaid'];
      const list = state.subscriptions.filter(sub => !route.filter || (route.filter === 'Unpaid' ? balance(sub) > 0 : status(sub,refDate) === route.filter))
        .sort((a,b) => b.start.localeCompare(a.start));
      return hero('Memberships','Start or renew a subscription\nand review its payment status.',btn('New subscription','new-subscription')) +
        sections('Memberships') +
        directory('subscriptions',filter('Subscription status filter','All statuses',values),
          ['Member','Plan','Term','Start','Expiry',badge('Status'),number('Fee'),badge('Payment'),actionColumn('Actions')],list,sub =>
            [esc(name(sub.member)),esc(plan(sub.plan)),termName(byId('plans',sub.plan)?.months),dateText(sub.start,s,'compact'),dateText(sub.end,s,'compact'),
              chip(status(sub,refDate)),money(sub.fee,sub.currency,s),chip(paymentStatus(sub)),
              btn('Details','subscription',sub.id) + btn('Renew','renew',sub.id) + (balance(sub) > 0 ? btn('Record payment','pay',sub.id) : '')],
          'Expiry alert window: 7 days');
    }
    case 'Payments': {
      const list = state.payments.filter(p => !route.filter || p.method === route.filter).sort((a,b) => b.date.localeCompare(a.date));
      return hero('Payments','Review recorded fees,\npayment methods and receipts.',btn('Record payment','pick-payment')) +
        directory('payments',filter('Payment method filter','All methods',methods),
          paymentColumns,list,paymentRow,'All-time collected ' + moneyTotals(totalsByCurrency(state.payments),s));
    }
    case 'Plans': {
      const list = state.plans.filter(p => !route.filter || p.offered === (route.filter === 'Offered')).sort(byName('name'));
      return hero('Plans','Set the fee and duration\nfor plans available to members.',btn('New plan','new-plan')) + sections('Plans') +
        directory('plans',filter('Plan offer filter','All plans',['Offered','Retired']),
          ['Plan','Term',number('Fee'),badge('Offer'),actionColumn('Actions')],list,p =>
            [esc(p.name),termName(p.months),money(p.fee,p.currency || s.currency,s),chip(p.offered ? 'Offered' : 'Retired'),btn('Edit plan','edit-plan',p.id)]);
    }
    case 'Reports': return reportsView();
    case 'Operations': return hero('Operations', 'Attendance, schedules and staff access', '') +
      '<section id="operations-content" aria-label="Operations workspace"></section>';
  }
}

const paymentColumns = ['Receipt','Member','Plan','Paid on','Method',number('Amount'),actionColumn('Actions')];
const paymentRow = p => {
  const sub = byId('subscriptions',p.subscription);
  return [esc(p.receiptCode || p.id),esc(name(sub?.member)),esc(plan(sub?.plan)),dateText(p.date,state.settings),
    esc(p.method),money(p.amount,p.currency,state.settings),btn('Details','receipt',p.id) + btn('Save receipt','download-receipt',p.id)];
};
const paymentTable = payments => table(paymentColumns,[...payments].sort((a,b) => b.date.localeCompare(a.date)).map(paymentRow));

function mountDirectory() {
  const directory = screen.querySelector('.directory');
  if (!directory) return;
  const heading = directory.querySelector('thead th:last-child');
  const rows = [...directory.querySelectorAll('tbody tr')].filter(row => row.cells.length > 1);
  const toolbar = document.createElement('div');
  toolbar.className = 'record-actions';
  toolbar.setAttribute('role','group');
  toolbar.setAttribute('aria-label','Selected record actions');
  directory.querySelector('.record-tools').append(toolbar);
  heading.hidden = true;
  const sortColumn = ({Memberships:3,Payments:3})[route.view] ?? 0;
  directory.querySelectorAll('thead th')[sortColumn].setAttribute('aria-sort', sortColumn ? 'descending' : 'ascending');
  const search = directory.querySelector('#record-search');
  function selectRow(row) {
    for (const item of rows) item.classList.toggle('selected-record',item === row);
    toolbar.replaceChildren();
    if (row) toolbar.append(...[...row.lastElementChild.children].map(button => button.cloneNode(true)));
    else {
      const actions = new Map(rows.flatMap(item => [...item.lastElementChild.children]).map(button => [button.dataset.action,button]));
      for (const button of actions.values()) {
        const inactive = button.cloneNode(true);
        inactive.disabled = true;
        toolbar.append(inactive);
      }
    }
  }
  for (const row of rows) {
    row.lastElementChild.hidden = true;
    row.tabIndex = 0;
    row.addEventListener('dblclick',() => row.lastElementChild.querySelector('button')?.click());
    row.addEventListener('click',() => selectRow(row));
    row.addEventListener('keydown',event => {
      if (!['Enter',' '].includes(event.key) && !(event.shiftKey && event.key === 'F10')) return;
      event.preventDefault();
      if (event.key === 'Enter') row.lastElementChild.querySelector('button')?.click();
      else {
        selectRow(row);
        toolbar.querySelector('button')?.focus();
      }
    });
  }
  if (!rows.length) directory.querySelector('tbody td').colSpan--;
  search.addEventListener('input',() => {
    const query = search.value.trim().toLocaleLowerCase();
    for (const row of rows) row.hidden = ![...row.cells].slice(0,-1).some(cell => cell.textContent.toLocaleLowerCase().includes(query));
    directory.querySelector('[data-record-count]').textContent = rows.filter(row => !row.hidden).length;
    selectRow(null);
  });
  selectRow(null);
}

function presetDates(preset) {
  const d = activeToday();
  if (preset === '30d') return [offset(d, -29), d];
  if (preset === 'month') return [d.slice(0, 7) + '-01', d];
  if (preset === '3' || preset === '6') {
    const month = new Date(d.slice(0,7) + '-01T00:00:00Z');
    month.setUTCMonth(month.getUTCMonth() - Number(preset) + 1);
    return [month.toISOString().slice(0,10), d];
  }
  if (preset === 'ytd') return [d.slice(0, 4) + '-01-01', d];
  return ['', d];
}

function reportsView() {
  const s = state.settings;
  const refDate = activeToday();
  if (!reportState.through) reportState.through = refDate;
  if (reportState.preset !== 'custom') {
    const [f, t] = presetDates(reportState.preset);
    reportState.from = f;
    reportState.through = t;
  }
  const rep = businessReport(state, reportState.from, reportState.through, refDate);
  const average = new Map([...rep.collected].map(([code, total]) => [code, total / rep.filteredPayments.filter(p => (p.currency || 'INR') === code).length]));
  const memberStatuses = state.members.map(m => currentMemberStatus(state,m.id,refDate));
  const kpiHtml = '<div class="report-kpis">' +
    panel('Collected in range', '<p class="metric">' + moneyTotals(rep.collected, s) + '</p><small>' + rep.filteredPayments.length + ' payments · Avg ' + (average.size ? moneyTotals(average,s) : '—') + '</small>') +
    panel('Current active members', '<p class="metric">' + state.members.filter(m => ['Active', 'Expiring'].includes(currentMemberStatus(state, m.id, refDate))).length + ' / ' + state.members.length + '</p><small>As of ' + dateText(refDate,s) + ': ' + memberStatuses.filter(kind => kind === 'Expiring').length +
      ' expiring · ' + memberStatuses.filter(kind => kind === 'Expired').length + ' expired</small>') +
    panel('Current unpaid exposure', '<p class="metric">' + moneyTotals(rep.unpaidTotals,s) + '</p><small>All open unpaid: ' + rep.unpaidCount + ' · ' + rep.renewals.length + ' in renewal queue</small>') +
    '</div>';

  let detailHtml = '';
  if (reportState.tab === 'revenue') {
    detailHtml = panel('Collections by payment method (in selected range)', table(['Payment method', number('Payments'), number('Count share'), number('Collected in range')],
      rep.methodBreakdown.map(r => [esc(r.method), String(r.count), esc(r.share), moneyTotals(r.totals, s)])));
  } else if (reportState.tab === 'plans') {
    detailHtml = panel('Plan performance (range vs current)', table(['Plan', 'Term', number('Listed fee'), number('Started in range'), number('Active now'), number('Unpaid now'), number('Collected in range')],
      rep.planBreakdown.map(r => [esc(r.plan.name), termName(r.plan.months), money(r.plan.fee, r.plan.currency, s), String(r.starts), String(r.activeSubs), String(r.unpaid), moneyTotals(r.collected, s)])));
  } else if (reportState.tab === 'renewals') {
    detailHtml = panel('Current renewal & unpaid pipeline (as of today)', table(['Member', 'Plan', 'End date', badge('Current status'), number('Fee'), badge('Payment')],
      rep.renewals.map(sub => [esc(name(sub.member)), esc(plan(sub.plan)), dateText(sub.end, s), status(sub, refDate), money(sub.fee, sub.currency, s), paymentStatus(sub)])));
  } else {
    detailHtml = panel('Payment & tax ledger', paymentTable(rep.filteredPayments));
  }

  return hero('Reports', 'Revenue, memberships, renewals\nand tax-ready payment ledgers.',
    btn('Export PDF','print-report') + btn('Export CSV','export-report-csv') + btn('Print','print-report')) +
    '<div class="segments report-tabs" aria-label="Report views">' +
    [['revenue','Revenue & collections'],['plans','Memberships & plans'],['renewals','Renewals & unpaid pipeline'],['ledger','Payment & tax ledger']]
      .map(([key,label]) => btn(label,'report-tab',key,reportState.tab === key ? 'selected' : '')).join('') +
    '</div><div class="tools report-tools">' +
    '<label class="inline-date">Period <select id="report-preset" aria-label="Report period">' +
    options(reportPeriods, reportState.preset) + '</select></label>' +
    '<label class="inline-date">From <input id="report-from" type="date" value="' + esc(reportState.from) + '"></label>' +
    '<label class="inline-date">To <input id="report-through" type="date" value="' + esc(reportState.through) + '"></label>' +
    btn('Apply','apply-report') + '<span class="report-period-label">' + reportPeriods.find(([key]) => key === reportState.preset)[1] + '</span></div>' +
    kpiHtml + '<div class="printable-sheet report-detail">' + detailHtml +
    '<div class="record-foot">' + (reportState.tab === 'revenue' ? rep.methodBreakdown.length + ' methods' : '') + '</div></div>';
}

function render() {
  $('#navigation').innerHTML = links.map((view, index) => '<button data-action="navigate" data-id="' + view + '"' +
    (view === route.view ? ' aria-current="page"' : '') + ' aria-label="' + view + '">' + icon(navGlyphs[index]) + '<span class="rail-label">' + view + '</span></button>').join('');
  $('#back').disabled = !back.length;
  $('#forward').disabled = !forward.length;
  const renewalAlert = $('#renewal-alert');
  const d = activeToday();
  renewalAlert.hidden = !state.settings.notifications;
  const due = state.members.filter(member => currentMemberStatus(state, member.id, d) === 'Expiring').length;
  renewalAlert.innerHTML = icon('BELL') + (due ? '<span class="alert-count">' + due + '</span>' : '');
  renewalAlert.setAttribute('aria-label', due + ' due for renewal');
  $('#legacy-demo').hidden = state.fixtureVersion === DEMO_FIXTURE_VERSION;
  screen.dataset.view = route.view;
  screen.innerHTML = route.view === 'Dashboard' ? dashboard() : records();
  mountDirectory();
  if (route.view === 'Operations') operations.mount($('#operations-content'));
  else operations.leave();
}

function memberDetails(id) {
  const member = byId('members',id);
  const current = displaySubscription(state,id,activeToday());
  const trainer = byId('trainers',member.trainer);
  show(member.name, '<dl class="member-details"><dt>Phone</dt><dd>' + esc(member.phone || '—') +
    '</dd><dt>Email</dt><dd>' + esc(member.email || '—') + '</dd><dt>Trainer</dt><dd>' +
    esc(trainer?.name || 'Unassigned') + '</dd><dt>Plan</dt><dd>' + esc(current ? plan(current.plan) : '—') +
    '</dd><dt>Membership status</dt><dd>' + chip(status(current,activeToday())) + '</dd></dl><div class="tools">' +
    btn('Edit','edit-member',id) + btn('Allocate','allocate',id) + '</div>');
}

function memberForm(id) {
  const member = byId('members', id);
  form(member ? 'Edit member' : 'Register member',
    input('name', 'Fictional name', member?.name, 'text', 'required maxlength="60" placeholder="Full name"') +
    input('phone', 'Phone', member?.phone ?? member?.contact, 'tel', 'maxlength="20" placeholder="10-digit number"') +
    input('email', 'Email', member?.email || (member?.contact?.includes('@') ? member.contact : ''), 'email', 'placeholder="name@example.com"'),
    'Save member', data => {
      const memberId = id || crypto.randomUUID();
      const label = data.get('name').trim();
      if (!label) throw Error('Enter a fictional member name.');
      const phone = data.get('phone').trim();
      change((member ? 'Member updated' : 'Member registered') + ' · ' + label, 'Members', memberId, draft => {
        const fields = { name: label, phone, email: data.get('email').trim(), contact: phone };
        if (member) Object.assign(byId('members', memberId, draft), fields);
        else draft.members.push({ id: memberId, ...fields, joinedOn: activeToday(), trainer: '' });
      });
    }, 'Enter a fictional member name, phone number and optional email.');
}

function trainerForm(id) {
  const trainer = byId('trainers', id);
  form(trainer ? 'Edit trainer' : 'Add trainer', input('name', 'Fictional name', trainer?.name, 'text', 'required maxlength="60"') +
    input('specialty', 'Specialty', trainer?.specialty, 'text', 'required maxlength="60"') +
    input('capacity', 'Member capacity', trainer?.capacity ?? 5, 'number', 'required min="1" max="100"'), 'Save trainer', data => {
    const trainerId = id || crypto.randomUUID();
    const capacity = Number(data.get('capacity'));
    if (capacity < assigned(trainerId)) throw Error('Capacity must cover the currently assigned members.');
    const label = data.get('name').trim(), specialty = data.get('specialty').trim();
    if (!label || !specialty) throw Error('Enter a fictional name and specialty.');
    change('Trainer saved · ' + label, 'Trainers', trainerId, draft => {
      if (trainer) Object.assign(byId('trainers', trainerId, draft), { name: label, specialty, capacity });
      else draft.trainers.push({ id: trainerId, name: label, specialty, phone: '9900000999', capacity });
    });
  });
}

function allocate(id) {
  const member = byId('members', id);
  form('Allocate trainer · ' + member.name, select('trainer', 'Trainer', [['', 'Unassigned'], ...state.trainers.map(t =>
    [t.id, t.name + ' · ' + assigned(t.id) + ' / ' + t.capacity])], member.trainer), 'Save allocation', data => {
    const trainer = byId('trainers', data.get('trainer'));
    if (trainer && trainer.id !== member.trainer && assigned(trainer.id) >= trainer.capacity) throw Error('That trainer is at capacity.');
    change('Trainer allocation updated · ' + member.name, 'Members', id, draft => {
      byId('members', id, draft).trainer = trainer?.id ?? '';
    });
  });
}

function trainerAllocate(id) {
  const trainer = byId('trainers',id);
  const candidates = state.members.filter(member => member.trainer !== id).map(member => [member.id,member.name]);
  form('Allocate member · ' + trainer.name, select('member','Member',candidates,'','Choose a member'),
    'Save allocation', data => {
      const member = byId('members',data.get('member'));
      if (!member) throw Error('Choose a member.');
      if (assigned(id) >= trainer.capacity) throw Error('That trainer is at capacity.');
      change('Trainer allocation updated · ' + member.name,'Members',member.id,draft => {
        byId('members',member.id,draft).trainer = id;
      });
    });
}

function planForm(id) {
  const current = byId('plans', id);
  const cur = current?.currency || state.settings.currency || 'INR';
  const decimals = CURRENCIES[cur]?.decimals ?? 2;
  form(current ? 'Edit plan' : 'Add plan', input('name', 'Plan name', current?.name, 'text', 'required maxlength="60"') +
    input('months', 'Term in months', current?.months ?? 1, 'number', 'required min="1" max="24"') +
    input('fee', 'Fee in ' + cur, current?.fee ?? 1500, 'number', 'required min="1" max="1000000" step="' + (decimals === 0 ? '1' : '.01') + '"') +
    '<label><input type="checkbox" name="offered" ' + (!current || current.offered ? 'checked' : '') + '> Offer this plan</label>', 'Save plan', data => {
    const planId = id || crypto.randomUUID();
    const fields = { name: data.get('name').trim(), months: Number(data.get('months')), fee: Number(data.get('fee')), currency: cur, offered: data.has('offered') };
    if (!fields.name) throw Error('Enter a plan name.');
    change('Plan saved · ' + fields.name, 'Plans', planId, draft => {
      if (current) Object.assign(byId('plans', planId, draft), fields);
      else draft.plans.push({ id: planId, ...fields });
    });
  });
}

function subscriptionForm(old) {
  const offered = state.plans.filter(p => p.offered);
  if (!offered.length || !state.members.length) {
    show('Add subscription', '<p>An offered plan and a member are required.</p>');
    return;
  }
  const d = activeToday();
  const last = old && state.subscriptions.filter(sub => sub.member === old.member).sort((a, b) => b.end.localeCompare(a.end))[0];
  const start = last && last.end >= d ? offset(last.end, 1) : d;
  form(old ? 'Renew · ' + name(old.member) : 'Add subscription',
    (old ? '' : select('member', 'Member', state.members.map(m => [m.id, m.name]), '', 'Choose a member')) +
    select('plan', 'Plan', offered.map(p => [p.id, p.name + ' · ' + money(p.fee, p.currency || state.settings.currency, state.settings)]), offered.find(p => p.id === old?.plan)?.id, 'Choose a plan') +
    input('start', 'Start date', start, 'date', 'required'), 'Save subscription', data => {
    const member = old?.member ?? data.get('member');
    const selected = byId('plans', data.get('plan'));
    const begins = data.get('start'), end = expiry(begins, selected.months);
    if (state.subscriptions.some(sub => sub.member === member && sub.start <= end && sub.end >= begins)) throw Error('This term overlaps an existing subscription.');
    if (old && begins < start) throw Error('Select a date on or after the next available start.');
    const id = crypto.randomUUID();
    change((old ? 'Subscription renewed' : 'Subscription added') + ' · ' + name(member), 'Memberships', id, draft => {
      draft.subscriptions.push({ id, member, plan: selected.id, start: begins, end, fee: selected.fee, currency: selected.currency || state.settings.currency });
    });
  });
}

function recordPayment(id) {
  const unpaid = state.subscriptions.filter(sub => balance(sub) > 0);
  if (!unpaid.length) { show('Record fee', '<p>All subscription fees have been recorded.</p>'); return; }
  const d = activeToday();
  form('Record fee', select('subscription', 'Subscription', unpaid.map(sub => [sub.id, name(sub.member) + ' · ' + plan(sub.plan) + ' · ' + dateText(sub.start, state.settings) + ' · ' + money(balance(sub), sub.currency, state.settings) + ' due']), unpaid.find(sub => sub.id === id)?.id, 'Choose a subscription') +
    input('date', 'Payment date', d, 'date', 'required max="' + d + '"') +
    select('method', 'Payment method', methods.map(m => [m, m]), state.settings.method) +
    input('amount', 'Amount received', '', 'text', 'inputmode="decimal" placeholder="Full balance if blank"'), 'Save payment', data => {
    const subscription = byId('subscriptions', data.get('subscription'));
    const due = balance(subscription);
    const currency = subscription.currency || state.settings.currency;
    const digits = CURRENCIES[currency]?.decimals ?? 2;
    const raw = data.get('amount').trim();
    const decimal = new Intl.NumberFormat(state.settings.locale).formatToParts(1.1)
      .find(part => part.type === 'decimal')?.value ?? '.';
    const text = decimal === '.' ? raw : raw.replace(decimal, '.');
    const parts = text.split('.');
    if (raw && (!/^[0-9]+(?:\.[0-9]+)?$/.test(text) || (parts[1]?.length ?? 0) > digits)) {
      throw Error('Enter a valid amount in ' + currency + '.');
    }
    const amount = raw ? Number(text) : due;
    if (!(amount > 0 && amount <= due)) throw Error('Enter an amount up to the balance due.');
    const paidOn = data.get('date');
    const member = byId('members', subscription.member);
    if (!member || paidOn > d || (member.joinedOn && paidOn < member.joinedOn)) {
      throw Error('Choose a payment date between the joining date and today.');
    }
    const receiptCode = nextReceiptCode(state.payments, state.settings, paidOn);
    const record = {
      id: crypto.randomUUID(), receiptCode, subscription: subscription.id,
      amount, currency,
      date: paidOn, method: data.get('method')
    };
    change('Payment recorded · ' + name(subscription.member), 'Payments', record.id, draft => draft.payments.push(record));
  });
}

function previewReceipt(record) {
  const term = byId('subscriptions', record.subscription);
  const s = state.settings;
  const rNo = record.receiptCode || record.id;
  const html = '<div class="printable-sheet receipt-card">' +
    '<div class="receipt-head"><div><strong>' + esc(s.gym || 'GymStack') + '</strong><br><small>' +
    esc([s.branch, s.address].filter(Boolean).join(' · ')) +
    (s.gymPhone || s.gymEmail ? '<br>' + esc([s.gymPhone, s.gymEmail].filter(Boolean).join(' · ')) : '') +
    (s.taxId ? '<br>Tax ID: ' + esc(s.taxId) : '') + '</small></div>' +
    '<div class="receipt-right"><span>FEE RECEIPT</span><strong>' + esc(rNo) + '</strong><small>DEMO / SAMPLE RECEIPT</small></div></div>' +
    '<p class="metric">' + money(record.amount, record.currency, s) + '</p>' +
    '<dl><dt>Member</dt><dd>' + esc(name(term?.member)) + '</dd>' +
    '<dt>Plan</dt><dd>' + esc(plan(term?.plan)) + '</dd>' +
    '<dt>Period</dt><dd>' + (term ? dateText(term.start, s) + ' – ' + dateText(term.end, s) : '—') + '</dd>' +
    '<dt>Payment</dt><dd>' + dateText(record.date, s) + ' · ' + esc(record.method) + ' (' + esc(record.currency || s.currency) + ')</dd>' +
    '<dt>Reference</dt><dd>' + esc(rNo) + '</dd></dl>' +
    (s.receiptFooter ? '<p class="muted">' + esc(s.receiptFooter) + '</p>' : '') +
    '</div><div class="tools">' +
    '<button type="button" class="primary" id="print-receipt-btn">Print / Save PDF</button>' +
    btn('Download text receipt', 'download-receipt', record.id) + '</div>';
  show('Payment receipt', html);
  $('#print-receipt-btn')?.addEventListener('click', () => window.print());
}

function openCsvImport() {
  show('Import Members CSV', '<p class="muted">Upload a UTF-8 CSV file with Name, Phone, and optional Trainer columns. Preview duplicates and validation errors before importing.</p>' +
    '<div class="tools"><input id="csv-file-input" type="file" accept=".csv,text/csv"></div>' +
    '<div id="csv-preview-area"><p class="muted">Choose a CSV file to preview rows.</p></div>' +
    '<footer class="tools"><button type="button" data-action="close">Cancel</button><button type="button" class="primary" id="csv-commit-btn" disabled>Import valid rows</button></footer>');
  let readyRows = [];
  $('#csv-file-input').addEventListener('change', async e => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const parsed = parseCsv(await file.text());
      const findCol = aliases => parsed.headers.findIndex(h => aliases.some(a => h.toLowerCase().includes(a)));
      const mapping = {
        name: Math.max(0, findCol(['name', 'member'])),
        phone: findCol(['phone', 'mobile', 'contact']) >= 0 ? findCol(['phone', 'mobile', 'contact']) : (parsed.headers.length > 1 ? 1 : 0),
        trainer: findCol(['trainer', 'coach']),
        contact: findCol(['email', 'contact'])
      };
      const evalRows = previewCsvMembers(parsed, state, mapping);
      readyRows = evalRows.filter(r => r.status === 'Ready').map(r => r.record);
      const dupCount = evalRows.filter(r => r.status === 'Duplicate').length;
      const errCount = evalRows.filter(r => r.status === 'Error').length;
      $('#csv-preview-area').innerHTML = '<p><strong>' + readyRows.length + ' ready</strong> · ' + dupCount + ' duplicates skipped · ' + errCount + ' errors</p>' +
        table([number('Row'), badge('Status'), 'Summary', 'Details'], evalRows.slice(0, 12).map(r => [String(r.row), esc(r.status), esc(r.summary), esc(r.message)]));
      $('#csv-commit-btn').disabled = readyRows.length === 0 || errCount > 0;
    } catch (err) {
      $('#csv-preview-area').innerHTML = '<p role="alert">' + esc(err.message) + '</p>';
    }
  });
  $('#csv-commit-btn').addEventListener('click', () => {
    if (!readyRows.length) return;
    change('CSV import · ' + readyRows.length + ' members', 'Members', readyRows[0].id, draft => {
      draft.members.push(...readyRows);
    });
  });
}

function calendar(date = activeToday()) {
  const days = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
  show('Daily schedule', '<label for="schedule-date">Choose a day</label> <input id="schedule-date" type="date" value="' + date + '"><div id="schedule"></div>');
  const update = () => {
    const selected = $('#schedule-date').value;
    if (!selected) return;
    const day = days[new Date(selected + 'T00:00:00Z').getUTCDay()];
    const hours = state.settings.days.split(',').map(d => d.trim()).includes(day) ? esc(state.settings.opens) + ' – ' + esc(state.settings.closes) : 'Closed';
    const starts = state.subscriptions.filter(sub => sub.start === selected);
    const ends = state.subscriptions.filter(sub => sub.end === selected);
    const fees = state.payments.filter(p => p.date === selected);
    $('#schedule').innerHTML = '<p class="metric">' + hours + '</p><p>' + esc(state.settings.branch) + ' · ' + dateText(selected, state.settings) + '</p><ul>' +
      starts.map(sub => '<li>Starts · ' + esc(name(sub.member)) + '</li>').join('') + ends.map(sub => '<li>Expires · ' + esc(name(sub.member)) + '</li>').join('') +
      fees.map(p => '<li>Fee recorded · ' + money(p.amount, p.currency, state.settings) + '</li>').join('') +
      (!starts.length && !ends.length && !fees.length ? '<li>No subscription or payment activity for this date.</li>' : '') + '</ul>';
  };
  $('#schedule-date').addEventListener('change', update);
  update();
}

function settings() {
  const s = state.settings;
  const activeDays = s.days.split(',').map(day => day.trim());
  const days = ['Mon','Tue','Wed','Thu','Fri','Sat','Sun'];
  const group = (title, fields) => '<fieldset class="settings-section"><legend>' + title + '</legend><div class="settings-fields">' + fields + '</div></fieldset>';
  const wide = control => '<div class="settings-wide">' + control + '</div>';
  form('Settings',
    group('Gym profile',
      input('gym','Gym name',s.gym,'text','required maxlength="80"') +
      input('branch','Branch',s.branch,'text','required maxlength="80"') +
      wide(input('address','Location',s.address,'text','maxlength="120" placeholder="Address or location"'))) +
    group('Business hours',
      wide('<div class="opening-days" role="group" aria-label="Opening days">' + days.map(day =>
        '<label><input name="days" type="checkbox" value="' + day + '"' + (activeDays.includes(day) ? ' checked' : '') + '> ' + day + '</label>').join('') + '</div>') +
      input('opens','Opens',s.opens,'time','required') +
      input('closes','Closes',s.closes,'time','required')) +
    group('Region, currency and timezone',
      select('locale','Locale',LOCALES,s.locale || 'en-IN') +
      select('currency','Workspace currency',Object.entries(CURRENCIES).map(([k,v]) => [k,v.label]),s.currency || 'INR') +
      select('timezone','Time zone',TIMEZONES.map(z => [z,z]),s.timezone || 'Asia/Kolkata') +
      select('dateStyle','Date format',DATE_STYLES,s.dateStyle || 'MEDIUM_DMY')) +
    group('Receipts and branding',
      input('gymPhone','Gym phone',s.gymPhone,'text','maxlength="30" placeholder="Desk or support phone"') +
      input('gymEmail','Gym email',s.gymEmail,'text','maxlength="90" placeholder="billing@example.com"') +
      input('taxId','Tax / GST ID',s.taxId,'text','maxlength="40"') +
      input('receiptPrefix','Receipt prefix',s.receiptPrefix || 'GS','text','maxlength="8"') +
      wide(input('receiptFooter','Receipt footer',s.receiptFooter,'text','maxlength="140"'))) +
    group('Billing and notifications',
      select('method','Default payment method',methods.map(m => [m,m]),s.method) +
      wide('<label><input name="notifications" type="checkbox" ' + (s.notifications ? 'checked' : '') + '> Include renewals in workspace summary</label>')),
    'Save preferences', data => {
      if (data.get('opens') >= data.get('closes')) throw Error('Closing time must be after opening time.');
      change('Workspace preferences saved','Settings','',draft => {
        draft.settings = { ...DEFAULT_SETTINGS, ...Object.fromEntries(data), days:data.getAll('days').join(', '), notifications:data.has('notifications') };
      });
    }, 'Demo workspace preferences are stored in this browser.');
}

function subscriptionDetails(s) {
  show('Subscription · ' + name(s.member), '<p>' + esc(plan(s.plan)) + ' · ' + dateText(s.start, state.settings) + ' – ' + dateText(s.end, state.settings) +
    '</p><p>' + status(s, activeToday()) + ' · ' + paymentStatus(s) + '</p><p>Balance due ' +
    money(balance(s), s.currency, state.settings) + '</p><div class="tools">' +
    (balance(s) > 0 ? btn('Pay', 'pay', s.id, 'pay') : '') +
    state.payments.filter(p => p.subscription === s.id)
      .map(p => btn(p.receiptCode || 'Receipt', 'receipt', p.id)).join('') +
    btn('Renew', 'renew', s.id) + '</div>');
}

function search() {
  const query = $('#search').value.trim().toLocaleLowerCase();
  show('Search results', query ? '<div class="tools">' + Object.entries({ members: 'edit-member', trainers: 'edit-trainer', plans: 'edit-plan', payments: 'receipt' })
    .flatMap(([k, action]) => state[k].map(record => [record, action, record.name ?? ((record.receiptCode || 'Receipt') + ' · ' + name(byId('subscriptions', record.subscription)?.member))]))
    .filter(([record, action, label]) => (label + ' ' + record.id).toLocaleLowerCase().includes(query)).slice(0, 18)
    .map(([record, action, label]) => btn(label, action, record.id)).join('') + '</div>' : '<p>Enter a name or record reference.</p>');
  if (query && !body.querySelector('button')) body.innerHTML = '<p>No matching records.</p>';
}

function openActivity(item) {
  const lookup = {
    Members: ['members', memberForm], Trainers: ['trainers', trainerForm], Plans: ['plans', planForm],
    Memberships: ['subscriptions', id => subscriptionDetails(byId('subscriptions', id))],
    Payments: ['payments', id => previewReceipt(byId('payments', id))]
  };
  if (item.view === 'Settings') { settings(); return; }
  const target = lookup[item.view];
  if (target && byId(target[0], item.id)) target[1](item.id);
  else show('Activity details', '<p>' + esc(item.message) + ' · ' + dateText(item.date, state.settings) + '</p>');
}

function exportEntityCsv(kind) {
  const s = state.settings;
  const d = activeToday();
  if (kind === 'members') {
    downloadFile('gymstack-demo-members.csv', 'text/csv;charset=utf-8',
      serializeCsv(['Name', 'Phone', 'Trainer', 'Status'], state.members.map(m => [m.name, m.phone || m.contact, byId('trainers', m.trainer)?.name || 'Unassigned', currentMemberStatus(state, m.id, d)])));
  } else if (kind === 'trainers') {
    downloadFile('gymstack-demo-trainers.csv', 'text/csv;charset=utf-8',
      serializeCsv(['Name', 'Specialty', 'Assigned', 'Capacity'], state.trainers.map(t => [t.name, t.specialty, assigned(t.id), t.capacity])));
  } else if (kind === 'plans') {
    downloadFile('gymstack-demo-plans.csv', 'text/csv;charset=utf-8',
      serializeCsv(['Plan', 'Months', 'Currency', 'Fee', 'Offered'], state.plans.map(p => [p.name, p.months, p.currency || s.currency, p.fee, p.offered ? 'Yes' : 'No'])));
  } else if (kind === 'subscriptions') {
    downloadFile('gymstack-demo-memberships.csv', 'text/csv;charset=utf-8',
      serializeCsv(['Member', 'Plan', 'Start', 'End', 'Currency', 'Fee', 'Status'], state.subscriptions.map(sub => [name(sub.member), plan(sub.plan), dateText(sub.start, s), dateText(sub.end, s), sub.currency || s.currency, sub.fee, status(sub, d)])));
  } else if (kind === 'payments') {
    downloadFile('gymstack-demo-payments.csv', 'text/csv;charset=utf-8',
      serializeCsv(['Receipt', 'Date', 'Member', 'Plan', 'Method', 'Currency', 'Amount'], state.payments.map(p => [p.receiptCode || p.id, dateText(p.date, s), name(byId('subscriptions', p.subscription)?.member), plan(byId('subscriptions', p.subscription)?.plan), p.method, p.currency || s.currency, p.amount])));
  }
}

const operations = createOperations({
  getState: () => state,
  update: operation => {
    const draft = structuredClone(state);
    operation(draft);
    persist(draft);
    state = draft;
  },
  esc, download:downloadFile, refresh:render
});

const actions = {
  navigate: navigate, 'filter-members': id => navigate('Members', id), 'filter-subscriptions': id => navigate('Memberships', id),
  'download-demo': () => downloadFile('gymstack-browser-demo-backup.json', 'application/json', JSON.stringify(state, null, 2)),
  close: () => dialog.close(), 'new-member': () => memberForm(), 'edit-member': memberForm,
  'new-trainer': () => trainerForm(), 'edit-trainer': trainerForm, allocate,
  'member-details': memberDetails, 'trainer-allocate': trainerAllocate,
  roster: id => show('Trainer roster · ' + byId('trainers', id).name, '<ul>' + state.members.filter(m => m.trainer === id).map(m => '<li>' + esc(m.name) + '</li>').join('') + '</ul>'),
  'new-plan': () => planForm(), 'edit-plan': planForm, 'new-subscription': () => subscriptionForm(),
  renew: id => subscriptionForm(byId('subscriptions', id)), subscription: id => subscriptionDetails(byId('subscriptions', id)),
  'pick-payment': () => recordPayment(), pay: recordPayment, receipt: id => previewReceipt(byId('payments', id)),
  'download-receipt': id => {
    const p = byId('payments', id), term = byId('subscriptions', p.subscription);
    const bodyText = `GYMSTACK DEMO RECEIPT\nReceipt: ${p.receiptCode || p.id}\nDate: ${dateText(p.date, state.settings)}\nMember: ${name(term?.member)}\nPlan: ${plan(term?.plan)}\nMethod: ${p.method}\nAmount: ${money(p.amount, p.currency, state.settings)}\n`;
    downloadFile(`${p.receiptCode || p.id}.txt`, 'text/plain;charset=utf-8', bodyText);
  },
  calendar: () => calendar(),
  'import-csv': openCsvImport,
  'export-csv': exportEntityCsv,
  'apply-report': () => render(),
  'report-tab': id => { reportState.tab = id; render(); },
  'export-report-csv': () => {
    const rep = businessReport(state, reportState.from, reportState.through, activeToday());
    downloadFile(`gymstack-demo-${reportState.tab}-report.csv`, 'text/csv;charset=utf-8',
      serializeCsv(['Receipt', 'Date', 'Member', 'Plan', 'Method', 'Currency', 'Amount'],
        rep.filteredPayments.map(p => [p.receiptCode || p.id, dateText(p.date, state.settings), name(byId('subscriptions', p.subscription)?.member), plan(byId('subscriptions', p.subscription)?.plan), p.method, p.currency || 'INR', p.amount])));
  },
  'print-report': () => window.print(),
  'expand-revenue': () => show('Revenue overview', screen.querySelector('.chart').outerHTML),
  month: id => {
    const group = report(state.payments, period, activeToday()).find(m => m.month === id);
    show('Monthly collections · ' + id, '<p class="metric">' + moneyTotals(group.totalsByCurrency, state.settings) + '</p><p>' + group.records.length +
      ' recorded payments</p>' + paymentTable(group.records));
  },
  activity: () => show('Activity history', state.activity.map(activityRow).join('')),
  'activity-record': id => openActivity(state.activity[Number(id)])
};

document.addEventListener('click', event => {
  const button = event.target.closest('button[data-action]');
  if (button) actions[button.dataset.action]?.(button.dataset.id);
  for (const menu of document.querySelectorAll('.toolbar-menu[open]')) {
    if (!menu.contains(event.target) || (button && menu.contains(button))) menu.open = false;
  }
});

screen.addEventListener('change', event => {
  const { id, value } = event.target;
  if (id === 'period') { period = value; render(); $('#period').focus(); }
  if (id === 'filter') { navigate(route.view, value); $('#filter').focus(); }
  if (id === 'quick' && value) { event.target.value = ''; actions[value](); }
  if (id === 'report-preset') { reportState.preset = value; render(); $('#report-preset')?.focus(); }
  if (id === 'report-from') { reportState.preset = 'custom'; reportState.from = value; render(); }
  if (id === 'report-through') { reportState.preset = 'custom'; reportState.through = value; render(); }
});

$('#settings').innerHTML = icon('SETTINGS') + '<span class="rail-label">Settings</span>';
$('#settings').setAttribute('aria-label', 'Settings');
$('#close').innerHTML = icon('CLOSE');
$('#rail-toggle').innerHTML = icon('SIDEBAR');
document.querySelector('.toolbar search').insertAdjacentHTML('afterbegin', icon('SEARCH'));
$('#export-workspace').innerHTML = icon('EXPORT') + 'Export';
$('#export-workspace').addEventListener('click', () => {
  const settings = state.settings;
  const lines = [
    'GymStack Demo workspace', 'Members: ' + state.members.length,
    'Trainers: ' + state.trainers.length, 'Subscriptions: ' + state.subscriptions.length,
    'Payments: ' + state.payments.length,
    'All-time collected: ' + moneyTotals(totalsByCurrency(state.payments), settings),
    '', 'Payments', ...[...state.payments].sort((a,b) => b.date.localeCompare(a.date))
      .map(record => [record.receiptCode || record.id,dateText(record.date,settings),
        name(byId('subscriptions',record.subscription)?.member),record.method,money(record.amount,record.currency,settings)].join(' · '))
  ];
  downloadFile('gymstack-demo-summary.txt','text/plain;charset=utf-8',lines.join('\n'));
});
$('#exports').innerHTML = [['members','Members'],['trainers','Trainers'],['subscriptions','Subscriptions'],['payments','Payments'],['plans','Plans']]
  .map(([id,label]) => btn(label + ' CSV', 'export-csv', id)).join('');
const railToggle = $('#rail-toggle');
const setRailCollapsed = collapsed => {
  document.body.classList.toggle('rail-collapsed', collapsed);
  railToggle.setAttribute('aria-expanded', String(!collapsed));
  railToggle.setAttribute('aria-label', collapsed ? 'Expand navigation' : 'Collapse navigation');
};
const compactRail = matchMedia('(max-width:1099px)');
const expandedRail = matchMedia('(min-width:1200px)');
const updateSearchPrompt = () => {
  $('#search').placeholder = compactRail.matches ? 'Find a record…' : 'Find a member, trainer, plan or payment…';
};
setRailCollapsed(compactRail.matches);
updateSearchPrompt();
compactRail.addEventListener('change', event => {
  if (event.matches) setRailCollapsed(true);
  updateSearchPrompt();
});
expandedRail.addEventListener('change', event => { if (event.matches) setRailCollapsed(false); });
railToggle.addEventListener('click', () => setRailCollapsed(railToggle.getAttribute('aria-expanded') === 'true'));
$('#settings').innerHTML = icon('SETTINGS') + '<span class="rail-label">Settings</span>';
$('#settings').addEventListener('click', settings);
$('#close').addEventListener('click', () => dialog.close());
$('#back').addEventListener('click', () => travel(back, forward));
$('#forward').addEventListener('click', () => travel(forward, back));
$('#search').addEventListener('keydown', event => {
  if (event.key !== 'Enter') return;
  event.preventDefault();
  search();
});
$('#reset').addEventListener('click', () => {
  $('#reset').closest('details').open = false;
  show('Reset Demo', '<p>Replace all browser Demo records and preferences with the complete GymStack sample workspace?</p>' +
    '<p>Download a copy first to keep any members, payments or preferences you entered.</p><div class="tools">' +
    btn('Download current records', 'download-demo') + btn('Cancel', 'close') +
    '<button class="primary" id="confirm-reset">Reset fictional records</button></div>');
  $('#confirm-reset').addEventListener('click', () => {
    const fresh = makeDemo();
    try { persist(fresh); } catch { body.insertAdjacentHTML('beforeend', '<p role="alert">Browser storage is unavailable.</p>'); return; }
    state = fresh;
    back = []; forward = []; route = { view: 'Dashboard', filter: '' };
    dialog.close(); render();
    screen.focus();
    $('#announcement').textContent = 'Demo records reset.';
  });
});

document.addEventListener('keydown', event => {
  if (!dialog.open && (event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault(); $('#search').focus();
  }
  if (!dialog.open && event.altKey && ['ArrowLeft', 'ArrowRight'].includes(event.key)) {
    event.preventDefault();
    if (event.key === 'ArrowLeft') travel(back, forward);
    else travel(forward, back);
  }
});

render();
