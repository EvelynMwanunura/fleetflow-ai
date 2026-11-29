package com.fleetflow.backend;

public record CustomerSummary(
        Long id,
        String name,
        String contactPerson,
        String email,
        String phone,
        String businessRegistration,
        String billingAddress,
        String deliveryAddress,
        boolean active) {

    static CustomerSummary from(Customer customer) {
        return new CustomerSummary(
                customer.getId(),
                customer.getName(),
                customer.getContactPerson(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getBusinessRegistration(),
                customer.getBillingAddress(),
                customer.getDeliveryAddress(),
                customer.isActive());
    }
}
