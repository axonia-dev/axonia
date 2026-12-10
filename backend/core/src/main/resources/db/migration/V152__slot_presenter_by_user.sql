-- A member's attended sessions count the talks they presented once an audience is recorded, so presenters are looked up by person.
CREATE INDEX idx_event_slot_presenter_user ON public.event_slot_presenter USING btree (user_id);
