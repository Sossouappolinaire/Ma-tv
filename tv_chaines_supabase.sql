-- TV Kouamé : chaînes vérifiées par Supabase. À coller en entier dans SQL Editor, puis « Run ».
create extension if not exists pg_cron;
create extension if not exists pg_net;

create table if not exists public.tv_chaines (
  url text primary key,
  nom text not null,
  cc text not null default '',
  logo text not null default '',
  marche boolean not null default false,
  echecs int not null default 0,
  teste_le timestamptz,
  vu_le timestamptz not null default now(),
  categorie text generated always as (case
    when nom ~* '^a ?(\+|plus)' then 'Chaînes A+'
    when nom ~* 'novela' then 'Novelas'
    when nom ~* '\(sports\)$|\msports?\M' then 'Sport'
    when nom ~* '\(movies\)$|\m(cine|ciné|cinema|cinéma|films?|movies?)\M' then 'Cinéma'
    else coalesce(substring(nom from '  \(([^()]*)\)$'), 'Autres') end) stored);
create table if not exists public.tv_tests (
  request_id bigint primary key,
  url text not null,
  quoi text not null default 'chaine',
  cree_le timestamptz not null default now());
-- Personne ne peut écrire depuis l'application : seul le serveur remplit ces tables.
alter table public.tv_chaines enable row level security;
alter table public.tv_tests enable row level security;

-- Demande à iptv-org la liste des chaînes en français (une fois par jour)
create or replace function public._tv_listes() returns void
language plpgsql security definer set search_path = public as $f$
begin
  insert into tv_tests (request_id, url, quoi)
  select net.http_get(u, timeout_milliseconds := 60000), u, 'liste'
    from (values ('https://iptv-org.github.io/iptv/languages/fra.m3u')) as v(u);
end $f$;

-- Lit les réponses reçues, puis lance les tests suivants (chaque minute)
create or replace function public._tv_tourner() returns void
language plpgsql security definer set search_path = public as $f$
declare rep record;
begin
  -- 1. liste des chaînes en français : aucune autre chaîne n'entre dans la base
  for rep in select r.content from tv_tests t join net._http_response r on r.id = t.request_id
             where t.quoi = 'liste' and r.status_code = 200 loop
    insert into tv_chaines (url, nom, cc, logo)
    select distinct on (suivante) suivante,
           coalesce(nullif(trim(regexp_replace(ligne, '^.*,', '')), ''), 'Chaîne')
             || coalesce('  (' || nullif(split_part(substring(ligne from 'group-title="([^"]*)"'), ';', 1), '') || ')', ''),
           upper(coalesce(substring(ligne from 'tvg-id="[^"@]*\.([a-z]{2})[@"]'), '')),
           coalesce(substring(ligne from 'tvg-logo="([^"]*)"'), '')
      from (select trim(x) as ligne, trim(lead(x) over (order by n)) as suivante
              from regexp_split_to_table(rep.content, '\r?\n') with ordinality as s(x, n)
             where trim(x) <> '' and (x like '#EXTINF%' or x not like '#%')) l
     where ligne like '#EXTINF%' and suivante like 'http%' and suivante like '%.m3u8%'
    on conflict (url) do update set nom = excluded.nom, cc = excluded.cc, logo = excluded.logo, vu_le = now();
    delete from tv_chaines where vu_le < now() - interval '7 days';
  end loop;

  -- 2. résultats des tests : retirée après 3 échecs de suite
  update tv_chaines c set
         marche = res.ok or (c.marche and c.echecs < 2),
         echecs = case when res.ok then 0 else c.echecs + 1 end,
         teste_le = now()
    from (select t.url, coalesce(r.status_code = 200
                   and position('#EXTM3U' in left(r.content, 200)) > 0, false) as ok
            from tv_tests t join net._http_response r on r.id = t.request_id
           where t.quoi = 'chaine') res
   where c.url = res.url;

  delete from tv_tests t where exists (select 1 from net._http_response r where r.id = t.request_id)
                            or t.cree_le < now() - interval '10 minutes';

  -- 3. 100 nouveaux tests : jamais testées, puis les plus anciennes
  insert into tv_tests (request_id, url)
  select net.http_get(s.url, timeout_milliseconds := 8000), s.url
    from (select c.url from tv_chaines c
           where not exists (select 1 from tv_tests t where t.url = c.url)
             and (c.teste_le is null or c.teste_le < now() - interval '1 hour')
           order by c.teste_le - case when c.marche then interval '12 hours' else interval '0' end nulls first,
                    c.cc in ('BJ','TG','CI','NE','BF','SN','ML','GN','GA','CM','CG','CD','FR') desc
           limit 100) s;
end $f$;

-- Ce que l'application télécharge : [nom, pays, adresse, logo, français]
create or replace function public.tv_chaines_public() returns json
language sql security definer set search_path = public as $f$
  select coalesce(json_agg(json_build_array(nom, cc, url, logo, true)), '[]'::json)
    from tv_chaines where marche and teste_le > now() - interval '2 days';
$f$;

revoke all on table public.tv_chaines, public.tv_tests from anon, authenticated;
revoke all on function public._tv_listes(), public._tv_tourner() from public, anon, authenticated;
revoke all on function public.tv_chaines_public() from public;
grant execute on function public.tv_chaines_public() to anon, authenticated;

select cron.schedule('tv-chaines-test', '* * * * *', 'select public._tv_tourner()');
select cron.schedule('tv-chaines-listes', '17 3 * * *', 'select public._tv_listes()');
select public._tv_listes();   -- premier téléchargement tout de suite
