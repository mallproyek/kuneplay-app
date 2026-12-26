-- Langkah 1: Tambahkan kolom device_id pada public.watch_activity
-- Aman dijalankan ulang (idempotent).

alter table public.watch_activity
  add column if not exists device_id text not null default 'default_device';

create index if not exists idx_watch_activity_account_date
  on public.watch_activity (user_id, activity_date desc);
