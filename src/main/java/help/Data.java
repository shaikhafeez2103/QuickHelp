package help;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.*;
@Component
class Data{
 final JdbcTemplate sql;
 Data(JdbcTemplate sql){this.sql=sql;}
 List<Map<String,Object>> list(String q,Object... args){return sql.queryForList(q,args);}
 Map<String,Object> one(String q,Object... args){var rows=list(q,args);if(rows.isEmpty())throw new Problem(404,"Record unavailable.");return rows.getFirst();}
 int count(String q,Object... args){return sql.queryForObject(q,Integer.class,args);}
 void write(String q,Object... args){sql.update(q,args);}
 void tell(Object uid,String msg){if(uid!=null)write("insert into notices(uid,message) values(?,?)",uid,msg);}
 void log(long uid,Long booking,String action){write("insert into events(actor,booking,action) values(?,?,?)",uid,booking,action);}
 static void need(boolean ok,String text){if(!ok)throw new Problem(409,text);}
 static long id(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
 static boolean yes(Map<String,Object> row,String key){return Boolean.TRUE.equals(row.get(key))||"1".equals(String.valueOf(row.get(key)));}
}
