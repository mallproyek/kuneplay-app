-- Langkah 3 (DIPERBAIKI: #variable_conflict use_column agar ON CONFLICT tidak ambigu dengan kolom output): RPC merge_watch_activity_batch (idempotent, tolak tanggal masa depan, gabung per device & tanggal)
-- Memakai SECURITY INVOKER agar kebijakan RLS tetap berlaku untuk setiap pengguna.

create or replace function public.merge_watch_activity_batch(p_rows jsonb)
returns table (
  device_id text,
  activity_date date,
  watch_seconds integer
)
language plpgsql
security invoker
set search_path = public
as $$
#variable_conflict use_column
declare
  v_uid uuid := auth.uid();
  v_row jsonb;
  v_device text;
  v_date date;
  v_seconds integer;
  v_sessions integer;
  v_media_id text;
  v_updated_ms bigint;
  v_saved_seconds integer;
begin
  if v_uid is null then
    raise exception 'Not authenticated';
  end if;

  if p_rows is null or jsonb_typeof(p_rows) <> 'array' then
    return;
  end if;

  for v_row in select * from jsonb_array_elements(p_rows)
  loop
    v_device := coalesce(nullif(trim(v_row->>'device_id'), ''), 'default_device');
    v_date := (v_row->>'activity_date')::date;
    v_seconds := greatest(coalesce((v_row->>'watch_seconds')::integer, 0), 0);
    v_sessions := greatest(coalesce((v_row->>'sessions_count')::integer, 1), 0);
    v_media_id := nullif(trim(v_row->>'last_media_id'), '');
    v_updated_ms := coalesce((v_row->>'client_updated_at_ms')::bigint, (extract(epoch from now()) * 1000)::bigint);

    -- Tolak tanggal di masa depan (beri toleransi +1 hari UTC untuk perbedaan zona waktu seperti WIB/WITA/WIT)
    if v_date is null or v_date > (current_date + 1) then
      continue;
    end if;

    insert into public.watch_activity (
      user_id, profile_id, device_id, activity_date, watch_seconds,
      sessions_count, last_media_id, client_updated_at_ms
    )
    values (
      v_uid, '__account__', v_device, v_date, v_seconds,
      v_sessions, v_media_id, v_updated_ms
    )
    on conflict (user_id, device_id, activity_date) do update set
      watch_seconds = greatest(public.watch_activity.watch_seconds, excluded.watch_seconds),
      sessions_count = greatest(public.watch_activity.sessions_count, excluded.sessions_count),
      last_media_id = coalesce(excluded.last_media_id, public.watch_activity.last_media_id),
      client_updated_at_ms = greatest(public.watch_activity.client_updated_at_ms, excluded.client_updated_at_ms),
      updated_at = timezone('utc', now())
    returning public.watch_activity.watch_seconds into v_saved_seconds;

    device_id := v_device;
    activity_date := v_date;
    watch_seconds := v_saved_seconds;
    return next;
  end loop;
end;
$$;

grant execute on function public.merge_watch_activity_batch(jsonb) to authenticated;
