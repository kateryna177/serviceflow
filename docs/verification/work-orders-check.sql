-- Step 2.4 check: V4 backfill and the atomic write-off of spare parts.
-- Run on an empty database after V1..V3 have been applied, then V4. Expected results are in the comments.
\set ON_ERROR_STOP off
INSERT INTO app_user (email,password_hash,full_name,role) VALUES ('c@x.test','h','Cust','CUSTOMER'),('t@x.test','h','Tech','TECHNICIAN');
INSERT INTO customer (user_id) SELECT id FROM app_user WHERE email='c@x.test';
INSERT INTO technician (user_id,home_latitude,home_longitude) SELECT id,55.93,23.31 FROM app_user WHERE email='t@x.test';
INSERT INTO service_request (customer_id,service_type_id,address_line,city,latitude,longitude,priority_weight,sla_deadline)
 SELECT (SELECT id FROM app_user WHERE email='c@x.test'),(SELECT id FROM service_type WHERE code='AC_REPAIR'),'A '||g,'Siauliai',55.9,23.3,4,now()+interval '1 day' FROM generate_series(1,5) g;
INSERT INTO appointment (request_id,technician_id,start_at,end_at,status)
 SELECT r.id,(SELECT id FROM app_user WHERE email='t@x.test'),
        ('2026-11-1'||r.rn||' 09:00+00')::timestamptz, ('2026-11-1'||r.rn||' 10:00+00')::timestamptz,
        (ARRAY['CONFIRMED','PROPOSED','IN_PROGRESS','DONE','CANCELLED'])[r.rn]
 FROM (SELECT id, row_number() OVER (ORDER BY id) rn FROM service_request) r;

\echo '--- V4 (run the migration file now), then:'
\echo '1) expected: CONFIRMED->ASSIGNED, PROPOSED->ASSIGNED, IN_PROGRESS->IN_PROGRESS, DONE->COMPLETED, CANCELLED->(no order)'
SELECT a.status AS appointment, w.status AS work_order FROM appointment a LEFT JOIN work_order w ON w.appointment_id = a.id ORDER BY a.id;

\echo '2) the same statement the application uses for a write-off (stock 3, ask 2 twice: first UPDATE 1, second UPDATE 0)'
UPDATE spare_part SET stock_qty = 3 WHERE sku = 'CAP-35UF';
UPDATE spare_part SET stock_qty = stock_qty - 2 WHERE sku = 'CAP-35UF' AND stock_qty >= 2;
UPDATE spare_part SET stock_qty = stock_qty - 2 WHERE sku = 'CAP-35UF' AND stock_qty >= 2;
SELECT sku, stock_qty FROM spare_part WHERE sku = 'CAP-35UF';   -- expected 1

\echo '3) the same part twice in one order (expect unique violation), zero quantity (expect check violation)'
INSERT INTO work_order_part (work_order_id, spare_part_id, quantity) SELECT (SELECT min(id) FROM work_order), id, 1 FROM spare_part WHERE sku='CAP-35UF';
INSERT INTO work_order_part (work_order_id, spare_part_id, quantity) SELECT (SELECT min(id) FROM work_order), id, 1 FROM spare_part WHERE sku='CAP-35UF';
INSERT INTO work_order_part (work_order_id, spare_part_id, quantity) SELECT (SELECT min(id) FROM work_order), id, 0 FROM spare_part WHERE sku='FAN-MTR-02';
