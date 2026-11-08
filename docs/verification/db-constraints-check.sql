\set ON_ERROR_STOP off
-- fixtures
INSERT INTO app_user (email,password_hash,full_name,role) VALUES
 ('c@x.test','h','Cust','CUSTOMER'),('t@x.test','h','Tech','TECHNICIAN');
INSERT INTO customer (user_id) SELECT id FROM app_user WHERE email='c@x.test';
INSERT INTO technician (user_id,home_latitude,home_longitude) SELECT id,55.93,23.31 FROM app_user WHERE email='t@x.test';
INSERT INTO service_request (customer_id,service_type_id,address_line,city,latitude,longitude,priority_weight,sla_deadline)
 SELECT (SELECT id FROM app_user WHERE email='c@x.test'),(SELECT id FROM service_type WHERE code='AC_REPAIR'),'A 1','Siauliai',55.9,23.3,4,now()+interval '1 day' FROM generate_series(1,3);

\echo '1) first appointment (expect INSERT 0 1)'
INSERT INTO appointment (request_id,technician_id,start_at,end_at)
 SELECT (SELECT min(id) FROM service_request),(SELECT id FROM app_user WHERE email='t@x.test'),'2026-11-10 09:00+00','2026-11-10 11:00+00';
\echo '2) overlapping appointment for same technician (expect exclusion violation)'
INSERT INTO appointment (request_id,technician_id,start_at,end_at)
 SELECT (SELECT min(id)+1 FROM service_request),(SELECT id FROM app_user WHERE email='t@x.test'),'2026-11-10 10:30+00','2026-11-10 12:00+00';
\echo '3) back-to-back appointment 11:00-12:00 (expect OK)'
INSERT INTO appointment (request_id,technician_id,start_at,end_at)
 SELECT (SELECT min(id)+1 FROM service_request),(SELECT id FROM app_user WHERE email='t@x.test'),'2026-11-10 11:00+00','2026-11-10 12:00+00';
\echo '4) second active appointment for the same request (expect unique violation)'
INSERT INTO appointment (request_id,technician_id,start_at,end_at)
 SELECT (SELECT min(id) FROM service_request),(SELECT id FROM app_user WHERE email='t@x.test'),'2026-11-11 09:00+00','2026-11-11 10:00+00';
\echo '5) cancel first, then overlapping slot becomes possible (expect OK)'
UPDATE appointment SET status='CANCELLED' WHERE start_at='2026-11-10 09:00+00';
INSERT INTO appointment (request_id,technician_id,start_at,end_at)
 SELECT (SELECT min(id)+2 FROM service_request),(SELECT id FROM app_user WHERE email='t@x.test'),'2026-11-10 09:30+00','2026-11-10 10:30+00';
\echo '6) negative stock (expect check violation)'
UPDATE spare_part SET stock_qty = -1 WHERE sku='FLT-AC-01';
\echo '7) end before start (expect check violation)'
INSERT INTO absence (technician_id,starts_at,ends_at) SELECT id,'2026-11-12 10:00+00','2026-11-12 09:00+00' FROM app_user WHERE email='t@x.test';
\echo '8) duplicate email, different case (expect unique violation)'
INSERT INTO app_user (email,password_hash,full_name,role) VALUES ('C@X.test','h','Dup','CUSTOMER');
