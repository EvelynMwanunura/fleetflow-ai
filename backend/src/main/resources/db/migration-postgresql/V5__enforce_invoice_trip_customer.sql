DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM invoices invoice
        JOIN trips trip
            ON trip.tenant_id = invoice.tenant_id
           AND trip.id = invoice.trip_id
        JOIN transport_requests request
            ON request.tenant_id = trip.tenant_id
           AND request.id = trip.transport_request_id
        WHERE invoice.trip_id IS NOT NULL
          AND invoice.customer_id <> request.customer_id
    ) THEN
        RAISE EXCEPTION
            'Cannot enforce invoice trip/customer integrity: existing mismatches found';
    END IF;
END $$;

ALTER TABLE trips
    ADD COLUMN customer_id BIGINT;

UPDATE trips
SET customer_id = (
    SELECT transport_requests.customer_id
    FROM transport_requests
    WHERE transport_requests.tenant_id = trips.tenant_id
      AND transport_requests.id = trips.transport_request_id
);

ALTER TABLE trips
    ALTER COLUMN customer_id SET NOT NULL;

ALTER TABLE transport_requests
    ADD CONSTRAINT uq_transport_requests_tenant_id_customer
        UNIQUE (tenant_id, id, customer_id);

ALTER TABLE trips
    DROP CONSTRAINT fk_trips_request;

ALTER TABLE trips
    ADD CONSTRAINT fk_trips_request_customer
        FOREIGN KEY (tenant_id, transport_request_id, customer_id)
        REFERENCES transport_requests(tenant_id, id, customer_id)
        ON DELETE RESTRICT;

ALTER TABLE trips
    ADD CONSTRAINT uq_trips_tenant_id_customer
        UNIQUE (tenant_id, id, customer_id);

ALTER TABLE invoices
    DROP CONSTRAINT fk_invoices_trip;

ALTER TABLE invoices
    ADD CONSTRAINT fk_invoices_trip_customer
        FOREIGN KEY (tenant_id, trip_id, customer_id)
        REFERENCES trips(tenant_id, id, customer_id)
        ON DELETE RESTRICT;
