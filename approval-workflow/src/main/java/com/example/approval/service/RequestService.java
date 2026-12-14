package com.example.approval.service;

import com.example.approval.dto.common.PageResponseDto;
import com.example.approval.dto.request.CreateRequestDto;
import com.example.approval.dto.request.RequestDecisionDto;
import com.example.approval.dto.request.RequestResponseDto;
import com.example.approval.dto.request.RequestSearchDto;
import com.example.approval.dto.request.UpdateRequestDto;
import com.example.approval.exception.BadRequestException;
import com.example.approval.exception.ConflictException;
import com.example.approval.exception.ForbiddenException;
import com.example.approval.exception.ResourceNotFoundException;
import com.example.approval.mapper.DtoMapper;
import com.example.approval.model.ApprovalRequest;
import com.example.approval.model.User;
import com.example.approval.model.enums.ActorRole;
import com.example.approval.model.enums.DecisionOutcome;
import com.example.approval.model.enums.HistoryAction;
import com.example.approval.model.enums.RequestStatus;
import com.example.approval.model.enums.Role;
import com.example.approval.repository.RequestRepository;
import com.example.approval.repository.UserRepository;
import com.example.approval.security.UserPrincipal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/**
 * Central service enforcing all approval workflow rules and audit history.
 * Lifecycle: DRAFT -> PENDING -> (ESCALATED) -> APPROVED / REJECTED -> CLOSED -> archived
 */
@Service
public class RequestService {

    private static final Duration SLA = Duration.ofDays(3);

    private final RequestRepository requests;
    private final UserRepository users;
    private final RequestNumberService requestNumbers;

    public RequestService(RequestRepository requests, UserRepository users, RequestNumberService requestNumbers) {
        this.requests = requests;
        this.users = users;
        this.requestNumbers = requestNumbers;
    }

    // ---------------------------------------------------------------- create / update / read

    public RequestResponseDto create(CreateRequestDto dto, UserPrincipal principal) {
        User user = activeUser(principal.getId());
        Instant now = Instant.now();

        ApprovalRequest r = new ApprovalRequest();
        r.setRequestNo(requestNumbers.next());
        r.setTitle(dto.title().trim());
        r.setDescription(dto.description().trim());
        r.setCategory(dto.category());
        r.setPriority(dto.priority());
        r.setStatus(RequestStatus.DRAFT);
        r.setCreatedBy(new ApprovalRequest.UserSnapshot(user.getId(), user.getName()));
        r.setArchived(false);
        r.setDeleted(false);
        r.setHistory(new ArrayList<>());
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        r.setVersion(0L);
        addHistory(r, HistoryAction.CREATED, null, user, "Request created in DRAFT status");

        ApprovalRequest saved = requests.save(r);
        adjustActiveRequestCount(user.getId(), 1);
        return DtoMapper.request(saved);
    }

    public RequestResponseDto update(String id, UpdateRequestDto dto, UserPrincipal principal) {
        User user = activeUser(principal.getId());
        ApprovalRequest r = find(id);
        requireCreator(r, user, "Only the creator can update this request");
        requireStatus(r, "Only DRAFT requests can be updated", RequestStatus.DRAFT);

        r.setTitle(dto.title().trim());
        r.setDescription(dto.description().trim());
        r.setCategory(dto.category());
        r.setPriority(dto.priority());
        addHistory(r, HistoryAction.UPDATED, r.getStatus(), user, "Draft updated");
        return DtoMapper.request(requests.save(r));
    }

    public RequestResponseDto getDto(String id, UserPrincipal principal) {
        User user = activeUser(principal.getId());
        ApprovalRequest r = find(id);
        if (user.getRole() == Role.USER && !isCreator(r, user)) {
            throw new ForbiddenException("Cannot view another user's request");
        }
        if (user.getRole() == Role.REVIEWER && r.getStatus() == RequestStatus.DRAFT && !isCreator(r, user)) {
            throw new ForbiddenException("Reviewers cannot view another user's DRAFT request");
        }
        return DtoMapper.request(r);
    }

    // ---------------------------------------------------------------- lifecycle actions

