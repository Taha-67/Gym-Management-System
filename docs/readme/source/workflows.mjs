import {
  asset, pairs, panel, edge, sage, sageBright, sageMid, amber, ink, muted,
  text, heavy, rect, label, line, dot, group, box, focus, flow, reveal, pathSignal, prepareHeadings
} from './shared.mjs';

const width = 540;
const note = (value, y = 180) => label(16, y, value, 14.5, muted);
const badge = (x, y, w, value, color = sage, pulseDelay = null) =>
  rect(x, y, w, 32, '#213026', '#56705c', 8) +
  heavy(x + 12, y + 22, value, 16.5, color) +
  (pulseDelay === null ? '' :
    '<!-- motion-only -->' + rect(x, y, w, 32, 'none', color, 8,
      'class="node-pulse anim-only" style="--delay:' + pulseDelay + 's" stroke-width="1.4"') + '<!-- end motion-only -->');
const tray = title => rect(0, 0, width, 192, '#0d1412', '#3a4b44', 14, 'fill-opacity=".94"') + label(17, 26, title, 14.5, sage);
const route = (labels, timing = .3) => labels.map(([title, subtitle], index) => {
  const x = 13 + index * 177;
  const item = box(x, 72, 160, 67, title, subtitle, sage, index * 1.3);
  return reveal(item, timing + index * .24) +
    (index ? flow('M' + (x - 17) + ' 106H' + x, index * .65, sage, 4.4) : '');
}).join('');

function dashboard() {
  return tray('GYM OVERVIEW') +
    ['Members', 'Trainers', 'Memberships'].map((title, i) =>
      reveal(rect(15 + 171 * i, 41, 165, 48, panel, edge, 11) +
        heavy(28 + 171 * i, 71, title, 18.5), .08 + i * .12)).join('') +
    flow('M97 89V114', .2, sageMid, 4.4) +
    flow('M268 89V103H425V114', .8, sage, 4.8) +
    rect(15, 114, 294, 64, panel, edge, 11) + text(30, 139, 'Recent activity', 18.5) +
    line('M31 155H170m-139 10h212', '#779084', 2) +
    reveal(rect(325, 114, 200, 64, panel, edge, 11) + text(342, 139, 'Renewal queue', 18.5) +
      text(342, 163, 'Open the due term', 16.5, muted), .35) +
    focus(325, 114, 200, 64, .5);
}

function revenue() {
  const bars = [17, 49, 49, 92, 38, 14].map((h, i) =>
    rect(25 + i * 42, 150 - h, 25, h, i === 3 ? sage : '#6b876e', 'none', 3,
      'class="bar' + (i === 3 ? ' bar-pulse' : '') + '" style="--delay:' + (.1 + i * .08) + 's"')).join('');
  return tray('REVENUE OVERVIEW') + line('M18 150H277') + bars +
    text(139, 176, 'Oct', 16.5, sage) +
    flow('M163 54H290V80H304', .3, sage, 4.8) +
    reveal(box(306, 53, 218, 98, 'Monthly collections', 'Exact total · Payment count', sage, 0.8) +
      text(322, 131, 'Open Payments →', 17.5, sageBright), .35);
}

function people() {
  return tray('TRAINER ASSIGNMENT') +
    box(16, 58, 166, 72, 'Member', 'Select Allocate', sage, 0) +
    box(358, 54, 166, 77, 'Trainer roster', 'Check capacity', sage, 1.8) +
    flow('M182 93H276V91H358', .3, sage, 4.8) +
    reveal(badge(197, 107, 149, 'Assign trainer', sageBright, 1.1), .35) +
    note('EDIT RECORDS  /  OPEN ROSTER');
}

function plans() {
  return tray('PLAN → SUBSCRIPTION') + route([
    ['Plan', 'Fee and term'], ['Member', 'Choose an offer'], ['Subscription', 'Set start date']
  ]) +
    flow('M93 139V158H447V139', .5, sageMid, 6.2) +
    note('SUBSCRIPTION HISTORY STAYS WITH THE MEMBER');
}

