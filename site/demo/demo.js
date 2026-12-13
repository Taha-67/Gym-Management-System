import { today, offset, expiry, dateText, money, methods, statuses, status, currentMemberStatus,
  makeDemo, loadWorkspace, persist, report } from './workspace.js';

const $ = selector => document.querySelector(selector);
const screen = $('#screen');
const dialog = $('#dialog');
const body = $('#dialog-body');
const links = ['Dashboard','Members','Trainers','Memberships','Payments','Plans'];
let state = loadWorkspace();
let route = { view:'Dashboard', filter:'' };
let back = [], forward = [], period = '6';
const esc = value => String(value ?? '').replace(/[&<>"']/g, ch => ({
  '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'
})[ch]);
const byId = (collection,id,workspace=state) => workspace[collection].find(record => record.id===id);
const name = id => byId('members',id)?.name ?? 'Archived member';
const plan = id => byId('plans',id)?.name ?? 'Archived plan';
const paid = id => state.payments.find(record => record.subscription===id);
const shortDate = date => dateText(date).split(' ').slice(0,2).join(' ');
const btn = (label,action,id='',classes='') => '<button type="button" class="'+classes+
  '" data-action="'+action+'" data-id="'+esc(id)+'">'+esc(label)+'</button>';
const options = (items,value) => items.map(([key,label])=>'<option value="'+esc(key)+'"'+
  (String(key)===String(value)?' selected':'')+'>'+esc(label)+'</option>').join('');
const select = (field,title,items,value,placeholder='') => {
  const id = 'dialog-field-'+field;
  return '<div class="field"><label for="'+id+'">'+title+'</label><select id="'+id+'" name="'+field+'"'+
    (placeholder?' required><option value="" disabled'+(value?'':' selected')+'>'+placeholder+'</option>':'>')+
    options(items,value)+'</select></div>';
};
const input = (field,title,value='',type='text',attrs='') => '<label>'+title+'<input name="'+field+
  '" type="'+type+'" value="'+esc(value)+'" '+attrs+'></label>';
const table = (columns,rows) => '<div class="table-wrap"><table><thead><tr>'+columns.map(c=>'<th scope="col">'+c+'</th>').join('')+
  '</tr></thead><tbody>'+ (rows.length?rows.map(row=>'<tr>'+row.map(cell=>'<td>'+cell+'</td>').join('')+'</tr>').join(''):
  '<tr><td colspan="'+columns.length+'">No matching records.</td></tr>')+'</tbody></table></div>';
const hero = (title, description, actions) => '<div class="hero-layout"><header class="banner"><div class="banner-copy"><h1>'+esc(title)+
  '</h1><p>'+description.split('\n').map(esc).join('<br>')+'</p></div></header><div class="banner-actions">'+actions+'</div></div>';
const show = (title,html) => {
  $('#dialog-title').textContent=title;
  body.innerHTML=html;
  if (!dialog.open) dialog.showModal();
  (body.querySelector('input, select, button') ?? $('#close')).focus();
};
function navigate(view,filter='') {
  if (route.view===view && route.filter===filter) return;
  back.push(route);
  forward=[];
  route={view,filter};
  render();
  screen.focus();
}
function travel(from,to) {
  if (!from.length) return;
  to.push(route);
  route=from.pop();
  render();
  screen.focus();
}
function change(message,view,id,operation) {
  const draft=structuredClone(state);
  operation(draft);
  draft.activity.unshift({message,date:today(),view,id});
  persist(draft);
  state=draft;
  dialog.close();
  render();
  screen.focus();
  $('#announcement').textContent=message;
}
function form(title,fields,submit,operation) {
  show(title,'<form><div class="fields">'+fields+'</div><p role="alert" hidden></p><footer>'+
    btn('Cancel','close')+'<button class="primary" type="submit">'+submit+'</button></footer></form>');
  body.querySelector('form').addEventListener('submit',event=>{
    event.preventDefault();
    try { operation(new FormData(event.currentTarget)); }
    catch(error) {
      const message=body.querySelector('[role=alert]');
      message.hidden=false;
      message.textContent=error instanceof DOMException?'Browser storage is unavailable. Allow local storage and try again.':error.message;
    }
  });
}
const panel = (title,content) => '<section class="panel"><h2>'+title+'</h2>'+content+'</section>';
const metric = (title,value,note) => panel(title,'<p class="metric">'+value+'</p><small>'+note+'</small>');
const assigned = id => state.members.filter(m=>m.trainer===id).length;
const activityRow = (item,index) => '<button class="activity-row" data-action="activity-record" data-id="'+index+'"><span>'+esc(item.message)+'</span><time datetime="'+item.date+'">'+shortDate(item.date)+'</time></button>';

