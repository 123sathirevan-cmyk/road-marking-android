import pathlib
p = pathlib.Path.home() / "workspace/fivelakh-save-apk/app/src/main/assets/index.html"
s = p.read_text()
def rep(a, b, cnt=1):
    global s
    assert a in s, a[:90]
    s = s.replace(a, b, cnt)

rep("Version 1.9 · Main Account", "Version 2.0 · Balance History Fix")
rep("⭐ Main Account: Slice", "⭐ Main Account: IDBI Bank")
rep('placeholder="Main Account bank name (eg. Slice)"', 'placeholder="Main Account bank name (eg. IDBI Bank)"')

new_cards = '''
<div class="card">
  <h2>🏦 Bank Balance Now</h2>
  <div id="balNow"><div class="note">Bank notification vandhadhum inga latest balance theriyum.</div></div>
  <canvas id="balChart" width="640" height="220" style="width:100%;height:140px;margin-top:10px"></canvas>
  <div class="note">Chart: kadaisi bank balance entries.</div>
</div>

<div class="card">
  <h2>💵 Income / Expense</h2>
  <div class="note">Salary, road-marking work income, selavu — savings total-la seraadhu, thani kanakku.</div>
  <div class="grid" style="margin-top:10px">
    <div><div class="lbl">Indha maasam income</div><div class="num" id="incMonth">₹0</div></div>
    <div><div class="lbl">Indha maasam expense</div><div class="num" id="expMonth">₹0</div></div>
  </div>
  <input type="number" id="cfAmt" inputmode="numeric" placeholder="Amount ₹">
  <input type="text" id="cfNote" placeholder="Note — eg. salary, site work, diesel">
  <div style="display:flex;gap:8px">
    <button style="flex:1" onclick="addCash('income')">➕ Income</button>
    <button class="ghost" style="flex:1" onclick="addCash('expense')">➖ Expense</button>
  </div>
</div>

<div class="card">
  <h2>📅 EMI List</h2>
  <div class="note">EMI name, amount, due date podunga. Adutha 30 naal EMI total-um, main bank balance-la kuraiyudha-nu kaattum.</div>
  <div id="emiSummary" style="margin-top:10px"></div>
  <div id="emiList"></div>
  <input type="text" id="emiName" placeholder="EMI name — eg. LTFS, Moneyview">
  <input type="number" id="emiAmt" inputmode="numeric" placeholder="EMI amount ₹">
  <input type="date" id="emiDate">
  <button onclick="addEmi()">EMI add pannu</button>
</div>

<div class="card">
  <h2>⏰ Daily Saving Reminder</h2>
  <div class="note">Daily indha time-la phone notification varum. App open panna thevai illa.</div>
  <input type="time" id="remTime" value="20:00">
  <button class="ghost" id="remBtn" onclick="toggleReminder()">Reminder ON pannu</button>
  <div class="meta" id="remStatus"></div>
</div>

'''
rep('<div class="card">\n  <h2>📋 History', new_cards + '<div class="card">\n  <h2>📋 History')

rep('<button class="ghost" onclick="exp()">',
    '<button class="ghost" onclick="setPin()">🔒 PIN lock set / change / remove</button>\n  <button class="ghost" onclick="exp()">')
lock = '''
<div id="pinLock" style="display:none;position:fixed;inset:0;z-index:200;background:#071a12;padding:40px 24px;text-align:center">
  <div style="font-size:54px">🔒</div><h1>Savings 5 Lakh</h1>
  <div class="note">PIN podunga Jack</div>
  <input type="password" id="pinInput" inputmode="numeric" placeholder="PIN" style="text-align:center;font-size:22px">
  <button onclick="unlockPin()">Open</button>
</div>
'''
rep('<h1>💰 Savings 5 Lakh</h1>', lock + '<h1>💰 Savings 5 Lakh</h1>')

rep("return JSON.parse(localStorage.getItem(KEY))||{entries:[],targetDate:''}",
    "return JSON.parse(localStorage.getItem(KEY))||{entries:[],targetDate:'',primaryBank:'IDBI Bank',emis:[]}")