    public RequestResponseDto submit(String id, UserPrincipal principal) {
        User user = activeUser(principal.getId());
        ApprovalRequest r = find(id);
        requireCreator(r, user, "Only the creator can submit this request");
        requireStatus(r, "Only DRAFT requests can be submitted", RequestStatus.DRAFT);

        Instant now = Instant.now();
        RequestStatus old = r.getStatus();
        r.setStatus(RequestStatus.PENDING);
        r.setSubmittedAt(now);
        r.setSla(new ApprovalRequest.SlaInfo(now.plus(SLA), false, null));
        addHistory(r, HistoryAction.SUBMITTED, old, user, "Submitted for review");
        return DtoMapper.request(requests.save(r));
    }

    public RequestResponseDto assign(String id, String reviewerId, UserPrincipal principal) {
        User admin = activeUser(principal.getId());
        requireRole(admin, Role.ADMIN);
        User reviewer = activeUser(reviewerId);
        if (reviewer.getRole() != Role.REVIEWER) {
            throw new BadRequestException("Assignee must have REVIEWER role");
        }
        ApprovalRequest r = find(id);
        if (r.getStatus() == RequestStatus.CLOSED) {
            throw new BadRequestException("Cannot assign a reviewer to a CLOSED request");
        }
        r.setAssignedReviewer(new ApprovalRequest.UserSnapshot(reviewer.getId(), reviewer.getName()));
        addHistory(r, HistoryAction.ASSIGNED, r.getStatus(), admin, "Assigned to " + reviewer.getName());
        return DtoMapper.request(requests.save(r));
    }

    /** Approves (approve=true) or rejects (approve=false) an eligible request. */
    public RequestResponseDto decide(String id, RequestDecisionDto dto, UserPrincipal principal, boolean approve) {
        User user = activeUser(principal.getId());
        requireRole(user, Role.ADMIN, Role.REVIEWER);
        ApprovalRequest r = find(id);
        requireStatus(r, "Only PENDING or ESCALATED requests can be decided",
                RequestStatus.PENDING, RequestStatus.ESCALATED);
        requireAssignedReviewerOrAdmin(r, user);

        DecisionOutcome outcome = approve ? DecisionOutcome.APPROVED : DecisionOutcome.REJECTED;
        String reason = dto == null || dto.reason() == null ? null : dto.reason().trim();
        RequestStatus old = r.getStatus();
        r.setStatus(approve ? RequestStatus.APPROVED : RequestStatus.REJECTED);
        r.setDecision(new ApprovalRequest.Decision(outcome, actor(user), reason, Instant.now()));
        addHistory(r, approve ? HistoryAction.APPROVED : HistoryAction.REJECTED, old, user, reason);
        return DtoMapper.request(requests.save(r));
    }

    public RequestResponseDto escalate(String id, UserPrincipal principal) {
        User user = activeUser(principal.getId());
        requireRole(user, Role.ADMIN, Role.REVIEWER);
        ApprovalRequest r = find(id);
        requireStatus(r, "Only PENDING requests can be escalated", RequestStatus.PENDING);
        requireAssignedReviewerOrAdmin(r, user);
        if (r.getSla() == null || r.getSla().getDueAt() == null || r.getSla().getDueAt().isAfter(Instant.now())) {
            throw new BadRequestException("SLA deadline has not passed");
        }

        Instant now = Instant.now();
        RequestStatus old = r.getStatus();
        r.setStatus(RequestStatus.ESCALATED);
        r.setEscalatedAt(now);
        r.getSla().setBreached(true);
        r.getSla().setBreachedAt(now);
        addHistory(r, HistoryAction.ESCALATED, old, user, "SLA breached");
        return DtoMapper.request(requests.save(r));
    }

    public RequestResponseDto close(String id, UserPrincipal principal) {
        User admin = activeUser(principal.getId());
        requireRole(admin, Role.ADMIN);
        ApprovalRequest r = find(id);
        requireStatus(r, "Only APPROVED or REJECTED requests can be closed",
                RequestStatus.APPROVED, RequestStatus.REJECTED);

        RequestStatus old = r.getStatus();
        r.setStatus(RequestStatus.CLOSED);
        r.setClosedAt(Instant.now());
        addHistory(r, HistoryAction.CLOSED, old, admin, "Request closed");

        ApprovalRequest saved = requests.save(r);
        if (r.getCreatedBy() != null && r.getCreatedBy().getUserId() != null) {
            adjustActiveRequestCount(r.getCreatedBy().getUserId(), -1);
        }
        return DtoMapper.request(saved);
    }

