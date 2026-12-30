-- Projet tv-kouame-2 : SQL Editor > Run
create table if not exists public.tv_programmes (
  chaine text not null,
  debut  timestamptz not null,
  titre  text not null,
  primary key (chaine, debut)
);
alter table public.tv_programmes enable row level security;
grant select, insert, update, delete on public.tv_programmes to service_role;

-- Prochaine émission de chaque chaîne dans les 60 minutes (30 annonces au plus)
create or replace function public.tv_programmes_a_venir() returns json
language sql stable security definer set search_path = public as $$
  select coalesce(json_agg('À ' || to_char(debut at time zone 'Africa/Porto-Novo', 'HH24"h"MI')
           || ' sur ' || chaine || ' : ' || titre order by debut, chaine), '[]'::json)
  from (select * from (
          select distinct on (chaine) chaine, debut, titre from tv_programmes
          where debut > now() and debut <= now() + interval '60 minutes'
          order by chaine, debut) u
        order by debut, chaine limit 30) x
$$;
revoke all on function public.tv_programmes_a_venir() from public;
grant execute on function public.tv_programmes_a_venir() to anon, authenticated;
