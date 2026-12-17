package help;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.core.env.Environment;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.http.MediaType;
import static help.Data.*;

@RestController @RequestMapping("/api/alerts")
class Alerts {
 final Data d;final Environment env;
 Alerts(Data d,Environment env){this.d=d;this.env=env;}
 String value(String key){return env.getProperty(key,"").trim();}
 boolean mail(String email){return !value("RESEND_API_KEY").isEmpty()&&!value("ALERT_FROM").isEmpty()&&Arrays.asList(value("ALERT_EMAIL_ALLOWLIST").split(",")).contains(email);}
 boolean sms(String phone){return phone.matches("[+][1-9][0-9]{7,14}")&&value("TWILIO_ACCOUNT_SID").matches("AC[a-fA-F0-9]{32}")&&!value("TWILIO_AUTH_TOKEN").isEmpty()&&!value("TWILIO_FROM").isEmpty()&&Arrays.asList(value("ALERT_SMS_ALLOWLIST").split(",")).contains(phone);}
 record Opt(boolean email,boolean sms){}
 @GetMapping Map<String,Boolean> status(@AuthenticationPrincipal Long uid){
  var a=d.one("select email,phone,mailon,smson from accounts a left join alertprefs p on a.id=p.uid where a.id=?",uid);
  return Map.of("mailReady",mail((String)a.get("email")),"smsReady",sms((String)a.get("phone")),"email",yes(a,"mailon"),"sms",yes(a,"smson"));
 }
 @PostMapping @Transactional public void preferences(@AuthenticationPrincipal Long uid,@RequestBody Opt p){
  d.one("select id from accounts where id=? for update",uid);
  var ready=status(uid);
  need((!p.email||ready.get("mailReady"))&&(!p.sms||ready.get("smsReady")),"Delivery channel unavailable.");
  d.write("delete from alertprefs where uid=?",uid);
  d.write("insert into alertprefs(uid,mailon,smson,afterid) select ?,?,?,coalesce(max(id),0) from notices where uid=?",uid,p.email,p.sms,uid);
 }
 @org.springframework.scheduling.annotation.Scheduled(fixedDelay=30000)
 public void dispatch(){
  if(value("RESEND_API_KEY").isBlank()&&value("TWILIO_AUTH_TOKEN").isBlank())return;
  for(String ch:List.of("email","sms")){
   boolean email=ch.equals("email");
   var rows=d.list("select n.id,a.email,a.phone from notices n join accounts a on a.id=n.uid join alertprefs p on p.uid=n.uid where a.enabled=true and n.id>p.afterid and "+(email?"p.mailon":"p.smson")+"=true and not exists(select 1 from deliveries where notice=n.id and channel=?) order by n.id limit 10",ch);
   for(var row:rows){
    var id=row.get("id");String recipient=(String)row.get(email?"email":"phone");
    try{d.write("insert into deliveries(notice,channel,outcome) values(?,?,'QUEUED')",id,ch);}
    catch(org.springframework.dao.DuplicateKeyException e){continue;}
    String outcome="SKIPPED";
    try{
     String text="Quick Help: you have a new update. Sign in to read your notifications.";
     if(email&&mail(recipient)){
      Checkout.client().build().post().uri("https://api.resend.com/emails").headers(h->h.setBearerAuth(value("RESEND_API_KEY")))
       .body(Map.of("from",value("ALERT_FROM"),"to",List.of(recipient),"subject","Quick Help update","text",text)).retrieve().toBodilessEntity();
      outcome="ACCEPTED";
     }else if(!email&&sms(recipient)){
      var form=new LinkedMultiValueMap<String,String>();form.add("From",value("TWILIO_FROM"));form.add("To",recipient);form.add("Body",text);
      String sid=value("TWILIO_ACCOUNT_SID");
      Checkout.client().build().post().uri("https://api.twilio.com/2010-04-01/Accounts/{sid}/Messages.json",sid)
       .headers(h->h.setBasicAuth(sid,value("TWILIO_AUTH_TOKEN"))).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().toBodilessEntity();
      outcome="ACCEPTED";
     }
    }catch(RuntimeException e){outcome="FAILED";}
    d.write("update deliveries set outcome=? where notice=? and channel=?",outcome,id,ch);
   }
  }
 }
}