rep("catch(e){return{entries:[],targetDate:''}}",
    "catch(e){return{entries:[],targetDate:'',primaryBank:'IDBI Bank',emis:[]}}")
s = s.replace("d.primaryBank||'Slice'", "d.primaryBank||'IDBI Bank'")
s = s.replace("load().primaryBank||'Slice'", "load().primaryBank||'IDBI Bank'")
rep("d.primaryBank=(b||document.getElementById('primaryBank').value).trim()||'Slice';if(d.primaryBank==='All')d.primaryBank='Slice';",
    "d.primaryBank=(b||document.getElementById('primaryBank').value).trim()||'IDBI Bank';if(d.primaryBank==='All')d.primaryBank='IDBI Bank';")

old_same = s[s.index("function sameBank"):s.index("\nfunction applySliceBalance")]
new_same = """function normBank(b){b=(b||'').toLowerCase().replace(/[^a-z]/g,'');
  var alias={axisbank:'axis',idbibank:'idbi',idfcfirstbank:'idfc',statebankofindia:'sbi',statebank:'sbi',punjabnationalbank:'pnb',bankofbaroda:'bob',cityunionbank:'cub',unionbankofindia:'union',indianbank:'indian',canarabank:'canara',kotakmahindrabank:'kotak',hdfcbank:'hdfc',icicibank:'icici',yesbank:'yes',federalbank:'federal',aubank:'au',rblbank:'rbl',bandhanbank:'bandhan',karurvysyabank:'kvb',dcbbank:'dcb',centralbankofindia:'central',bankofindia:'boi',bankofmaharashtra:'maharashtra',ucobank:'uco',karnatakabank:'karnataka',southindianbank:'sib',csbbank:'csb',equitasbank:'equitas',ujjivanbank:'ujjivan',janabank:'jana',esafbank:'esaf',utkarshbank:'utkarsh',suryodaybank:'suryoday',unitybank:'unity',shivalikbank:'shivalik',capitalbank:'capital',fincarebank:'fincare',jiobank:'jio',finobank:'fino',paytmbank:'paytm',airtelbank:'airtel'};
  if(alias[b])return alias[b];
  return b.replace(/bank$/,'');}
function sameBank(a,b){return normBank(a)===normBank(b)&&normBank(a)!==''}"""
s = s.replace(old_same, new_same)

rep("function entryBank(e){var m=/Auto \\(([^)]+)\\)/.exec(e.note||'');",
    "function entryBank(e){if(e.bank)return e.bank;if(e.kind==='cashflow')return e.type==='income'?'Income':'Expense';var m=/Auto \\(([^)]+)\\)/.exec(e.note||'');")
rep("function entryBalance(e){var m=/balance (₹[\\d,]+(?:\\.\\d+)?)/.exec(e.note||'');return m?m[1]:''}",
    "function entryBalance(e){if(e.balance!=null)return fmtAmt(e.balance);var m=/balance (₹[\\d,]+(?:\\.\\d+)?)/.exec(e.note||'');return m?m[1]:''}")

rep("d.entries.push({id:Date.now()+'_'+Math.random().toString(36).slice(2,7),ts:Date.now(),amount:a,",
    "d.entries.push({id:Date.now()+'_'+Math.random().toString(36).slice(2,7),ts:Date.now(),kind:'savings',amount:a,")

rep("ti.textContent=days>0?('Target date: '+d.targetDate+' · maasam '+fmt(remain/(days/30.44))+' sertha podhum (mudinja alavu)')",
    "ti.textContent=days>0?('Target date: '+d.targetDate+' · daily '+fmt(remain/days)+' / maasam '+fmt(remain/(days/30.44))+' sertha 5 lakh mudiyum (mudinja alavu)')")

rep("  renderHistory();\n}\nvar histFilter", "  renderHistory();\n  renderExtras();\n}\nvar histFilter")

