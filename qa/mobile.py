"""Mobile emulation on a disposable local instance. No physical microphone required."""
from playwright.sync_api import sync_playwright,expect
from datetime import datetime,timedelta
from uuid import uuid4
import secrets
url='http://127.0.0.1:8199'
with sync_playwright() as w:
 b=w.chromium.launch(channel='chrome')
 for lang,heading in [('hi','सहायता बुक करें'),('te','సహాయం బుక్ చేయండి')]:
  ctx=b.new_context(**w.devices['Pixel 7'])
  p=ctx.new_page()
  errors=[]
  p.on('pageerror',lambda e:errors.append(str(e)))
  p.set_default_timeout(7000)
  p.goto(url+'/#register')
  for k,v in dict(name='Mobile QA',email=uuid4().hex+'@example.org',phone='9000000000',password=secrets.token_hex(16)).items():
   p.locator('[name='+k+']').fill(v)
  p.locator('main form button').click()
  p.wait_for_url('**/#dashboard')
  p.locator('#lang').select_option(lang)
  p.get_by_text(heading,exact=True).click()
  p.locator('[data-act^=category]').first.click()
  p.locator('[data-act^=select]').first.click()
  p.locator('[name=starts]').fill((datetime.now()+timedelta(days=4)).strftime('%Y-%m-%dT15:30'))
  p.locator('main form button').click()
  p.locator('[name=location]').fill('QA')
  notes=p.locator('[name=notes]');notes.fill('Manual entry')
  permission='navigator.permissions.query({name:"microphone"}).then(x=>x.state)'
  state=p.evaluate(permission)
  p.locator('[data-act=dictate]').click()
  expect(p.locator('dialog')).to_be_visible()
  p.locator('dialog [value=no]').click()
  assert state==p.evaluate(permission)
  expect(notes).to_have_value('Manual entry')
  ctx.grant_permissions([],origin=url)
  assert p.evaluate(permission)=='denied'
  if p.evaluate(permission)=='denied':
   p.locator('[data-act=dictate]').click()
   p.locator('dialog [value=yes]').click()
   expect(p.locator('#toast')).to_contain_text('अनुमति' if lang=='hi' else 'అనుమతి')
   expect(notes).to_have_value('Manual entry')
   print(lang,'mic denied fallback passed')
  p.locator('main form button:not([type=button])').click()
  expect(p.locator('main')).to_contain_text('Manual entry')
  p.locator('[data-act=next]').click()
  p.locator('[data-act=confirm]').click()
  p.locator('[data-act^=cancel]').click()
  p.locator('dialog [value=yes]').click()
  expect(p.locator('main')).to_contain_text('₹0')
  assert p.evaluate('document.documentElement.scrollWidth<=innerWidth')
  assert not errors,errors
  print(lang,'PASS mobile booking, microphone cancel, manual entry, cancellation')
  ctx.close()
 b.close()
