package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TransportRequestService {

    private final TransportRequestRepository requestRepository;
    private final TransportRequestHistoryRepository historyRepository;
    private final CustomerRepository customerRepository;
    private final TenantContext tenantContext;

    public TransportRequestService(
            TransportRequestRepository requestRepository,
            TransportRequestHistoryRepository historyRepository,
            CustomerRepository customerRepository,
            TenantContext tenantContext) {
        this.requestRepository = requestRepository;
        this.historyRepository = historyRepository;
        this.customerRepository = customerRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public Page<TransportRequestSummary> list(
            TransportRequestStatus status,
            Pageable pageable) {
        Long tenantId = tenantContext.requireTenantId();
        Page<TransportRequest> requests = status == null
                ? requestRepository.findAllByTenantId(tenantId, pageable)
                : requestRepository.findAllByTenantIdAndStatus(
                        tenantId,
                        status,
                        pageable);
        return requests.map(TransportRequestSummary::from);
    }

    @Transactional(readOnly = true)
    public TransportRequestSummary get(Long id) {
        return TransportRequestSummary.from(findScoped(id));
    }

    @Transactional
    public TransportRequestSummary create(TransportRequestRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        Customer customer = customerRepository.findByIdAndTenantId(
                        request.customerId(),
                        tenantId)
                .filter(Customer::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active customer not found."));
        TransportRequest entity = requestRepository.saveAndFlush(
                new TransportRequest(
                        tenantId,
                        customer.getId(),
                        request.pickupLocation().trim(),
                        request.deliveryLocation().trim(),
                        request.requestedPickupAt(),
                        request.cargoDescription().trim(),
                        request.cargoWeight(),
                        request.requiredCapacity()));
        addHistory(entity, tenantId);
        return TransportRequestSummary.from(entity);
    }

    @Transactional
    public TransportRequestSummary updateStatus(
            Long id,
            TransportRequestStatus newStatus) {
        TransportRequest request = findScopedForUpdate(id);
        if (request.getStatus() != TransportRequestStatus.REQUESTED
                || newStatus != TransportRequestStatus.CANCELLED) {
            throw new ResourceConflictException(
                    "Transport request status changes must use the trip lifecycle. "
                            + "Only unassigned requested orders can be cancelled directly.");
        }
        transition(request, TransportRequestStatus.CANCELLED);
        return TransportRequestSummary.from(request);
    }

    @Transactional(readOnly = true)
    public List<TransportRequestHistory> history(Long id) {
        TransportRequest request = findScoped(id);
        return historyRepository
                .findAllByTenantIdAndRequestIdOrderByChangedAtAsc(
                        request.getTenantId(),
                        request.getId());
    }

    @Transactional
    TransportRequest markAssigned(Long id) {
        TransportRequest request = findScopedForUpdate(id);
        transition(request, TransportRequestStatus.ASSIGNED);
        return request;
    }

    @Transactional
    TransportRequest markInProgress(Long id) {
        TransportRequest request = findScopedForUpdate(id);
        transition(request, TransportRequestStatus.IN_PROGRESS);
        return request;
    }

    @Transactional
    TransportRequest markCompleted(Long id) {
        TransportRequest request = findScopedForUpdate(id);
        transition(request, TransportRequestStatus.COMPLETED);
        return request;
    }

    @Transactional
    TransportRequest markCancelled(Long id) {
        TransportRequest request = findScopedForUpdate(id);
        transition(request, TransportRequestStatus.CANCELLED);
        return request;
    }

    TransportRequest findScoped(Long id) {
        return requestRepository.findByIdAndTenantId(
                        id,
                        tenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Transport request not found."));
    }

    TransportRequest findScopedForUpdate(Long id) {
        return requestRepository.findByIdAndTenantIdForUpdate(
                        id,
                        tenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Transport request not found."));
    }

    private void transition(
            TransportRequest request,
            TransportRequestStatus newStatus) {
        boolean valid = switch (request.getStatus()) {
            case REQUESTED -> newStatus == TransportRequestStatus.ASSIGNED
                    || newStatus == TransportRequestStatus.CANCELLED;
            case ASSIGNED -> newStatus == TransportRequestStatus.IN_PROGRESS
                    || newStatus == TransportRequestStatus.CANCELLED;
            case IN_PROGRESS -> newStatus == TransportRequestStatus.COMPLETED
                    || newStatus == TransportRequestStatus.CANCELLED;
            case COMPLETED, CANCELLED -> false;
        };
        if (!valid) {
            throw new ResourceConflictException(
                    "Invalid transport request status transition.");
        }
        request.transitionTo(newStatus);
        addHistory(request, request.getTenantId());
    }

    private void addHistory(TransportRequest request, Long tenantId) {
        ApplicationUser user = tenantContext.requireCurrentUser();
        if (!tenantId.equals(request.getTenantId())
                || !tenantId.equals(user.getTenantId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Transport request history actor must belong to the same tenant.");
        }
        historyRepository.save(new TransportRequestHistory(
                tenantId,
                request.getId(),
                request.getStatus(),
                user.getId()));
    }
}
