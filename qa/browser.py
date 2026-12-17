"""Use only on an isolated local database. Creates labelled QA records."""
from playwright.sync_api import sync_playwright,expect
import os,datetime,uuid,secrets
base=os.environ.get("QA_URL","http://127.0.0.1:8199")
assert base=='http://127.0.0.1:8199'
run=uuid.uuid4().hex[:10]
pw=secrets.token_urlsafe(18)
err=[]
def page(width):
 p=b.new_page(viewport={'width':width,'height':900})
 p.set_default_timeout(10000)
 p.on('pageerror',lambda e:err.append(str(e)))
 p.on('console',lambda m:err.append(m.text[:110]) if m.type=='error' else None)
 p.on('requestfailed',lambda r:err.append(r.url))
 p.on('response',lambda r:err.append((r.status,r.url)) if r.status>=400 else None)
 p.goto(base)
 expect(p.locator('h1')).to_contain_text('Helping You')
 assert p.evaluate('document.documentElement.scrollWidth')<=width
 return p
def click(p,label):p.get_by_text(label,exact=True).first.click()
def fill(p,**kw):
 for key,val in kw.items():p.locator('[name="'+key+'"]').fill(str(val))
def submit(p):
 p.locator('main form button:not([type=button])').first.click()
def join(p,name):
 if name=='worker':click(p,'Become an Assistant')
 else:click(p,'Log in');click(p,'Create citizen account')
 fill(p,name='QA '+run+name,phone='9000000000',email=run+name+'@example.org',password=pw)
 submit(p)
def action(p,label):
 click(p,label);p.locator('dialog button[value=yes]').click()
def ready(p,text):expect(p.locator('main')).to_contain_text(text)
def log(msg):print('PASS',msg,flush=True)
with sync_playwright() as w:
 b=w.chromium.launch(channel='chrome')
 c=page(390);h=page(1366);a=page(1180)
 try:
  c.locator('#lang').select_option('te');ready(c,'సహాయం బుక్ చేయండి')
  c.locator('#lang').select_option('hi');ready(c,'सहायता बुक करें')
  c.locator('#lang').select_option('en');ready(c,'Book Assistance')
  click(c,'Easy Mode');c.reload();ready(c,'Book Assistance');click(c,'Standard view')
  log('Homepage, Telugu, Hindi, English, Easy Mode persistence')
  join(h,'worker');fill(h,address='QA town',skills='Forms',experience='2 years',languages='Hindi',hours='Weekdays')
  submit(h);ready(h,'PENDING')
  click(a,'Log in');fill(a,email=os.environ['ADMIN_EMAIL'],password=os.environ['ADMIN_PASSWORD']);submit(a);ready(a,'Welcome')
  click(a,'Applications');a.locator('main .card').filter(has_text=run).get_by_text('Approve',exact=True).click();a.locator('dialog [value=yes]').click()
  ready(a,'APPROVED');click(h,'Overview');click(h,'Go available');ready(h,'Go offline')
  log('Assistant submitted, admin approved, worker available')
  join(c,'citizen');ready(c,'Welcome');click(c,'Book Assistance');click(c,'Government');c.locator('[data-act^=select]').click()
  day=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=5,minutes=30)))+datetime.timedelta(minutes=12)
  fill(c,starts=day.strftime('%Y-%m-%dT%H:%M'),duration=2);submit(c)
  fill(c,location='QA public office',notes='Help with a form');submit(c);ready(c,'₹120');click(c,'Next');click(c,'Book My Assistance')
  ready(c,'Waiting for an assistant.');bid=c.url.split('/')[-1];assert bid.isdecimal()
  print('QA',run,bid,flush=True)
  assert c.evaluate('document.documentElement.scrollWidth')<=390
  log('Six-step mobile booking and rate calculation')
  h.reload();ready(h,'Requests')
  h.locator('main .card').filter(has_text='#'+bid).get_by_text('Accept',exact=True).click();h.locator('dialog [value=yes]').click()
  ready(h,'ACCEPTED');click(h,'View details');action(h,'Start service');ready(h,'IN_PROGRESS');action(h,'Complete service');ready(h,'COMPLETED')
  c.reload();ready(c,'Leave a review');fill(c,feedback='QA feedback '+run);submit(c);ready(c,'QA feedback '+run)
  log('Accept, start, complete, rate')
  click(a,'Bookings');a.locator('main .card').filter(has_text='#'+bid).get_by_text('View details').click()
  fill(a,reference='test'+run);submit(a);a.locator('dialog [value=yes]').click();ready(a,'test'+run)
  click(a,'Overview');ready(a,'Recorded paid');click(a,'Manage services');click(a,'Edit');submit(a);ready(a,'Add service')
  log('Payment tracking, statistics and catalogue update')
  click(c,'Contact');fill(c,text='Test support '+run);submit(c);ready(c,'Test support '+run)
  click(a,'Complaints');ticket=a.locator('main .card').filter(has_text='Test support '+run);ticket.locator('textarea').fill('Test reply '+run);ticket.locator('button').click();expect(a.locator('#toast')).to_have_text('Saved');a.wait_for_timeout(650);c.reload();ready(c,'Test reply '+run)
  c.locator('a[href="#notices"]').click();click(c,'Mark all as read');ready(c,'COMPLETED')
  click(c,'Log out');ready(c,'Helping You')
  log('Support reply, notifications, sign out')
  click(c,'Log in');fill(c,email=run+'citizen@example.org',password=pw);submit(c);ready(c,'Welcome')
  click(c,'Profile');fill(c,name='Updated citizen',address='QA Town');submit(c);c.wait_for_timeout(700);c.reload();expect(c.locator('[name=name]')).to_have_value('Updated citizen')
  click(c,'Overview');click(c,'Book Assistance');click(c,'Railway');c.locator('[data-act^=select]').click()
  fill(c,starts=(day+datetime.timedelta(days=2)).strftime('%Y-%m-%dT%H:%M'),duration=1);submit(c)
  fill(c,location='Station');submit(c);click(c,'Next');click(c,'Book My Assistance');ready(c,'Waiting for an assistant.')
  action(c,'Cancel booking');ready(c,'CANCELLED');ready(c,'No payment due');click(c,'History');ready(c,'CANCELLED')
  log('Sign back in, profile persistence, cancellation and history')
  click(c,'Profile');fill(c,current=pw,replacement=pw+'Z');c.locator('form[data-form=password] button').click()
  c.wait_for_url('**/#login');fill(c,email=run+'citizen@example.org',password=pw+'Z');submit(c);ready(c,'Updated citizen')
  log('Password change and login with new password')
  click(a,'Activity log');ready(a,'CANCELLED');click(a,'Users');ready(a,'Updated citizen')
  a.goto(base+'/#detail/'+bid);ready(a,'Record payment');fill(a,reference='refund'+run);submit(a);a.locator('dialog [value=yes]').click();ready(a,'refund'+run)
  log('Admin activity log, users and refund tracking')
 finally:
  print('Errors',err[:10],flush=True)

  b.close()
 assert not err
