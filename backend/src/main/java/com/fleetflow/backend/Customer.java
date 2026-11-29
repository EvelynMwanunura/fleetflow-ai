package com.fleetflow.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "contact_person", length = 200)
    private String contactPerson;

    @Column(length = 320)
    private String email;

    @Column(length = 50)
    private String phone;

    @Column(name = "business_registration", length = 100)
    private String businessRegistration;

    @Column(name = "billing_address", length = 1000)
    private String billingAddress;

    @Column(name = "delivery_address", length = 1000)
    private String deliveryAddress;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    protected Customer() {
    }

    public Customer(
            Long tenantId,
            String name,
            String contactPerson,
            String email,
            String phone,
            String businessRegistration,
            String billingAddress,
            String deliveryAddress) {
        this.tenantId = tenantId;
        this.name = name;
        this.contactPerson = contactPerson;
        this.email = email;
        this.phone = phone;
        this.businessRegistration = businessRegistration;
        this.billingAddress = billingAddress;
        this.deliveryAddress = deliveryAddress;
    }

    public Long getId() {
        return id;
    }

    Long getTenantId() {
        return tenantId;
    }

    public String getName() {
        return name;
    }

    public String getContactPerson() {
        return contactPerson;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getBusinessRegistration() {
        return businessRegistration;
    }

    public String getBillingAddress() {
        return billingAddress;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public boolean isActive() {
        return active;
    }

    void update(
            String name,
            String contactPerson,
            String email,
            String phone,
            String businessRegistration,
            String billingAddress,
            String deliveryAddress) {
        this.name = name;
        this.contactPerson = contactPerson;
        this.email = email;
        this.phone = phone;
        this.businessRegistration = businessRegistration;
        this.billingAddress = billingAddress;
        this.deliveryAddress = deliveryAddress;
        this.updatedAt = OffsetDateTime.now();
    }

    void deactivate() {
        active = false;
        updatedAt = OffsetDateTime.now();
    }
}
