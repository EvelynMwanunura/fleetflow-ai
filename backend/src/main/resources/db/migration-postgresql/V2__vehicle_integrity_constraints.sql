DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM vehicles
        GROUP BY UPPER(BTRIM(registration_number))
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION
            'Cannot add normalized registration uniqueness: existing collisions found';
    END IF;
END $$;

ALTER TABLE vehicles
    ADD CONSTRAINT ck_vehicles_vehicle_type
        CHECK (vehicle_type IN (
            'TRUCK', 'PICKUP', 'VAN', 'BUS', 'TRAILER', 'CAR', 'OTHER'
        ));

ALTER TABLE vehicles
    ADD CONSTRAINT ck_vehicles_status
        CHECK (status IN (
            'AVAILABLE', 'IN_USE', 'IN_MAINTENANCE', 'INACTIVE'
        ));

ALTER TABLE vehicles
    ADD CONSTRAINT ck_vehicles_year
        CHECK (year_of_manufacture BETWEEN 1900 AND 2100);

ALTER TABLE vehicles
    ADD CONSTRAINT ck_vehicles_capacity
        CHECK (capacity IS NULL OR capacity >= 0);

ALTER TABLE vehicles
    ADD CONSTRAINT ck_vehicles_current_mileage
        CHECK (current_mileage IS NULL OR current_mileage >= 0);

CREATE UNIQUE INDEX uq_vehicles_registration_number_normalized
    ON vehicles (UPPER(BTRIM(registration_number)));

ALTER TABLE vehicles
    DROP CONSTRAINT vehicles_registration_number_key;
