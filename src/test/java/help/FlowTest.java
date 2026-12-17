package help;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import java.time.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:test;MODE=MySQL;DATABASE_TO_LOWER=TRUE","spring.datasource.username=sa","spring.datasource.password=","ADMIN_EMAIL=testadmin@example.org","ADMIN_PASSWORD=testOnly123456!"})
@AutoConfigureMockMvc
class FlowTest{
 @Autowired MockMvc mvc; @Autowired Data db; @Autowired ObjectMapper json;
 MockHttpSession session;
 JsonNode call(String path,Object body,int status)throws Exception{
  var r=(body==null?get("/api/"+path):post("/api/"+path).contentType("application/json").content(json.writeValueAsBytes(body))).header("X-Quick","1");
  if(session!=null)r.session(session);
  var reply=mvc.perform(r).andReturn();assertEquals(status,reply.getResponse().getStatus(),path);
  if(path.equals("auth/login")&&status==200)session=(MockHttpSession)reply.getRequest().getSession(false);
  return json.readTree(reply.getResponse().getContentAsByteArray());
 }
 String pass="testOnly123456!";
 void sign(String name,String kind,int status)throws Exception{call("auth/register",Map.of("email",name+"@example.org","password",pass,"kind",kind,"profile",Map.of("name",name,"phone","9000000000")),status);}
 void login(String name)throws Exception{session=null;call("auth/login",Map.of("email",name+"@example.org","password",pass),200);}
 @Test void access()throws Exception{
  sign("bad","ADMIN",400);call("bookings",null,401);
  call("auth/login",Map.of("email","wrong@example.org","password",pass),401);
  sign("normal","CITIZEN",200);sign("normal","CITIZEN",409);
  assertTrue(db.one("select hashval from accounts where name='normal'").get("hashval").toString().startsWith("$2"));
  login("normal");call("admin/people",null,403);call("worker/offers",null,403);
  assertEquals(403,mvc.perform(post("/api/logout").session(session)).andReturn().getResponse().getStatus());
 }
 @Test void booking()throws Exception{
  sign("worker","ASSISTANT",200);login("worker");var worker=session;long uid=call("me",null,200).get("id").asLong();
  call("worker/apply",Map.of("address","Town","skills","Forms","experience","1 year","languages","Hindi","hours","Days"),200);
  call("worker/available/true",Map.of(),409);login("testadmin");var admin=session;
  call("admin/decision/"+uid+"/APPROVED",Map.of(),200);session=worker;call("worker/available/true",Map.of(),200);
  sign("first","CITIZEN",200);login("first");var first=session;
  var req=new HashMap<String,Object>(Map.of("starts",LocalDateTime.now().plusDays(1).withNano(0).toString(),"duration",2,"rate",60,"service",1,"location","Station","notes",""));
  req.put("duration",0);call("citizen/bookings",req,400);req.put("duration",2);
  long id=call("citizen/bookings",req,200).get("id").asLong();String b="bookings/"+id;
  call("citizen/bookings",req,409);assertEquals(120,call(b,null,200).get("total").asInt());
  var review=Map.of("rating",5,"feedback","Helpful");call("citizen/review/"+id,review,404);
  sign("other","CITIZEN",200);login("other");var other=session;
  call(b,null,404);call(b+"/cancel",Map.of(),403);
  String second="bookings/"+call("citizen/bookings",req,200).get("id").asLong();
  session=worker;assertFalse(call("worker/offers",null,200).get(0).has("contact"));call(b,null,404);
  call(b+"/accept",Map.of(),200);call(second+"/accept",Map.of(),409);call(second+"/reject",Map.of(),200);assertEquals("VOID",db.one("select state from payments where booking=?",Long.parseLong(second.split("/")[1])).get("state"));
  call(b+"/complete",Map.of(),409);call(b+"/start",Map.of(),409);
  db.write("update bookings set starts=?,ends=? where id=?",java.sql.Timestamp.valueOf(LocalDateTime.now().plusMinutes(5)),java.sql.Timestamp.valueOf(LocalDateTime.now().plusMinutes(125)),id);
  call(b+"/start",Map.of(),200);call(b+"/complete",Map.of(),200);
  session=first;call("citizen/review/"+id,review,200);call("citizen/review/"+id,review,409);
  assertTrue(call("notices",null,200).size()>=4);
  session=admin;call("admin/payment/"+id,Map.of("state","PAID","reference","REC001"),200);
  assertEquals("PAID",call(b,null,200).get("state").asText());
  session=other;String third="bookings/"+call("citizen/bookings",req,200).get("id").asLong();
  call(third+"/cancel",Map.of(),200);call(third+"/cancel",Map.of(),409);assertEquals("VOID",call(third,null,200).get("state").asText());
 }
 @Test void privatePhotoAndRejection()throws Exception{
  sign("applicant","ASSISTANT",200);login("applicant");long uid=call("me",null,200).get("id").asLong();
  call("worker/apply",Map.of("address","Office","skills","Reading","experience","Volunteering","languages","Telugu","hours","Day"),200);
  var bytes=new java.io.ByteArrayOutputStream();
  javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4,4,1),"png",bytes);
  for(byte[] input:List.of(new byte[]{1,2,3},bytes.toByteArray())){
   var file=new org.springframework.mock.web.MockMultipartFile("file","profile.png","image/png",input);
   assertEquals(input.length==3?400:200,mvc.perform(multipart("/api/worker/photo").file(file).header("X-Quick","1").session(session)).andReturn().getResponse().getStatus());
  }
  call("admin/photo/"+uid,null,403);login("testadmin");
  var r=mvc.perform(get("/api/admin/photo/"+uid).session(session)).andReturn().getResponse();
  assertEquals(200,r.getStatus());assertEquals("image/png",r.getContentType());
  call("admin/decision/"+uid+"/REJECTED",Map.of(),200);
  login("applicant");call("worker/available/true",Map.of(),409);
 }
 @Test void suspension()throws Exception{
  sign("blocked","CITIZEN",200);login("blocked");var citizen=session;
  long id=call("me",null,200).get("id").asLong();login("testadmin");
  call("admin/decision/"+id+"/SUSPEND",Map.of(),200);
  session=citizen;call("bookings",null,401);
  session=null;call("auth/login",Map.of("email","blocked@example.org","password",pass),401);
 }
 @Test void changePassword()throws Exception{
  sign("change","CITIZEN",200);login("change");
  call("profile",Map.of("name","New name","phone","9000000001","address","Office"),200);
  assertEquals("New name",call("me",null,200).get("name").asText());
  call("password",Map.of("current",pass,"replacement",pass+"new"),200);session=null;
  call("auth/login",Map.of("email","change@example.org","password",pass),401);
  call("auth/login",Map.of("email","change@example.org","password",pass+"new"),200);
 }
 @Test void catalogRules()throws Exception{
  login("testadmin");var service=new HashMap<String,Object>(Map.of("name","Extra","category","General","description","Guidance","documents","List","instructions","Ask","estimate",1,"rate",40,"active",true));
  long id=call("admin/services",service,200).get("id").asLong();
  service.put("id",id);service.put("active",false);call("admin/services",service,200);
  assertFalse(call("services",null,200).toString().contains("Extra"));
 }
 @Test void paymentValidation() {
  var node=json.createObjectNode().put("id","plink_123").put("reference_id","qh-32").put("status","paid").put("amount",12000).put("amount_paid",12000).put("currency","INR");
  assertTrue(Checkout.verified(node,"plink_123",32,12000));
  assertFalse(Checkout.verified(node,"plink_123",33,12000));
  assertFalse(Checkout.verified(node,"plink_123",32,6000));
  assertFalse(Checkout.verified(node.put("status","created"),"plink_123",32,12000));
 }
 @Test void channelsOff()throws Exception{
  sign("alerts","CITIZEN",200);login("alerts");
  assertFalse(call("alerts",null,200).get("mailReady").asBoolean());
  call("alerts",Map.of("email",true,"sms",true),409);
  call("alerts",Map.of("email",false,"sms",false),200);
 }
 @org.springframework.beans.factory.annotation.Autowired Bookings jobs;
 @Test void expiredBooking()throws Exception{
  sign("late","CITIZEN",200);login("late");
  var r=Map.of("starts",LocalDateTime.now().plusDays(2).withNano(0).toString(),"duration",1,"rate",60,"service",1,"location","Office","notes","");
  long id=call("citizen/bookings",r,200).get("id").asLong();
  db.write("update bookings set starts=? where id=?",java.sql.Timestamp.valueOf(LocalDateTime.now().minusHours(1)),id);
  jobs.expire();assertEquals("VOID",call("bookings/"+id,null,200).get("state").asText());
 }
}
