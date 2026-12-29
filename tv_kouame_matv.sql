-- À exécuter une fois dans Supabase (SQL Editor).
create table if not exists public.tv_pub (id int primary key default 1 check (id = 1), texte text not null default '');
insert into public.tv_pub (id, texte) values (1, 'Votre publicité ici') on conflict (id) do nothing;
alter table public.tv_pub enable row level security;

create or replace function public.tv_planning_public() returns json
language plpgsql security definer set search_path = public as $$
begin
  perform public._tv_si_besoin();
  return json_build_object(
    'jour', (now() at time zone 'Africa/Porto-Novo')::date,
    'maintenant_ms', (extract(epoch from (now() at time zone 'Africa/Porto-Novo')::time) * 1000)::bigint,
    'publicite', (select texte from public.tv_pub where id = 1),
    'programmes', coalesce((
      select json_agg(json_build_object('ordre', t.ordre, 'canal', t.canal, 'titre', f.titre, 'duree_ms', f.duree_ms,
                                        'debut_ms', t.debut_ms, 'lien', f.lien, 'serie', f.serie, 'episode', f.episode)
                      order by t.ordre)
        from public.tv_programme t join public.films_facebook f on f.id = t.film_id
       where f.duree_ms > 0), '[]'::json));
end $$;

revoke all on function public.tv_planning_public() from public;
grant execute on function public.tv_planning_public() to anon, authenticated;
