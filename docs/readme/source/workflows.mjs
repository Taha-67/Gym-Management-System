import {
  asset, pairs, panel, edge, sage, amber, ink, muted,
  text, heavy, rect, label, line, dot, group, box, focus, flow, reveal, pathSignal, prepareHeadings
} from './shared.mjs';

const width = 540;
const note = (value, y = 180) => label(16, y, value, 16, muted);
const badge = (x, y, w, value, color = sage) =>
  rect(x, y, w, 32, '#253129', '#4c6050', 7) + heavy(x + 11, y + 22, value, 17, color);
const tray = title => rect(0, 0, width, 192, '#0e1514', edge, 14) + label(17, 26, title, 15);
const route = (labels, timing = .3) => labels.map(([title, subtitle], index) => {
  const x = 13 + index * 177;
  const item = box(x, 72, 160, 67, title, subtitle);
  return reveal(item, timing + index * .51) +
    (index ? flow('M' + (x - 17) + ' 106H' + x, timing + index * .51 - .15) : '');
}).join('');

function dashboard() {
  return tray('GYM OVERVIEW') + ['Members','Trainers','Memberships'].map((title, i) =>
    reveal(rect(15 + 171 * i, 41, 165, 50) + heavy(28 + 171 * i, 72, title, 19), .12 + i * .18)).join('') +
    rect(15, 100, 294, 73) + text(30, 126, 'Recent activity', 19) +
    line('M31 141H160m-129 14h193', '#779084', 2) +
    reveal(rect(325, 100, 200, 73) + text(342, 127, 'Renewal queue', 19) +
      text(342, 153, 'Open the due term', 17, muted), .93) + focus(325, 100, 200, 73, .81);
}
function revenue() {
  const bars = [17, 49, 49, 92, 38, 14].map((h, i) =>
    rect(25 + i * 42, 150 - h, 25, h, i === 3 ? sage : '#779476', 'none', 3,
      'class="bar" style="--delay:' + (.12 + i * .12) + 's"')).join('');
  return tray('REVENUE OVERVIEW') + line('M18 150H277') + bars +
    text(139, 176, 'Oct', 17, sage) +
    flow('M163 54H290V80H304', 1.05) +
    reveal(box(306, 53, 218, 98, 'Monthly collections', 'Exact total · Payment count') +
      text(322, 131, 'Open Payments →', 18, sage), 1.22);
}
function people() {
  return tray('TRAINER ASSIGNMENT') + box(16, 58, 166, 72, 'Member', 'Select Allocate') +
    box(358, 54, 166, 77, 'Trainer roster', 'Check capacity') +
    flow('M182 93H276V91H358', .4, sage, 11) + pathSignal('M182 93H276V91H358', 1.8, .24) +
    reveal(badge(197, 107, 149, 'Assign trainer'), 1.55) + note('EDIT RECORDS  /  OPEN ROSTER');
}
function plans() {
  return tray('PLAN → SUBSCRIPTION') + route([
    ['Plan','Fee and term'], ['Member','Choose an offer'], ['Subscription','Set start date']
  ]) + note('SUBSCRIPTION HISTORY STAYS WITH THE MEMBER');
}
function renewals() {
  const points = [
    [80,'Upcoming','#9cc2d2'], [205,'Active',sage], [338,'Expiring',amber], [462,'Expired','#dda69e']
  ].map(([x,labelText,color], i) => {
    const left = x - 54;
    return dot(x, 101, 6, color) + reveal(heavy(left, 74, labelText, 19, color), .37 + i * .2);
  }).join('');
  return tray('MEMBERSHIP LIFECYCLE') +
    flow('M50 101H490', .17, sage, 12) + points +
    flow('M338 108V146H374', 1.05, amber, 8) +
    reveal(badge(374, 129, 150, 'Renewal queue', amber), 1.35) + note('VIEW LATER EXPIRATIONS');
}
function payments() {
  return tray('FEE RECORDING') + box(14, 58, 138, 71, 'Pay', 'Fee due', amber) +
    flow('M152 94H187', .3) + reveal(box(187, 58, 159, 71, 'Record fee', 'Select method'), .65) +
    flow('M346 94H382', .96, sage, 10) + reveal(box(382, 58, 143, 71, 'Paid', 'Open receipt'), 1.24) +
    reveal(note('RECEIPT CAN BE SAVED AS TEXT'), 1.66);
}
function calendar() {
  const days = [12,13,14,15,16,17,18].map((day, i) => {
    const x = 16 + i * 36;
    return rect(x, 82, 33, 34, day === 16 ? '#35463a' : panel, day === 16 ? sage : edge, 6) +
      text(x + 7, 105, day, 17, ink);
  }).join('');
  return tray('DAILY SCHEDULE') + text(16, 63, 'Choose a day', 21) + days +
    focus(160, 82, 33, 34, .35) + flow('M193 99H280', .68) +
    reveal(rect(282, 47, 242, 123) + heavy(298, 75, 'Day view', 21) +
      text(298, 101, 'Business hours', 18, muted) + text(298, 126, 'Starts and expirations', 18, muted) +
      text(298, 151, 'Recorded collections', 18, muted), .96);
}
function settings() {
  return tray('WORKSPACE PREFERENCES') + box(15, 46, 161, 69, 'Gym profile', 'Branch details') +
    box(190, 46, 162, 69, 'Hours', 'Daily schedule') +
    box(365, 46, 160, 69, 'Billing', 'Default method') +
    flow('M95 115V137H445V115M271 115V137', .47) +
    reveal(badge(173, 148, 192, 'Save preferences'), .99);
}
function search() {
  return tray('GLOBAL QUICK SEARCH') + rect(16, 44, 508, 37, '#1b2521') +
    heavy(27, 69, 'Ctrl+K', 18, sage) + text(101, 69, 'Search for a record', 19) +
    reveal(rect(22, 90, 331, 70, '#1b2521') + heavy(38, 116, 'Matching member', 19) +
    text(38, 143, 'Enter to open', 17, muted), .44) +
    flow('M353 124H380', .91) + reveal(box(380, 89, 144, 74, 'Open record', 'Back / Forward'), 1.12);
}
function workspaces() {
  return tray('WORKSPACE MENU') +
    box(16, 57, 237, 92, 'Demo', 'Fictional records · Reset') +
    box(286, 57, 238, 92, 'Live', 'Operational records') +
    focus(16, 57, 237, 92, .2) + focus(286, 57, 238, 92, 1.22) +
    line('M270 62V144', '#6d7f72', 2, 'stroke-dasharray="4 7"') +
    note('SEPARATE LOCAL FILES AND PREFERENCES');
}
function exports() {
  return tray('LOCAL PERSISTENCE & EXPORTS') +
    box(15, 61, 173, 72, 'Validated save', 'On this device') +
    flow('M188 96H268V73H307M268 96V140H307', .45) +
    reveal(box(307, 46, 217, 51, 'Workspace export', ''), .86) +
    reveal(box(307, 113, 217, 51, 'Receipt text file', ''), 1.2) +
    note('LOCAL FILES  /  USER-CHOSEN EXPORTS');
}

