-- Matchora: bildirimlerin kullanıcının seçtiği dilde gönderilmesi için cihaz dil etiketi.
-- Mevcut veritabanında bu dosyanın tamamını tek seferde çalıştırabilirsiniz (tekrar çalıştırılabilir).
BEGIN;

ALTER TABLE public.push_devices ADD COLUMN IF NOT EXISTS language_tag TEXT NOT NULL DEFAULT 'tr-TR';

INSERT INTO public.schema_migrations(version, applied_at) VALUES(16, (extract(epoch from now()) * 1000)::bigint) ON CONFLICT(version) DO NOTHING;

COMMIT;

SELECT version FROM public.schema_migrations WHERE version = 16;
SELECT column_name, data_type, column_default FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'push_devices' AND column_name = 'language_tag';
