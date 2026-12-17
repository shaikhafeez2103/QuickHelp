package help;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.validation.Valid;
import java.util.*;
@Entity @Table(name="services")
class ServiceItem{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @NotBlank @Size(max=90) public String name;
 @NotBlank @Size(max=70) public String category;
 @NotBlank @Size(max=500) public String description;
 @NotBlank @Size(max=400) public String instructions;
 @NotBlank @Size(max=200) public String documents;
 @Min(1) @Max(8) public int estimate;
 @Min(1) @Max(10000) public int rate;
 public boolean active;
}
interface Catalog extends JpaRepository<ServiceItem,Long>{List<ServiceItem> findByActiveTrueOrderById();}
@RestController @RequestMapping("/api")
class Listings{final Catalog catalog;final Data db; Listings(Catalog c,Data d){catalog=c;db=d;}
 @GetMapping("/services") List<ServiceItem> services(){return catalog.findByActiveTrueOrderById();}
 @GetMapping("/admin/services") List<ServiceItem> all(){return catalog.findAll();}
 @PostMapping("/admin/services") @Transactional public ServiceItem save(@AuthenticationPrincipal Long uid,@Valid @RequestBody ServiceItem item){
  if(item.id!=null)db.one("select id from services where id=? for update",item.id);
  var saved=catalog.saveAndFlush(item);db.log(uid,null,"Updated service #"+saved.id);return saved;
 }
 @GetMapping("/community") List<?> community(){return db.list("select title,avg(rating) as stars,count(*) as votes from reviews r join bookings b on r.booking=b.id group by title");}
}
