ALTER TABLE communication_delivery ADD COLUMN requested_by VARCHAR(255);
CREATE INDEX communication_delivery_requested_by ON communication_delivery (organization_id, requested_by) WHERE requested_by IS NOT NULL;
