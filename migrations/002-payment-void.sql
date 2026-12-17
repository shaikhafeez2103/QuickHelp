-- Existing MySQL 8 databases created with the first Quick Help schema only.
ALTER TABLE payments DROP CHECK payments_chk_1,
 ADD CONSTRAINT payment_states CHECK (state IN ('PENDING','PAID','FAILED','REFUNDED','VOID'));
UPDATE payments p JOIN bookings b ON p.booking=b.id SET p.state='VOID'
 WHERE p.state='PENDING' AND b.status IN ('CANCELLED','REJECTED');
