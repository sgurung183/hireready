-- Simultaneous uploads could leave a user with several main resumes. Keep the newest as main.
update resume r
set is_main = false
where r.is_main
  and exists (select 1 from resume newer where newer.user_id = r.user_id and newer.is_main and newer.id > r.id);

create unique index one_main_resume_per_user on resume (user_id) where is_main;
