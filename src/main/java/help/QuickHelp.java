package help;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.beans.factory.annotation.Value;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication(exclude=UserDetailsServiceAutoConfiguration.class)
public class QuickHelp {
 public static void main(String[] args){TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));SpringApplication.run(QuickHelp.class,args);}
 @Bean BCryptPasswordEncoder bcrypt(){return new BCryptPasswordEncoder(11);}
 @Bean SecurityFilterChain chain(HttpSecurity http,JdbcTemplate db)throws Exception{
  return http.csrf(c->c.disable()).requestCache(c->c.disable()).logout(c->c.disable())
   .headers(h->h.contentSecurityPolicy(c->c.policyDirectives("default-src 'self'; img-src 'self' blob: data:; object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")))
   .addFilterBefore(new OncePerRequestFilter(){
    final Map<String,Integer> hits=new ConcurrentHashMap<>();long window;
    synchronized boolean limit(String ip){
     long now=System.currentTimeMillis()/60000;
     if(now!=window){window=now;hits.clear();}
     return hits.size()>10000||hits.merge(ip,1,Integer::sum)>30;
    }
    protected void doFilterInternal(HttpServletRequest r,HttpServletResponse s,FilterChain chain)throws ServletException,java.io.IOException{
     String path=r.getServletPath();
     // All writes require a non-simple header. No cross-origin preflight is allowed.
     if(!"GET".equals(r.getMethod())&&(!"1".equals(r.getHeader("X-Quick"))||"cross-site".equals(r.getHeader("Sec-Fetch-Site")))){s.setStatus(403);return;}
     if(path.startsWith("/api/auth/")&&limit(r.getRemoteAddr())){s.setStatus(429);return;}
     var session=r.getSession(false);
     if(session!=null&&session.getAttribute("uid") instanceof Long id){
      var kinds=db.queryForList("select kind from accounts where id=? and enabled=true and epoch=?",String.class,id,session.getAttribute("epoch"));
      if(kinds.isEmpty())session.invalidate();
      else SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(id,null,List.of(new SimpleGrantedAuthority("ROLE_"+kinds.getFirst()))));
     }
     chain.doFilter(r,s);
    }
   },AnonymousAuthenticationFilter.class)
   .authorizeHttpRequests(c->c.requestMatchers("/api/admin/**").hasRole("ADMIN").requestMatchers("/api/worker/**").hasRole("ASSISTANT")
    .requestMatchers("/api/citizen/**").hasRole("CITIZEN").requestMatchers("/api/me","/api/auth/login","/api/auth/register","/api/services","/api/community").permitAll()
    .requestMatchers("/api/**").authenticated().anyRequest().permitAll())
   .exceptionHandling(c->c.authenticationEntryPoint((r,s,e)->s.setStatus(401)).accessDeniedHandler((r,s,e)->s.setStatus(403))).build();
 }
 @Bean ApplicationRunner seed(JdbcTemplate db,BCryptPasswordEncoder enc,@Value("${ADMIN_EMAIL:}") String admin,@Value("${ADMIN_PASSWORD:}") String secret){
  return args->{
   if(!admin.isBlank()&&secret.length()>=14&&db.queryForObject("select count(*) from accounts where kind='ADMIN'",Integer.class)==0)
    db.update("insert into accounts(name,email,phone,kind,hashval) values('Coordinator',?,'','ADMIN',?)",admin.toLowerCase(Locale.ROOT),enc.encode(secret));
   if(db.queryForObject("select count(*) from services",Integer.class)==0){
    for(String entry:List.of(
     "Government|Forms & certificates|Get help with applications, certificate requests and public office procedures.|Bring your form and any official checklist.",
     "Railway|Station guidance|Find your platform and coach, understand a ticket or get boarding guidance.|Bring your ticket. Confirm changes with station staff.",
     "Banking|Bank paperwork|Understand forms, receipts and digital banking steps. No transactions or credential handling.|Bring the blank form. Keep account details covered.",
     "Digital|Online applications|Learn to fill in online forms, upload documents and use your device.|Bring your own device and keep control of it.",
     "General|Everyday assistance|Get patient, step-by-step help navigating an unfamiliar public service.|Bring any written instructions you received.")){
     var a=entry.split("[|]");
     db.update("insert into services(category,name,description,documents,instructions,estimate,rate) values(?,?,?,?,?,1,60)",a[0],a[1],a[2],a[3],"Meet in a public place. Never share passwords, OTPs or PINs.");
    }
   }
  };
 }
}
class Problem extends RuntimeException {
 final int status;
 Problem(int status,String text){super(text);this.status=status;}
}
@RestControllerAdvice class Errors{
 @ExceptionHandler(Problem.class) ResponseEntity<?> problem(Problem p){return ResponseEntity.status(p.status).body(Map.of("error",p.getMessage()));}
 @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class) ResponseEntity<?> duplicate(){return ResponseEntity.status(409).body(Map.of("error","This entry already exists."));}
 @ExceptionHandler({org.springframework.web.bind.MethodArgumentNotValidException.class,org.springframework.http.converter.HttpMessageNotReadableException.class,IllegalArgumentException.class})
 ResponseEntity<?> invalid(){return ResponseEntity.badRequest().body(Map.of("error","Check the required fields and try again."));}
}
