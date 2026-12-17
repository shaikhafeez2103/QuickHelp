package help;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.core.env.Environment;
import com.fasterxml.jackson.databind.JsonNode;
import static help.Data.*;

@RestController @RequestMapping("/api/citizen/checkout")
class Checkout {
 final Data d;
 final Environment env;
 Checkout(Data d,Environment env){this.d=d;this.env=env;}
 static RestClient.Builder client(){
  var http=new SimpleClientHttpRequestFactory();http.setConnectTimeout(4000);http.setReadTimeout(8000);
  return RestClient.builder().requestFactory(http);
 }
 boolean ready(){return env.getProperty("RAZORPAY_KEY_ID","").startsWith("rzp_test_")&&!env.getProperty("RAZORPAY_KEY_SECRET","").isBlank();}
 static boolean verified(JsonNode data,String link,long id,long paise){
  return data!=null && link.equals(data.path("id").asText()) && ("qh-"+id).equals(data.path("reference_id").asText())
    && "paid".equals(data.path("status").asText())&&"INR".equals(data.path("currency").asText())
    && data.path("amount").asLong(-1)==paise && data.path("amount_paid").asLong(-1)==paise;
 }
 @PostMapping("/{id}") @Transactional
 public Map<String,String> checkout(@AuthenticationPrincipal Long uid,@PathVariable long id){
  var b=d.one("select p.state,p.amount,b.helper from bookings b join payments p on b.id=p.booking where b.id=? and b.citizen=? and b.status='COMPLETED' for update",id,uid);
  if(!ready())throw new Problem(503,"Test checkout is unavailable.");
  need(Set.of("PENDING","FAILED").contains(b.get("state")),"Payment already settled.");
  long amount=id(b,"amount")*100;
  var client=client().baseUrl("https://api.razorpay.com/v1/payment_links")
    .defaultHeaders(h->h.setBasicAuth(env.getRequiredProperty("RAZORPAY_KEY_ID"),env.getRequiredProperty("RAZORPAY_KEY_SECRET"))).build();
  var previous=d.list("select linkid,linkurl from checkout where booking=?",id);
  try{
   if(previous.isEmpty()){
    var data=client.post().body(Map.of("amount",amount,"currency","INR","reference_id","qh-"+id,"accept_partial",false,
      "description","Quick Help test appointment","notify",Map.of("sms",false,"email",false))).retrieve().body(JsonNode.class);
    String link=data.path("id").asText(),url=data.path("short_url").asText();
    need(link.matches("plink_[a-zA-Z0-9]+")&&url.matches("https://rzp[.]io/[a-zA-Z0-9_/-]+"),"Invalid checkout response.");
    d.write("insert into checkout(booking,linkid,linkurl) values(?,?,?)",id,link,url);
    return Map.of("url",url);
   }
   String link=(String)previous.getFirst().get("linkid");
   var data=client.get().uri("/{key}",link).retrieve().body(JsonNode.class);
   if(!verified(data,link,id,amount)){
    need(data!=null&&"created".equals(data.path("status").asText()),"Payment not verified.");
    return Map.of("url",(String)previous.getFirst().get("linkurl"));
   }
   d.write("update payments set state='PAID',reference=? where booking=?",link,id);
   d.log(uid,id,"Test payment verified");d.tell(uid,"Test payment verified #"+id);d.tell(b.get("helper"),"Test payment verified #"+id);
   return Map.of("state","PAID");
  }catch(org.springframework.web.client.RestClientException ex){throw new Problem(502,"Payment not verified.");}
 }
}
