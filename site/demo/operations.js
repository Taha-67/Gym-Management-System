import { table, badge, actionColumn } from './tables.js';
import { icon } from './glyphs.js';
import { dateText, expiry, money, offset, serializeCsv, status, today } from './workspace.js';

const roles = {OWNER:'Owner', FRONT_DESK:'Front desk', TRAINER:'Trainer'};
const sections = {
  OWNER:['Attendance','Attendance history','Trainer schedules','Renewals','Staff','Audit history'],
  FRONT_DESK:['Attendance','Attendance history','Trainer schedules','Renewals'],
  TRAINER:['Trainer schedules']
};
const passIterations = 600000;

export function localInstant(date, time, zone) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !/^([01]\d|2[0-3]):[0-5]\d$/.test(time)) {
    throw Error('Choose a date and enter a time in 24-hour HH:mm format.');
  }
  const nominal = Date.parse(date + 'T' + time + ':00Z');
  const formatter = new Intl.DateTimeFormat('en-CA', {
    timeZone:zone, year:'numeric', month:'2-digit', day:'2-digit', hour:'2-digit',
    minute:'2-digit', hourCycle:'h23', timeZoneName:'shortOffset'
  });
  const fields = value => Object.fromEntries(formatter.formatToParts(new Date(value)).map(({type,value}) => [type,value]));
  const offsets = new Set([nominal - 86400000,nominal,nominal + 86400000].map(value => fields(value).timeZoneName));
  const possible = [];
  for (const label of offsets) {
    const [,sign,hour,minute] = label.match(/GMT([+-])(\d+)(?::(\d+))?/) || [];
    const difference = sign ? (sign === '-' ? -1 : 1) * (Number(hour) * 60 + Number(minute || 0)) : 0;
    const value = nominal - difference * 60000;
    const f = fields(value);
    if (f.year+'-'+f.month+'-'+f.day === date && f.hour+':'+f.minute === time) possible.push(value);
  }
  if (new Set(possible).size !== 1) throw Error('Choose a time outside the clock-change interval.');
  return possible[0];
}

function seed(state) {
  const day = today(state.settings.timezone);
  const at = (date,time) => localInstant(date,time,state.settings.timezone);
  const m = state.members;
  const t = state.trainers;
  const staff = [
    {id:'demo.owner', username:'demo.owner', name:'Demo owner', role:'OWNER', enabled:true},
    {id:'demo.desk', username:'demo.desk', name:'Demo front desk', role:'FRONT_DESK', enabled:true},
    {id:'staff.desk.pm', username:'evening.desk', name:'Evening front desk', role:'FRONT_DESK', enabled:true}
  ];
  const visits = [];
  const slots = [];
  if (m[0]) visits.push({id:'demo.visit1',memberId:m[0].id,member:m[0].name,
    checkedIn:at(offset(day,-1),'09:00'),checkedOut:at(offset(day,-1),'10:15')});
  if (m[1]) visits.push({id:'demo.visit2',memberId:m[1].id,member:m[1].name,checkedIn:at(day,'08:00'),checkedOut:null});
  if (m[2]) visits.push({id:'demo.visit3',memberId:m[2].id,member:m[2].name,checkedIn:at(day,'08:25'),checkedOut:null});
  if (m[3]) visits.push({id:'demo.visit4',memberId:m[3].id,member:m[3].name,
    checkedIn:at(offset(day,-2),'17:30'),checkedOut:at(offset(day,-2),'18:45')});
  if (m[4]) visits.push({id:'demo.visit5',memberId:m[4].id,member:m[4].name,checkedIn:at(day,'09:10'),checkedOut:null});
  if (m[5]) visits.push({id:'demo.visit6',memberId:m[5].id,member:m[5].name,
    checkedIn:at(offset(day,-3),'07:15'),checkedOut:at(offset(day,-3),'08:30')});
  if (m[6]) visits.push({id:'demo.visit7',memberId:m[6].id,member:m[6].name,
    checkedIn:at(offset(day,-4),'18:00'),checkedOut:at(offset(day,-4),'19:10')});
  if (m[7]) visits.push({id:'demo.visit8',memberId:m[7].id,member:m[7].name,
    checkedIn:at(offset(day,-5),'06:45'),checkedOut:at(offset(day,-5),'07:55')});
  if (t[0]) {
    staff.push({id:'demo.trainer',username:'demo.trainer',name:'Demo trainer',role:'TRAINER',trainerId:t[0].id,enabled:true});
    slots.push(
      {id:'demo.slot1',trainerId:t[0].id,trainer:t[0].name,starts:at(day,'09:00'),ends:at(day,'11:00'),availability:'Available'},
      {id:'demo.slot2',trainerId:t[0].id,trainer:t[0].name,starts:at(day,'14:00'),ends:at(day,'16:00'),availability:'Unavailable'}
    );
  }
  if (t[2]) {
    slots.push(
      {id:'demo.slot3',trainerId:t[2].id,trainer:t[2].name,starts:at(day,'10:00'),ends:at(day,'12:00'),availability:'Available'},
      {id:'demo.slot4',trainerId:t[2].id,trainer:t[2].name,starts:at(offset(day,1),'16:00'),ends:at(offset(day,1),'18:00'),availability:'Available'}
    );
  }
  if (t[3]) {
    staff.push({id:'staff.coach',username:'leena.coach',name:'Leena Iyer (Coach)',role:'TRAINER',trainerId:t[3].id,enabled:true});
    slots.push(
      {id:'demo.slot5',trainerId:t[3].id,trainer:t[3].name,starts:at(day,'15:00'),ends:at(day,'17:00'),availability:'Available'},
      {id:'demo.slot6',trainerId:t[3].id,trainer:t[3].name,starts:at(offset(day,1),'08:00'),ends:at(offset(day,1),'10:00'),availability:'Unavailable'}
    );
  }
  const now = Date.now();
  return {staff,visits,slots,audit:[
    {at:now - 180000,actor:'Demo owner (demo.owner)',action:'Demo operations initialized',subject:'Sample workspace'},
    {at:now - 120000,actor:'Demo front desk (demo.desk)',action:'Morning shift opened',subject:'Front desk · Demo front desk'},
    {at:now - 60000,actor:'Demo owner (demo.owner)',action:'Trainer schedule published',subject:'Vikram Rao, Aditya Mehta, Leena Iyer'},
    {at:now - 30000,actor:'Demo front desk (demo.desk)',action:'Active floor check-ins synced',subject:'Maya Dutta, Rohan Das, Kabir Saha'}
  ]};
}

