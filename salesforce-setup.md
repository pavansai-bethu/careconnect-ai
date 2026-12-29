# Salesforce Developer Org integration — ClaimsLab + CareConnect

Use a dedicated Salesforce **Developer Org**, not a production or employer org. The public GitHub Pages applications always simulate Salesforce; run the server locally for actual calls. Use fictional data exclusively.

## 1. Case and permissions

In Salesforce Setup → Object Manager → Case → Fields & Relationships, create Text (80) field **Demo Integration ID**, API name `Demo_Integration_ID__c`. Mark **External ID** and **Unique**. Grant field read/write and Case create/read/update to a dedicated API integration user via the least-privilege permission set. Follow your org's access and required-field policies; don't grant admin privileges just for this demo.

## 2. OAuth

In Setup, use External Client Apps to create a local app for this demonstration, enable OAuth with the API scope, enable the client credentials flow, and configure the dedicated run-as integration user in the policy. Copy the consumer key and secret privately into your local environment. The exact controls may differ by Salesforce edition. Use the HTTPS My Domain URL for your Developer Org.

[External Client Apps](https://developer.salesforce.com/docs/platform/external-client-apps/overview) · [Client credentials OAuth flow](https://help.salesforce.com/s/articleView?id=xcloud.remoteaccess_oauth_client_credentials_flow.htm&type=5) · [REST upsert using external ID](https://developer.salesforce.com/docs/atlas.en-us.api_rest.meta/api_rest/dome_upsert.htm)

## 3. Run locally

Set these environment variables in your local shell or a secure secrets manager; do not put real values in Git, browser JavaScript, screenshots, or chat.

| Variable | Meaning |
|---|---|
| SF_INSTANCE_URL | https://your-domain.my.salesforce.com |
| SF_CLIENT_ID | OAuth consumer key |
| SF_CLIENT_SECRET | OAuth consumer secret |
| SF_API_VERSION | Optional, defaults to v61.0 |
| SF_TARGET | Set to case for ClaimsLab; CareConnect always uses Case |

As an alternative for short manual testing, provide a short-lived `SF_ACCESS_TOKEN` instead of the client ID and secret. Client credentials are preferred; servers acquire a token and retry once with a new token on a 401. Never use your Salesforce password in code.

Run ClaimsLab with `python server.py` and CareConnect with `mvn spring-boot:run`. Open localhost:8000 or localhost:8080 respectively. Confirm configuration mode, then select a fictional claim/patient and sync. Verify the Case in Salesforce by the external ID (`CLAIMSLAB-CLM-1001` or `CARECONNECT-P-1001`), then sync again and confirm it updates the same Case rather than creating a duplicate. The integration activity panel records success/failure and mode; no assertion of external success is made before a successful response. Resetting the local demo does not delete external Cases. Remove test Cases in the Developer Org when done.

For legacy ClaimsLab installations, the default `SF_TARGET=claim` uses the existing custom object `Healthcare_Claim__c` and `External_Claim_ID__c`; Case mode requires only the new Case field. No real patient data is permitted in either project, and no live credentials have been used in this repository's automated tests.