# ---- core fix: replace applySliceBalance + processSlice entry logic ----
start = s.index("function applySliceBalance")
end = s.index("function renderSlice")
new_core = '''function prevBalance(d,bank,beforeTs){
  var best=null;
  d.entries.forEach(function(e){
    if(e.balance==null||!sameBank(entryBank(e),bank))return;
    var ts=e.ts||Date.parse(e.date)||0;
    if(beforeTs&&ts>beforeTs)return;
    if(!best||ts>=(best.ts||0))best={balance:+e.balance,ts:ts};
  });
  return best?best.balance:null;
}
function latestBalance(bank){return prevBalance(load(),bank,0)}
/* Every bank event becomes a history entry — even if the balance did not
   change. Savings total moves only by the change vs the SAME bank's previous
   balance (v1.9 compared against the whole savings total and skipped the
   entry when the difference was zero, so history went missing/wrong). */
function addBankEntry(d,ev){
  var bank=ev.bank||'Bank', prim=d.primaryBank||'IDBI Bank', isPrim=sameBank(bank,prim);
  var ts=ev.time||Date.now();
  var prev=prevBalance(d,bank,ts);
  var signed=ev.amount?(ev.type==='debit'?-ev.amount:ev.amount):0;
  var balance=(ev.balance!=null)?+ev.balance:(prev!=null&&signed?Math.round((prev+signed)*100)/100:null);
  var counted=0;
  if(isPrim){
    if(balance!=null&&prev!=null)counted=Math.round((balance-prev)*100)/100;
    else if(balance!=null&&prev==null&&currentTotal(d)===0)counted=balance;
    else if(balance==null&&signed)counted=signed;
  }
  var label='Auto ('+bank+') '+(ev.type==='credit'?'cash vandhuchu':ev.type==='debit'?'cash pochhu':'balance');
  if(ev.source==='manual')label=bank+' balance set (manual)';
  if(ev.amount)label+=' '+fmtAmt(ev.amount);
  var entry={id:ev.id||('m_'+ts+'_'+Math.random().toString(36).slice(2,7)),ts:ts,
    kind:'bank',bank:bank,type:ev.type||'balance',source:ev.source||'notification',
    txnAmount:ev.amount||null,balance:balance,amount:counted,noCount:!isPrim||counted===0,
    date:new Date(ts).toISOString().slice(0,10),
    note:label+(balance!=null?' · balance '+fmtAmt(balance):'')+(isPrim?'':' · total follow pannaadhu')};
  if(isPrim&&counted!==0)entry.noCount=false;
  d.entries.push(entry);
  return entry;
}
function applySliceBalance(balance,note,type){
  var d=load();
  addBankEntry(d,{bank:d.primaryBank||'IDBI Bank',balance:balance,type:'balance',source:'manual',time:Date.now()});
  save(d);render();
}
function editBal(id){
  var d=load(),e=null;
  d.entries.forEach(function(x){if(x.id===id)e=x});
  if(!e)return;
  var v=prompt('Correct balance ₹ podunga',e.balance!=null?e.balance:'');
  if(v===null)return;
  var nb=parseFloat(v);
  if(isNaN(nb)||nb<0){alert('Amount sari illa');return}
  if(!e.noCount&&e.balance!=null)e.amount=Math.round((e.amount+(nb-e.balance))*100)/100;
  e.balance=nb;
  e.note=(e.note||'').replace(/balance ₹[\\d,]+(?:\\.\\d+)?/,'balance '+fmtAmt(nb));
  if((e.note||'').indexOf('balance')<0)e.note=(e.note?e.note+' · ':'')+'balance '+fmtAmt(nb);
  save(d);render();
}
function processSlice(){
  if(!(window.Android&&Android.getSliceState))return;
  var st=sliceState(); if(!st)return;
  slicePaused=!!st.paused;
  var pend=st.pending||[], ack=[];
  if(pend.length&&!slicePaused){
    var d=load(); d.processedIds=d.processedIds||[];
    pend.sort(function(a,b){return a.time-b.time});
    pend.forEach(function(ev){
      ack.push(ev.id);
      if(d.processedIds.indexOf(ev.id)>=0)return;
      d.processedIds.push(ev.id);
      var bank=ev.bank||'Bank';
      if((d.disabledBanks||[]).some(function(x){return sameBank(x,bank)}))return;
      addBankEntry(d,ev);
    });
    d.processedIds=d.processedIds.slice(-500);
    save(d);
    if(window.Android.ackSlicePending)Android.ackSlicePending(JSON.stringify(ack));
    render();
  }
  renderSlice(st);
}
'''
s = s[:start] + new_core + s[end:]

