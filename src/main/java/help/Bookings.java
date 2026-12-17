package help;
import java.util.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static help.Data.*;
import java.time.*;
import java.sql.Timestamp;
@RestController @RequestMapping("/api") @Transactional
class Bookings{
 final Data d; final Checkout checkout;
 Bookings(Data d,Checkout checkout){this.d=d;this.checkout=checkout;}
 @org.springframework.scheduling.annotation.Scheduled(fixedDelay=60000)
 public void expire(){
  var due=d.list("select id,citizen,helper from bookings where (status='PENDING' and starts<=current_timestamp) or (status='ACCEPTED' and ends<=current_timestamp) order by id limit 100 for update");
  for(var b:due){
   long id=id(b,"id");
   d.write("update bookings set status='CANCELLED' where id=?",id);
   voidPending(id);
   d.write("insert into events(actor,booking,action) values(null,?,'Expired automatically')",id);
   d.tell(b.get("citizen"),"Booking #"+id+" expired");
   d.tell(b.get("helper"),"Booking #"+id+" expired");
  }
 }
 private void voidPending(long id){
  d.write("update payments set state='VOID' where booking=? and state='PENDING'",id);
 }
 record Request(@Positive long service,@NotNull LocalDateTime starts,@Min(1) @Max(8) int duration,@NotBlank @Size(max=200) String location,@NotNull @Size(max=400) String notes,@Positive int rate){}
 static void offerOpen(Data d,long uid){
  for(var b:d.list("select id from bookings where status='PENDING' and starts>current_timestamp and not exists(select 1 from offers where uid=? and booking=bookings.id)",uid)){
   d.write("insert into offers(booking,uid) values(?,?)",b.get("id"),uid);
   d.tell(uid,"New request #"+b.get("id"));
  }
 }
 @PostMapping("/citizen/bookings") Map<String,Long> create(@AuthenticationPrincipal Long u,@Valid @RequestBody Request r){
  var start=Timestamp.valueOf(r.starts);var end=Timestamp.valueOf(r.starts.plusHours(r.duration));
  need(r.starts.isAfter(LocalDateTime.now())&&r.starts.isBefore(LocalDateTime.now().plusYears(1)),"Choose a future time within one year.");
  d.one("select uid from citizens where uid=? for update",u);
  var svc=d.one("select * from services where id=? and active=true for update",r.service);
  need(id(svc,"rate")==r.rate,"Price changed. Review your booking again.");
  need(d.count("select count(*) from bookings where citizen=? and status in ('PENDING','ACCEPTED','IN_PROGRESS') and starts<? and ends>?",u,end,start)==0,"You already have a booking at that time.");
  int cost=r.rate*r.duration;
  d.write("insert into bookings(citizen,service,title,description,starts,ends,duration,location,notes,rate,total,status) values(?,?,?,?,?,?,?,?,?,?,?,'PENDING')",u,r.service,svc.get("name"),svc.get("description"),start,end,r.duration,r.location,r.notes,r.rate,cost);
  long id=id(d.one("select id from bookings where citizen=? order by id desc limit 1",u),"id");
  d.write("insert into payments(booking,amount,state) values(?,?,'PENDING')",id,cost);
  for(var h:d.list("select uid from helpers join accounts on uid=id where approval='APPROVED' and available=true and enabled=true")){
   d.write("insert into offers(booking,uid) values(?,?)",id,h.get("uid"));d.tell(h.get("uid"),"New request #"+id);
  }
  d.log(u,id,"PENDING");d.tell(u,"Booking #"+id+" PENDING");return Map.of("id",id);
 }
 static final String SELECT="""
 select b.*,p.state,p.reference,r.rating,r.feedback,a.name as assistant,c.name as customer,c.phone as contact
 from bookings b join payments p on p.booking=b.id left join reviews r on r.booking=b.id
 left join accounts a on a.id=b.helper join accounts c on c.id=b.citizen
 """;
 String role(long uid){return (String)d.one("select kind from accounts where id=?",uid).get("kind");}
 @GetMapping("/bookings") List<?> all(@AuthenticationPrincipal Long u){
  var where=switch(role(u)){case "ADMIN"->"1=1";case "ASSISTANT"->"b.helper=?";default->"b.citizen=?";};
  return d.list(SELECT+" where "+where+" order by b.id desc",where.contains("?")?new Object[]{u}:new Object[0]);
 }
 @GetMapping("/worker/offers") List<?> offers(@AuthenticationPrincipal Long u){
  return d.list("select b.id,b.title,b.starts,b.duration,b.total,b.status from bookings b join offers o on o.booking=b.id join helpers h on h.uid=o.uid where o.uid=? and h.available=true and h.approval='APPROVED' and o.declined=false and b.status='PENDING' and b.starts>current_timestamp order by b.starts",u);
 }
 @GetMapping("/bookings/{id}") Map<String,Object> details(@AuthenticationPrincipal Long u,@PathVariable long id){
  var b=d.one(SELECT+" where b.id=? and (b.citizen=? or b.helper=? or ?='ADMIN')",id,u,u,role(u));
  b.put("testMode",checkout.ready());
  b.put("linked",d.count("select count(*) from checkout where booking=?",id)>0);
  b.put("timeline",d.list("select action,created from events where booking=? order by id",id));return b;
 }
 @PostMapping("/bookings/{id}/{action}") void transition(@AuthenticationPrincipal Long u,@PathVariable long id,@PathVariable String action){
  var kind=role(u);
  if(kind.equals("ASSISTANT"))d.one("select uid from helpers where uid=? and approval='APPROVED' for update",u);
  var b=d.one("select * from bookings where id=? for update",id);
  var old=b.get("status");var helper=b.get("helper");String next;
  if(action.equals("cancel")){
   if(!kind.equals("ADMIN")&&!u.equals(b.get("citizen")))throw new Problem(403,"Not your booking.");
   need(Set.of("PENDING","ACCEPTED").contains(old),"This booking cannot be cancelled.");next="CANCELLED";
  }else{
   if(!kind.equals("ASSISTANT"))throw new Problem(403,"Assistant access only.");
   if(action.equals("accept")||action.equals("reject")){
    need(old.equals("PENDING")&&d.count("select count(*) from offers o join helpers h on o.uid=h.uid where booking=? and o.uid=? and declined=false and available=true",id,u)==1,"This request is unavailable.");
    if(action.equals("reject")){
     d.write("update offers set declined=true where booking=? and uid=?",id,u);
     if(d.count("select count(*) from offers o join helpers h on h.uid=o.uid join accounts a on a.id=h.uid where booking=? and declined=false and available=true and enabled=true",id)>0){
      d.log(u,id,"Assistant declined");d.tell(b.get("citizen"),"Booking #"+id+" declined by one assistant. Still open.");return;
     }
     next="REJECTED";
    }else{
     need(d.count("select count(*) from bookings where id=? and starts>current_timestamp",id)==1,"This request has expired.");
     need(d.count("select count(*) from bookings where helper=? and status in ('ACCEPTED','IN_PROGRESS') and starts<? and ends>?",u,b.get("ends"),b.get("starts"))==0,"You have a conflicting appointment.");
     helper=u;next="ACCEPTED";
    }
   }else{
    if(!u.equals(helper))throw new Problem(403,"This assignment is unavailable.");
    if(action.equals("start")&&old.equals("ACCEPTED")){
     need(d.count("select count(*) from bookings where id=? and starts<=? and ends>current_timestamp",id,Timestamp.valueOf(LocalDateTime.now().plusMinutes(15)))==1,"Start within 15 minutes of the appointment or during its scheduled time.");
     need(d.count("select count(*) from bookings where helper=? and status='IN_PROGRESS'",u)==0,"Finish your current service first.");
     next="IN_PROGRESS";
    }else if(action.equals("complete")&&old.equals("IN_PROGRESS"))next="COMPLETED";
    else throw new Problem(409,"Invalid booking step.");
   }
  }
  d.write("update bookings set helper=?,status=?,completed=? where id=?",helper,next,next.equals("COMPLETED")?Timestamp.valueOf(LocalDateTime.now()):null,id);
  if(Set.of("CANCELLED","REJECTED").contains(next))voidPending(id);
  d.log(u,id,next);d.tell(b.get("citizen"),"Booking #"+id+" "+next);d.tell(helper,"Booking #"+id+" "+next);
 }
 record Review(@Min(1) @Max(5)int rating,@NotBlank @Size(max=500)String feedback){}
 @PostMapping("/citizen/review/{id}") void review(@AuthenticationPrincipal Long u,@PathVariable long id,@Valid @RequestBody Review r){
  var b=d.one("select helper from bookings where id=? and citizen=? and status='COMPLETED' for update",id,u);
  d.write("insert into reviews(booking,rating,feedback) values(?,?,?)",id,r.rating,r.feedback);d.tell(b.get("helper"),"Review for booking #"+id);d.log(u,id,"Reviewed");
 }
 record Payment(@NotNull @Pattern(regexp="PAID|FAILED|REFUNDED")String state,@NotBlank @Pattern(regexp="[a-zA-Z0-9_-]{3,90}")String reference){}
 @PostMapping("/admin/payment/{id}") void pay(@AuthenticationPrincipal Long u,@PathVariable long id,@Valid @RequestBody Payment p){
  var b=d.one("select state,citizen,helper from payments join bookings on booking=id where id=? and status='COMPLETED' for update",id);
  need(d.count("select count(*) from checkout where booking=?",id)==0,"Use the payment provider for this booking.");
  need(switch(b.get("state").toString()){case "PENDING","FAILED"->!p.state.equals("REFUNDED");case "PAID"->p.state.equals("REFUNDED");default->false;},"Invalid payment change.");
  d.write("update payments set state=?,reference=? where booking=?",p.state,p.reference,id);
  String msg="Payment "+p.state;d.log(u,id,msg);d.tell(b.get("citizen"),msg+" #"+id);d.tell(b.get("helper"),msg+" #"+id);
 }
}
