# Panduan Setup Supabase — Kuneplay (Fase 7–10)

Dokumen ini menjelaskan cara menyiapkan proyek Supabase untuk **Kuneplay** tanpa mengubah sistem sinkronisasi `SupabaseSyncManager` dan `MediaSyncManager` yang sudah ada.

> **Penting (Keamanan & Penyimpanan)**
> - Gunakan **Project URL** dan **Publishable / Anon Key** saja di panel Secrets AI Studio / `.env`.
> - **JANGAN PERNAH** menaruh `service_role` key atau secret database di aplikasi/APK maupun Git.
> - **JANGAN menyimpan gambar, video, atau file besar di Supabase.** Semua tabel di bawah hanya menyimpan metadata teks, ID, timestamp, dan URL gambar eksternal (mis. TMDB). Avatar kustom pengguna disimpan lokal di perangkat.

---

## 1. Mengaktifkan Auth Email

1. Buka **Supabase Dashboard** → pilih proyek Kuneplay Anda.
2. Masuk ke **Authentication** → **Providers**.
3. Pastikan provider **Email** dalam status **Enabled**.
4. Pengaturan yang disarankan untuk pengembangan awal:
   - Aktifkan **Enable Email provider**.
   - Atur **Confirm email** sesuai kebutuhan (dapat dimatikan sementara saat pengujian internal, aktifkan kembali untuk produksi).
5. *(Opsional untuk Fase 8 — Login Google)*: Saat `GOOGLE_WEB_CLIENT_ID` sudah siap, aktifkan provider **Google** di halaman yang sama dan isi **Client ID** (Web) serta redirect URL dari Supabase.

---

## 2. Pengaturan Keamanan Umum (RLS)

Semua tabel wajib mengaktifkan **Row Level Security (RLS)** agar setiap pengguna yang login (`authenticated`) hanya dapat membaca, menambah, mengubah, dan menghapus baris miliknya sendiri (`auth.uid() = user_id`).

---

## 3. SQL Migration Lengkap

Salin dan jalankan seluruh skrip SQL berikut di **Supabase Dashboard → SQL Editor → New query**.  
Nama tabel, kolom, primary key, dan RPC function sudah disesuaikan persis dengan `SupabaseRestClient.kt` dan `SupabaseModels.kt`.