# history row: show txn amount + Edit for bank entries
rep("var bal=entryBalance(e), amt=+e.amount||0;",
    "var bal=entryBalance(e), amt=(e.txnAmount!=null?(e.type==='debit'?-e.txnAmount:e.txnAmount):(+e.amount||0));")
rep("+'<button class=\"del\" onclick=\"del(\\''+e.id+'\\')\">Delete</button></div>'}).join('');",
    "+'<div style=\"display:flex;flex-direction:column;gap:6px\">'+(e.kind==='bank'?'<button class=\"del\" style=\"background:rgba(255,215,94,.18);color:#ffd75e\" onclick=\"editBal(\\''+e.id+'\\')\">Edit</button>':'')+'<button class=\"del\" onclick=\"del(\\''+e.id+'\\')\">Delete</button></div></div>'}).join('');")

# import: keep emis etc.
rep("save({entries:d.entries,targetDate:d.targetDate||'',processedIds:d.processedIds||[],primaryBank:d.primaryBank||'IDBI Bank',disabledBanks:d.disabledBanks||[]});",
    "save({entries:d.entries,targetDate:d.targetDate||'',processedIds:d.processedIds||[],primaryBank:d.primaryBank||'IDBI Bank',disabledBanks:d.disabledBanks||[],emis:d.emis||[]});")

