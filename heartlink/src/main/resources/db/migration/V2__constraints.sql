-- A3: rules that Phase 1 only enforced in service code, now enforced by the database as well.
-- Before applying to a database that already holds data, these two queries must return 0 rows:
--   select id from swipes  where swiper_id = target_id;
--   select id from matches where user_a_id >= user_b_id;
ALTER TABLE swipes  ADD CONSTRAINT ck_swipe_not_self  CHECK (swiper_id <> target_id);
ALTER TABLE matches ADD CONSTRAINT ck_match_ordered   CHECK (user_a_id < user_b_id);
