-- Checks the notification table after migration V5: a message can point to a request and be marked as read,
-- the status stays inside the allowed values, and deleting a request removes its messages.
-- Run it against a scratch database after all migrations; everything happens in a transaction that is rolled back.
\set ON_ERROR_STOP on
begin;
insert into app_user(email,password_hash,full_name,role) values ('c@x','x','Cust','CUSTOMER');
insert into customer(user_id) select id from app_user where email='c@x';
insert into service_request(customer_id,service_type_id,address_line,city,latitude,longitude,urgency,priority_weight,sla_deadline,status,created_at,updated_at)
 select (select id from app_user where email='c@x'),(select id from service_type limit 1),'a','b',55.93,23.31,'NORMAL',4,now()+interval '1 day','NEW',now(),now();
insert into notification(user_id,request_id,type,subject,body,status,created_at,sent_at)
 select u.id,r.id,'VISIT_SCHEDULED','Visit scheduled','body','SENT',now(),now() from app_user u, service_request r where u.email='c@x';
select count(*) as unread from notification where user_id=(select id from app_user where email='c@x') and read_at is null;
update notification set read_at=now();
select count(*) as unread_after from notification where read_at is null;
-- an unknown status is refused by the CHECK constraint (this statement is expected to fail)
\set ON_ERROR_STOP off
savepoint s;
insert into notification(user_id,type,subject,body,status) select id,'X','s','b','DELIVERED' from app_user limit 1;
rollback to s;
\set ON_ERROR_STOP on
-- deleting the request removes its messages
delete from service_request;
select count(*) as left_after_request_deleted from notification;
rollback;