# ---- extras JS before final render() calls ----
extras = '''
/* ---- v2.0 extras: balance now + chart, income/expense, EMI, reminder, PIN ---- */
function bankBalances(d){
  var map={};
  d.entries.slice().sort(function(a,b){return (a.ts||0)-(b.ts||0)}).forEach(function(e){
    if(e.balance!=null)map[entryBank(e)]={bank:entryBank(e),balance:+e.balance,ts:e.ts||0};
  });
  return Object.keys(map).map(function(k){return map[k]});
}
function renderExtras(){
  var d=load(), prim=d.primaryBank||'IDBI Bank';
  var bals=bankBalances(d);
  var el=document.getElementById('balNow');
  if(el){
    el.innerHTML=bals.length?bals.map(function(b){
      return '<div class="row"><div>🏦 '+esc(b.bank)+(sameBank(b.bank,prim)?' <b style="color:#ffd75e">⭐ MAIN</b>':'')
        +'<div class="meta">'+esc(new Date(b.ts).toLocaleString('en-IN'))+'</div></div>'
        +'<div class="amt">'+fmtAmt(b.balance)+'</div></div>'}).join('')
      :'<div class="note">Bank notification vandhadhum inga latest balance theriyum. Illana keela manual balance set pannunga.</div>';
  }
  drawChart(d,prim);
  var now=new Date(), mk=now.getFullYear()+'-'+now.getMonth(), inc=0, exp=0;
  d.entries.forEach(function(e){
    if(e.kind!=='cashflow')return;
    var dt=new Date(e.ts||e.date);
    if(dt.getFullYear()+'-'+dt.getMonth()!==mk)return;
    if(e.type==='income')inc+=+e.txnAmount||0; else exp+=+e.txnAmount||0;
  });
  var im=document.getElementById('incMonth'), em=document.getElementById('expMonth');
  if(im)im.textContent=fmt(inc);
  if(em)em.textContent=fmt(exp);
  renderEmi(d,prim);
}
function drawChart(d,prim){
  var cv=document.getElementById('balChart'); if(!cv||!cv.getContext)return;
  var pts=d.entries.filter(function(e){return e.balance!=null&&sameBank(entryBank(e),prim)})
    .sort(function(a,b){return (a.ts||0)-(b.ts||0)}).slice(-30);
  var ctx=cv.getContext('2d'), W=cv.width, H=cv.height;
  ctx.clearRect(0,0,W,H);
  ctx.fillStyle='rgba(255,255,255,.65)';ctx.font='20px system-ui';
  if(pts.length<2){ctx.fillText('Balance chart: 2+ entries vandha theriyum',14,H/2);return}
  var vals=pts.map(function(e){return +e.balance});
  var min=Math.min.apply(null,vals), max=Math.max.apply(null,vals);
  if(max===min){max+=1;min-=1}
  var pad=34;
  ctx.strokeStyle='rgba(255,215,94,.35)';ctx.lineWidth=2;
  ctx.beginPath();ctx.moveTo(pad,12);ctx.lineTo(pad,H-30);ctx.lineTo(W-12,H-30);ctx.stroke();
  ctx.strokeStyle='#ffd75e';ctx.lineWidth=4;ctx.beginPath();
  pts.forEach(function(e,i){
    var x=pad+(W-pad-24)*(i/(pts.length-1));
    var y=16+(H-56)*(1-((+e.balance-min)/(max-min)));
    if(i===0)ctx.moveTo(x,y);else ctx.lineTo(x,y);
  });
  ctx.stroke();
  ctx.fillStyle='#8ff5b2';
  pts.forEach(function(e,i){
    var x=pad+(W-pad-24)*(i/(pts.length-1));
    var y=16+(H-56)*(1-((+e.balance-min)/(max-min)));
    ctx.beginPath();ctx.arc(x,y,5,0,7);ctx.fill();
  });
  ctx.fillStyle='rgba(255,255,255,.8)';
  ctx.fillText(fmtAmt(max),pad,24);
  ctx.fillText(fmtAmt(min),pad,H-8);
  ctx.fillText('Latest '+fmtAmt(vals[vals.length-1]),W-230,24);
}
function addCash(type){
  var a=parseFloat(document.getElementById('cfAmt').value);
  if(!a||a<=0){alert('Amount podunga Jack');return}
  var d=load();
  d.entries.push({id:Date.now()+'_'+Math.random().toString(36).slice(2,7),ts:Date.now(),
    kind:'cashflow',type:type,txnAmount:a,amount:0,noCount:true,date:today(),
    note:(type==='income'?'Income':'Expense')+' '+fmtAmt(a)+(document.getElementById('cfNote').value.trim()?' · '+document.getElementById('cfNote').value.trim():'')});
  save(d);document.getElementById('cfAmt').value='';document.getElementById('cfNote').value='';render();
}
function nextEmiDate(day){
  var now=new Date(); now.setHours(0,0,0,0);
  function mk(y,m){var last=new Date(y,m+1,0).getDate();return new Date(y,m,Math.min(day,last))}
  var d=mk(now.getFullYear(),now.getMonth());
  if(d<now)d=mk(now.getFullYear(),now.getMonth()+1);
  return d;
}
function addEmi(){
  var name=document.getElementById('emiName').value.trim();
  var amt=parseFloat(document.getElementById('emiAmt').value);
  var date=document.getElementById('emiDate').value;
  if(!name||!amt||amt<=0||!date){alert('EMI name, amount, date podunga Jack');return}
  var d=load(); d.emis=d.emis||[];
  d.emis.push({id:Date.now()+'',name:name,amount:amt,day:new Date(date+'T00:00:00').getDate()});
  save(d);
  document.getElementById('emiName').value='';document.getElementById('emiAmt').value='';
  render();
}
function delEmi(id){if(!confirm('Indha EMI delete pannava?'))return;
  var d=load();d.emis=(d.emis||[]).filter(function(e){return e.id!==id});save(d);render()}
function renderEmi(d,prim){
  var list=document.getElementById('emiList'), sum=document.getElementById('emiSummary');
  if(!list)return;
  var emis=(d.emis||[]).map(function(e){return {id:e.id,name:e.name,amount:+e.amount,day:e.day,next:nextEmiDate(e.day)}})
    .sort(function(a,b){return a.next-b.next});
  var horizon=new Date(); horizon.setDate(horizon.getDate()+30);
  var total30=emis.filter(function(e){return e.next<=horizon}).reduce(function(s,e){return s+e.amount},0);
  var bal=latestBalance(prim);
  var html='<div class="meta">Adutha 30 naal EMI total: <b style="color:#ffd75e">'+fmt(total30)+'</b></div>';
  if(bal!=null){
    html+= total30>bal
      ? '<div class="meta" style="color:#fca5a5;font-weight:800">⚠️ Main balance '+fmtAmt(bal)+' — EMI-ku innum '+fmt(total30-bal)+' thevai!</div>'
      : '<div class="meta" style="color:#8ff5b2;font-weight:800">✅ Main balance '+fmtAmt(bal)+' — EMI-ku podhum, meedhi '+fmt(bal-total30)+'</div>';
  } else html+='<div class="meta">Main bank balance theriyala — notification illa manual set pannunga.</div>';
  sum.innerHTML=html;
  list.innerHTML=emis.length?emis.map(function(e){
    return '<div class="row"><div><b>'+esc(e.name)+'</b><div class="meta">Due: '
      +e.next.toLocaleDateString('en-IN',{day:'numeric',month:'short'})+' (monthly)</div></div>'
      +'<div style="display:flex;align-items:center"><span class="amt">'+fmt(e.amount)+'</span>'
      +'<button class="del" onclick="delEmi(\\''+e.id+'\\')">Delete</button></div></div>'}).join('')
    :'<div class="note">Innum EMI add pannala.</div>';
}
var remOn=false;
function renderReminder(){
  var btn=document.getElementById('remBtn'), st=document.getElementById('remStatus');
  if(!(window.Android&&Android.getReminderState)){if(st)st.textContent='Reminder phone app-la dhaan work aagum.';return}
  try{
    var r=JSON.parse(Android.getReminderState()); remOn=!!r.enabled;
    document.getElementById('remTime').value=String(r.hour).padStart(2,'0')+':'+String(r.minute).padStart(2,'0');
  }catch(e){}
  if(btn)btn.textContent=remOn?'⏰ Reminder ON — OFF panna tap pannunga':'Reminder ON pannu';
  if(st)st.textContent=remOn?'Daily reminder ON. Notification permission Allow kudunga.':'Reminder OFF.';
}
function toggleReminder(){
  if(!(window.Android&&Android.setReminder)){alert('Reminder phone app-la dhaan work aagum');return}
  var t=document.getElementById('remTime').value||'20:00';
  var parts=t.split(':');
  Android.setReminder(!remOn,parseInt(parts[0])||20,parseInt(parts[1])||0);
  setTimeout(renderReminder,300);
}
function pinHash(pin){var h=5381;for(var i=0;i<pin.length;i++)h=((h<<5)+h+pin.charCodeAt(i))>>>0;return 'h'+h}
function setPin(){
  var d=load();
  var pin=prompt(d.pinHash?'Pudhu PIN podunga (remove panna empty vidunga)':'PIN podunga (4+ numbers)');
  if(pin===null)return;
  pin=pin.trim();
  if(!pin){delete d.pinHash;save(d);alert('PIN lock remove aayiduchu');return}
  if(pin.length<4){alert('PIN 4 numbers-ku mela irukkanum');return}
  var again=prompt('PIN marupadiyum podunga');
  if(again!==pin){alert('PIN match aagala');return}
  d.pinHash=pinHash(pin);save(d);alert('🔒 PIN lock ON. App open pannum podhu PIN kekkum. PIN marandha app data clear pannanum, nyabagam vechukonga!');
}
function unlockPin(){
  var d=load(), v=document.getElementById('pinInput').value.trim();
  if(pinHash(v)===d.pinHash){document.getElementById('pinLock').style.display='none'}
  else alert('PIN thappu Jack');
}
(function(){var d=load();if(d.pinHash)document.getElementById('pinLock').style.display='block'})();

'''
rep("render();\nrenderBankUI();", extras + "render();\nrenderBankUI();\nrenderReminder();")

p.write_text(s)
print("patched", len(s))