function dashboard() {
  const date=today();
  const statusesHtml=statuses.map(kind=>{
    const count=state.members.filter(m=>currentMemberStatus(state,m.id)===kind).length;
    const share=state.members.length?Math.round(count/state.members.length*100):0;
    return '<button data-action="filter-members" data-id="'+kind+'"><span>'+kind+'</span><span>'+count+' · '+share+'%</span></button>';
  }).join('');
  const groups=report(state.payments,period);
  const total=groups.reduce((sum,m)=>sum+m.total,0);
  const highest=Math.max(1,...groups.map(m=>m.total));
  const chart=groups.map(group=>{
    const label=new Intl.DateTimeFormat('en',{month:'short',timeZone:'UTC'}).format(new Date(group.month+'-01T00:00:00Z'));
    return '<button type="button" data-action="month" data-id="'+group.month+'" aria-label="'+label+' '+group.month.slice(0,4)+', '+money(group.total)+', '+
      group.records.length+' payments"><span class="bar" style="--bar-height:'+Math.round(group.total/highest*76)+'%"></span><span>'+label+'</span></button>';
  }).join('');
  const queue=state.subscriptions.filter(s=>status(s,date)==='Expiring').sort((a,b)=>a.end.localeCompare(b.end));
  const later=state.subscriptions.filter(s=>s.end>offset(date,7)).sort((a,b)=>a.end.localeCompare(b.end))[0];
  const queueRows=queue.slice(0,5).map(s=>{
    const payment=paid(s.id);
    const remaining=Math.round((Date.parse(s.end)-Date.parse(date))/86400000);
    return '<div class="renewal-row"><div><b>'+esc(name(s.member))+'</b><small>'+esc(plan(s.plan))+' · '+shortDate(s.end)+'</small></div>'+
      (payment?'<span class="paid" title="Fee recorded">Paid</span>':btn('Pay','pay',s.id,'pay'))+
      '<span class="days">'+(remaining===0?'Today':remaining+' '+(remaining===1?'day':'days'))+'</span>'+btn('Renew','renew',s.id)+'</div>';
  }).join('');
  const unpaid=state.subscriptions.filter(s=>!paid(s.id)).length;
  return hero('Gym overview','Your gym at a glance.',
    btn(dateText(date),'calendar','', 'calendar-action')+
    '<select id="quick" aria-label="Quick actions"><option value="">Quick actions</option><option value="new-member">Register member</option><option value="new-subscription">Add subscription</option><option value="pick-payment">Record fee</option></select>')+
    '<div class="dashboard-grid"><div><div class="summary-row">'+metric('Members',state.members.length,state.members.filter(m=>m.trainer).length+' with a trainer')+
    metric('Trainers',state.trainers.length,state.trainers.filter(t=>assigned(t.id)).length+' with assignments')+
    panel('Memberships','<p class="metric">'+state.subscriptions.length+'</p><div class="statuses">'+statusesHtml+'</div>')+
    '</div><section class="panel"><div class="panel-head"><h2>Revenue overview</h2><select id="period" aria-label="Revenue period">'+
    options([['3','Last 3 months'],['6','Last 6 months'],['12','Last 12 months'],['all','All history']],period)+'</select></div>'+
    '<p class="metric">'+money(state.payments.reduce((sum,p)=>sum+p.amount,0))+' <small>All-time revenue</small></p>'+
    '<p class="muted">Selected period · <strong class="amount">'+money(total)+'</strong></p><div class="chart">'+chart+'</div></section></div>'+
    '<section class="panel queue"><div class="panel-head"><h2>Renewal queue</h2><span title="All unpaid subscriptions in this workspace">'+btn('Unpaid ('+unpaid+')','filter-subscriptions','Unpaid')+'</span>'+
    btn('View all ('+queue.length+')','filter-subscriptions','Expiring')+'</div>'+queueRows+
    (queue.length<5?'<p class="muted">Renewal outlook · '+(later?'Next after the queue '+dateText(later.end):'No later expirations scheduled')+'</p>':'')+
    '<div class="renewal-foot"><span>'+queue.length+' pending</span><span>Next due · '+(queue.length?shortDate(queue[0].end):'—')+'</span></div></section></div>'+
    '<section class="panel activity"><div class="panel-head"><h2>Recent activity</h2>'+btn('View all','activity')+'</div>'+
    state.activity.slice(0,4).map(activityRow).join('')+'</section>';
}

