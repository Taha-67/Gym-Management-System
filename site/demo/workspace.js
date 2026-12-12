const key = 'gymstack-showcase-demo-v1';
export const today = () => {
  const now = new Date();
  return new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
};
export function offset(date, days) {
  const value = new Date(date + 'T00:00:00Z');
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}
export function expiry(start, months) {
  const value = new Date(start + 'T00:00:00Z');
  const date = value.getUTCDate();
  value.setUTCDate(1);
  value.setUTCMonth(value.getUTCMonth() + months + 1, 0);
  value.setUTCDate(Math.min(date, value.getUTCDate()));
  return offset(value.toISOString().slice(0, 10), -1);
}
export const dateText = date => new Intl.DateTimeFormat('en-IN', {dateStyle:'medium',timeZone:'UTC'}).format(new Date(date+'T00:00:00Z'));
export const money = amount => new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR',maximumFractionDigits:2}).format(amount);
export const methods = ['Cash', 'UPI', 'Card', 'Bank transfer', 'Other'];
export const statuses = ['Active','Expiring','Expired','Upcoming','No membership'];
export function status(subscription, date = today()) {
  if (!subscription) return 'No membership';
  if (subscription.start > date) return 'Upcoming';
  if (subscription.end < date) return 'Expired';
  return subscription.end <= offset(date,7) ? 'Expiring' : 'Active';
}
export function currentMemberStatus(state, member) {
  const terms = state.subscriptions.filter(term => term.member === member).sort((a,b) => a.start.localeCompare(b.start));
  return status(terms.find(term => ['Active','Expiring'].includes(status(term))) ??
    terms.find(term => status(term) === 'Upcoming') ?? terms.at(-1));
}
export function makeDemo() {
  const date = today();
  const names = ['Aarav Sen','Maya Dutta','Rohan Das','Ishita Roy','Nikhil Kar','Diya Sanyal','Anika Rao','Vihaan Shah','Meera Paul'];
  const members = names.map((name,i) => ({id:'M'+i,name,contact:'',trainer:i<6?'T'+i%3:''}));
  const trainers = [['Neha Kapoor','Strength',4],['Kabir Sethi','Conditioning',4],['Leena Malik','Mobility',3]].map(([name,specialty,capacity],i) => ({id:'T'+i,name,specialty,capacity}));
  const plans = [{id:'P0',name:'Foundation',months:1,fee:1500,offered:true},{id:'P1',name:'Performance',months:3,fee:3900,offered:true},{id:'P2',name:'All Access',months:6,fee:6900,offered:true}];
  const subscriptions = members.slice(0,8).map((member,i) => {
    const start = offset(date,i<5?-28+i:i===5?-12:i===6?5:-95);
    const plan = plans[i<5?0:1];
    return {id:'S'+i,member:member.id,plan:plan.id,start,end:i<5?offset(date,i):expiry(start,plan.months),fee:plan.fee};
  });
  // Older, non-overlapping terms give the chart meaningful history.
  for (let i=0;i<12;i++) {
    const start=offset(date,-220+i*11);
    subscriptions.push({id:'H'+i,member:members[i%5].id,plan:'P0',start,end:expiry(start,1),fee:1500});
  }
  const payments = subscriptions.filter(s => ['S0','S1','S5'].includes(s.id)||s.id.startsWith('H'))
    .map(s => ({id:'R-'+s.id,subscription:s.id,amount:s.fee,date:s.start,method:'Cash'}));
  return {members,trainers,plans,subscriptions,payments,
    activity:[{message:'Payment recorded · Aarav Sen',date,view:'Payments',id:'R-S0'},{message:'Subscription added · Diya Sanyal',date:offset(date,-12),view:'Memberships',id:'S5'}],
    settings:{gym:'GymStack Demo',branch:'Main branch',address:'Demo location',opens:'06:00',closes:'22:00',days:'Mon, Tue, Wed, Thu, Fri, Sat',method:'Cash',notifications:true}};
}
export function loadWorkspace() {
  try {
    const value = JSON.parse(localStorage.getItem(key));
    if (value && Array.isArray(value.members) && value.settings) return value;
  } catch { /* A fresh Demo is always available. */ }
  return makeDemo();
}
export function persist(state) {
  localStorage.setItem(key,JSON.stringify(state));
}
export function report(payments, period, date=today()) {
  const months = new Map();
  if (period !== 'all') {
    const cursor = new Date(date.slice(0,7)+'-01T00:00:00Z');
    cursor.setUTCMonth(cursor.getUTCMonth()-Number(period)+1);
    while (cursor.toISOString().slice(0,7)<=date.slice(0,7)) {
      months.set(cursor.toISOString().slice(0,7),[]);
      cursor.setUTCMonth(cursor.getUTCMonth()+1);
    }
  }
  payments.forEach(payment => {
    const month=payment.date.slice(0,7);
    if (period==='all'&&!months.has(month)) months.set(month,[]);
    months.get(month)?.push(payment);
  });
  return Array.from(months).sort(([a],[b])=>a.localeCompare(b))
    .map(([month,records])=>({month,records,total:records.reduce((sum,record)=>sum+record.amount,0)}));
}
