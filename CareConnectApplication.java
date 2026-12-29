package com.careconnect;
import java.time.*;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@SpringBootApplication
public class CareConnectApplication {
 public static void main(String[] args){SpringApplication.run(CareConnectApplication.class,args);}
 @RestController @RequestMapping("/api")
 static class CoordinationController {
  private final JdbcTemplate db;
  CoordinationController(JdbcTemplate db){this.db=db;}
  record Booking(String patientId,String providerId,LocalDate date,LocalTime time,String type){}
  record StatusChange(String status){}
  @GetMapping("/health") Map<String,String> health(){return Map.of("status","ok","mode","synthetic-local");}
  @GetMapping("/patients") List<Map<String,Object>> patients(){return db.queryForList("select * from patient order by id");}
  @GetMapping("/providers") List<Map<String,Object>> providers(){return db.queryForList("select * from provider order by id");}
  @GetMapping("/appointments") List<Map<String,Object>> appointments(){return db.queryForList("select * from appointment order by visit_date,visit_time");}
  @GetMapping("/providers/{id}/availability") List<Map<String,Object>> availability(@PathVariable String id,@RequestParam LocalDate date){
   validateDate(date);return db.queryForList("select slot from provider_slot s where provider_id=? and not exists(select 1 from appointment a where a.provider_id=s.provider_id and a.visit_date=? and a.visit_time=s.slot and a.status<>'Cancelled') order by slot",id,date);
  }
  @PostMapping("/appointments") @ResponseStatus(HttpStatus.CREATED) Map<String,Object> book(@RequestBody Booking b){
   validate(b);try{return db.queryForMap("insert into appointment(patient_id,provider_id,visit_date,visit_time,visit_type) values(?,?,?,?,?) returning *",b.patientId(),b.providerId(),b.date(),b.time(),b.type());}catch(DataIntegrityViolationException ex){throw new ResponseStatusException(HttpStatus.CONFLICT,"Unavailable slot or invalid demo identifier");}
  }
  @PutMapping("/appointments/{id}") Map<String,Object> reschedule(@PathVariable long id,@RequestBody Booking b){
   validate(b);try{int count=db.update("update appointment set patient_id=?,provider_id=?,visit_date=?,visit_time=?,visit_type=? where id=? and status='Scheduled'",b.patientId(),b.providerId(),b.date(),b.time(),b.type(),id);if(count!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Scheduled appointment not found");return db.queryForMap("select * from appointment where id=?",id);}catch(DataIntegrityViolationException ex){throw new ResponseStatusException(HttpStatus.CONFLICT,"Unavailable slot or invalid demo identifier");}
  }
  @PatchMapping("/appointments/{id}/status") Map<String,Object> status(@PathVariable long id,@RequestBody StatusChange change){
   if(change.status()==null||!Set.of("Completed","Cancelled").contains(change.status()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid status");
   if(db.update("update appointment set status=? where id=? and status='Scheduled'",change.status(),id)!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Appointment is not scheduled");
   return db.queryForMap("select * from appointment where id=?",id);
  }
  private void validate(Booking b){validateDate(b.date());if(b.patientId()==null||b.providerId()==null||b.time()==null||b.type()==null||!Set.of("Routine visit","Follow-up","New patient visit","Care coordination").contains(b.type()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid demo booking");}
  private void validateDate(LocalDate d){if(d==null||d.isBefore(LocalDate.now())||d.getDayOfWeek()==DayOfWeek.SATURDAY||d.getDayOfWeek()==DayOfWeek.SUNDAY)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select a current or future weekday");}
 }
}