function memberIdentity(memberName) {
  const words = memberName.trim().split(/\s+/);
  const initials = words[0][0] + (words.length > 1 ? words.at(-1)[0] : '');
  return '<span class="record-identity"><span class="record-avatar" aria-hidden="true">'+esc(initials)+
    '</span><span>'+esc(memberName)+'</span></span>';
}

function trainerLoad(trainer) {
  const used = assigned(trainer.id);
  const scaled = Math.min(1, used / trainer.capacity) * 5;
  const bars = Array.from({length:5}, (_, index) => {
    const part = scaled - index;
    const tone = part >= .85 ? 'filled' : part > .15 ? 'partial' : 'empty';
    return '<span class="'+tone+'"></span>';
  }).join('');
  return '<span class="record-load"><span class="load-meter" aria-hidden="true">'+bars+'</span>'+
    '<span class="load-ratio"><span>'+used+'</span> / <span>'+trainer.capacity+'</span></span></span>';
}

function records() {
  switch(route.view) {
    case 'Members': {
      const list=state.members.filter(m=>!route.filter||currentMemberStatus(state,m.id)===route.filter);
      const current=state.members.filter(m=>['Active','Expiring'].includes(currentMemberStatus(state,m.id))).length;
      return hero('Members',state.members.length+' registered members\n'+current+' current memberships',btn('Register member','new-member'))+
        '<div class="tools"><select id="filter" aria-label="Member status filter">'+options([['','All statuses'],...statuses.map(s=>[s,s])],route.filter)+'</select></div>'+
        panel('Directory',table(['Member','Trainer','Membership status','Actions'],list.map(m=>[memberIdentity(m.name),esc(byId('trainers',m.trainer)?.name??'Unassigned'),
          currentMemberStatus(state,m.id),btn('Edit','edit-member',m.id)+btn('Allocate trainer','allocate',m.id)])));
    }
    case 'Trainers':
      return hero('Trainers','Manage trainer capacity\nand see who is assigned to each coach.',btn('Add trainer','new-trainer'))+
        panel('Trainer roster',table(['Trainer','Specialty','Capacity','Actions'],state.trainers.map(t=>[
          esc(t.name),esc(t.specialty),trainerLoad(t),btn('Edit','edit-trainer',t.id)+btn('Roster','roster',t.id)])));
    case 'Memberships': {
      const filters=['Active','Expiring','Expired','Upcoming','Unpaid'];
      const list=state.subscriptions.filter(s=>!route.filter || (route.filter==='Unpaid'?!paid(s.id):status(s)===route.filter));
      return hero('Memberships','Start or renew a subscription\nand review its payment status.',btn('Add subscription','new-subscription'))+
        '<div class="tools"><select id="filter" aria-label="Subscription status filter">'+options([['','All subscriptions'],...filters.map(s=>[s,s])],route.filter)+'</select></div>'+
        panel('Subscriptions',table(['Member','Plan','End date','Status','Actions'],list.map(s=>[
          esc(name(s.member)),esc(plan(s.plan)),dateText(s.end),status(s)+' · '+(paid(s.id)?'Paid':'Unpaid'),
          btn('Details','subscription',s.id)+(!paid(s.id)?btn('Pay','pay',s.id,'pay'):'')+btn('Renew','renew',s.id)])));
    }
    case 'Payments':
      return hero('Payments','Review recorded fees,\npayment methods and receipts.',btn('Record fee','pick-payment'))+
        panel('Collection history',paymentTable(state.payments));
    case 'Plans':
      return hero('Plans','Set the fee and duration\nfor plans available to members.',btn('Add plan','new-plan'))+
        panel('Membership plans',table(['Plan','Term','Fee','Status','Actions'],state.plans.map(p=>[
          esc(p.name),p.months+' mo',money(p.fee),p.offered?'Offered':'Archived',btn('Edit','edit-plan',p.id)])));
  }
}
const paymentTable = payments => table(['Member','Recorded on','Amount','Method','Receipt'],
  [...payments].sort((a,b)=>b.date.localeCompare(a.date)).map(p=>[esc(name(byId('subscriptions',p.subscription)?.member)),
    dateText(p.date),money(p.amount),esc(p.method),btn('Receipt','receipt',p.id)]));

