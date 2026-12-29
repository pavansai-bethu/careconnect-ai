package com.careconnect;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import java.time.LocalDate;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class CoordinationApiTest {
 @Autowired TestRestTemplate http;
 private HttpEntity<Map<String,Object>> request(Map<String,Object> body){var h=new HttpHeaders();h.set("X-CareConnect-Demo","1");h.setContentType(MediaType.APPLICATION_JSON);return new HttpEntity<>(body,h);}
 @Test void persistedWorkflowAndConflict(){
  assertEquals(HttpStatus.FORBIDDEN,http.postForEntity("/api/reset",Map.of(),Map.class).getStatusCode());
  assertEquals(HttpStatus.OK,http.postForEntity("/api/reset",request(Map.of()),Map.class).getStatusCode());
  LocalDate d=LocalDate.now().plusDays(7);while(d.getDayOfWeek().getValue()>5)d=d.plusDays(1);
  Map<String,Object> b=Map.of("patient","P-1001","provider","D1","date",d.toString(),"time","14:00","type","Follow-up");
  var a=http.postForEntity("/api/appointments",request(b),Map.class);assertEquals(HttpStatus.CREATED,a.getStatusCode());
  assertEquals(HttpStatus.CONFLICT,http.postForEntity("/api/appointments",request(b),Map.class).getStatusCode());
  String id=a.getBody().get("id").toString().substring(2);
  // TestRestTemplate default JDK transport need not support PATCH; use Java HTTP client.
  try{
   var uri=java.net.URI.create(http.getRootUri()+"/api/appointments/"+id+"/status");
   var req=java.net.http.HttpRequest.newBuilder(uri).header("Content-Type","application/json").header("X-CareConnect-Demo","1").method("PATCH",java.net.http.HttpRequest.BodyPublishers.ofString("{\"status\":\"Completed\"}")).build();
   assertEquals(200,java.net.http.HttpClient.newHttpClient().send(req,java.net.http.HttpResponse.BodyHandlers.ofString()).statusCode());
  }catch(Exception ex){fail(ex);}
  assertTrue(http.getForObject("/api/workspace",String.class).contains("T-A-"+id));
 }
}
