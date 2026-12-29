package com.careconnect;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import java.time.*;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
public class CareConnectApplication {
 public static void main(String[] args){SpringApplication.run(CareConnectApplication.class,args);}
 @RestController @RequestMapping("/api")
 public static class CoordinationController {
  private final JdbcTemplate db; private final TransactionTemplate tx;
  private final IntegrationGateway integrations;
  CoordinationController(JdbcTemplate db,TransactionTemplate tx,ObjectMapper json){this.db=db;this.tx=tx;this.integrations=new IntegrationGateway(System.getenv(),json);}
  public record Booking(@JsonAlias("patient") String patientId,@JsonAlias("provider") String providerId,LocalDate date,LocalTime time,String type){}
  public record StatusChange(String status){}
  public record TaskChange(boolean done){}
  private static final String APPOINTMENT="select 'A-'||id as id, patient_id as patient, provider_id as provider, to_char(visit_date,'YYYY-MM-DD') as date, substring(visit_time::text,1,5) as time, visit_type as type, status from appointment";
  private static final String TASK="select id,patient_id as patient,title,to_char(due_date,'YYYY-MM-DD') as due,done from followup_task";
  @PostConstruct void initialize(){
   tx.executeWithoutResult(t->{
    if(db.queryForObject("select count(*) from workspace_event",Long.class)==0){seed();}
   });
  }
  private LocalDate weekday(LocalDate d){while(d.getDayOfWeek()==DayOfWeek.SATURDAY||d.getDayOfWeek()==DayOfWeek.SUNDAY)d=d.plusDays(1);return d;}
  private void seed(){
   LocalDate day=weekday(LocalDate.now()),next=weekday(day.plusDays(1));
   for(Object[] row:new Object[][]{{"P-1001","D1",day,LocalTime.parse("09:00"),"Routine visit","Scheduled"},{"P-1002","D2",day,LocalTime.parse("09:30"),"New patient visit","Scheduled"},{"P-1003","D3",day,LocalTime.parse("10:00"),"Follow-up","Scheduled"},{"P-1004","D1",next,LocalTime.parse("11:00"),"New patient visit","Scheduled"},{"P-1005","D2",day.minusDays(3),LocalTime.parse("11:30"),"Routine visit","Completed"}}){
    db.update("insert into appointment(patient_id,provider_id,visit_date,visit_time,visit_type,status) values(?,?,?,?,?,?) on conflict do nothing",row);
   }
   for(Object[] row:new Object[][]{{"T1","P-1005","Confirm follow-up appointment",next},{"T2","P-1002","Send appointment reminder",day},{"T3","P-1004","Verify intake form completion",next}})db.update("insert into followup_task(id,patient_id,title,due_date) values(?,?,?,?) on conflict do nothing",row);
   event("Initialized fictional coordination workspace");
  }
  private void event(String msg){db.update("insert into workspace_event(message) values(?)",msg);}
  private void integrationEvent(String id,String service,String mode,String outcome){
   tx.executeWithoutResult(t->{db.update("insert into integration_event(patient_id,service,mode,outcome) values(?,?,?,?)",id,service,mode,outcome);event(id+": "+service+" "+mode+" — "+outcome);});
  }
  private void writeGuard(HttpServletRequest req){if(!"1".equals(req.getHeader("X-CareConnect-Demo")))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Missing demo request header");}
  private void patient(String id){if(id==null||!id.matches("P-100[1-5]"))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Unknown synthetic patient");}
  @GetMapping("/health") Map<String,String> health(){return Map.of("status","ok","mode","synthetic-local","ai",integrations.aiMode(),"salesforce",integrations.sfMode());}
  @GetMapping("/patients") List<Map<String,Object>> patients(){return db.queryForList("select * from patient order by id");}
  @GetMapping("/providers") List<Map<String,Object>> providers(){return db.queryForList("select * from provider order by id");}
  @GetMapping("/appointments") List<Map<String,Object>> appointments(){return db.queryForList(APPOINTMENT+" order by visit_date,visit_time,id");}
  @GetMapping("/tasks") List<Map<String,Object>> tasks(){return db.queryForList(TASK+" order by due_date,id");}
  @GetMapping("/workspace") Map<String,Object> workspace(){return Map.of("appointments",appointments(),"tasks",tasks(),"activity",db.queryForList("select message from workspace_event order by seq desc limit 20",String.class),"cases",List.of(),"integrations",db.queryForList("select patient_id,service,mode,outcome,at::text as time from integration_event order by seq desc limit 20"));}
  @GetMapping("/integrations") Map<String,Object> integrationStatus(){return Map.of("configuration",health(),"events",db.queryForList("select patient_id,service,mode,outcome,at::text as time from integration_event order by seq desc limit 50"));}
  @GetMapping("/providers/{id}/availability") List<Map<String,Object>> availability(@PathVariable String id,@RequestParam LocalDate date){
   validateDate(date);return db.queryForList("select substring(slot::text,1,5) as time from provider_slot s where provider_id=? and not exists(select 1 from appointment a where a.provider_id=s.provider_id and a.visit_date=? and a.visit_time=s.slot and a.status<>'Cancelled') order by slot",id,date);
  }
  @PostMapping("/appointments") @ResponseStatus(HttpStatus.CREATED) @Transactional public Map<String,Object> book(@RequestBody Booking b,HttpServletRequest req){
   writeGuard(req);validate(b);try{Long id=db.queryForObject("insert into appointment(patient_id,provider_id,visit_date,visit_time,visit_type) values(?,?,?,?,?) returning id",Long.class,b.patientId(),b.providerId(),b.date(),b.time(),b.type());event("Booked A-"+id);return db.queryForMap(APPOINTMENT+" where id=?",id);}catch(DataIntegrityViolationException ex){throw new ResponseStatusException(HttpStatus.CONFLICT,"Unavailable slot or invalid demo identifier");}
  }
  @PutMapping("/appointments/{id}") @Transactional public Map<String,Object> reschedule(@PathVariable long id,@RequestBody Booking b,HttpServletRequest req){
   writeGuard(req);validate(b);try{int count=db.update("update appointment set patient_id=?,provider_id=?,visit_date=?,visit_time=?,visit_type=? where id=? and status='Scheduled'",b.patientId(),b.providerId(),b.date(),b.time(),b.type(),id);if(count!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Scheduled appointment not found");event("Rescheduled A-"+id);return db.queryForMap(APPOINTMENT+" where id=?",id);}catch(DataIntegrityViolationException ex){throw new ResponseStatusException(HttpStatus.CONFLICT,"Unavailable slot or invalid demo identifier");}
  }
  @PatchMapping("/appointments/{id}/status") @Transactional public Map<String,Object> status(@PathVariable long id,@RequestBody StatusChange change,HttpServletRequest req){
   writeGuard(req);if(change.status()==null||!Set.of("Completed","Cancelled").contains(change.status()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid status");
   if(db.update("update appointment set status=? where id=? and status='Scheduled'",change.status(),id)!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Appointment is not scheduled");
   if(change.status().equals("Completed"))db.update("insert into followup_task(id,patient_id,title,due_date) select ?,patient_id,'Confirm administrative follow-up',? from appointment where id=? on conflict do nothing","T-A-"+id,weekday(LocalDate.now().plusDays(1)),id);
   event("A-"+id+" marked "+change.status());return db.queryForMap(APPOINTMENT+" where id=?",id);
  }
  @PatchMapping("/tasks/{id}") @Transactional public Map<String,Object> task(@PathVariable String id,@RequestBody TaskChange change,HttpServletRequest req){
   writeGuard(req);if(db.update("update followup_task set done=? where id=?",change.done(),id)!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Task not found");event(id+(change.done()?" completed":" reopened"));return db.queryForMap(TASK+" where id=?",id);
  }
  private int scheduled(String id){return db.queryForObject("select count(*) from appointment where patient_id=? and status='Scheduled'",Integer.class,id);}
  private int pending(String id){return db.queryForObject("select count(*) from followup_task where patient_id=? and not done",Integer.class,id);}
  @PostMapping("/patients/{id}/plan") Map<String,Object> plan(@PathVariable String id,HttpServletRequest req){
   writeGuard(req);patient(id);try{var result=integrations.plan(scheduled(id),pending(id));integrationEvent(id,"openai",result.get("mode").toString(),"succeeded");return result;}catch(IllegalStateException ex){integrationEvent(id,"openai",integrations.aiMode(),"failed");throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,ex.getMessage());}
  }
  @PostMapping("/patients/{id}/salesforce") Map<String,Object> sync(@PathVariable String id,HttpServletRequest req){
   writeGuard(req);patient(id);try{var result=integrations.syncCase(id,scheduled(id),pending(id));integrationEvent(id,"salesforce",result.get("mode").toString(),"succeeded");return result;}catch(IllegalStateException ex){integrationEvent(id,"salesforce",integrations.sfMode(),"failed");throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,ex.getMessage());}
  }
  @PostMapping("/reset") @Transactional public Map<String,String> reset(HttpServletRequest req){
   writeGuard(req);db.update("delete from followup_task");db.update("delete from appointment");db.update("delete from integration_event");db.update("delete from workspace_event");seed();return Map.of("status","reset");
  }
  private void validate(Booking b){validateDate(b.date());patient(b.patientId());if(b.providerId()==null||b.time()==null||b.type()==null||!Set.of("Routine visit","Follow-up","New patient visit","Care coordination").contains(b.type()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid demo booking");}
  private void validateDate(LocalDate d){if(d==null||d.isBefore(LocalDate.now())||d.getDayOfWeek()==DayOfWeek.SATURDAY||d.getDayOfWeek()==DayOfWeek.SUNDAY)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select a current or future weekday");}
 }
}
