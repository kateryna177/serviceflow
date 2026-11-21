-- Step 2.4: every active visit has a work order. Visits created before this step get theirs here.
-- (From now on the application opens the order when it creates the visit.)
INSERT INTO work_order (appointment_id, status)
SELECT a.id,
       CASE a.status
           WHEN 'IN_PROGRESS' THEN 'IN_PROGRESS'
           WHEN 'DONE'        THEN 'COMPLETED'
           ELSE 'ASSIGNED'
       END
FROM appointment a
WHERE a.status <> 'CANCELLED'
  AND NOT EXISTS (SELECT 1 FROM work_order w WHERE w.appointment_id = a.id);