function renewals() {
  const points = [
    [80, 'Upcoming', '#9cc2d2'], [205, 'Active', sage], [338, 'Expiring', amber], [462, 'Expired', '#dda69e']
  ].map(([x, labelText, color], i) => {
    const left = x - 54;
    return dot(x, 101, 6, color) + reveal(heavy(left, 74, labelText, 18.5, color), .12 + i * .14);
  }).join('');
  return tray('MEMBERSHIP LIFECYCLE') +
    flow('M50 101H490', .1, sage, 5.6) + points +
    flow('M338 108V146H374', .9, amber, 4.2, amber) +
    reveal(badge(374, 129, 150, 'Renewal queue', amber, 1.2), .4) +
    note('VIEW LATER EXPIRATIONS');
}

function payments() {
  return tray('FEE RECORDING') +
    box(14, 58, 138, 71, 'Pay', 'Fee due', amber, 0) +
    flow('M152 94H187', .2, amber, 4.2, amber) +
    reveal(box(187, 58, 159, 71, 'Record fee', 'Select method', sageMid, 1.2), .22) +
    flow('M346 94H382', .7, sage, 4.2) +
    reveal(box(382, 58, 143, 71, 'Paid', 'Open receipt', sageBright, 2.4), .42) +
    note('SAVE BRANDED PDF RECEIPT OR PRINT');
}

function calendar() {
  const days = [12, 13, 14, 15, 16, 17, 18].map((day, i) => {
    const x = 16 + i * 36;
    return rect(x, 82, 33, 34, day === 16 ? '#2d3f33' : panel, day === 16 ? sage : edge, 6) +
      text(x + 7, 105, day, 16.5, ink);
  }).join('');
  return tray('DAILY SCHEDULE') + text(16, 63, 'Choose a day', 20) + days +
    focus(160, 82, 33, 34, .2) +
    flow('M193 99H280', .3, sage, 4.5) +
    reveal(rect(282, 47, 242, 123, panel, edge, 11) + heavy(298, 75, 'Day view', 20) +
      text(298, 101, 'Business hours', 17.5, muted) + text(298, 126, 'Starts and expirations', 17.5, muted) +
      text(298, 151, 'Recorded collections', 17.5, muted), .32) +
    focus(282, 47, 242, 123, 1.6);
}

function settings() {
  return tray('WORKSPACE PREFERENCES') +
    box(15, 43, 161, 72, 'Region', 'Locale · Currency', sage, 0) +
    box(190, 43, 162, 72, 'Branding', 'Logo · Tax ID', sage, 1.2) +
    box(365, 43, 160, 72, 'Hours', 'Daily schedule', sage, 2.4) +
    flow('M95 115V137H271V164', .2, sage, 4.8) +
    flow('M445 115V137H271', .9, sageMid, 4.8) +
    reveal(badge(189, 148, 164, 'Save preferences', sageBright, 1.4), .35);
}

function reportsDiagram() {
  return tray('BUSINESS REPORTING') +
    box(15, 62, 173, 71, 'Date range', 'Presets & custom', sage, 0) +
    flow('M188 98H232V66H268', .2, sage, 4.4) +
    flow('M188 98H232V138H268', .8, sageBright, 4.4) +
    reveal(box(268, 34, 256, 65, 'Revenue & Plans', 'Multi-currency totals', sage, 1.1), .2) +
    reveal(box(268, 105, 256, 65, 'PDF / CSV / Print', 'Formula-safe export', sageBright, 2.1), .36) +
    note('REVENUE · PLANS · RENEWALS · PAYMENT LEDGER', 184);
}

function search() {
  return tray('GLOBAL QUICK SEARCH') + rect(16, 44, 508, 37, '#18221e', '#4c6256', 9) +
    heavy(27, 69, 'Ctrl+K', 17.5, sageBright) + text(101, 69, 'Search for a record', 18.5) +
    reveal(rect(22, 90, 331, 70, '#18221e', '#4c6256', 10) + heavy(38, 116, 'Matching member', 18.5) +
      text(38, 143, 'Enter to open', 16.5, muted), .2) +
    focus(22, 90, 331, 70, .3) +
    flow('M353 124H380', .5, sage, 3.8) +
    reveal(box(380, 89, 144, 74, 'Open record', 'Back / Forward', sageBright, 1.4), .35);
}

