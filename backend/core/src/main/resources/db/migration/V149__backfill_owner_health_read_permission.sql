-- Owners founded before health:read existed hold every permission of their founding only; a hub never holds it.
INSERT INTO public.role_permission (role_id, permission)
SELECT r.id, 'health:read'
FROM public.role r
JOIN public.organization o ON o.id = r.organization_id
WHERE r.system = true
  AND r.slug = 'owner'
  AND o.kind <> 'HUB'
  AND NOT EXISTS (
      SELECT 1 FROM public.role_permission rp
      WHERE rp.role_id = r.id AND rp.permission = 'health:read'
  );
