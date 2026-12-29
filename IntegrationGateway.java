package com.careconnect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;

/** Server-only integration boundary. Never send real patient information. */
public final class IntegrationGateway {
    record Reply(int status,String body){}
    @FunctionalInterface interface Transport { Reply send(URI uri,String method,Map<String,String> headers,String body) throws Exception; }
    private final Map<String,String> env;
    private final ObjectMapper json;
    private final Transport transport;
    private String token;
    private URI instance;
    public IntegrationGateway(Map<String,String> env,ObjectMapper json) {
        this(env,json,httpTransport());
    }
    IntegrationGateway(Map<String,String> env,ObjectMapper json,Transport transport){
        this.env=Map.copyOf(env); this.json=json; this.transport=transport;
    }
    private static Transport httpTransport(){
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
        return (uri,method,headers,body)->{
            var request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20)).method(method,HttpRequest.BodyPublishers.ofString(body));
            headers.forEach(request::header);
            var result=client.send(request.build(),HttpResponse.BodyHandlers.ofString());
            return new Reply(result.statusCode(),result.body());
        };
    }
    private String value(String key){return env.getOrDefault(key,"");}
    private boolean has(String key){return !value(key).isBlank();}
    public String aiMode(){return has("OPENAI_API_KEY")?"configured":"rules-demo";}
    public String sfMode(){
        if(has("SF_INSTANCE_URL")&&(has("SF_ACCESS_TOKEN")||(has("SF_CLIENT_ID")&&has("SF_CLIENT_SECRET"))))return "configured";
        if(has("SF_INSTANCE_URL")||has("SF_ACCESS_TOKEN")||has("SF_CLIENT_ID")||has("SF_CLIENT_SECRET"))return "incomplete";
        return "simulation";
    }
    static URI sfOrigin(String raw){
        try{
            var u=URI.create(raw);
            if(!"https".equals(u.getScheme())||u.getHost()==null||!u.getHost().endsWith(".salesforce.com")||u.getUserInfo()!=null||u.getPort()!=-1||u.getQuery()!=null||u.getFragment()!=null||!Set.of("","/").contains(u.getPath()))throw new IllegalArgumentException();
            return URI.create("https://"+u.getHost());
        }catch(RuntimeException e){throw new IllegalStateException("Invalid Salesforce HTTPS My Domain.");}
    }
    private Reply call(URI uri,String method,Map<String,String> headers,String body){
        try{
            Reply r=transport.send(uri,method,headers,body);
            if(r.body()!=null&&r.body().length()>1_000_000)throw new IllegalStateException("Response too large");
            return r;
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("External service interrupted.");}
        catch(Exception e){throw new IllegalStateException("External service unavailable.");}
    }
    private JsonNode parse(Reply r){
        if(r.status()<200||r.status()>=300)throw new IllegalStateException("External service returned HTTP "+r.status()+".");
        try{return r.body()==null||r.body().isBlank()?json.createObjectNode():json.readTree(r.body());}
        catch(Exception e){throw new IllegalStateException("Invalid external response.");}
    }
    private String encode(Object payload){
        try{return json.writeValueAsString(payload);}catch(Exception e){throw new IllegalStateException("Unable to encode request.");}
    }
    /** Use dedicated dev-org credentials. Reacquire token only on 401, once. */
    private synchronized void authorize(boolean force){
        if(!force&&token!=null)return;
        URI origin=sfOrigin(value("SF_INSTANCE_URL"));
        if(has("SF_CLIENT_ID")||has("SF_CLIENT_SECRET")){
            if(!has("SF_CLIENT_ID")||!has("SF_CLIENT_SECRET"))throw new IllegalStateException("Salesforce client credentials incomplete.");
            String basic=Base64.getEncoder().encodeToString((value("SF_CLIENT_ID")+":"+value("SF_CLIENT_SECRET")).getBytes(StandardCharsets.UTF_8));
            JsonNode response=parse(call(origin.resolve("/services/oauth2/token"),"POST",Map.of("Authorization","Basic "+basic,"Content-Type","application/x-www-form-urlencoded"),"grant_type=client_credentials"));
            token=response.path("access_token").asText("");
            instance=sfOrigin(response.path("instance_url").asText(origin.toString()));
            if(token.isBlank()){token=null;throw new IllegalStateException("Salesforce returned no access token.");}
        }else{token=value("SF_ACCESS_TOKEN");instance=origin;if(token.isBlank()){token=null;throw new IllegalStateException("Salesforce token missing.");}}
    }
    private synchronized Reply caseRequest(String path,String body,boolean force){
        authorize(force);
        return call(instance.resolve(path),"PATCH",Map.of("Authorization","Bearer "+token,"Content-Type","application/json"),body);
    }
    public Map<String,Object> syncCase(String patient,int scheduled,int pending){
        if(!patient.matches("P-100[1-5]"))throw new IllegalArgumentException("Only defined synthetic patient IDs are accepted.");
        String external="CARECONNECT-"+patient;
        if(sfMode().equals("simulation"))return Map.of("mode","simulation","externalId",external,"text","Simulated Case upsert; no external record was created.");
        if(!sfMode().equals("configured"))throw new IllegalStateException("Salesforce configuration incomplete.");
        String version=env.getOrDefault("SF_API_VERSION","v61.0");
        if(!version.matches("v[0-9]{2,3}\\.0"))throw new IllegalStateException("Invalid Salesforce API version.");
        String path="/services/data/"+version+"/sobjects/Case/Demo_Integration_ID__c/"+external;
        // No actual patient identity, diagnosis, contact details, or clinical data.
        String body=encode(Map.of("Subject","[CareConnect demo] "+patient,"Origin","Web","Description","Fictional coordination only. Scheduled visits: "+scheduled+"; pending administrative tasks: "+pending+"."));
        Reply response=caseRequest(path,body,false);
        if(response.status()==401&&has("SF_CLIENT_ID")&&has("SF_CLIENT_SECRET"))response=caseRequest(path,body,true);
        JsonNode result=parse(response);
        return Map.of("mode","salesforce","externalId",external,"recordId",result.path("id").asText(""),"text","Synthetic Case upsert succeeded.");
    }
    public Map<String,Object> plan(int scheduled,int pending){
        if(scheduled<0||pending<0)throw new IllegalArgumentException("Counts must be nonnegative.");
        if(aiMode().equals("rules-demo"))return Map.of("mode","rules-demo","text",scheduled+" scheduled visit(s); "+pending+" pending administrative task(s).","actions",List.of("Confirm appointment logistics.","Review open administrative tasks.","Check communication preferences."));
        String prompt="Provide a short administrative care coordination summary and checklist for fictional records. Do not provide clinical advice, treatment, diagnosis, or insurance decisions. Use only these aggregate counts: scheduled appointments="+scheduled+", pending administrative tasks="+pending+".";
        JsonNode response=parse(call(URI.create("https://api.openai.com/v1/responses"),"POST",Map.of("Authorization","Bearer "+value("OPENAI_API_KEY"),"Content-Type","application/json"),encode(Map.of("model",env.getOrDefault("OPENAI_MODEL","gpt-4.1-mini"),"input",prompt,"max_output_tokens",350,"store",false))));
        var parts=new ArrayList<String>();
        for(JsonNode item:response.path("output"))if(item.path("type").asText().equals("message"))for(JsonNode part:item.path("content"))if(part.path("type").asText().equals("output_text"))parts.add(part.path("text").asText());
        String answer=String.join("\n",parts).strip();
        if(answer.isEmpty())throw new IllegalStateException("OpenAI returned no text.");
        return Map.of("mode","openai","text",answer.substring(0,Math.min(3000,answer.length())),"actions",List.of());
    }
}