function workspaces() {
  return tray('WORKSPACE MENU') +
    box(16, 57, 237, 92, 'Demo', 'Fictional records · Reset', amber, 0) +
    box(286, 57, 238, 92, 'Live', 'Operational records', sageBright, 2.2) +
    focus(16, 57, 237, 92, .1, amber) + focus(286, 57, 238, 92, 2.2, sageBright) +
    flow('M253 103H286', .4, sage, 4.2) +
    note('SEPARATE LOCAL FILES AND PREFERENCES');
}

function exports() {
  return tray('LOCAL PERSISTENCE & EXPORTS') +
    box(15, 61, 173, 72, 'Validated save', 'On this device', sage, 0) +
    flow('M188 96H268V73H307', .2, sage, 4.6) +
    flow('M188 96H268V140H307', .8, sageBright, 4.8) +
    reveal(box(307, 46, 217, 51, 'CSV import & export', '', sage, 1.2), .25) +
    reveal(box(307, 113, 217, 51, 'PDF receipt & report', '', sageBright, 2.2), .4);
}

const modules = [
  ['overview', 'Overview', ['Read the floor.'], ['Membership status, collections', 'and linked recent activity.'], dashboard],
  ['revenue', 'Collections', ['Open the month.'], ['Select a period and inspect the', 'payments behind a monthly bar.'], revenue],
  ['people', 'Members and trainers', ['Find a trainer.'], ['Assign a member with visibility', 'into rosters and remaining capacity.'], people],
  ['plans', 'Plans and subscriptions', ['Set the term.'], ['Offer plan fees and durations.', 'Start or renew a member’s term.'], plans],
  ['renewals', 'Membership lifecycle', ['Review renewals.'], ['Filter by status and use the queue', 'to open a term that is due.'], renewals],
  ['payments', 'Payments and receipts', ['Record the fee.'], ['Update Pay to Paid and generate', 'branded PDF or printable receipts.'], payments],
  ['reports', 'Business reports', ['Filter and export.'], ['Review revenue, plans, renewals', 'and tax ledgers across date ranges.'], reportsDiagram],
  ['calendar', 'Calendar', ['Open the day.'], ['Review business hours, term dates', 'and recorded fees for a chosen day.'], calendar],
  ['settings', 'Global settings', ['Set the locale.'], ['Configure currency, timezone, dates,', 'logo, contact info and tax prefix.'], settings],
  ['search', 'Search and navigation', ['Find the record.'], ['Use quick search to open a record', 'and history to retrace your steps.'], search],
  ['workspaces', 'Demo and Live', ['Choose a workspace.'], ['Explore with fictional Demo data', 'or keep separate Live records.'], workspaces],
  ['exports', 'CSV & PDF transfer', ['Move data safely.'], ['Preview CSV imports, skip duplicates', 'and export formula-safe spreadsheets.'], exports]
];
prepareHeadings(modules.flatMap(module => module[2]));
for (const [name, category, titleLines, details, diagram] of modules) {
  pairs(name, (mobile, filename) => {
    const frame = mobile ? [480, 339] : [1200, 271];
    const x = mobile ? 23 : 40;
    const y = mobile ? 75 : 126;
    const titleSize = mobile ? 40 : 49;
    const copy = label(x, mobile ? 35 : 64, category.toUpperCase(), mobile ? 17 : 15.5) +
      titleLines.map((value, i) => heavy(x, y + i * 47, value, titleSize)).join('') +
      details.map((value, i) => text(x, y + 41 + i * 28, value, mobile ? 22 : 22, muted)).join('') +
      (mobile ? '' : line('M40 232H540', '#2b3a33', 1.2) +
        '<!-- motion-only --><circle class="anim-only" cx="40" cy="232" r="4.5" fill="url(#rule-pulse)" opacity="0">' +
        '<animate attributeName="cx" values="40;530" dur="5.6s" begin="0.3s" repeatCount="indefinite" calcMode="spline" keyTimes="0;1" keySplines=".45 0 .55 1"/>' +
        '<animate attributeName="opacity" values="0;.9;0" keyTimes="0;.15;1" dur="5.6s" begin="0.3s" repeatCount="indefinite"/></circle><!-- end motion-only -->');
    const illustration = mobile ? group(22, 167, diagram(), .81) : group(602, 39, diagram());
    asset(filename, ...frame, category + ' — ' + titleLines.join(' '), details.join(' '), copy + illustration);
  });
}