    public RequestResponseDto archive(String id, UserPrincipal principal) {
        User admin = activeUser(principal.getId());
        requireRole(admin, Role.ADMIN);
        ApprovalRequest r = find(id);
        requireStatus(r, "Only CLOSED requests can be archived", RequestStatus.CLOSED);
        if (Boolean.TRUE.equals(r.getArchived())) {
            throw new ConflictException("Request is already archived");
        }

        r.setArchived(true);
        r.setArchivedAt(Instant.now());
        addHistory(r, HistoryAction.ARCHIVED, r.getStatus(), admin, "Request archived");
        return DtoMapper.request(requests.save(r));
    }

    /** Soft-deletes a DRAFT request while preserving audit history in MongoDB. */
    public void softDelete(String id, UserPrincipal principal) {
        User user = activeUser(principal.getId());
        ApprovalRequest r = find(id);
        if (user.getRole() != Role.ADMIN && !isCreator(r, user)) {
            throw new ForbiddenException("Only the creator or an admin may delete this DRAFT request");
        }
        requireStatus(r, "Only DRAFT requests can be deleted", RequestStatus.DRAFT);

        r.setDeleted(true);
        r.setDeletedAt(Instant.now());
        addHistory(r, HistoryAction.DELETED, r.getStatus(), user, "Soft deleted");
        requests.save(r);

        if (r.getCreatedBy() != null && r.getCreatedBy().getUserId() != null) {
            adjustActiveRequestCount(r.getCreatedBy().getUserId(), -1);
        }
    }

    // ---------------------------------------------------------------- list / search

    public PageResponseDto<RequestResponseDto> search(RequestSearchDto f, UserPrincipal principal) {
        User user = activeUser(principal.getId());

        Stream<ApprovalRequest> stream = requests.findByDeletedFalseOrderByCreatedAtDesc().stream();

        if (user.getRole() == Role.USER) {
            stream = stream.filter(r -> isCreator(r, user));
        } else {
            if (user.getRole() == Role.REVIEWER) {
                stream = stream.filter(r -> r.getStatus() != RequestStatus.DRAFT || isCreator(r, user));
            }
            if (f.createdByUserId() != null && !f.createdByUserId().isBlank()) {
                stream = stream.filter(r -> r.getCreatedBy() != null
                        && f.createdByUserId().equals(r.getCreatedBy().getUserId()));
            }
        }
        if (f.status() != null) {
            stream = stream.filter(r -> r.getStatus() == f.status());
        }
        if (f.priority() != null) {
            stream = stream.filter(r -> r.getPriority() == f.priority());
        }
        if (f.category() != null) {
            stream = stream.filter(r -> r.getCategory() == f.category());
        }
        if (f.assignedReviewerId() != null && !f.assignedReviewerId().isBlank()) {
            stream = stream.filter(r -> r.getAssignedReviewer() != null
                    && f.assignedReviewerId().equals(r.getAssignedReviewer().getUserId()));
        }
        if (f.archived() != null) {
            stream = stream.filter(r -> Boolean.TRUE.equals(r.getArchived()) == f.archived());
        }
        if (f.search() != null && !f.search().isBlank()) {
            String term = f.search().trim().toLowerCase(Locale.ROOT);
            stream = stream.filter(r ->
                    containsIgnoreCase(r.getTitle(), term)
                    || containsIgnoreCase(r.getDescription(), term)
                    || containsIgnoreCase(r.getRequestNo(), term));
        }

        return toPage(stream, f.page(), f.size(), f.sortBy(), f.sortDir());
    }

    public PageResponseDto<RequestResponseDto> byUser(String targetUserId, UserPrincipal principal,
                                                      Integer page, Integer size,
                                                      String sortBy, String sortDir) {
        User caller = activeUser(principal.getId());
        if (caller.getRole() == Role.USER && !caller.getId().equals(targetUserId)) {
            throw new ForbiddenException("Cannot view another user's requests");
        }

        Stream<ApprovalRequest> stream = requests
                .findByCreatedByUserIdAndDeletedFalseOrderByCreatedAtDesc(targetUserId)
                .stream();
        if (caller.getRole() == Role.REVIEWER && !caller.getId().equals(targetUserId)) {
            stream = stream.filter(r -> r.getStatus() != RequestStatus.DRAFT);
        }

        return toPage(stream, page, size, sortBy, sortDir);
    }

    // ---------------------------------------------------------------- helpers

