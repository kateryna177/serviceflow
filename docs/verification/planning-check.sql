-- Checks that the data written by the automatic planner (schedule_run + appointments that point to it)
-- is accepted by the schema and that the exclusion constraint still stops overlapping visits.
-- Run it against a scratch database after all migrations; it only creates demo rows inside a transaction
-- that is never committed (the last statement is expected to fail with no_overlapping_appointments).
\set ON_ERROR_STOP on
begin;
-- minimal data: customer, technician, two requests
insert into app_user(email,password_hash,full_name,role) values ('c@x','x','Cust','CUSTOMER'),('t@x','x','Tech','TECHNICIAN') ;
insert into customer(user_id) select id from app_user where email='c@x';
insert into technician(user_id,home_latitude,home_longitude,active) select id,55.93,23.31,true from app_user where email='t@x';
insert into service_request(customer_id,service_type_id,address_line,city,latitude,longitude,urgency,priority_weight,sla_deadline,status,created_at,updated_at)
 select (select id from app_user where email='c@x'),(select id from service_type limit 1),'a','b',55.93,23.31,'NORMAL',4,now()+interval '1 day','UNSCHEDULED',now(),now() from generate_series(1,2);
-- what the service does: schedule_run row + appointments pointing to it
insert into schedule_run(planning_date,algorithm,status,created_by,started_at) values (current_date,'HEURISTIC','RUNNING',(select id from app_user where email='t@x'),now()) returning id \gset run_
insert into appointment(request_id,technician_id,schedule_run_id,start_at,end_at,travel_minutes_before,status,locked,explanation)
 select r.id,(select user_id from technician limit 1),:run_id, now()+ (row_number() over (order by r.id)) * interval '1 hour', now()+ (row_number() over (order by r.id)) * interval '1 hour' + interval '50 minutes',0,'CONFIRMED',false,'x' from service_request r;
update schedule_run set status='CONFIRMED', finished_at=now() where id=:run_id;
select id,status,algorithm from schedule_run;
select count(*) as visits_with_run from appointment where schedule_run_id=:run_id;
-- the exclusion constraint still protects against a second overlapping run
savepoint s;
insert into appointment(request_id,technician_id,schedule_run_id,start_at,end_at,status,locked)
 select r.id,(select user_id from technician limit 1),:run_id, a.start_at, a.end_at,'CONFIRMED',false from service_request r join appointment a on a.request_id<>r.id limit 1;

rollback;
