-- Langkah 2: Gabungkan baris lama per (user_id, device_id, activity_date)
-- lalu jadikan (user_id, device_id, activity_date) sebagai primary key
-- agar streak dihitung per akun (gabungan semua profil) dan tetap terpisah per perangkat.

do $$
begin
  -- Gabungkan baris duplikat (jika sebelumnya ada beberapa profile_id di tanggal & device sama)
  create temp table _watch_activity_merged on commit drop as
  select
    user_id,
    device_id,
    activity_date,
    coalesce(sum(watch_seconds), 0)::integer as watch_seconds,
    coalesce(sum(sessions_count), 0)::integer as sessions_count,
    max(last_media_id) as last_media_id,
    max(client_updated_at_ms) as client_updated_at_ms,
    max(updated_at) as updated_at
  from public.watch_activity
  group by user_id, device_id, activity_date;

  -- Jika primary key saat ini masih mencakup profile_id, ganti ke (user_id, device_id, activity_date)
  if exists (
    select 1
    from information_schema.key_column_usage kcu
    join information_schema.table_constraints tc
      on tc.constraint_name = kcu.constraint_name
     and tc.table_schema = kcu.table_schema
     and tc.table_name = kcu.table_name
    where tc.table_schema = 'public'
      and tc.table_name = 'watch_activity'
      and tc.constraint_type = 'PRIMARY KEY'
      and kcu.column_name = 'profile_id'
  ) then
    delete from public.watch_activity;

    insert into public.watch_activity (
      user_id, profile_id, device_id, activity_date, watch_seconds,
      sessions_count, last_media_id, client_updated_at_ms, updated_at
    )
    select
      user_id, '__account__', device_id, activity_date, watch_seconds,
      sessions_count, last_media_id, client_updated_at_ms, updated_at
    from _watch_activity_merged;

    alter table public.watch_activity drop constraint if exists watch_activity_pkey;
    alter table public.watch_activity
      add constraint watch_activity_pkey primary key (user_id, device_id, activity_date);
  end if;
end $$;
