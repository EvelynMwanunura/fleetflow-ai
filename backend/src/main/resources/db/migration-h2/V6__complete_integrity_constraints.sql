CREATE LOCAL TEMPORARY TABLE migration_v6_registration_guard (
    valid BOOLEAN NOT NULL CHECK (valid = TRUE)
);

INSERT INTO migration_v6_registration_guard (valid)
SELECT FALSE
FROM vehicles
GROUP BY tenant_id,
    UPPER(TRIM(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
        registration_number,
        CHAR(9), ' '),
        CHAR(10), ' '),
        CHAR(11), ' '),
        CHAR(12), ' '),
        CHAR(13), ' ')))
HAVING COUNT(*) > 1;

DROP TABLE migration_v6_registration_guard;

CREATE LOCAL TEMPORARY TABLE migration_v6_history_guard (
    valid BOOLEAN NOT NULL CHECK (valid = TRUE)
);

INSERT INTO migration_v6_history_guard (valid)
SELECT FALSE
FROM transport_request_history history
JOIN app_users actor
    ON actor.id = history.changed_by_user_id
WHERE history.changed_by_user_id IS NOT NULL
  AND (actor.tenant_id IS NULL OR history.tenant_id <> actor.tenant_id);

DROP TABLE migration_v6_history_guard;

CREATE ALIAS FLEETFLOW_DROP_SINGLE_COLUMN_UNIQUE AS $$
void dropSingleColumnUnique(
        java.sql.Connection connection,
        String tableName,
        String columnName) throws java.sql.SQLException {
    String table = tableName.toUpperCase(java.util.Locale.ROOT);
    String column = columnName.toUpperCase(java.util.Locale.ROOT);
    java.util.List<String> names = new java.util.ArrayList<>();
    String sql = "SELECT tc.CONSTRAINT_NAME "
            + "FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS tc "
            + "JOIN INFORMATION_SCHEMA.KEY_COLUMN_USAGE kcu "
            + "ON kcu.CONSTRAINT_CATALOG = tc.CONSTRAINT_CATALOG "
            + "AND kcu.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA "
            + "AND kcu.CONSTRAINT_NAME = tc.CONSTRAINT_NAME "
            + "AND kcu.TABLE_CATALOG = tc.TABLE_CATALOG "
            + "AND kcu.TABLE_SCHEMA = tc.TABLE_SCHEMA "
            + "AND kcu.TABLE_NAME = tc.TABLE_NAME "
            + "WHERE tc.TABLE_SCHEMA = 'PUBLIC' "
            + "AND tc.TABLE_NAME = ? "
            + "AND tc.CONSTRAINT_TYPE = 'UNIQUE' "
            + "GROUP BY tc.CONSTRAINT_NAME "
            + "HAVING COUNT(*) = 1 AND MAX(kcu.COLUMN_NAME) = ?";
    try (java.sql.PreparedStatement query =
                    connection.prepareStatement(sql)) {
        query.setString(1, table);
        query.setString(2, column);
        try (java.sql.ResultSet result = query.executeQuery()) {
            while (result.next()) {
                names.add(result.getString(1));
            }
        }
    }
    if (names.size() != 1) {
        throw new java.sql.SQLException(
                "Expected one unique constraint for "
                        + table + "." + column + ".");
    }
    String escapedTable = table.replace("\"", "\"\"");
    String escapedName = names.getFirst().replace("\"", "\"\"");
    try (java.sql.Statement statement = connection.createStatement()) {
        statement.execute(
                "ALTER TABLE PUBLIC.\"" + escapedTable
                        + "\" DROP CONSTRAINT \"" + escapedName + "\"");
    }
}
$$;

CALL FLEETFLOW_DROP_SINGLE_COLUMN_UNIQUE('TENANTS', 'SLUG');
CALL FLEETFLOW_DROP_SINGLE_COLUMN_UNIQUE('APP_USERS', 'EMAIL');
DROP ALIAS FLEETFLOW_DROP_SINGLE_COLUMN_UNIQUE;

ALTER TABLE tenants
    ADD CONSTRAINT uq_tenants_slug UNIQUE (slug);

ALTER TABLE app_users
    ADD CONSTRAINT uq_app_users_email UNIQUE (email);

ALTER TABLE deliveries
    DROP CONSTRAINT ck_deliveries_status;

ALTER TABLE deliveries
    ADD CONSTRAINT ck_deliveries_status CHECK (status IN (
        'PENDING', 'DELIVERED', 'FAILED', 'CANCELLED'
    ));

ALTER TABLE vehicles
    DROP CONSTRAINT uq_vehicles_tenant_registration_number_normalized;

ALTER TABLE vehicles
    DROP COLUMN registration_number_normalized;

ALTER TABLE vehicles
    ADD COLUMN registration_number_normalized VARCHAR(255)
        GENERATED ALWAYS AS (
            UPPER(TRIM(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
                registration_number,
                CHAR(9), ' '),
                CHAR(10), ' '),
                CHAR(11), ' '),
                CHAR(12), ' '),
                CHAR(13), ' ')))
        );

ALTER TABLE vehicles
    ADD CONSTRAINT uq_vehicles_tenant_registration_number_normalized
        UNIQUE (tenant_id, registration_number_normalized);

ALTER TABLE transport_request_history
    ADD CONSTRAINT fk_request_history_actor_tenant
        FOREIGN KEY (tenant_id, changed_by_user_id)
        REFERENCES app_users(tenant_id, id)
        ON DELETE NO ACTION;
