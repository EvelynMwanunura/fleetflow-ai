package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final TenantContext tenantContext;

    public CustomerService(
            CustomerRepository customerRepository,
            TenantContext tenantContext) {
        this.customerRepository = customerRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public Page<CustomerSummary> list(Pageable pageable) {
        return customerRepository
                .findAllByTenantId(tenantContext.requireTenantId(), pageable)
                .map(CustomerSummary::from);
    }

    @Transactional(readOnly = true)
    public CustomerSummary get(Long id) {
        return CustomerSummary.from(findScoped(id));
    }

    @Transactional
    public CustomerSummary create(CustomerRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        String registration = normalizeRegistration(
                request.businessRegistration());
        if (registration != null
                && customerRepository.existsByTenantIdAndBusinessRegistration(
                        tenantId,
                        registration)) {
            throw new ResourceConflictException(
                    "A customer with that business registration already exists.");
        }
        try {
            Customer customer = customerRepository.saveAndFlush(new Customer(
                    tenantId,
                    request.name().trim(),
                    normalize(request.contactPerson()),
                    normalizeEmail(request.email()),
                    normalize(request.phone()),
                    registration,
                    normalize(request.billingAddress()),
                    normalize(request.deliveryAddress())));
            return CustomerSummary.from(customer);
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicateRegistration(exception)) {
                throw duplicateRegistration();
            }
            throw exception;
        }
    }

    @Transactional
    public CustomerSummary update(Long id, CustomerRequest request) {
        Customer customer = findScoped(id);
        String registration = normalizeRegistration(
                request.businessRegistration());
        Long tenantId = tenantContext.requireTenantId();
        if (registration != null
                && !registration.equals(customer.getBusinessRegistration())
                && customerRepository.existsByTenantIdAndBusinessRegistration(
                        tenantId,
                        registration)) {
            throw new ResourceConflictException(
                    "A customer with that business registration already exists.");
        }
        customer.update(
                request.name().trim(),
                normalize(request.contactPerson()),
                normalizeEmail(request.email()),
                normalize(request.phone()),
                registration,
                normalize(request.billingAddress()),
                normalize(request.deliveryAddress()));
        try {
            return CustomerSummary.from(customerRepository.saveAndFlush(customer));
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicateRegistration(exception)) {
                throw duplicateRegistration();
            }
            throw exception;
        }
    }

    @Transactional
    public void deactivate(Long id) {
        findScoped(id).deactivate();
    }

    private Customer findScoped(Long id) {
        return customerRepository.findByIdAndTenantId(
                        id,
                        tenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found."));
    }

    private static String normalizeRegistration(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeEmail(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean isDuplicateRegistration(
            DataIntegrityViolationException exception) {
        return DatabaseConstraintViolation.isUnique(
                exception,
                "uq_customers_tenant_business_registration");
    }

    private static ResourceConflictException duplicateRegistration() {
        return new ResourceConflictException(
                "A customer with that business registration already exists.");
    }
}