const modules = [
  ['overview', 'Overview', ['Read the floor.'], ['Membership status, collections', 'and linked recent activity.'], dashboard],
  ['revenue', 'Collections', ['Open the month.'], ['Select a period and inspect the', 'payments behind a monthly bar.'], revenue],
  ['people', 'Members and trainers', ['Find a trainer.'], ['Assign a member with visibility', 'into rosters and remaining capacity.'], people],
  ['plans', 'Plans and subscriptions', ['Set the term.'], ['Offer plan fees and durations.', 'Start or renew a member’s term.'], plans],
  ['renewals', 'Membership lifecycle', ['Review renewals.'], ['Filter by status and use the queue', 'to open a term that is due.'], renewals],
  ['payments', 'Payments and receipts', ['Record the fee.'], ['Update Pay to Paid when a fee', 'is recorded for that subscription.'], payments],
  ['calendar', 'Calendar', ['Open the day.'], ['Review business hours, term dates', 'and recorded fees for a chosen day.'], calendar],
  ['settings', 'Gym settings', ['Set the defaults.'], ['Manage the gym profile, hours,', 'billing defaults and notifications.'], settings],
  ['search', 'Search and navigation', ['Find the record.'], ['Use quick search to open a record', 'and history to retrace your steps.'], search],
  ['workspaces', 'Demo and Live', ['Choose a workspace.'], ['Explore with fictional Demo data', 'or keep separate Live records.'], workspaces],
  ['exports', 'Local data', ['Keep a local copy.'], ['Reopen saved records and export', 'workspace data or a receipt.'], exports]
];
prepareHeadings(modules.flatMap(module => module[2]));
for (const [name, category, titleLines, details, diagram] of modules) {
  pairs(name, (mobile, filename) => {
    const frame = mobile ? [480, 339] : [1200, 271];
    const x = mobile ? 23 : 40;
    const y = mobile ? 75 : 126;
    const titleSize = mobile ? 40 : 49;
    const copy = label(x, mobile ? 35 : 64, category.toUpperCase(), mobile ? 18 : 17) +
      titleLines.map((value, i) => heavy(x, y + i * 47, value, titleSize)).join('') +
      details.map((value, i) => text(x, y + 41 + i * 28, value, mobile ? 24 : 24, muted)).join('');
    const illustration = mobile ? group(22, 167, diagram(), .81) : group(602, 39, diagram());
    asset(filename, ...frame, category + ' — ' + titleLines.join(' '), details.join(' '), copy + illustration);
  });
}
