-- Who was actually present at a held session, as the organizer recorded it, apart from who said they would go.
CREATE TABLE public.session_audience (
    id bigserial PRIMARY KEY,
    organization_id character varying(255) NOT NULL,
    session_id bigint NOT NULL,
    user_id character varying(255) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    version bigint NOT NULL,
    CONSTRAINT uq_session_audience_session_user UNIQUE (session_id, user_id),
    CONSTRAINT fk_session_audience_session FOREIGN KEY (session_id) REFERENCES public.community_session(id)
);

CREATE INDEX idx_session_audience_organization_user ON public.session_audience USING btree (organization_id, user_id);

ALTER TABLE public.session_audience ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.session_audience
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

-- Present people no account could be matched to, and when the audience was last recorded; null until it ever was.
ALTER TABLE public.community_session ADD COLUMN guest_count integer CHECK (guest_count >= 0);
ALTER TABLE public.community_session ADD COLUMN audience_recorded_at timestamp with time zone;