function render() {
  $('#navigation').innerHTML=links.map(view=>'<button data-action="navigate" data-id="'+view+'"'+
    (view===route.view?' aria-current="page"':'')+'>'+view+'</button>').join('');
  $('#back').disabled=!back.length;
  $('#forward').disabled=!forward.length;
  const renewalAlert=$('#renewal-alert');
  renewalAlert.hidden=!state.settings.notifications;
  renewalAlert.textContent=state.subscriptions.filter(s=>status(s)==='Expiring').length+' due';
  renewalAlert.setAttribute('aria-label',renewalAlert.textContent+' for renewal');
  screen.innerHTML=route.view==='Dashboard'?dashboard():records();
}

function memberForm(id) {
  const member=byId('members',id);
  form(member?'Edit member':'Register member', input('name','Fictional name',member?.name,'text','required maxlength="60"')+
    input('contact','Demo contact reference',member?.contact,'text','maxlength="65"'), 'Save member', data=>{
    const memberId=id||crypto.randomUUID();
    const label=data.get('name').trim();
    if(!label) throw Error('Enter a fictional member name.');
    change((member?'Member updated':'Member registered')+' · '+label,'Members',memberId,draft=>{
      const fields={name:label,contact:data.get('contact')};
      if(member) Object.assign(byId('members',memberId,draft),fields);
      else draft.members.push({id:memberId,...fields,trainer:''});
    });
  });
}
function trainerForm(id) {
  const trainer=byId('trainers',id);
  form(trainer?'Edit trainer':'Add trainer',input('name','Fictional name',trainer?.name,'text','required maxlength="60"')+
    input('specialty','Specialty',trainer?.specialty,'text','required maxlength="60"')+
    input('capacity','Member capacity',trainer?.capacity??5,'number','required min="1" max="100"'),'Save trainer',data=>{
    const trainerId=id||crypto.randomUUID();
    const capacity=Number(data.get('capacity'));
    if(capacity<assigned(trainerId)) throw Error('Capacity must cover the currently assigned members.');
    const name=data.get('name').trim(),specialty=data.get('specialty').trim();
    if(!name||!specialty) throw Error('Enter a fictional name and specialty.');
    change('Trainer saved · '+name,'Trainers',trainerId,draft=>{
      if(trainer) Object.assign(byId('trainers',trainerId,draft),{name,specialty,capacity});
      else draft.trainers.push({id:trainerId,name,specialty,capacity});
    });
  });
}
function allocate(id) {
  const member=byId('members',id);
  form('Allocate trainer · '+member.name,select('trainer','Trainer', [['','Unassigned'],...state.trainers.map(t=>
    [t.id,t.name+' · '+assigned(t.id)+' / '+t.capacity])],member.trainer),'Save allocation',data=>{
    const trainer=byId('trainers',data.get('trainer'));
    if(trainer&&trainer.id!==member.trainer&&assigned(trainer.id)>=trainer.capacity) throw Error('That trainer is at capacity.');
    change('Trainer allocation updated · '+member.name,'Members',id,draft=>{
      byId('members',id,draft).trainer=trainer?.id??'';
    });
  });
}
function planForm(id) {
  const current=byId('plans',id);
  form(current?'Edit plan':'Add plan',input('name','Plan name',current?.name,'text','required maxlength="60"')+
    input('months','Term in months',current?.months??1,'number','required min="1" max="24"')+
    input('fee','Fee in INR',current?.fee??1500,'number','required min=".01" max="1000000" step=".01"')+
    '<label><input type="checkbox" name="offered" '+(!current||current.offered?'checked':'')+'> Offer this plan</label>','Save plan',data=>{
    const planId=id||crypto.randomUUID();
    const fields={name:data.get('name').trim(),months:Number(data.get('months')),fee:Number(data.get('fee')),offered:data.has('offered')};
    if(!fields.name) throw Error('Enter a plan name.');
    change('Plan saved · '+fields.name,'Plans',planId,draft=>{
      if(current) Object.assign(byId('plans',planId,draft),fields);
      else draft.plans.push({id:planId,...fields});
    });
  });
}
function subscriptionForm(old) {
  const offered=state.plans.filter(p=>p.offered);
  if (!offered.length || !state.members.length) {
    show('Add subscription','<p>An offered plan and a member are required.</p>');
    return;
  }
  const last=old&&state.subscriptions.filter(s=>s.member===old.member).sort((a,b)=>b.end.localeCompare(a.end))[0];
  const start=last&&last.end>=today()?offset(last.end,1):today();
  form(old?'Renew · '+name(old.member):'Add subscription',
    (old?'':select('member','Member',state.members.map(m=>[m.id,m.name]),'','Choose a member'))+
    select('plan','Plan',offered.map(p=>[p.id,p.name+' · '+money(p.fee)]),offered.find(p=>p.id===old?.plan)?.id,'Choose a plan')+
    input('start','Start date',start,'date','required'),'Save subscription',data=>{
    const member=old?.member??data.get('member');
    const selected=byId('plans',data.get('plan'));
    const begins=data.get('start'),end=expiry(begins,selected.months);
    if(state.subscriptions.some(s=>s.member===member&&s.start<=end&&s.end>=begins)) throw Error('This term overlaps an existing subscription.');
    if(old&&begins<start) throw Error('Select a date on or after the next available start.');
    const id=crypto.randomUUID();
    change((old?'Subscription renewed':'Subscription added')+' · '+name(member),'Memberships',id,draft=>{
      draft.subscriptions.push({id,member,plan:selected.id,start:begins,end,fee:selected.fee});
    });
  });
}
function recordPayment(id) {
  const unpaid=state.subscriptions.filter(s=>!paid(s.id));
  if (!unpaid.length) { show('Record fee','<p>All subscription fees have been recorded.</p>'); return; }
  form('Record fee',select('subscription','Subscription',unpaid.map(s=>[s.id,name(s.member)+' · '+plan(s.plan)+' · '+dateText(s.start)+' · '+money(s.fee)]),unpaid.find(s=>s.id===id)?.id,'Choose a subscription')+
    input('date','Payment date',today(),'date','required max="'+today()+'"')+
    select('method','Payment method',methods.map(m=>[m,m]),state.settings.method),'Save payment',data=>{
    const subscription=byId('subscriptions',data.get('subscription'));
    if(paid(subscription.id)) throw Error('A payment is already recorded.');
    const record={id:crypto.randomUUID(),subscription:subscription.id,amount:subscription.fee,date:data.get('date'),method:data.get('method')};
    change('Payment recorded · '+name(subscription.member),'Payments',record.id,draft=>draft.payments.push(record));
  });
}
function previewReceipt(record) {
  const term=byId('subscriptions',record.subscription);
  show('Payment receipt','<p>'+esc(state.settings.gym)+' · Demo receipt</p><p class="metric">'+money(record.amount)+
    '</p><dl><dt>Member</dt><dd>'+esc(name(term?.member))+'</dd><dt>Plan</dt><dd>'+esc(plan(term?.plan))+
    '</dd><dt>Payment</dt><dd>'+dateText(record.date)+' · '+esc(record.method)+'</dd><dt>Reference</dt><dd>'+esc(record.id)+'</dd></dl>');
}
function calendar(date=today()) {
  const days=['Sun','Mon','Tue','Wed','Thu','Fri','Sat'];
  show('Daily schedule','<label for="schedule-date">Choose a day</label> <input id="schedule-date" type="date" value="'+date+'"><div id="schedule"></div>');
  const update=()=>{
    const selected=$('#schedule-date').value;
    if(!selected) return;
    const day=days[new Date(selected+'T00:00:00Z').getUTCDay()];
    const hours=state.settings.days.split(',').map(day=>day.trim()).includes(day)?esc(state.settings.opens)+' – '+esc(state.settings.closes):'Closed';
    const starts=state.subscriptions.filter(s=>s.start===selected);
    const ends=state.subscriptions.filter(s=>s.end===selected);
    const fees=state.payments.filter(p=>p.date===selected);
    $('#schedule').innerHTML='<p class="metric">'+hours+'</p><p>'+esc(state.settings.branch)+' · '+dateText(selected)+'</p><ul>'+
      starts.map(s=>'<li>Starts · '+esc(name(s.member))+'</li>').join('')+ends.map(s=>'<li>Expires · '+esc(name(s.member))+'</li>').join('')+
      fees.map(p=>'<li>Fee recorded · '+money(p.amount)+'</li>').join('')+
      (!starts.length&&!ends.length&&!fees.length?'<li>No subscription or payment activity for this date.</li>':'')+'</ul>';
  };
  $('#schedule-date').addEventListener('change',update);
  update();
}
function settings() {
  const s=state.settings;
  form('Workspace settings',input('gym','Gym name',s.gym,'text','required maxlength="80"')+
    input('branch','Branch',s.branch,'text','required maxlength="80"')+input('address','Location',s.address,'text','maxlength="120"')+
    input('days','Opening days, comma-separated',s.days,'text','maxlength="40"')+input('opens','Opens',s.opens,'time','required')+
    input('closes','Closes',s.closes,'time','required')+select('method','Default payment method',methods.map(m=>[m,m]),s.method)+
    '<label><input name="notifications" type="checkbox" '+(s.notifications?'checked':'')+'> Include renewals in workspace summary</label>',
    'Save preferences',data=>{
      if(data.get('opens')>=data.get('closes')) throw Error('Closing time must be after opening time.');
      const days=data.get('days').split(',').map(day=>day.trim()).filter(Boolean);
      if(days.some(day=>!['Mon','Tue','Wed','Thu','Fri','Sat','Sun'].includes(day))) throw Error('Use weekday names such as Mon, Tue and Sat.');
      change('Workspace preferences saved','Settings','',draft=>{
        draft.settings={...Object.fromEntries(data),days:days.join(', '),notifications:data.has('notifications')};
      });
    });
}
function subscriptionDetails(s) {
  show('Subscription · '+name(s.member),'<p>'+esc(plan(s.plan))+' · '+dateText(s.start)+' – '+dateText(s.end)+
    '</p><p>'+status(s)+' · '+(paid(s.id)?'Paid':'Unpaid')+'</p><div class="tools">'+
    (paid(s.id)?btn('Receipt','receipt',paid(s.id).id):btn('Pay','pay',s.id,'pay'))+btn('Renew','renew',s.id)+'</div>');
}
function search() {
  const query=$('#search').value.trim().toLocaleLowerCase();
  show('Search results',query?'<div class="tools">'+Object.entries({members:'edit-member',trainers:'edit-trainer',plans:'edit-plan',payments:'receipt'})
    .flatMap(([key,action])=>state[key].map(record=>[record,action,record.name??'Receipt · '+name(byId('subscriptions',record.subscription)?.member)]))
    .filter(([record,action,label])=>(label+' '+record.id).toLocaleLowerCase().includes(query)).slice(0,18)
    .map(([record,action,label])=>btn(label,action,record.id)).join('')+'</div>':'<p>Enter a name or record reference.</p>');
  if(query&&!body.querySelector('button')) body.innerHTML='<p>No matching records.</p>';
}
function openActivity(item) {
  const lookup={Members:['members',memberForm],Trainers:['trainers',trainerForm],Plans:['plans',planForm],
    Memberships:['subscriptions',id=>subscriptionDetails(byId('subscriptions',id))],
    Payments:['payments',id=>previewReceipt(byId('payments',id))]};
  if(item.view==='Settings') {settings();return;}
  const [key,open]=lookup[item.view];
  if(byId(key,item.id)) open(item.id);
  else show('Activity details','<p>'+esc(item.message)+' · '+dateText(item.date)+'</p>');
}
const actions={
  navigate:navigate,'filter-members':id=>navigate('Members',id),'filter-subscriptions':id=>navigate('Memberships',id),
  close:()=>dialog.close(),'new-member':()=>memberForm(),'edit-member':memberForm,
  'new-trainer':()=>trainerForm(),'edit-trainer':trainerForm,allocate,
  roster:id=>show('Trainer roster · '+byId('trainers',id).name,'<ul>'+state.members.filter(m=>m.trainer===id).map(m=>'<li>'+esc(m.name)+'</li>').join('')+'</ul>'),
  'new-plan':()=>planForm(),'edit-plan':planForm,'new-subscription':()=>subscriptionForm(),
  renew:id=>subscriptionForm(byId('subscriptions',id)),subscription:id=>subscriptionDetails(byId('subscriptions',id)),
  'pick-payment':()=>recordPayment(),pay:recordPayment,receipt:id=>previewReceipt(byId('payments',id)),calendar:()=>calendar(),
  month:id=>{
    const group=report(state.payments,period).find(m=>m.month===id);
    show('Monthly collections · '+id,'<p class="metric">'+money(group.total)+'</p><p>'+group.records.length+
      ' recorded payments</p>'+paymentTable(group.records));
  },
  activity:()=>show('Activity history',state.activity.map(activityRow).join('')),
  'activity-record':id=>openActivity(state.activity[Number(id)])
};
document.addEventListener('click',event=>{
  const button=event.target.closest('button[data-action]');
  if(button) actions[button.dataset.action]?.(button.dataset.id);
});
screen.addEventListener('change',event=>{
  const {id,value}=event.target;
  if(id==='period') {period=value;render();$('#period').focus();}
  if(id==='filter') {navigate(route.view,value);$('#filter').focus();}
  if(id==='quick'&&value) {event.target.value='';actions[value]();}
});
$('#settings').addEventListener('click',settings);
$('#close').addEventListener('click',()=>dialog.close());
$('#back').addEventListener('click',()=>travel(back,forward));
$('#forward').addEventListener('click',()=>travel(forward,back));
$('#search').addEventListener('keydown',event=>{
  if(event.key!=='Enter') return;
  event.preventDefault();
  search();
});
$('#reset').addEventListener('click',()=>{
  show('Reset Demo','<p>Replace the fictional records and preferences stored in this browser?</p><div class="tools">'+
    btn('Cancel','close')+'<button class="primary" id="confirm-reset">Reset fictional records</button></div>');
  $('#confirm-reset').addEventListener('click',()=>{
    const fresh=makeDemo();
    try {persist(fresh);} catch {body.insertAdjacentHTML('beforeend','<p role="alert">Browser storage is unavailable.</p>');return;}
    state=fresh;
    back=[];forward=[];route={view:'Dashboard',filter:''};
    dialog.close();render();
    screen.focus();
    $('#announcement').textContent='Demo records reset.';
  });
});
document.addEventListener('keydown',event=>{
  if(!dialog.open&&(event.ctrlKey||event.metaKey)&&event.key.toLowerCase()==='k'){
    event.preventDefault();$('#search').focus();
  }
  if(!dialog.open&&event.altKey&&['ArrowLeft','ArrowRight'].includes(event.key)){
    event.preventDefault();
    if(event.key==='ArrowLeft') travel(back,forward);
    else travel(forward,back);
  }
});
render();
