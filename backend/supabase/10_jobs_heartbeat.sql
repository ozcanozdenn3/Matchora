-- Zamanlanmış işler için dakikalık çağrı.
--
-- Hesap silme, hatırlatma ve süre dolumu işleri API'ye istek geldikçe çalışır.
-- Kimse uygulamayı açmazsa bekleme süresi dolan hesap silinmeden kalır. Bu dosya,
-- API'nin sağlık adresini dakikada bir çağıran işi kurar; işler böylece kendiliğinden yürür.
--
-- Supabase SQL Editor'da bir kez çalıştırılır. Yeniden çalıştırmak güvenlidir.
-- Veri eklemez, silmez veya değiştirmez; yalnızca iki eklentiyi açar ve tek bir iş tanımlar.

CREATE EXTENSION IF NOT EXISTS pg_cron WITH SCHEMA pg_catalog;
CREATE EXTENSION IF NOT EXISTS pg_net WITH SCHEMA extensions;

SELECT cron.unschedule('matchora-jobs-heartbeat')
WHERE EXISTS (SELECT 1 FROM cron.job WHERE jobname = 'matchora-jobs-heartbeat');

SELECT cron.schedule(
  'matchora-jobs-heartbeat',
  '* * * * *',
  $cron$SELECT net.http_get(url := 'https://rqtppytkoetwnjyfxulw.supabase.co/functions/v1/matchora-api/health');$cron$
);

-- Kontrol: tek satır dönmeli ve active = true olmalı.
SELECT jobname, schedule, active FROM cron.job WHERE jobname = 'matchora-jobs-heartbeat';

-- Birkaç dakika sonra çalıştığını görmek için:
-- SELECT status, return_message, start_time FROM cron.job_run_details
-- WHERE jobid = (SELECT jobid FROM cron.job WHERE jobname = 'matchora-jobs-heartbeat')
-- ORDER BY start_time DESC LIMIT 5;
