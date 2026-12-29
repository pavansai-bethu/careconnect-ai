package com.careconnect;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
class IntegrationGatewayTest {
 @Test void simulationAndRules(){
  var i=new IntegrationGateway(Map.of(),new ObjectMapper(),(u,m,h,b)->{throw new AssertionError("Simulation must not call external API");});
  assertEquals("rules-demo",i.plan(1,2).get("mode"));
  assertEquals("simulation",i.syncCase("P-1001",1,2).get("mode"));
 }
 @Test void oauthAndIdempotentCaseUpsert(){
  AtomicInteger tokens=new AtomicInteger(),patches=new AtomicInteger();
  var i=new IntegrationGateway(Map.of("SF_INSTANCE_URL","https://sample.my.salesforce.com","SF_CLIENT_ID","id","SF_CLIENT_SECRET","secret"),new ObjectMapper(),(u,m,h,b)->{
   if(u.getPath().equals("/services/oauth2/token")){tokens.incrementAndGet();assertEquals("POST",m);assertEquals("grant_type=client_credentials",b);return new IntegrationGateway.Reply(200,"{\"access_token\":\"fake-token\",\"instance_url\":\"https://sample.my.salesforce.com\"}");}
   assertEquals("PATCH",m);assertTrue(u.getPath().endsWith("/Case/Demo_Integration_ID__c/CARECONNECT-P-1001"));
   return new IntegrationGateway.Reply(patches.incrementAndGet()==1?401:204,"");
  });
  assertEquals("salesforce",i.syncCase("P-1001",1,2).get("mode"));assertEquals(2,tokens.get());assertEquals(2,patches.get());
 }
 @Test void openaiUsesOnlyCounts(){
  var i=new IntegrationGateway(Map.of("OPENAI_API_KEY","dummy"),new ObjectMapper(),(u,m,h,b)->{assertEquals("api.openai.com",u.getHost());assertTrue(b.contains("scheduled appointments=2"));assertFalse(b.contains("P-1001"));assertTrue(b.contains("\"store\":false"));return new IntegrationGateway.Reply(200,"{\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Check scheduling.\"}]}]}");});
  assertEquals("openai",i.plan(2,1).get("mode"));
 }
 @Test void disallowUntrustedHosts(){assertThrows(IllegalStateException.class,()->IntegrationGateway.sfOrigin("https://evil.example"));assertThrows(IllegalStateException.class,()->IntegrationGateway.sfOrigin("https://foo.salesforce.com/anything"));}
}