    private PageResponseDto<RequestResponseDto> toPage(Stream<ApprovalRequest> stream, Integer page, Integer size,
                                                       String sortBy, String sortDir) {
        int p = page == null ? 0 : Math.max(0, page);
        int n = size == null ? 20 : Math.min(100, Math.max(1, size));

        Comparator<ApprovalRequest> comparator = resolveSort(sortBy, sortDir);
        List<ApprovalRequest> all = stream.sorted(comparator).toList();

        int from = Math.min(p * n, all.size());
        int to = Math.min(from + n, all.size());
        List<RequestResponseDto> content = all.subList(from, to).stream().map(DtoMapper::request).toList();
        int totalPages = (int) Math.ceil((double) all.size() / n);
        return new PageResponseDto<>(content, p, n, all.size(), totalPages, p >= Math.max(0, totalPages - 1));
    }

    private Comparator<ApprovalRequest> resolveSort(String sortBy, String sortDir) {
        Comparator<ApprovalRequest> base = switch (sortBy == null ? "createdAt" : sortBy) {
            case "updatedAt" -> Comparator.comparing(
                    ApprovalRequest::getUpdatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case "submittedAt" -> Comparator.comparing(
                    ApprovalRequest::getSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case "priority" -> Comparator.comparing(
                    r -> r.getPriority() == null ? -1 : r.getPriority().ordinal());
            case "status" -> Comparator.comparing(
                    r -> r.getStatus() == null ? "" : r.getStatus().name());
            case "title" -> Comparator.comparing(
                    ApprovalRequest::getTitle, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "requestNo" -> Comparator.comparing(
                    ApprovalRequest::getRequestNo, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            default -> Comparator.comparing(
                    ApprovalRequest::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        };
        // Default newest first when sortDir is omitted or desc
        if ("asc".equalsIgnoreCase(sortDir)) {
            return base;
        }
        return base.reversed();
    }

    private boolean containsIgnoreCase(String value, String lowerTerm) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerTerm);
    }

    private User activeUser(String id) {
        User user = users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!Boolean.TRUE.equals(user.getActive())) {
            throw new ForbiddenException("User is inactive");
        }
        return user;
    }

    private ApprovalRequest find(String id) {
        ApprovalRequest r = requests.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));
        if (Boolean.TRUE.equals(r.getDeleted())) {
            throw new ResourceNotFoundException("Request not found");
        }
        return r;
    }

    private boolean isCreator(ApprovalRequest r, User user) {
        return r.getCreatedBy() != null && user.getId().equals(r.getCreatedBy().getUserId());
    }

    private void requireCreator(ApprovalRequest r, User user, String message) {
        if (!isCreator(r, user)) {
            throw new ForbiddenException(message);
        }
    }

    private void requireRole(User user, Role... allowed) {
        for (Role role : allowed) {
            if (user.getRole() == role) {
                return;
            }
        }
        throw new ForbiddenException(allowed.length == 1
                ? allowed[0].name() + " role required"
                : "Reviewer or admin role required");
    }

    private void requireStatus(ApprovalRequest r, String message, RequestStatus... allowed) {
        for (RequestStatus status : allowed) {
            if (r.getStatus() == status) {
                return;
            }
        }
        throw new BadRequestException(message);
    }

    private void requireAssignedReviewerOrAdmin(ApprovalRequest r, User user) {
        if (r.getAssignedReviewer() != null
                && user.getRole() != Role.ADMIN
                && !user.getId().equals(r.getAssignedReviewer().getUserId())) {
            throw new ForbiddenException("Request is assigned to another reviewer");
        }
    }

    private ApprovalRequest.DecisionActor actor(User user) {
        return new ApprovalRequest.DecisionActor(user.getId(), user.getName(), ActorRole.from(user.getRole()));
    }

    private void addHistory(ApprovalRequest r, HistoryAction action, RequestStatus from, User user, String remarks) {
        if (r.getHistory() == null) {
            r.setHistory(new ArrayList<>());
        }
        r.getHistory().add(new ApprovalRequest.HistoryEntry(
                action, from, r.getStatus(), actor(user), remarks, Instant.now()));
        touch(r);
    }

    private void touch(ApprovalRequest r) {
        r.setUpdatedAt(Instant.now());
        r.setVersion(Objects.requireNonNullElse(r.getVersion(), 0L) + 1);
    }

    private void adjustActiveRequestCount(String userId, int delta) {
        users.findById(userId).ifPresent(creator -> {
            int current = Objects.requireNonNullElse(creator.getActiveRequestCount(), 0);
            creator.setActiveRequestCount(Math.max(0, current + delta));
            creator.setUpdatedAt(Instant.now());
            users.save(creator);
        });
    }
}
