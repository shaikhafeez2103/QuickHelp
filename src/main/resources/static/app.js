'use strict'
const $=s=>document.querySelector(s), root=$('main'), header=$('header')
let lang=localStorage.language||'en', easy=localStorage.easy==='true',user,services=[],draft={},page='',serial=0,timer,busy=false
const esc=v=>String(v??'').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;').replaceAll("'","&#39;")
const t=k=>lang==='en'&&k==='VOID'?'No payment due':Object.hasOwn(words,k)&&words[k]?.[lang==='te'?0:1]&&lang!=='en'?words[k][lang==='te'?0:1]:k
const icon=i=>i?`<img src="/icons/${i}.svg" alt="" class="ico">`:''
const link=(path,label,cls='soft',i='')=>`<a href="#${path}" class="btn ${cls} ${page===path?'active':''}">${icon(i)}${esc(t(label))}</a>`
const button=(a,label,cls='',i='')=>`<button type="button" data-act="${a}" class="${cls}">${icon(i)}${esc(t(label))}</button>`
const field=(k,l,type='text',v='',extra='required')=>`<label>${t(l)}<input name="${k}" type="${type}" value="${esc(v)}" ${extra}></label>`
const area=(k,l,v='',max=400,required=true)=>`<label>${t(l)}<textarea name="${k}" maxlength="${max}" ${required?'required':''}>${esc(v)}</textarea></label>`
const form=(id,body,label='Save')=>`<form data-form="${id}">${body}<p role="alert" class="error"></p><button>${t(label)}</button></form>`
const row=x=>'<div class="row">'+x+'</div>',card=x=>'<div class="card">'+x+'</div>',note=x=>'<div class="note">'+x+'</div>'
const tag=x=>`<span class="tag ${esc(x)}">${esc(t(x))}</span>`
const title=x=>'<h1>'+esc(t(x))+'</h1>', narrow=(h,x)=>`<div class="narrow">${title(h)}${x}</div>`
const grid=(list,render)=>list.length?'<div class="grid">'+list.map(render).join('')+'</div>':note(t('Nothing here yet.'))
const money=n=>'₹'+Number(n).toLocaleString('en-IN')
const date=x=>new Date(x).toLocaleString(lang+'-IN',{dateStyle:'medium',timeStyle:'short',timeZone:'Asia/Kolkata'})+' IST'
const role=()=>user?.kind, citizen=()=>role()==='CITIZEN',worker=()=>role()==='ASSISTANT',admin=()=>role()==='ADMIN'
function message(x){
 if(lang==='en'||!x)return x
 const m=x.match(/^(.*?)( #\d+)?(?: (PENDING|ACCEPTED|COMPLETED|CANCELLED|IN_PROGRESS|APPROVED|REJECTED|FAILED|REFUNDED|PAID|expired|declined by one assistant[.] Still open[.]))?$/)
 if(!m)return t(x)
 const first=m[1].replace(/^(APPROVED|REJECTED|ENABLE|SUSPEND) account$/,(_,v)=>t(v))
 return t(first)+(m[2]||'')+(m[3]?' '+t(m[3]):'')
}
function toast(x){clearTimeout(timer);$('#toast').hidden=false;$('#toast').textContent=t(x);timer=setTimeout(()=>$('#toast').hidden=true,5200)}
async function api(path,data){
 const file=data instanceof FormData
 const r=await fetch('/api/'+path,{method:data?'POST':'GET',headers:{'X-Quick':'1',...data&&!file?{'Content-Type':'application/json'}:{}},body:file?data:JSON.stringify(data),cache:'no-store',signal:AbortSignal.timeout(25000)})
 const result=await r.json().catch(()=>null)
 if(!r.ok){
  if(r.status===401&&path==='me')return null
  if(r.status===401&&path!=='auth/login'){user=null;location.hash='login'}
  throw Error(t(result?.error||({401:'Check your login.',403:'Access denied.',404:'Record unavailable.',413:'File too large.',429:'Too many requests. Try again in a minute.'}[r.status]||'Please check your connection and try again.')))
 }
 return result
}
function confirmAction(text){
 const dlg=$('dialog');$('#question').textContent=t(text);dlg.returnValue='no'
 dlg.querySelector('[value=no]').textContent=t('Back');dlg.querySelector('[value=yes]').textContent=t('Confirm')
 return new Promise(resolve=>{dlg.onclose=()=>resolve(dlg.returnValue==='yes');dlg.showModal()})
}
const brand=`<a class="brand" href="#home"><img alt="" src="/icons/hand-heart.svg">Quick Help</a>`
function shell(){
 document.body.classList.toggle('easy',easy);document.documentElement.lang=lang;$('.skip').textContent=t('Skip navigation')
 header.innerHTML='<div class="wrap">'+brand+'<nav>'+link('services','Services','plain')+link('help','Help Center','plain')+(user?link('dashboard','Dashboard','plain')+link('notices',t('Notifications')+' '+user.unread,'soft','bell'):'')+'</nav>'+row(`<select aria-label="Language" id="lang"><option value="en">English</option><option value="te">తెలుగు</option><option value="hi">हिन्दी</option></select>`+button('easy',easy?'Standard view':'Easy Mode','mint','accessibility')+(user?button('logout','Log out','soft'):link('login','Log in','')) )+'</div>'
 $('#lang').value=lang
 $('footer').innerHTML='<div class="split">'+brand+row(link('help','Help Center','plain')+link('contact','Contact','plain')+button('speak','Read aloud','soft','volume-2'))+'</div>'+note(t('Quick Help is not an emergency service. For urgent danger, contact local emergency services.'))
}
function tabs(){
 let links=[['dashboard','Overview'],['bookings','Bookings'],['history','History'],['reviews','Reviews'],['profile','Profile']]
 if(admin())links.push(['people','Users'],['applications','Applications'],['manage','Manage services'],['complaints','Complaints'],['events','Activity log'])
 if(worker())links.push(['application','Application'])
 return '<nav class="navline">'+links.map(([p,l])=>link(p,l,'plain')).join('')+'</nav>'
}
const svcIcon={Government:'landmark',Railway:'train-front',Banking:'banknote',Digital:'monitor-smartphone',General:'users'}
const byId=id=>services.find(x=>x.id===Number(id))
function tiles(list,choose=false){return grid(list,x=>`<section class="card tile"><div class="stamp">${icon(svcIcon[x.category]||'hand-heart')}</div><span class="label">${esc(t(x.category))}</span><h3>${esc(t(x.name))}</h3><p>${esc(t(x.description))}</p><b>${money(x.rate)} / ${t('hour')}</b>${choose?button('select:'+x.id,'Select service'):link('service/'+x.id,'View details','soft','arrow-right')}</section>`)}
function faq(){return [['How do I book?','Choose a service, date and public meeting place. Review the amount before confirming. An assistant must accept before the visit is arranged.'],['What should I bring?','Open the service details for a checklist. Keep your original documents with you.'],['Can I cancel?','Open Bookings, choose View details and cancel before the assistant starts.'],['How do I pay?','The platform records payment status only. It does not collect card details or transfer money.'],['Is it safe to share a password?','Never share passwords, OTPs, UPI or ATM PINs. Enter private information yourself.']].map(([q,a])=>`<details><summary>${t(q)}</summary><p>${t(a)}</p></details>`).join('')}
async function home(){
 const ratings=await api('community')
 return `<section class="hero"><div><div class="label">${icon('heart-handshake')} ${t('Personal assistance')}</div><h1>${t('Helping You Access')} <span>${t('Public Services, Easily.')}</span></h1><p>${t('Quick Help connects you with trusted assistants for government services, railway assistance, banking paperwork, and everyday digital needs.')}</p>${row(link('book','Book Assistance','','arrow-right')+link('services','Explore Services'))}${!user?link('join','Become an Assistant','plain','users'):''}</div><img class="art" src="/guide.svg" alt=""></section>
 <section class="section"><div class="split"><h2>${t('What help do you need?')}</h2>${link('services','All services','plain','arrow-right')}</div>${tiles(services.slice(0,3))}</section>
 <section class="section"><h2>${t('How it works')}</h2>${note(t('Choose a service, date and public meeting place. Review the amount before confirming. An assistant must accept before the visit is arranged.'))}</section>
 <section class="extra section"><h2>${t('Why Quick Help?')}</h2>${grid([['shield-check','Admin-reviewed applications'],['clock','Clear hourly rates'],['bell','Booking updates']],x=>card(icon(x[0])+' '+t(x[1])))}
 <h2 class="section">${t('Community ratings')}</h2>${grid(ratings,r=>card(esc(r.title)+' · '+Number(r.stars).toFixed(1)+' / 5 ('+r.votes+')'))}</section>
 <section class="section pair"><div><h2>${t('Help Center')}</h2>${faq()}</div><div>${card('<h2>'+t('Become an Assistant')+'</h2><p>'+t('Share your skills, tell us your availability and submit an application for review.')+'</p>'+(!user?link('join','Become an Assistant',''):link('contact','Contact')))}${note(link('contact','Contact','plain','circle-help'))}</div></section>`
}
const identity=()=>field('name','Full name','text',user?.name,'required maxlength="70"')+field('phone','Phone number','tel',user?.phone,'required pattern="[+]?[0-9]{10,15}"')
const pass=(name,label)=>field(name,label,'password','','required minlength="10" maxlength="72"')
function auth(type){
 const login=type==='login',join=type==='join'
 const label=login?'Log in':join?'Become an Assistant':'Create citizen account'
 return narrow(label,card(form(type,(!login?identity():'')+field('email','Email','email','','required maxlength="180"')+pass('password','Password (10+ characters)'),label)+row(login?link('register','Create citizen account')+link('join','Become an Assistant','plain'):link('login','Log in','plain'))))
}
function service(s){return narrow(s.name,card(tag(s.category)+'<p>'+esc(t(s.description))+'</p><h3>'+t('What should I bring?')+'</h3><p>'+esc(t(s.documents))+'</p>'+note(esc(t(s.instructions)))+'<p>'+money(s.rate)+' / '+t('hour')+' · '+t('Estimated hours')+' '+s.estimate+'</p>'+(!user||citizen()?link('book/'+s.id,'Book Assistance',''):link('dashboard','Dashboard'))))}
function booking(step){
 if(step!==1&&!draft.category)return booking(1)
 const svc=byId(draft.service)
 if(step>2&&!svc)return booking(1)
 const names=['What help do you need?','Select service','Choose date and time','Meeting place','Review charges','Confirm booking']
 let content=''
 const review=()=>card('<h2>'+esc(t(svc.name))+'</h2>'+esc(draft.starts.replace('T',' '))+' IST<p>'+esc(draft.location)+'<br>'+esc(draft.notes)+'</p><div class="price">'+money(svc.rate)+' × '+draft.duration+' = '+money(svc.rate*draft.duration)+'</div>'+note(esc(t(svc.instructions))))
 if(step===1)content=grid([...new Set(services.map(s=>s.category))],c=>button('category:'+services.find(s=>s.category===c).id,c,'soft',svcIcon[c]||'users'))
 if(step===2)content=tiles(services.filter(s=>s.category===draft.category),true)
 if(step===3)content=card(form('time','<h2>'+esc(t(svc.name))+'</h2>'+field('starts','Date and time (IST)','datetime-local',draft.starts)+field('duration','Hours (1–8)','number',draft.duration||svc.estimate,'min="1" max="8" required'),'Next'))
 if(step===4)content=card(form('place',field('location','Public meeting place','text',draft.location||'','required maxlength="200"')+area('notes','Instructions (optional)',draft.notes,400,false)+button('dictate','Dictate instructions','soft','mic')+note(t('Never share passwords, OTPs, UPI or ATM PINs. Enter private information yourself.')),'Next'))
 if(step===5||step===6)content=review()+row(button('speak','Read aloud','soft','volume-2')+button(step===5?'next':'confirm',step===5?'Next':'Book My Assistance'))
 draft.step=step
 return narrow(names[step-1],`<div>${t('Step')} ${step} / 6<progress max="6" value="${step}"></progress></div>`+content+row(step>1?button('prev','Back','soft'):link('dashboard','Back')))
}
const closed=b=>['COMPLETED','CANCELLED','REJECTED'].includes(b.status)
const stats=pairs=>'<div class="stats">'+pairs.map(([l,v])=>card('<small>'+t(l)+'</small><strong>'+esc(v)+'</strong>')).join('')+'</div>'
function box(b,offer=false){
 const id=b.id
 return card(`<div class="split"><b>#${id}</b>${tag(b.status)}</div><h3>${esc(t(b.title))}</h3><p>${date(b.starts)} · ${b.duration} h<br>${money(b.state==='VOID'?0:b.total)} ${offer?'':(' · '+esc(b.assistant||t('Awaiting assistant')))}</p>`+(b.rating?'<strong>★ '+b.rating+' / 5</strong><p>'+esc(b.feedback)+'</p>':'')+row(offer?button('accept:'+id,'Accept')+button('reject:'+id,'Reject','danger'):link('detail/'+id,'View details','soft','chevron-right')))
}
function browse(list,off=false){return grid(list,b=>box(b,off))}
async function dashboard(){
 const list=await api('bookings'),active=list.filter(b=>!closed(b)),done=list.filter(b=>b.status==='COMPLETED'),paid=done.filter(b=>b.state==='PAID').reduce((x,b)=>x+b.total,0)
 let html=title(t('Welcome')+', '+user.name)
 if(admin()){
  const people=await api('admin/people'),apps=await api('admin/applications')
  html+=stats([['Citizens',people.filter(x=>x.kind==='CITIZEN').length],['Assistants',people.filter(x=>x.kind==='ASSISTANT').length],['Pending applications',apps.filter(x=>x.approval==='PENDING').length],['Bookings',list.length],['COMPLETED',done.length],['PENDING',active.filter(x=>x.status==='PENDING').length],['Recorded paid',money(paid)]])
 }else if(worker()){
  html+=stats([['Application',t(user.approval||'Apply')],['Active bookings',active.length],['COMPLETED',done.length],['Recorded earnings',money(paid)]])
  if(user.approval!=='APPROVED')return html+link('application','Application','')
  html+=button('available',user.available?'Go offline':'Go available',user.available?'mint':'')+note(t(user.available?'You are available. New requests appear below.':'Go available to receive requests.'))+'<h2>'+t('Requests')+'</h2>'+browse(await api('worker/offers'),true)
 }else html+=row(link('book','Book Assistance','','calendar-days')+link('services','Services')+link('help','Help Center'))+stats([['Active bookings',active.length],['COMPLETED',done.length],['Notifications',user.unread]])
 return html+'<h2 class="section">'+t('Active bookings')+'</h2>'+browse(active)+(citizen()?'<h2 class="section">'+t('Services')+'</h2>'+tiles(services):'')
}
function detail(b){
 const id=b.id
 let actions=button('speak','Read aloud','soft','volume-2')
 if((citizen()||admin())&&['PENDING','ACCEPTED'].includes(b.status))actions+=button('cancel:'+id,'Cancel booking','danger')
 if(worker()&&b.status==='ACCEPTED')actions+=button('start:'+id,'Start service')
 if(worker()&&b.status==='IN_PROGRESS')actions+=button('complete:'+id,'Complete service')
 let extra=''
 if(citizen()&&b.status==='COMPLETED'&&!b.rating)extra=card('<h2>'+t('Leave a review')+'</h2>'+form('review:'+id,field('rating','Rating (1–5)','number',5,'min="1" max="5" required')+area('feedback','Feedback','',500),'Submit review'))
 if(citizen()&&b.testMode&&b.status==='COMPLETED'&&['PENDING','FAILED'].includes(b.state))extra+=card(note(t('Test mode only. Do not use real money.'))+'<div id="paymentLink"></div>'+button('checkout:'+id,b.linked?'Check test payment':'Test checkout'))
 if(admin()&&!b.linked&&b.status==='COMPLETED'&&b.state!=='REFUNDED')extra=card('<h2>'+t('Record payment')+'</h2><p>'+t('Tracking only. No money is transferred.')+'</p>'+form('pay:'+id,'<label>'+t('Status')+'<select name="state">'+(b.state==='PAID'?'<option value=REFUNDED>'+t('REFUNDED')+'</option>':'<option value=PAID>'+t('PAID')+'</option><option value=FAILED>'+t('FAILED')+'</option>')+'</select></label>'+field('reference','Receipt reference (no bank details)','text','','required pattern="[A-Za-z0-9_\\-]{3,90}"')))
 return narrow(t('Booking')+' #'+id,card(tag(b.status)+'<h2>'+esc(t(b.title))+'</h2><p>'+date(b.starts)+' · '+b.duration+' h</p><b>'+esc(b.location)+'</b><p>'+esc(b.notes)+'</p>'+t('Assistant')+' · '+esc(b.assistant||t('Awaiting assistant'))+(!citizen()?'<p>'+esc(b.customer)+' · '+esc(b.contact)+'</p>':'')+'<hr><b>'+(b.state==='VOID'?money(0):money(b.rate)+' × '+b.duration+' = '+money(b.total))+'</b><p>'+t('Payment')+' · '+t(b.state)+' '+esc(b.reference)+'</p>'+note(t(({PENDING:'Waiting for an assistant. Check notifications for updates.',ACCEPTED:'Meet at the agreed time and location.',IN_PROGRESS:'Your assistant is currently helping you.',COMPLETED:'Service complete. Check your payment status.',CANCELLED:'This booking was cancelled.',REJECTED:'No assistant accepted. Try another time.'})[b.status]))+row(actions))+extra+card('<h2>'+t('History')+'</h2>'+b.timeline.map(x=>'<p>'+esc(message(x.action))+' · '+date(x.created)+'</p>').join(''))+link('bookings','Bookings'))
}
function application(){
 let status=user.approval
 return narrow('Application',note(esc(user.name)+' · '+esc(user.email)+' · '+esc(user.phone))+(status?tag(status):'')+
 (!status||status==='REJECTED'?card(form('apply',area('address','Address',user.address,200)+area('skills','Skills',user.skills,200)+area('experience','Experience',user.experience,200)+field('languages','Languages','text',user.languages,'maxlength="120" required')+field('hours','Availability','text',user.hours,'maxlength="120" required'),'Apply')):card('<p>'+[user.address,user.skills,user.experience,user.languages,user.hours].map(esc).join('<br>')+'</p>'))+
 (status==='PENDING'?card(form('photo',field('file','Profile photo · JPEG/PNG ≤ 1 MB','file','','accept="image/png,image/jpeg" required')+(user.hasphoto?note(t('Photo saved')):''),'Upload')):'')+link('dashboard','Dashboard'))
}
async function profile(){
 const pref=await api('alerts')
 const toggle=(key,label)=>'<label>'+t(label)+'<select name="'+key+'">'+['Off','On'].map((x,i)=>'<option value="'+i+'" '+(i===Number(pref[key])?'selected':'')+'>'+t(x)+'</option>').join('')+'</select></label>'
 const controls=(pref.mailReady||pref.email?toggle('email','Email alerts'):'')+(pref.smsReady||pref.sms?toggle('sms','SMS alerts'):'')
 const alerts=card('<h2>'+t('Notifications')+'</h2>'+note(t('In-app alerts are on. External alerts require a configured provider and an approved address.'))+(controls?form('alerts',controls,'Save alerts'):''))

 return narrow('Profile',card('<b>'+esc(user.email)+'</b>'+form('profile',identity()+(citizen()?area('address','Address',user.address,200,false):'')))+card(form('password',pass('current','Current password')+pass('replacement','New password (10+ characters)'),'Change password'))+alerts)
}
function editService(s={}){
 return narrow('Manage services',card(form('service:'+(s.id||0),field('name','Name','text',s.name,'maxlength="90" required')+field('category','Category','text',s.category,'maxlength="70" required')+area('description','Description',s.description,500)+area('instructions','Instructions',s.instructions)+area('documents','Documents',s.documents,200)+row(field('rate','Hourly rate','number',s.rate||60,'min="1" max="10000" required')+field('estimate','Estimated hours','number',s.estimate||1,'min="1" max="8" required'))+'<label>'+t('Availability')+'<select name="active"><option value="yes">'+t('Active')+'</option><option value="no" '+(s.active===false?'selected':'')+'>'+t('Inactive')+'</option></select></label>')))
}
async function manage(){
 let a=await api('admin/'+(page==='manage'?'services':page))
 let out=title(({manage:'Manage services',applications:'Applications',people:'Users',complaints:'Complaints',events:'Activity log'})[page])
 if(page==='manage')out+=row(link('edit/0','Add service',''))+'<hr>'
 if(page==='people'||page==='events')out+='<label>'+t('Search')+'<input type="search" id="filter"></label><hr>'
 return out+grid(a,x=>{
  switch(page){
   case 'manage':return card('<h3>'+esc(x.name)+'</h3>'+money(x.rate)+' · '+t(x.active?'Active':'Inactive')+row(link('edit/'+x.id,'Edit')))
   case 'people':return card(tag(x.kind)+'<h3>'+esc(x.name)+'</h3>'+esc(x.email)+'<br>'+esc(x.phone)+(x.kind!=='ADMIN'?row(button('decide:'+x.id+':'+(x.enabled?'SUSPEND':'ENABLE'),x.enabled?'Suspend':'Enable',x.enabled?'danger':'mint')):''))
   case 'events':return card('<b>'+esc(x.name)+'</b><p>'+date(x.created)+'</p>'+esc(message(x.action))+(x.booking?row(link('detail/'+x.booking,'#'+x.booking)):''))
   case 'applications':return card(tag(x.approval)+'<h3>'+esc(x.name)+'</h3>'+(x.hasphoto?`<img class="photo" alt="Profile" src="/api/admin/photo/${x.uid}">`:'')+['email','phone','address','skills','experience','languages','hours'].map(k=>'<p>'+t(k==='hours'?'Availability':k==='phone'?'Phone number':k[0].toUpperCase()+k.slice(1))+' · '+esc(x[k])+'</p>').join('')+(x.approval==='PENDING'?row(button('decide:'+x.uid+':APPROVED','Approve')+button('decide:'+x.uid+':REJECTED','Reject','danger')):''))
   case 'complaints':return card('<b>'+esc(x.name)+' #'+x.id+'</b><p>'+esc(x.body)+'</p>'+form('reply:'+x.id,area('text','Response',x.reply,600),'Reply'))
  }
 })
}
async function content(){
 const [p,id]=page.split('/')
 if(p==='home')return home()
 if(['login','register','join'].includes(p))return user?dashboard():auth(p)
 if(p==='services')return title('Services')+tiles(services)
 if(p==='service'&&byId(id))return service(byId(id))
 if(p==='help')return narrow('Help Center',row(button('speak','Read aloud','soft','volume-2')+link('services','Services')+link('contact','Contact'))+faq()+note(t('Quick Help is not an emergency service. For urgent danger, contact local emergency services.')))
 if(p==='contact')return narrow('Contact',note(t('Send a private message to the Quick Help team. Sign in to see replies.'))+(user?card(form('support',area('text','Question or complaint','',600),'Send'))+grid(await api('support'),x=>card('#'+x.id+' · '+date(x.created)+'<p>'+esc(x.body)+'</p><strong>'+esc(x.reply||t('Awaiting reply'))+'</strong>')):link('login','Log in','')))
 if(!user){sessionStorage.next=page;return auth('login')}
 if(p==='dashboard')return dashboard()
 if(p==='book'&&citizen()){
  if(id&&byId(id)){draft={category:byId(id).category,service:Number(id)};return booking(3)}
  draft={};return booking(1)
 }
 if(p==='book')return narrow('Citizen account required',note(t('Sign in with a citizen account to book assistance.'))+link('dashboard','Dashboard'))
 if(p==='application'&&worker())return application()
 if(p==='profile')return profile()
 if(p==='notices')return title('Notifications')+row(button('read','Mark all as read'))+'<hr>'+grid(await api('notices'),x=>card((!x.seen?tag('New'):'')+'<p>'+esc(message(x.message))+'</p>'+date(x.created)))
 if(p==='detail'&&/^\d+$/.test(id))return detail(await api('bookings/'+id))
 if(['bookings','history','reviews'].includes(p)){
  const list=await api('bookings')
  return title(t(p==='history'?'History':p==='reviews'?'Reviews':'Bookings'))+browse(list.filter(x=>p==='bookings'||(p==='history'?closed(x):x.rating)))
 }
 if(admin()&&p==='edit')return editService((await api('admin/services')).find(x=>x.id===Number(id)))
 if(admin()&&['people','events','applications','manage','complaints'].includes(p))return manage()
 return narrow('Page unavailable',link('dashboard','Dashboard'))
}
function display(html){root.innerHTML=(user?tabs():'')+html;root.focus({preventScroll:true});window.scrollTo(0,0)}
async function render(){
 const n=++serial;page=location.hash.slice(1)||'home'
 root.innerHTML='<div class="loading"></div>'+t('Loading…')
 try{
  const result=await Promise.all([api('me'),api('services')]);if(n!==serial)return
  ;[user,services]=result;shell()
  const html=await content();if(n===serial)display(html)
 }catch(e){if(n===serial){shell();display(narrow('Page unavailable',note(esc(e.message))+button('reload','Try again')+link('home','Home')))}}
}
function go(dest){if(dest===page)return render();location.hash=dest}

async function submit(f){
 const [key,id]=f.dataset.form.split(':'),data=new FormData(f),v=Object.fromEntries(data)
 let dest=page,msg='Saved'
 if(key==='login'||key==='register'||key==='join'){
  const {email,password,name,phone}=v
  if(key!=='login')await api('auth/register',{email,password,profile:{name,phone},kind:key==='join'?'ASSISTANT':'CITIZEN'})
  await api('auth/login',{email,password})
  user=await api('me')
  dest=worker()&&!user.approval?'application':citizen()&&sessionStorage.next?sessionStorage.next:'dashboard'
  delete sessionStorage.next;msg='Signed in'
 }else if(key==='time'){
  if(Date.parse(v.starts+'+05:30')<=Date.now())throw Error(t('Choose a future time.'))
  Object.assign(draft,v,{duration:+v.duration});return display(booking(4))
 }else if(key==='place'){
  Object.assign(draft,v);return display(booking(5))
 }else if(key==='service'){
  await api('admin/services',{...v,id:Number(id)||null,rate:+v.rate,estimate:+v.estimate,active:v.active==='yes'});dest='manage'
 }else if(key==='photo'){
  if(v.file.size>1048576)throw Error('Maximum 1 MB')
  await api('worker/photo',data)
 }else if(key==='review'){await api('citizen/review/'+id,{rating:+v.rating,feedback:v.feedback});dest='reviews'}
 else if(key==='alerts')await api('alerts',{email:v.email==='1',sms:v.sms==='1'})
 else if(key==='pay'){if(!await confirmAction('Record this payment status?'))return;await api('admin/payment/'+id,v)}
 else if(key==='reply')await api('admin/complaints/'+id,v)
 else if(key==='apply')await api('worker/apply',v)
 else if(key==='password'){await api('password',v);dest='login';msg='Please sign in again.'}
 else if(['support','profile'].includes(key))await api(key,v)
 else throw Error('Unknown form')
 go(dest);toast(msg)
}
function speech(){
 if(!window.speechSynthesis)return toast('Voice is unavailable. Use the text on screen.')
 if(speechSynthesis.speaking)return speechSynthesis.cancel()
 const u=new SpeechSynthesisUtterance(root.innerText.slice(0,1800))
 u.lang=lang+'-IN';u.onerror=e=>{if(!['canceled','interrupted'].includes(e.error))toast('Voice is unavailable. Use the text on screen.')};speechSynthesis.speak(u)
}
async function dictate(){
 const Voice=window.SpeechRecognition||window.webkitSpeechRecognition
 if(!Voice||!window.isSecureContext)return toast('Voice is unavailable. Use the text on screen.')
 if(!await confirmAction('Use the microphone for instructions? Your browser may send speech for processing. Avoid private information and review the text.'))return
 const rec=new Voice(),input=$('textarea[name=notes]');rec.lang=lang+'-IN'
 rec.onresult=e=>{input.value=e.results[0][0].transcript.slice(0,400);input.focus()}
 rec.onerror=()=>toast('Voice requires an available device and browser permission.');rec.start()
}
async function act(a){
 const [key,id,state]=a.split(':')
 if(key==='reload')return render()
 if(key==='speak')return speech()
 if(key==='dictate')return dictate()
 if(key==='easy'){easy=!easy;localStorage.easy=easy;return shell()}
 if(key==='category'){draft.category=byId(id).category;return display(booking(2))}
 if(key==='select'){draft.service=+id;return display(booking(3))}
 if(key==='prev'||key==='next')return display(booking(draft.step+(key==='next'?1:-1)))
 if(key==='confirm'){
  const {service,starts,duration,location,notes}=draft
  const b=await api('citizen/bookings',{service,starts,duration,location,notes,rate:byId(service).rate})
  draft={};toast('Booking saved');return go('detail/'+b.id)
 }
 if(key==='logout'){await api('logout',{});draft={};user=null;delete sessionStorage.next;go('home');return toast('Signed out')}
 if(key==='checkout'){
  const data=await api('citizen/checkout/'+id,{})
  if(data.state==='PAID')return render()
  const a=document.createElement('a')
  a.href=data.url
  if(a.protocol!=='https:'||a.hostname!=='rzp.io')throw Error(t('Invalid checkout response.'))
  a.textContent=t('Open test payment link');a.target='_blank';a.rel='noopener noreferrer'
  $('#paymentLink').replaceChildren(a)
  document.querySelector('[data-act^="checkout:"]').textContent=t('Check test payment')
  return
 }
 if(key==='read')await api('notices/read',{})
 else if(key==='available')await api('worker/available/'+!user.available,{})
 else if(key==='decide'){
  if(!await confirmAction(t(state)+' · #'+id+'?'))return
  await api('admin/decision/'+id+'/'+state,{})
 }else if(['accept','reject','start','complete','cancel'].includes(key)){
  if(!await confirmAction(t('Confirm')+' · '+t(key.toUpperCase())+' #'+id+'?'))return
  await api('bookings/'+id+'/'+key,{})
 }else return
 await render();toast('Saved')
}
async function run(btn,job,f){
 if(busy)return
 busy=true;btn.disabled=true
 try{await job()}catch(e){
  const msg=e.message||'Try again'
  toast(msg);if(f)f.querySelector('.error').textContent=msg
 }finally{busy=false;btn.disabled=false}
}
document.addEventListener('submit',e=>{
 const f=e.target;if(!f.dataset.form)return
 e.preventDefault();run(f.querySelector('button:not([type=button])'),()=>submit(f),f)
})
document.addEventListener('click',e=>{const b=e.target.closest('[data-act]');if(b)run(b,()=>act(b.dataset.act))})
document.addEventListener('input',e=>{if(e.target.id==='filter')document.querySelectorAll('.grid>.card').forEach(c=>c.hidden=!c.textContent.toLowerCase().includes(e.target.value.toLowerCase()))})
document.addEventListener('change',e=>{
 if(e.target.id!=='lang')return
 const f=root.querySelector('form'),old=f?new FormData(f):null
 localStorage.language=lang=e.target.value;shell()
 const step=page.startsWith('book/')||page==='book'?draft.step:0
 Promise.resolve(step?display(booking(step)):render()).then(()=>{
  const next=root.querySelector('form')
  if(next&&old&&next.dataset.form===f.dataset.form)for(const [k,v] of old)if(typeof v==='string'&&next.elements[k])next.elements[k].value=v
 })
})
window.addEventListener('hashchange',()=>{window.speechSynthesis?.cancel();render()})
setInterval(async()=>{
 if(user&&!document.hidden&&!busy){
  try{const u=await api('me');if(!u){user=null;draft={};return go('login')}
   if(u.unread!==user.unread){user=u;shell();toast('Notifications');if(page==='dashboard'||page==='notices')render()}
  }catch{toast('Please check your connection and try again.')}
 }
},30000)
render()
