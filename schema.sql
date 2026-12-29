CREATE TABLE IF NOT EXISTS patient (id text PRIMARY KEY, name text NOT NULL, program text NOT NULL);
CREATE TABLE IF NOT EXISTS provider (id text PRIMARY KEY, name text NOT NULL, specialty text NOT NULL);
CREATE TABLE IF NOT EXISTS provider_slot (provider_id text REFERENCES provider(id), slot time NOT NULL, PRIMARY KEY(provider_id,slot));
CREATE TABLE IF NOT EXISTS appointment (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, patient_id text REFERENCES patient(id) NOT NULL, provider_id text REFERENCES provider(id) NOT NULL, visit_date date NOT NULL, visit_time time NOT NULL, visit_type text NOT NULL, status text NOT NULL DEFAULT 'Scheduled' CHECK(status IN ('Scheduled','Completed','Cancelled')), FOREIGN KEY(provider_id,visit_time) REFERENCES provider_slot(provider_id,slot));
CREATE UNIQUE INDEX IF NOT EXISTS provider_booking ON appointment(provider_id,visit_date,visit_time) WHERE status <> 'Cancelled';
CREATE UNIQUE INDEX IF NOT EXISTS patient_booking ON appointment(patient_id,visit_date,visit_time) WHERE status <> 'Cancelled';
INSERT INTO patient VALUES ('P-1001','Demo Patient A','Primary care'),('P-1002','Demo Patient B','Preventive care'),('P-1003','Demo Patient C','Follow-up care'),('P-1004','Demo Patient D','New patient'),('P-1005','Demo Patient E','Primary care') ON CONFLICT DO NOTHING;
INSERT INTO provider VALUES ('D1','Dr. Morgan Lee','Primary care'),('D2','Dr. Casey Patel','Internal medicine'),('D3','Dr. Taylor Reed','Care coordination') ON CONFLICT DO NOTHING;
INSERT INTO provider_slot VALUES ('D1','09:00'),('D1','10:00'),('D1','11:00'),('D1','14:00'),('D2','09:30'),('D2','11:30'),('D2','13:30'),('D2','15:30'),('D3','10:00'),('D3','11:00'),('D3','14:00'),('D3','15:00') ON CONFLICT DO NOTHING;

CREATE TABLE IF NOT EXISTS followup_task (
    id text PRIMARY KEY, patient_id text NOT NULL REFERENCES patient(id),
    title text NOT NULL, due_date date NOT NULL, done boolean NOT NULL DEFAULT false
);
CREATE TABLE IF NOT EXISTS workspace_event (
    seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, at timestamptz NOT NULL DEFAULT now(), message text NOT NULL
);
CREATE TABLE IF NOT EXISTS integration_event (
    seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, at timestamptz NOT NULL DEFAULT now(),
    patient_id text NOT NULL REFERENCES patient(id), service text NOT NULL, mode text NOT NULL,
    outcome text NOT NULL CHECK(outcome IN ('succeeded','failed'))
);
