package help;
import java.util.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static help.Data.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.*;
import javax.imageio.ImageIO;
import java.io.*;
@RestController @RequestMapping("/api") @Transactional
class Accounts {
 final Data d; final BCryptPasswordEncoder enc;
 Accounts(Data d,BCryptPasswordEncoder enc){this.d=d;this.enc=enc;}
 record Identity(@NotBlank @Size(max=70)String name,@NotBlank @Pattern(regexp="[+]?[0-9]{10,15}")String phone,@Size(max=200)String address){}
 record Registration(@NotBlank @Email @Size(max=180)String email,@NotBlank @Size(min=10,max=72)String password,@NotNull @Pattern(regexp="CITIZEN|ASSISTANT")String kind,@NotNull @Valid Identity profile){}
 record Login(@NotBlank @Email @Size(max=180)String email,@NotBlank @Size(max=72)String password){}
 record Password(@NotBlank @Size(max=72)String current,@NotBlank @Size(min=10,max=72)String replacement){}
 String hash(String s){if(s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new IllegalArgumentException();return enc.encode(s);}
 @PostMapping("/auth/register") void register(@Valid @RequestBody Registration r){
  var p=r.profile; String email=r.email.toLowerCase(Locale.ROOT);
  d.write("insert into accounts(email,name,phone,kind,hashval) values(?,?,?,?,?)",email,p.name,p.phone,r.kind,hash(r.password));
  long uid=id(d.one("select id from accounts where email=?",email),"id");
  if("CITIZEN".equals(r.kind))d.write("insert into citizens(uid,address) values(?,?)",uid,p.address);
  d.log(uid,null,"Registered "+r.kind);
 }
 @PostMapping("/auth/login") void login(@Valid @RequestBody Login r,HttpServletRequest req){
  var rows=d.list("select id,hashval,enabled,epoch from accounts where email=?",r.email.toLowerCase(Locale.ROOT));
  if(rows.isEmpty()||!yes(rows.getFirst(),"enabled")||!enc.matches(r.password,(String)rows.getFirst().get("hashval")))throw new Problem(401,"Your login details are incorrect or your account is suspended.");
  if(req.getSession(false)!=null)req.getSession().invalidate();
  var s=req.getSession();var uid=id(rows.getFirst(),"id");s.setAttribute("uid",uid);s.setAttribute("epoch",rows.getFirst().get("epoch"));d.log(uid,null,"Signed in");
 }
 @PostMapping("/logout") void logout(HttpSession s){s.invalidate();}
 @GetMapping("/me") Map<String,Object> me(@AuthenticationPrincipal Long u){
  if(u==null)return null; var m=d.one("select a.id,a.kind,a.name,a.email,a.phone,coalesce(h.address,c.address) address,h.skills,h.experience,h.languages,h.hours,h.available,h.approval,(h.photo is not null) hasphoto from accounts a left join citizens c on c.uid=a.id left join helpers h on h.uid=a.id where a.id=?",u);
  m.put("unread",d.count("select count(*) from notices where uid=? and seen=false",u));return m;
 }
 @PostMapping("/profile") void edit(@AuthenticationPrincipal Long u,@Valid @RequestBody Identity p){
  if(!p.phone.equals(d.one("select phone from accounts where id=? for update",u).get("phone")))d.write("update alertprefs set smson=false where uid=?",u);
  d.write("update accounts set name=?,phone=? where id=?",p.name,p.phone,u);
  d.write("update citizens set address=? where uid=?",p.address,u);
  d.log(u,null,"Updated profile");
 }
 @PostMapping("/password") void password(@AuthenticationPrincipal Long u,@Valid @RequestBody Password p,HttpSession session){
  if(!enc.matches(p.current,(String)d.one("select hashval from accounts where id=? for update",u).get("hashval")))throw new Problem(403,"Check your current password.");
  d.write("update accounts set hashval=?,epoch=epoch+1 where id=?",hash(p.replacement),u);d.log(u,null,"Password changed");session.invalidate();
 }
 record Application(@NotBlank @Size(max=200) String address,@NotBlank @Size(max=200) String skills,@NotBlank @Size(max=200) String experience,@NotBlank @Size(max=120) String languages,@NotBlank @Size(max=120) String hours){}
 @PostMapping("/worker/apply") void apply(@AuthenticationPrincipal Long u,@Valid @RequestBody Application a){
  d.one("select id from accounts where id=? for update",u);
  var rows=d.list("select approval from helpers where uid=? for update",u);
  if(rows.isEmpty())d.write("insert into helpers(address,skills,experience,languages,hours,uid) values(?,?,?,?,?,?)",a.address,a.skills,a.experience,a.languages,a.hours,u);
  else{
   need("REJECTED".equals(rows.getFirst().get("approval")),"An application already exists.");
   d.write("update helpers set address=?,skills=?,experience=?,languages=?,hours=?,approval='PENDING',photo=null where uid=?",a.address,a.skills,a.experience,a.languages,a.hours,u);
  }
  d.log(u,null,"Applied to assist");d.write("insert into notices(uid,message) select id,? from accounts where kind='ADMIN'","New application #"+u);
 }
 @PostMapping("/worker/photo") void photo(@AuthenticationPrincipal Long u,@RequestParam MultipartFile file)throws IOException{
  try(var in=ImageIO.createImageInputStream(file.getInputStream())){
   var readers=ImageIO.getImageReaders(in);if(!readers.hasNext())throw new IllegalArgumentException();
   var reader=readers.next();
   try{reader.setInput(in);need(Set.of("PNG","JPEG").contains(reader.getFormatName().toUpperCase(Locale.ROOT))&&reader.getWidth(0)<=1400&&reader.getHeight(0)<=1400,"Choose a JPG or PNG up to 1400 pixels.");
    var out=new ByteArrayOutputStream();ImageIO.write(reader.read(0),"png",out);
    need(d.sql.update("update helpers set photo=? where uid=? and approval='PENDING'",out.toByteArray(),u)==1,"Only pending applications allow changes.");
   }finally{reader.dispose();}
  }catch(IOException e){throw new IllegalArgumentException();}
 }
 @GetMapping(value="/admin/photo/{id}",produces="image/png") byte[] photo(@PathVariable long id){return (byte[])d.one("select photo from helpers where uid=? and photo is not null",id).get("photo");}
 @PostMapping("/worker/available/{on}") void available(@AuthenticationPrincipal Long u,@PathVariable boolean on){
  need(d.sql.update("update helpers set available=? where uid=? and approval='APPROVED'",on,u)==1,"Approval required.");
  if(on)Bookings.offerOpen(d,u);
 }
 @GetMapping("/notices") List<?> inbox(@AuthenticationPrincipal Long u){return d.list("select id,message,created,seen from notices where uid=? order by id desc",u);}
 @PostMapping("/notices/read") void read(@AuthenticationPrincipal Long u){d.write("update notices set seen=true where uid=?",u);}
 record Message(@NotBlank @Size(max=600)String text){}
 @PostMapping("/support") void support(@AuthenticationPrincipal Long u,@Valid @RequestBody Message msg){
  d.write("insert into complaints(uid,body) values(?,?)",u,msg.text);
  d.write("insert into notices(uid,message) select id,'New support request' from accounts where kind='ADMIN'");
 }
 @GetMapping("/support") List<?> support(@AuthenticationPrincipal Long u){return d.list("select id,body,reply,created from complaints where uid=? order by id desc",u);}
 @GetMapping("/admin/{area}") List<?> admin(@PathVariable String area){return switch(area){
  case "people"->d.list("select id,name,email,kind,phone,enabled from accounts order by id desc");
  case "applications"->d.list("select h.uid,a.name,a.email,a.phone,h.address,h.skills,h.experience,h.languages,h.hours,h.approval,h.available,(h.photo is not null) hasphoto from helpers h join accounts a on a.id=h.uid order by h.updated desc");
  case "complaints"->d.list("select c.*,a.name from complaints c join accounts a on c.uid=a.id order by c.id desc");
  case "events"->d.list("select e.*,a.name from events e left join accounts a on a.id=e.actor order by e.id desc limit 500");
  default->throw new Problem(404,"Unknown section.");};}
 @PostMapping("/admin/complaints/{id}") void reply(@AuthenticationPrincipal Long u,@PathVariable long id,@Valid @RequestBody Message msg){
  var ticket=d.one("select uid from complaints where id=? for update",id);
  d.write("update complaints set reply=? where id=?",msg.text,id);d.tell(ticket.get("uid"),"Reply to support request #"+id);d.log(u,null,"Replied to request #"+id);
 }
 @PostMapping("/admin/decision/{id}/{decision}") void decide(@AuthenticationPrincipal Long u,@PathVariable long id,@PathVariable String decision){
  if(Set.of("APPROVED","REJECTED").contains(decision)){
   need(d.sql.update("update helpers set approval=?,available=false where uid=? and approval='PENDING'",decision,id)==1,"Application unavailable.");
   d.tell(id,"Application "+decision);
  }else if(Set.of("ENABLE","SUSPEND").contains(decision)){
   need(d.sql.update("update accounts set enabled=?,epoch=epoch+1 where id=? and kind<>'ADMIN'",decision.equals("ENABLE"),id)==1,"Cannot change this account.");
  }else throw new IllegalArgumentException();
  d.log(u,null,decision+" account #"+id);
 }
}
