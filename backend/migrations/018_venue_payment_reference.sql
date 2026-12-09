-- A venue types its own payment reference ("Nakit", a receipt number), so two bookings may share one.
DO $$
DECLARE found text;
BEGIN
  FOR found IN SELECT con.conname FROM pg_constraint con JOIN pg_class rel ON rel.oid=con.conrelid
    WHERE rel.relname='venue_payments' AND pg_table_is_visible(rel.oid) AND con.contype='u'
      AND pg_get_constraintdef(con.oid)='UNIQUE (provider_ref)'
  LOOP
    EXECUTE format('ALTER TABLE venue_payments DROP CONSTRAINT %I', found);
  END LOOP;
END $$;