async function passwordHash(password, salt) {
  const encoded = new TextEncoder().encode(password);
  try {
    const key = await crypto.subtle.importKey('raw',encoded,'PBKDF2',false,['deriveBits']);
    return Array.from(new Uint8Array(await crypto.subtle.deriveBits({
      name:'PBKDF2',salt:new Uint8Array(salt),iterations:passIterations,hash:'SHA-256'
    },key,256)));
  } finally {
    encoded.fill(0);
  }
}

export function createOperations({getState, update, esc, download, refresh}) {
  let body, staffId, view, from, through, visitSelection;
  let visitToken = 0;
  const state = () => getState();
  const records = () => state().operations;
  const zone = () => state().settings.timezone;
  const day = () => today(zone());
  const account = () => records()?.staff.find(staff => staff.id === staffId && staff.enabled);
  const actorName = staff => staff.name + ' (' + staff.username + ')';
  const button = (label,action,id='',className='') => '<button type="button" class="' + className +
    '" data-operation="' + action + '" data-operation-id="' + esc(id) + '">' + esc(label) + '</button>';
  const select = (title, field, options, placeholder = '') => '<div class="field"><label for="ops-' + field + '">' + title +
    '</label><select id="ops-' + field + '" name="' + field + '"' +
    (placeholder ? ' required><option value="" disabled selected>' + placeholder + '</option>' : '>') +
    options.map(([id,label]) => '<option value="' + esc(id) + '">' + esc(label) + '</option>').join('') + '</select></div>';
  const input = (title,name,type,value='') => '<label>' + title + '<input required name="' + name + '" type="' + type + '" value="' + esc(value) + '"></label>';
  const submitIcons = {range:'CHECK','sign-in':'CHECK','check-in':'CHECK',schedule:'PLUS','add-staff':'PLUS',renew:'RENEW'};
  const form = (fields,action,label) => '<form class="ops-form tools" data-ops-form="' + action + '">' + fields +
    '<button type="submit" class="' + (action === 'range' ? 'secondary' : 'primary') + '">' +
    icon(submitIcons[action]) + label + '</button></form>';
  const opsTable = (columns, rows, selectable = []) => table(columns, rows, {
    className: 'ops-table',
    rowAttributes: index => selectable[index] ? ' data-visit="' + esc(selectable[index]) + '" tabindex="0"' +
      (selectable[index] === visitSelection ? ' class="selected-record"' : '') : ''
  });
  const notice = '<p role="alert" class="ops-error" hidden></p>';
  const can = (...allowed) => {
    const staff = account();
    if (!staff || !allowed.includes(staff.role)) throw Error('You do not have permission for this operation.');
    return staff;
  };
  const audit = (draft,staff,action,subject) =>
    draft.operations.audit.push({at:Date.now(),actor:actorName(staff),action,subject});

  function range() {
    const begin = localInstant(from,'00:00',zone());
    const end = localInstant(offset(through,1),'00:00',zone());
    if (end <= begin) throw Error('Choose a valid date range.');
    return [begin,end];
  }
  function stamp(value) {
    if (value === null || value === undefined) return '—';
    const date = new Date(value);
    const key = new Intl.DateTimeFormat('en-CA',{timeZone:zone(),year:'numeric',month:'2-digit',day:'2-digit'}).format(date);
    const time = new Intl.DateTimeFormat(state().settings.locale,{timeZone:zone(),hour:'2-digit',minute:'2-digit',hourCycle:'h23'}).format(date);
    return dateText(key,state().settings) + ' · ' + time;
  }
  function setView(next) {
    view = next;
    visitSelection = undefined;
    from = next === 'Trainer schedules' ? day() : offset(day(),-6);
    through = next === 'Trainer schedules' ? offset(day(),6) : day();
    render();
  }
  function mount(root) {
    body = root;
    root.addEventListener('keydown', onKeyDown);
    root.addEventListener('click', onClick);
    root.addEventListener('submit', onSubmit);
    if (!records()) {
      try { update(draft => { draft.operations = seed(draft); }); }
      catch { root.innerHTML = '<p role="alert">Browser storage is unavailable. Allow local storage and try again.</p>'; return; }
    }
    render();
  }
  function leave() {
    if (!body) return;
    body = undefined;
    staffId = undefined;
    visitToken++;
  }
  function rangeControls() {
    return form(input('From','from','date',from) + input('Through','through','date',through),'range','Apply');
  }
  function history() {
    const [start,end] = range();
    return records().visits.filter(visit => visit.checkedIn >= start && visit.checkedIn < end)
      .sort((a,b) => b.checkedIn - a.checkedIn);
  }
  function visitRows(visits, openOnly) {
    return opsTable(['Member','Check-in','Check-out',badge('Status')],visits.map(visit => [
      esc(visit.member),esc(stamp(visit.checkedIn)),esc(stamp(visit.checkedOut)),
      visit.checkedOut === null ? 'Checked in' : 'Completed'
    ]), openOnly ? visits.map(visit => visit.id) : []);
  }
  function eligible() {
    const now = day();
    return state().members.flatMap(member => state().subscriptions.filter(term => term.member === member.id)
      .sort((a,b) => b.start.localeCompare(a.start)).slice(0,1))
      .filter(term => term.start <= now && term.end <= offset(now,30)).sort((a,b) => a.end.localeCompare(b.end));
  }
  function panel(staff) {
    switch (view) {
      case 'Attendance': {
        const visits = records().visits.filter(visit => visit.checkedOut === null);
        return '<section class="ops-attendance"><div class="ops-attendance-tools">' +
          form(select('Member','member',state().members.map(m => [m.id,m.name]),'Choose a member'),'check-in','Check in') +
          '<button type="button" id="ops-check-out" data-operation="check-out" data-operation-id="' + esc(visitSelection ?? '') + '"' +
          (visitSelection ? '' : ' disabled') + '>' + icon('CLOCK') + 'Check out</button></div>' +
          visitRows(visits,true) + '<footer>' + visits.length + (visits.length === 1 ? ' visit' : ' visits') + '</footer></section>';
      }
      case 'Attendance history': {
        const visits = history();
        return rangeControls() + '<div class="tools"><span>' + visits.filter(v => v.checkedOut !== null).length +
          ' completed</span>' + button('Export CSV','attendance-csv') + '</div>' + visitRows(visits,false);
      }
      case 'Trainer schedules': {
        const [start,end] = range();
        const slots = records().slots.filter(slot => slot.starts < end && slot.ends > start &&
          (staff.role !== 'TRAINER' || slot.trainerId === staff.trainerId)).sort((a,b) => a.starts - b.starts);
        const headers = ['Trainer','Start','End',badge('Availability')];
        if (staff.role !== 'TRAINER') headers.push(actionColumn('Action'));
        const editor = staff.role === 'TRAINER' ? '' : form(
          select('Trainer','trainer',state().trainers.map(t => [t.id,t.name]),'Choose a trainer') +
          input('Date','date','date',day()) + input('Start time','start','time','09:00') +
          input('End time','end','time','10:00') +
          select('Availability','availability',[['Available','Available'],['Unavailable','Unavailable']]),
          'schedule','Add schedule');
        return rangeControls() + editor + opsTable(headers,slots.map(slot => {
          const cells = [esc(slot.trainer),esc(stamp(slot.starts)),esc(stamp(slot.ends)),esc(slot.availability)];
          if (staff.role !== 'TRAINER') cells.push(button('Remove schedule','remove-slot',slot.id));
          return cells;
        }));
      }
      case 'Renewals': {
        const terms = eligible();
        return form(select('Subscription','term',terms.map(term => [term.id, state().members.find(m => m.id === term.member).name]),'Choose a subscription') +
          select('Renewal plan','plan',state().plans.filter(p=>p.offered).map(p => [
            p.id,p.name+' · '+money(p.fee,p.currency,state().settings)
          ]),'Choose renewal plan'),'renew','Renew') +
          opsTable(['Member','Plan','Expiry',badge('Status')],terms.map(term => [
            esc(state().members.find(m => m.id === term.member)?.name),esc(state().plans.find(p => p.id === term.plan)?.name),
            esc(dateText(term.end,state().settings)),esc(status(term,day()))
          ]));
      }
      case 'Staff':
        return form(input('Username','username','text') + input('Display name','name','text') +
          input('Password','password','password') + select('Role','role',[['FRONT_DESK','Front desk'],['TRAINER','Trainer']]) +
          select('Linked trainer','trainer',[['','None'],...state().trainers.map(t => [t.id,t.name])]),
          'add-staff','Add staff account') +
          opsTable(['Name','Username','Role',badge('Status'),actionColumn('Action')],records().staff.map(entry => [
            esc(entry.name),esc(entry.username),esc(roles[entry.role]),entry.enabled ? 'Enabled' : 'Disabled',
            entry.role === 'OWNER' ? '—' : button('Enable / disable','toggle-staff',entry.id)
          ]));
      case 'Audit history': {
        const [start,end] = range();
        const events = records().audit.filter(event => event.at >= start && event.at < end).reverse();
        return rangeControls() + opsTable(['When','Staff','Action','Subject'],events.map(entry =>
          [esc(stamp(entry.at)),esc(entry.actor),esc(entry.action),esc(entry.subject)])) +
          state().activity.filter(event => event.message.startsWith('Membership renewed') && event.date >= from && event.date <= through)
            .map(event => '<p>' + esc(dateText(event.date,state().settings) + ' · ' + event.message) + '</p>').join('');
      }
    }
  }
  function render() {
    if (!body) return;
    const active = body.contains(document.activeElement) ? document.activeElement : null;
    const staff = account();
    if (!staff) {
      body.innerHTML = '<p>Choose a sample role to see its permitted operations.</p>' +
        '<p class="muted">Browser demo simulation: sample credentials stay unencrypted in browser localStorage for evaluation only. Native desktop Live builds encrypt records on disk (ChaCha20-Poly1305 + DPAPI/passphrase) and enforce PBKDF2-HMAC-SHA256 staff roles.</p><div class="tools">' +
        records().staff.filter(entry => entry.id.startsWith('demo.') && entry.enabled)
          .map(entry => button('Continue as ' + roles[entry.role],'demo-role',entry.id)).join('') +
        '</div>' + form(input('Username','username','text') + input('Password','password','password'),'sign-in','Sign in') + notice;
    } else {
      body.innerHTML = '<div class="ops-heading"><span>' + esc(staff.name + ' · ' + roles[staff.role]) +
        '</span>' + button('Sign out','sign-out') + '</div><div class="segments" aria-label="Operations views">' +
        sections[staff.role].map(tab => button(tab,'view',tab,view === tab ? 'selected' : '')).join('') +
        '</div>' + notice + panel(staff);
    }
    if (active) {
      const equivalent = [...body.querySelectorAll('button')].find(candidate =>
        candidate.dataset.operation === active.dataset.operation && candidate.textContent === active.textContent);
      (equivalent ?? body.querySelector('.segments .selected, button, input'))?.focus({preventScroll:true});
    }
  }
  function fail(error) {
    const label = body?.querySelector('.ops-error');
    if (!label) return;
    label.hidden = false;
    label.textContent = error instanceof DOMException ? 'Browser storage is unavailable. Allow local storage and try again.' : error.message;
  }
  const click = {
    'demo-role': id => {
      if (!records().staff.some(entry => entry.id === id && id.startsWith('demo.') && entry.enabled)) throw Error('Sample role unavailable.');
      staffId = id;
      setView(sections[account().role][0]);
    },
    'sign-out': () => { visitToken++; staffId = undefined; render(); },
    view: tab => { if (!sections[account()?.role]?.includes(tab)) throw Error('You do not have permission for this operation.'); setView(tab); },
    'check-out': id => {
      const staff = can('OWNER','FRONT_DESK');
      update(draft => {
        const visit = draft.operations.visits.find(entry => entry.id === id && entry.checkedOut === null);
        if (!visit) throw Error('This visit is already closed or unavailable.');
        visit.checkedOut = Math.max(visit.checkedIn,Date.now());
        audit(draft,staff,'Member checked out',visit.member);
      });
      visitSelection = undefined;
      render();
    },
    'attendance-csv': () => {
      can('OWNER','FRONT_DESK');
      download('gymstack-attendance.csv','text/csv;charset=utf-8',serializeCsv(
        ['Member','Check-in','Check-out','Status'],history().map(v =>
          [v.member,stamp(v.checkedIn),stamp(v.checkedOut),v.checkedOut === null ? 'Checked in' : 'Completed'])));
    },
    'toggle-staff': id => {
      const staff = can('OWNER');
      update(draft => {
        const target = draft.operations.staff.find(entry => entry.id === id && entry.role !== 'OWNER');
        if (!target) throw Error('Choose a staff account.');
        target.enabled = !target.enabled;
        audit(draft,staff,target.enabled ? 'Staff account enabled' : 'Staff account disabled',target.name);
      });
      render();
    },
    'remove-slot': id => {
      const staff = can('OWNER','FRONT_DESK');
      update(draft => {
        const slot = draft.operations.slots.find(entry => entry.id === id);
        if (!slot) throw Error('The schedule entry is unavailable.');
        draft.operations.slots = draft.operations.slots.filter(entry => entry.id !== id);
        audit(draft,staff,'Trainer schedule removed',slot.trainer);
      });
      render();
    }
  };
  const submit = {
    range: data => {
      if (data.from > data.through) throw Error('Choose a valid date range.');
      from = data.from;
      through = data.through;
      render();
    },
    'sign-in': async (data, token) => {
      const staff = records().staff.find(entry => entry.username === data.username.trim().toLowerCase() && entry.enabled && entry.hash);
      const hash = await passwordHash(data.password,staff?.salt ?? Array(16).fill(0));
      if (token !== visitToken) return;
      if (!staff || hash.reduce((difference,value,index) => difference | (value ^ staff.hash[index]),0)) {
        throw Error('Incorrect username or password.');
      }
      staffId = staff.id;
      setView(sections[staff.role][0]);
    },
    'check-in': data => {
      const staff = can('OWNER','FRONT_DESK');
      const member = state().members.find(entry => entry.id === data.member);
      if (!member) throw Error('Choose a member.');
      update(draft => {
        if (draft.operations.visits.some(entry => entry.memberId === member.id && entry.checkedOut === null)) {
          throw Error('This member is already checked in.');
        }
        draft.operations.visits.push({id:crypto.randomUUID(),memberId:member.id,member:member.name,checkedIn:Date.now(),checkedOut:null});
        audit(draft,staff,'Member checked in',member.name);
      });
      render();
    },
    schedule: data => {
      const staff = can('OWNER','FRONT_DESK');
      const trainer = state().trainers.find(entry => entry.id === data.trainer);
      if (!trainer) throw Error('Choose a trainer.');
      const starts = localInstant(data.date,data.start,zone());
      const ends = localInstant(data.date,data.end,zone());
      if (ends <= starts || !['Available','Unavailable'].includes(data.availability)) throw Error('Choose a valid availability period.');
      update(draft => {
        if (draft.operations.slots.some(entry => entry.trainerId === trainer.id && entry.starts < ends && entry.ends > starts)) {
          throw Error('The trainer already has a schedule entry in that period.');
        }
        draft.operations.slots.push({id:crypto.randomUUID(),trainerId:trainer.id,trainer:trainer.name,starts,ends,
          availability:data.availability});
        audit(draft,staff,'Trainer schedule added',trainer.name);
      });
      render();
    },
    'add-staff': async (data, token) => {
      const staff = can('OWNER');
      const username = data.username.trim().toLowerCase();
      const name = data.name.trim();
      const trainer = data.role === 'TRAINER' ? state().trainers.find(entry => entry.id === data.trainer) : null;
      if (!/^[a-z0-9][a-z0-9._-]{2,47}$/.test(username) || !name || name.length > 60 ||
          data.password.length < 12 || data.password.length > 256 || !['FRONT_DESK','TRAINER'].includes(data.role) ||
          (data.role === 'TRAINER' && !trainer)) throw Error('Enter a valid account, password of 12–256 characters and linked trainer if required.');
      const salt = Array.from(crypto.getRandomValues(new Uint8Array(16)));
      const hash = await passwordHash(data.password,salt);
      if (token !== visitToken) return;
      can('OWNER');
      update(draft => {
        if (draft.operations.staff.some(entry => entry.username === username)) throw Error('That username is already in use.');
        draft.operations.staff.push({id:crypto.randomUUID(),username,name,role:data.role,trainerId:trainer?.id,enabled:true,salt,hash});
        audit(draft,staff,'Staff account created',name);
      });
      render();
    },
    renew: data => {
      const staff = can('OWNER','FRONT_DESK');
      const prior = eligible().find(term => term.id === data.term);
      const plan = state().plans.find(entry => entry.id === data.plan && entry.offered);
      if (!prior || !plan) throw Error('Choose an eligible renewal and an offered plan.');
      const start = prior.end < day() ? day() : offset(prior.end,1);
      const end = expiry(start,plan.months);
      const id = crypto.randomUUID();
      const member = state().members.find(entry => entry.id === prior.member);
      update(draft => {
        if (draft.subscriptions.some(term => term.member === member.id && term.start <= end && term.end >= start)) {
          throw Error('These dates overlap the member’s existing membership.');
        }
        draft.subscriptions.push({id,member:member.id,plan:plan.id,start,end,fee:plan.fee,currency:plan.currency});
        draft.activity.unshift({date:day(),view:'Memberships',id,
          message:'Membership renewed — ' + member.name + ' · ' + plan.name + ' · ' + actorName(staff)});
        draft.activity = draft.activity.slice(0,50);
      });
      refresh();
    }
  };
  function selectVisit(row) {
    visitSelection = row.dataset.visit;
    for (const item of body.querySelectorAll('[data-visit]')) item.classList.toggle('selected-record', item === row);
    const checkout = body.querySelector('#ops-check-out');
    checkout.dataset.operationId = visitSelection;
    checkout.disabled = false;
  }
  function onKeyDown(event) {
    const row = event.target.closest('[data-visit]');
    if (row && ['Enter',' '].includes(event.key)) {
      event.preventDefault();
      selectVisit(row);
      body.querySelector('#ops-check-out').focus();
    }
  }
  function onClick(event) {
    const row = event.target.closest('[data-visit]');
    if (row) { selectVisit(row); return; }
    const control = event.target.closest('[data-operation]');
    if (!control) return;
    try { click[control.dataset.operation](control.dataset.operationId); }
    catch (error) { fail(error); }
  }
  async function onSubmit(event) {
    const operation = event.target.dataset.opsForm;
    if (!operation) return;
    event.preventDefault();
    const data = Object.fromEntries(new FormData(event.target));
    if (event.submitter) event.submitter.disabled = true;
    const token = visitToken;
    try { await submit[operation](data, token); }
    catch (error) { if (token === visitToken) fail(error); }
    finally {
      if (event.submitter) event.submitter.disabled = false;
      if (event.target.elements.password) event.target.elements.password.value = '';
    }
  }
  return { mount, leave };
}
