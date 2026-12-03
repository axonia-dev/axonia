-- Whether members see who attended a held session; closed by default, so only organizers see names.
ALTER TABLE public.communities ADD COLUMN can_view_audience boolean DEFAULT false NOT NULL;
