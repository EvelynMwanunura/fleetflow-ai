DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM vehicles
        GROUP BY tenant_id,
            UPPER(BTRIM(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
                registration_number,
                CHR(9), ' '),
                CHR(10), ' '),
                CHR(11), ' '),
                CHR(12), ' '),
                CHR(13), ' ')))
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION
            'Cannot enforce normalized registration uniqueness: existing collisions found';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM transport_request_history history
        JOIN app_users actor
            ON actor.id = history.changed_by_user_id
        WHERE history.changed_by_user_id IS NOT NULL
          AND (actor.tenant_id IS NULL
              OR history.tenant_id <> actor.tenant_id)
    ) THEN
        RAISE EXCEPTION
            'Cannot enforce history actor tenant integrity: existing mismatches found';
    END IF;
END $$;

ALTER TABLE tenants
    DROP CONSTRAINT tenants_slug_key;

ALTER TABLE tenants
    ADD CONSTRAINT uq_tenants_slug UNIQUE (slug);

ALTER TABLE app_users
    DROP CONSTRAINT app_users_email_key;

ALTER TABLE app_users
    ADD CONSTRAINT uq_app_users_email UNIQUE (email);

ALTER TABLE deliveries
    DROP CONSTRAINT ck_deliveries_status;

ALTER TABLE deliveries
    ADD CONSTRAINT ck_deliveries_status CHECK (status IN (
        'PENDING', 'DELIVERED', 'FAILED', 'CANCELLED'
    ));

DROP INDEX uq_vehicles_tenant_registration_number_normalized;

CREATE UNIQUE INDEX uq_vehicles_tenant_registration_number_normalized
    ON vehicles (
        tenant_id,
        UPPER(BTRIM(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
            registration_number,
            CHR(9), ' '),
            CHR(10), ' '),
            CHR(11), ' '),
            CHR(12), ' '),
            CHR(13), ' ')))
    );

ALTER TABLE transport_request_history
    ADD CONSTRAINT fk_request_history_actor_tenant
        FOREIGN KEY (tenant_id, changed_by_user_id)
        REFERENCES app_users(tenant_id, id)
        ON DELETE NO ACTION;
