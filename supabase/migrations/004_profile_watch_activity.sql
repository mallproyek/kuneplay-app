-- Fase 10: Statistik profil (Opsi A) — total waktu menonton per profil, terpisah dari streak akun.
-- Idempotent & aman dijalankan ulang. Jalankan setelah migrasi 001–003.

create table if not exists public.profile_watch_activity (
  user_id uuid not null references auth.users (id) on delete cascade,
  profile_id text not null default 'default_user',
  device_id text not null default 'default_device',
  activity_date date not null,
  watch_seconds integer not null default 0 check (watch_seconds >= 0),
  client_updated_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at timestamptz not null default timezone('utc', now()),
  primary key (user_id, profile_id, device_id, activity_date)
);

create index if not exists idx_profile_watch_activity_user_profile_date
  on public.profile_watch_activity (user_id, profile_id, activity_date desc);

create index if not exists idx_profile_watch_activity_user_updated
  on public.profile_watch_activity (user_id, updated_at desc);

drop trigger if exists trg_profile_watch_activity_updated_at on public.profile_watch_activity;
create trigger trg_profile_watch_activity_updated_at
  before update on public.profile_watch_activity
  for each row execute function public.set_updated_at_now();

alter table public.profile_watch_activity enable row level security;

drop policy if exists "profile_watch_activity_select_own" on public.profile_watch_activity;
create policy "profile_watch_activity_select_own" on public.profile_watch_activity
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "profile_watch_activity_insert_own" on public.profile_watch_activity;
create policy "profile_watch_activity_insert_own" on public.profile_watch_activity
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "profile_watch_activity_update_own" on public.profile_watch_activity;
create policy "profile_watch_activity_update_own" on public.profile_watch_activity
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "profile_watch_activity_delete_own" on public.profile_watch_activity;
create policy "profile_watch_activity_delete_own" on public.profile_watch_activity
  for delete to authenticated using (auth.uid() = user_id);

-- RPC merge idempotent: ambil nilai maksimum per (user_id, profile_id, device_id, activity_date),
-- tolak tanggal di masa depan (+1 hari toleransi zona waktu), dan tetap menghormati RLS (SECURITY INVOKER).
create or replace function public.merge_profile_watch_activity_batch(p_rows jsonb)
returns void
language plpgsql
security invoker
set search_path = public
as $$
#variable_conflict use_column
declare
  v_uid uuid := auth.uid();
  v_row jsonb;
  v_profile text;
  v_device text;
  v_date date;
  v_seconds integer;
  v_updated_ms bigint;
begin
  if v_uid is null then
    raise exception 'Not authenticated';
  end if;

  if p_rows is null or jsonb_typeof(p_rows) <> 'array' then
    return;
  end if;

  for v_row in select * from jsonb_array_elements(p_rows)
  loop
    v_profile := coalesce(nullif(trim(v_row->>'profile_id'), ''), 'default_user');
    v_device := coalesce(nullif(trim(v_row->>'device_id'), ''), 'default_device');
    v_date := (v_row->>'activity_date')::date;
    v_seconds := greatest(coalesce((v_row->>'watch_seconds')::integer, 0), 0);
    v_updated_ms := coalesce((v_row->>'client_updated_at_ms')::bigint, (extract(epoch from now()) * 1000)::bigint);

    if v_date is null or v_date > (current_date + 1) then
      continue;
    end if;

    insert into public.profile_watch_activity (
      user_id, profile_id, device_id, activity_date, watch_seconds, client_updated_at_ms
    )
    values (
      v_uid, v_profile, v_device, v_date, v_seconds, v_updated_ms
    )
    on conflict (user_id, profile_id, device_id, activity_date) do update set
      watch_seconds = greatest(public.profile_watch_activity.watch_seconds, excluded.watch_seconds),
      client_updated_at_ms = greatest(public.profile_watch_activity.client_updated_at_ms, excluded.client_updated_at_ms),
      updated_at = timezone('utc', now());
  end loop;
end;
$$;

grant execute on function public.merge_profile_watch_activity_batch(jsonb) to authenticated;

-- Avatar default profil mengikuti set 15 avatar baru (Fase 10). Data lama tetap dinormalkan klien saat dibaca.
alter table if exists public.profiles
  alter column avatar_id set default 'anime_1';
