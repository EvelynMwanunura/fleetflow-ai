package com.fleetflow.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "drivers")
public class Driver {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    @Column(length = 320)
    private String email;

    @Column(length = 50)
    private String phone;

    @Column(name = "licence_number", nullable = false, length = 100)
    private String licenceNumber;

    @Column(name = "licence_expiry", nullable = false)
    private LocalDate licenceExpiry;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    protected Driver() {
    }

    public Driver(
            Long tenantId,
            String fullName,
            String email,
            String phone,
            String licenceNumber,
            LocalDate licenceExpiry) {
        this.tenantId = tenantId;
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.licenceNumber = licenceNumber;
        this.licenceExpiry = licenceExpiry;
        this.status = "AVAILABLE";
    }

    public Long getId() {
        return id;
    }

    Long getTenantId() {
        return tenantId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getLicenceNumber() {
        return licenceNumber;
    }

    public LocalDate getLicenceExpiry() {
        return licenceExpiry;
    }

    public String getStatus() {
        return status;
    }

    void update(
            String fullName,
            String email,
            String phone,
            String licenceNumber,
            LocalDate licenceExpiry) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.licenceNumber = licenceNumber;
        this.licenceExpiry = licenceExpiry;
        this.updatedAt = OffsetDateTime.now();
    }

    void setStatus(String status) {
        this.status = status;
        this.updatedAt = OffsetDateTime.now();
    }
}