```sql
-- ============================================================================
-- Kuneplay Supabase Schema & RLS Migration (Fase 7)
-- Kompatibel dengan SupabaseRestClient.kt & SupabaseModels.kt
-- TIDAK menyimpan gambar/file biner (hanya metadata teks & URL eksternal).
-- ============================================================================

-- Fungsi trigger untuk memperbarui kolom updated_at otomatis (watermark sync)
create or replace function public.set_updated_at_now()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = timezone('utc', now());
  return new;
end;
$$;

-- ----------------------------------------------------------------------------
-- 1. user_accounts (metadata akun & profil aktif)
-- ----------------------------------------------------------------------------
create table if not exists public.user_accounts (
  user_id uuid primary key references auth.users (id) on delete cascade,
  email text,
  display_name text,
  avatar_url text,
  active_profile_id text not null default 'default_user',
  entitlement_version integer not null default 0,
  client_updated_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at timestamptz not null default timezone('utc', now())
);

drop trigger if exists trg_user_accounts_updated_at on public.user_accounts;
create trigger trg_user_accounts_updated_at
  before update on public.user_accounts
  for each row execute function public.set_updated_at_now();

alter table public.user_accounts enable row level security;

drop policy if exists "user_accounts_select_own" on public.user_accounts;
create policy "user_accounts_select_own" on public.user_accounts
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "user_accounts_insert_own" on public.user_accounts;
create policy "user_accounts_insert_own" on public.user_accounts
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "user_accounts_update_own" on public.user_accounts;
create policy "user_accounts_update_own" on public.user_accounts
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "user_accounts_delete_own" on public.user_accounts;
create policy "user_accounts_delete_own" on public.user_accounts
  for delete to authenticated using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 2. profiles (multi-profil per akun)
-- ----------------------------------------------------------------------------
create table if not exists public.profiles (
  user_id uuid not null references auth.users (id) on delete cascade,
  profile_id text not null,
  name text not null,
  profile_type text not null default 'STANDARD',
  avatar_id text not null default 'anime_1',
  custom_avatar_url text, -- Hanya URL teks ringan, jangan simpan base64/file besar
  pin_hash text,
  pin_salt text,
  equipped_cosmetics jsonb not null default '{}'::jsonb,
  is_deleted boolean not null default false,
  client_updated_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at timestamptz not null default timezone('utc', now()),
  primary key (user_id, profile_id)
);

create index if not exists idx_profiles_user_client_updated
  on public.profiles (user_id, client_updated_at_ms asc);

drop trigger if exists trg_profiles_updated_at on public.profiles;
create trigger trg_profiles_updated_at
  before update on public.profiles
  for each row execute function public.set_updated_at_now();

alter table public.profiles enable row level security;

drop policy if exists "profiles_select_own" on public.profiles;
create policy "profiles_select_own" on public.profiles
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "profiles_insert_own" on public.profiles;
create policy "profiles_insert_own" on public.profiles
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "profiles_update_own" on public.profiles;
create policy "profiles_update_own" on public.profiles
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "profiles_delete_own" on public.profiles;
create policy "profiles_delete_own" on public.profiles
  for delete to authenticated using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 3. user_settings (preferensi pengguna per akun)
-- ----------------------------------------------------------------------------
create table if not exists public.user_settings (
  user_id uuid primary key references auth.users (id) on delete cascade,
  settings_json jsonb not null default '{}'::jsonb,
  schema_version integer not null default 1,
  updated_at timestamptz not null default timezone('utc', now())
);

drop trigger if exists trg_user_settings_updated_at on public.user_settings;
create trigger trg_user_settings_updated_at
  before update on public.user_settings
  for each row execute function public.set_updated_at_now();

alter table public.user_settings enable row level security;

drop policy if exists "user_settings_select_own" on public.user_settings;
create policy "user_settings_select_own" on public.user_settings
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "user_settings_insert_own" on public.user_settings;
create policy "user_settings_insert_own" on public.user_settings
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "user_settings_update_own" on public.user_settings;
create policy "user_settings_update_own" on public.user_settings
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "user_settings_delete_own" on public.user_settings;
create policy "user_settings_delete_own" on public.user_settings
  for delete to authenticated using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 4. playback_history (riwayat & progres lanjut tonton)
-- ----------------------------------------------------------------------------
create table if not exists public.playback_history (
  user_id uuid not null references auth.users (id) on delete cascade,
  profile_id text not null default 'default_user',
  provider text not null default 'default',
  media_id text not null,
  title text not null,
  episode_title text,
  season_number integer,
  episode_number integer,
  poster_url text,
  backdrop_url text,
  current_position_ms bigint not null default 0,
  duration_ms bigint not null default 0,
  is_completed boolean not null default false,
  is_dismissed boolean not null default false,
  is_deleted boolean not null default false,
  media_type text not null default 'MOVIE',
  episode_data text,
  last_watched_timestamp bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at timestamptz not null default timezone('utc', now()),
  primary key (user_id, profile_id, provider, media_id)
);

create index if not exists idx_playback_history_user_updated
  on public.playback_history (user_id, updated_at asc);

drop trigger if exists trg_playback_history_updated_at on public.playback_history;
create trigger trg_playback_history_updated_at
  before update on public.playback_history
  for each row execute function public.set_updated_at_now();

alter table public.playback_history enable row level security;

drop policy if exists "playback_history_select_own" on public.playback_history;
create policy "playback_history_select_own" on public.playback_history
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "playback_history_insert_own" on public.playback_history;
create policy "playback_history_insert_own" on public.playback_history
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "playback_history_update_own" on public.playback_history;
create policy "playback_history_update_own" on public.playback_history
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "playback_history_delete_own" on public.playback_history;
create policy "playback_history_delete_own" on public.playback_history
  for delete to authenticated using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 5. watchlist (daftar tonton / bookmark)
-- ----------------------------------------------------------------------------
create table if not exists public.watchlist (
  user_id uuid not null references auth.users (id) on delete cascade,
  profile_id text not null default 'default_user',
  media_id text not null,
  title text not null,
  poster_url text,
  backdrop_url text,
  media_type text not null default 'MOVIE',
  rating double precision,
  release_year integer,
  status text not null default 'TO_BE_WATCHED',
  is_deleted boolean not null default false,
  added_timestamp bigint not null default (extract(epoch from now()) * 1000)::bigint,
  client_updated_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at timestamptz not null default timezone('utc', now()),
  primary key (user_id, profile_id, media_id)
);

create index if not exists idx_watchlist_user_updated
  on public.watchlist (user_id, updated_at asc);

drop trigger if exists trg_watchlist_updated_at on public.watchlist;
create trigger trg_watchlist_updated_at
  before update on public.watchlist
  for each row execute function public.set_updated_at_now();

alter table public.watchlist enable row level security;

drop policy if exists "watchlist_select_own" on public.watchlist;
create policy "watchlist_select_own" on public.watchlist
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "watchlist_insert_own" on public.watchlist;
create policy "watchlist_insert_own" on public.watchlist
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "watchlist_update_own" on public.watchlist;
create policy "watchlist_update_own" on public.watchlist
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "watchlist_delete_own" on public.watchlist;
create policy "watchlist_delete_own" on public.watchlist
  for delete to authenticated using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 6. user_playlists (daftar putar & koleksi kustom)
-- ----------------------------------------------------------------------------
create table if not exists public.user_playlists (
  user_id uuid not null references auth.users (id) on delete cascade,
  profile_id text not null default 'default_user',
  playlist_id text not null,
  title text not null,
  is_system boolean not null default false,
  items_json jsonb not null default '[]'::jsonb,
  created_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint,
  last_played_at_ms bigint not null default 0,
  is_deleted boolean not null default false,
  client_updated_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at timestamptz not null default timezone('utc', now()),
  primary key (user_id, profile_id, playlist_id)
);

create index if not exists idx_user_playlists_user_updated
  on public.user_playlists (user_id, updated_at asc);

drop trigger if exists trg_user_playlists_updated_at on public.user_playlists;
create trigger trg_user_playlists_updated_at
  before update on public.user_playlists
  for each row execute function public.set_updated_at_now();

alter table public.user_playlists enable row level security;

drop policy if exists "user_playlists_select_own" on public.user_playlists;
create policy "user_playlists_select_own" on public.user_playlists
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "user_playlists_insert_own" on public.user_playlists;
create policy "user_playlists_insert_own" on public.user_playlists
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "user_playlists_update_own" on public.user_playlists;
create policy "user_playlists_update_own" on public.user_playlists
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "user_playlists_delete_own" on public.user_playlists;
create policy "user_playlists_delete_own" on public.user_playlists
  for delete to authenticated using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 7. user_addons (daftar addon/repo pengguna)
-- ----------------------------------------------------------------------------
create table if not exists public.user_addons (
  user_id uuid not null references auth.users (id) on delete cascade,
  manifest_url text not null,
  addon_type text not null default 'stremio',
  name text,
  is_deleted boolean not null default false,
  client_updated_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at timestamptz not null default timezone('utc', now()),
  primary key (user_id, manifest_url)
);

create index if not exists idx_user_addons_user_updated
  on public.user_addons (user_id, updated_at asc);

drop trigger if exists trg_user_addons_updated_at on public.user_addons;
create trigger trg_user_addons_updated_at
  before update on public.user_addons
  for each row execute function public.set_updated_at_now();

alter table public.user_addons enable row level security;

drop policy if exists "user_addons_select_own" on public.user_addons;
create policy "user_addons_select_own" on public.user_addons
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "user_addons_insert_own" on public.user_addons;
create policy "user_addons_insert_own" on public.user_addons
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "user_addons_update_own" on public.user_addons;
create policy "user_addons_update_own" on public.user_addons
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "user_addons_delete_own" on public.user_addons;
create policy "user_addons_delete_own" on public.user_addons
  for delete to authenticated using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 8. watch_activity (persiapan aktivitas menonton harian untuk Streak - Fase 9)
--    Tabel ini idempotent per (user_id, profile_id, activity_date).
-- ----------------------------------------------------------------------------
create table if not exists public.watch_activity (
  user_id uuid not null references auth.users (id) on delete cascade,
  profile_id text not null default 'default_user',
  activity_date date not null,
  watch_seconds integer not null default 0 check (watch_seconds >= 0),
  sessions_count integer not null default 1 check (sessions_count >= 0),
  last_media_id text,
  client_updated_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at timestamptz not null default timezone('utc', now()),
  primary key (user_id, profile_id, activity_date)
);

create index if not exists idx_watch_activity_user_date
  on public.watch_activity (user_id, profile_id, activity_date desc);

drop trigger if exists trg_watch_activity_updated_at on public.watch_activity;
create trigger trg_watch_activity_updated_at
  before update on public.watch_activity
  for each row execute function public.set_updated_at_now();

alter table public.watch_activity enable row level security;

drop policy if exists "watch_activity_select_own" on public.watch_activity;
create policy "watch_activity_select_own" on public.watch_activity
  for select to authenticated using (auth.uid() = user_id);

drop policy if exists "watch_activity_insert_own" on public.watch_activity;
create policy "watch_activity_insert_own" on public.watch_activity
  for insert to authenticated with check (auth.uid() = user_id);

drop policy if exists "watch_activity_update_own" on public.watch_activity;
create policy "watch_activity_update_own" on public.watch_activity
  for update to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "watch_activity_delete_own" on public.watch_activity;
create policy "watch_activity_delete_own" on public.watch_activity
  for delete to authenticated using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 9. profile_watch_activity (statistik total waktu tonton per profil - Fase 10)
--    Idempotent per (user_id, profile_id, device_id, activity_date).
--    Terpisah dari watch_activity agar streak tetap level akun.
-- ----------------------------------------------------------------------------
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

-- Default avatar profil mengikuti 15 avatar baru; data lama tetap dinormalkan klien.
alter table if exists public.profiles
  alter column avatar_id set default 'anime_1';

-- ============================================================================
-- RPC Functions (SECURITY INVOKER agar RLS tetap dipatuhi per pengguna)
-- ============================================================================

-- Merge user_settings per key dengan timestamp terbaru (last-write-wins per key)
create or replace function public.merge_user_settings(p_incoming_settings jsonb)
returns void
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_existing jsonb := '{}'::jsonb;
  v_merged jsonb;
  v_key text;
  v_inc_entry jsonb;
  v_cur_entry jsonb;
begin
  if v_uid is null then
    raise exception 'Not authenticated';
  end if;

  select coalesce(settings_json, '{}'::jsonb)
    into v_existing
    from public.user_settings
   where user_id = v_uid
   for update;

  if not found then
    v_existing := '{}'::jsonb;
  end if;

  v_merged := v_existing;

  for v_key, v_inc_entry in select key, value from jsonb_each(coalesce(p_incoming_settings, '{}'::jsonb))
  loop
    v_cur_entry := v_existing -> v_key;
    if v_cur_entry is null
       or coalesce((v_inc_entry ->> 'ts')::bigint, 0) >= coalesce((v_cur_entry ->> 'ts')::bigint, 0) then
      v_merged := jsonb_set(v_merged, array[v_key], v_inc_entry, true);
    end if;
  end loop;

  insert into public.user_settings (user_id, settings_json, schema_version)
  values (v_uid, v_merged, 1)
  on conflict (user_id) do update
    set settings_json = excluded.settings_json,
        updated_at = timezone('utc', now());
end;
$$;

-- Batch upsert playback_history dengan perlindungan posisi mundur / timestamp lama
create or replace function public.upsert_playback_history_batch(p_rows jsonb)
returns setof public.playback_history
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
begin
  if v_uid is null then
    raise exception 'Not authenticated';
  end if;

  return query
  insert into public.playback_history (
    user_id, profile_id, provider, media_id, title, episode_title,
    season_number, episode_number, poster_url, backdrop_url,
    current_position_ms, duration_ms, is_completed, is_dismissed,
    is_deleted, media_type, episode_data, last_watched_timestamp
  )
  select
    v_uid,
    coalesce(r.profile_id, 'default_user'),
    coalesce(r.provider, 'default'),
    r.media_id,
    r.title,
    r.episode_title,
    r.season_number,
    r.episode_number,
    r.poster_url,
    r.backdrop_url,
    coalesce(r.current_position_ms, 0),
    coalesce(r.duration_ms, 0),
    coalesce(r.is_completed, false),
    coalesce(r.is_dismissed, false),
    coalesce(r.is_deleted, false),
    coalesce(r.media_type, 'MOVIE'),
    r.episode_data,
    coalesce(r.last_watched_timestamp, (extract(epoch from now()) * 1000)::bigint)
  from jsonb_to_recordset(coalesce(p_rows, '[]'::jsonb)) as r(
    profile_id text, provider text, media_id text, title text, episode_title text,
    season_number integer, episode_number integer, poster_url text, backdrop_url text,
    current_position_ms bigint, duration_ms bigint, is_completed boolean, is_dismissed boolean,
    is_deleted boolean, media_type text, episode_data text, last_watched_timestamp bigint
  )
  on conflict (user_id, profile_id, provider, media_id) do update
    set title = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.title else public.playback_history.title end,
        episode_title = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.episode_title else public.playback_history.episode_title end,
        season_number = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.season_number else public.playback_history.season_number end,
        episode_number = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.episode_number else public.playback_history.episode_number end,
        poster_url = coalesce(excluded.poster_url, public.playback_history.poster_url),
        backdrop_url = coalesce(excluded.backdrop_url, public.playback_history.backdrop_url),
        current_position_ms = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.current_position_ms
          else greatest(public.playback_history.current_position_ms, excluded.current_position_ms) end,
        duration_ms = greatest(public.playback_history.duration_ms, excluded.duration_ms),
        is_completed = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.is_completed else public.playback_history.is_completed end,
        is_dismissed = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.is_dismissed else public.playback_history.is_dismissed end,
        is_deleted = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.is_deleted else public.playback_history.is_deleted end,
        media_type = excluded.media_type,
        episode_data = case
          when excluded.last_watched_timestamp >= public.playback_history.last_watched_timestamp
          then excluded.episode_data else public.playback_history.episode_data end,
        last_watched_timestamp = greatest(public.playback_history.last_watched_timestamp, excluded.last_watched_timestamp),
        updated_at = timezone('utc', now())
  returning *;
end;
$$;

-- Batch upsert user_addons dengan perlindungan penghapusan berbasis client_updated_at_ms
create or replace function public.upsert_user_addons_batch(p_rows jsonb)
returns void
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
begin
  if v_uid is null then
    raise exception 'Not authenticated';
  end if;

  insert into public.user_addons (
    user_id, manifest_url, addon_type, name, is_deleted, client_updated_at_ms
  )
  select
    v_uid,
    r.manifest_url,
    coalesce(r.addon_type, 'stremio'),
    r.name,
    coalesce(r.is_deleted, false),
    coalesce(r.client_updated_at_ms, (extract(epoch from now()) * 1000)::bigint)
  from jsonb_to_recordset(coalesce(p_rows, '[]'::jsonb)) as r(
    manifest_url text, addon_type text, name text, is_deleted boolean, client_updated_at_ms bigint
  )
  on conflict (user_id, manifest_url) do update
    set addon_type = excluded.addon_type,
        name = coalesce(excluded.name, public.user_addons.name),
        is_deleted = case
          when excluded.client_updated_at_ms >= public.user_addons.client_updated_at_ms
          then excluded.is_deleted else public.user_addons.is_deleted end,
        client_updated_at_ms = greatest(public.user_addons.client_updated_at_ms, excluded.client_updated_at_ms),
        updated_at = timezone('utc', now());
end;
$$;

-- Satu round-trip pull untuk seluruh data sinkronisasi milik pengguna aktif
create or replace function public.pull_sync_bundle(
  p_playback_since timestamptz default null,
  p_watchlist_since timestamptz default null,
  p_playlists_since timestamptz default null,
  p_addons_since timestamptz default null,
  p_include_profiles boolean default true,
  p_include_settings boolean default true
)
returns jsonb
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
begin
  if v_uid is null then
    raise exception 'Not authenticated';
  end if;

  return jsonb_build_object(
    'profiles', case when p_include_profiles then coalesce(
      (select jsonb_agg(p order by p.client_updated_at_ms asc)
         from public.profiles p where p.user_id = v_uid), '[]'::jsonb
    ) else '[]'::jsonb end,
    'settings', case when p_include_settings then
      (select to_jsonb(s) from public.user_settings s where s.user_id = v_uid limit 1)
    else null end,
    'addons', coalesce(
      (select jsonb_agg(a order by a.updated_at asc)
         from public.user_addons a
        where a.user_id = v_uid
          and (p_addons_since is null or a.updated_at > p_addons_since)), '[]'::jsonb
    ),
    'playback', coalesce(
      (select jsonb_agg(h order by h.updated_at asc)
         from public.playback_history h
        where h.user_id = v_uid
          and (p_playback_since is null or h.updated_at > p_playback_since)), '[]'::jsonb
    ),
    'watchlist', coalesce(
      (select jsonb_agg(w order by w.updated_at asc)
         from public.watchlist w
        where w.user_id = v_uid
          and (p_watchlist_since is null or w.updated_at > p_watchlist_since)), '[]'::jsonb
    ),
    'playlists', coalesce(
      (select jsonb_agg(pl order by pl.updated_at asc)
         from public.user_playlists pl
        where pl.user_id = v_uid
          and (p_playlists_since is null or pl.updated_at > p_playlists_since)), '[]'::jsonb
    )
  );
end;
$$;

-- Merge idempotent total waktu tonton per profil (Fase 10):
-- ambil nilai maksimum per (user_id, profile_id, device_id, activity_date),
-- tolak tanggal di masa depan (+1 hari toleransi zona waktu), tetap patuh RLS.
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

grant execute on function public.merge_user_settings(jsonb) to authenticated;
grant execute on function public.upsert_playback_history_batch(jsonb) to authenticated;
grant execute on function public.upsert_user_addons_batch(jsonb) to authenticated;
grant execute on function public.pull_sync_bundle(timestamptz, timestamptz, timestamptz, timestamptz, boolean, boolean) to authenticated;
grant execute on function public.merge_profile_watch_activity_batch(jsonb) to authenticated;
```

> **Fase 10:** Jika proyek Supabase Anda sudah menjalankan SQL Fase 7–9, cukup jalankan file `supabase/migrations/004_profile_watch_activity.sql` di SQL Editor. File tersebut idempotent dan berisi tabel `profile_watch_activity`, index, trigger `updated_at`, RLS 4 policy, RPC `merge_profile_watch_activity_batch`, serta perubahan default `profiles.avatar_id` menjadi `anime_1`.

---

## 4. Verifikasi RLS

Setelah menjalankan SQL di atas:
1. Buka **Authentication → Policies** di Supabase Dashboard dan pastikan semua 9 tabel (termasuk `profile_watch_activity`) berstatus **RLS Enabled** dengan 4 policy (`select`, `insert`, `update`, `delete`) yang membatasi `auth.uid() = user_id`.
2. Pastikan aplikasi Android hanya mengakses Supabase dengan `SUPABASE_ANON_KEY` (publishable/anon key) + JWT sesi pengguna.
3. Jangan membuat bucket publik untuk avatar/gambar besar — biarkan avatar kustom tersimpan lokal atau gunakan URL gambar dari provider eksternal (TMDB).
