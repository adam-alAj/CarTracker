-- CarTracker: one row per vehicle, reachable only through two RPC functions.
create table public.devices (
  device_id   uuid primary key,
  device_hash bytea not null,          -- sha256 of the tracker secret
  viewer_hash bytea not null unique    -- sha256 of the dashboard key
);

create table public.vehicle_location (
  device_id   uuid primary key references public.devices on delete cascade,
  latitude    double precision check (latitude between -90 and 90),
  longitude   double precision check (longitude between -180 and 180),
  speed_mps   real check (speed_mps between 0 and 150),
  accuracy_m  real check (accuracy_m between 0 and 100000),
  recorded_at timestamptz,             -- time of the GPS fix
  received_at timestamptz not null,    -- last time the phone reached the server
  gps_ok      boolean not null
);

-- RLS with no policies plus revoked grants: no direct access for API roles.
alter table public.devices enable row level security;
alter table public.vehicle_location enable row level security;
revoke all on public.devices, public.vehicle_location from anon, authenticated;

create function public.report_location(
  p_device_id uuid,
  p_secret text,
  p_gps_ok boolean,
  p_latitude double precision default null,
  p_longitude double precision default null,
  p_recorded_at timestamptz default null,
  p_speed double precision default null,
  p_accuracy double precision default null
) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  if p_secret is null or not exists (
    select 1 from public.devices d
    where d.device_id = p_device_id
      and d.device_hash = sha256(convert_to(p_secret, 'UTF8'))
  ) then
    raise exception 'unauthorized' using errcode = '28000';
  end if;

  if p_gps_ok is null
     or (p_latitude is null) <> (p_longitude is null)
     or (p_latitude is null) <> (p_recorded_at is null)
     or (p_gps_ok and p_latitude is null)
     -- BETWEEN also rejects NaN and Infinity
     or not coalesce(p_latitude between -90 and 90, true)
     or not coalesce(p_longitude between -180 and 180, true)
     or not coalesce(p_speed between 0 and 150, true)
     or not coalesce(p_accuracy between 0 and 100000, true)
     or p_recorded_at > now() + interval '5 minutes'
     or p_recorded_at < now() - interval '30 days'
  then
    raise exception 'invalid location' using errcode = '22023';
  end if;

  insert into public.vehicle_location as v
    (device_id, latitude, longitude, speed_mps, accuracy_m, recorded_at, received_at, gps_ok)
  values
    (p_device_id, p_latitude, p_longitude, p_speed, p_accuracy, p_recorded_at, now(), p_gps_ok)
  on conflict (device_id) do update set
    received_at = now(),
    gps_ok      = excluded.gps_ok,
    -- never replace a newer fix with an older or empty one
    (latitude, longitude, speed_mps, accuracy_m, recorded_at) = (
      select n.lat, n.lon, n.spd, n.acc, n.at
      from (values
        (excluded.latitude, excluded.longitude, excluded.speed_mps, excluded.accuracy_m, excluded.recorded_at, 1),
        (v.latitude, v.longitude, v.speed_mps, v.accuracy_m, v.recorded_at, 0)
      ) as n(lat, lon, spd, acc, at, pref)
      order by n.at desc nulls last, n.pref desc
      limit 1
    );
end $$;

create function public.get_location(p_viewer_key text)
returns json
language plpgsql security definer set search_path = ''
as $$
declare
  v_id uuid;
begin
  select d.device_id into v_id from public.devices d
  where d.viewer_hash = sha256(convert_to(p_viewer_key, 'UTF8'));
  if v_id is null then
    raise exception 'unauthorized' using errcode = '28000';
  end if;

  return (
    select json_build_object(
      'server_time', now(),
      'latitude', l.latitude,
      'longitude', l.longitude,
      'speed_mps', l.speed_mps,
      'accuracy_m', l.accuracy_m,
      'recorded_at', l.recorded_at,
      'received_at', l.received_at,
      'gps_ok', l.gps_ok)
    from (select 1) one
    left join public.vehicle_location l on l.device_id = v_id
  );
end $$;

revoke all on function public.report_location(uuid,text,boolean,double precision,double precision,timestamptz,double precision,double precision) from public;
revoke all on function public.get_location(text) from public;
grant execute on function public.report_location(uuid,text,boolean,double precision,double precision,timestamptz,double precision,double precision) to anon;
grant execute on function public.get_location(text) to anon;
