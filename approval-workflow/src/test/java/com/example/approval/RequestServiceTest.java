package com.example.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.approval.dto.common.PageResponseDto;
import com.example.approval.dto.request.CreateRequestDto;
import com.example.approval.dto.request.RequestResponseDto;
import com.example.approval.dto.request.RequestSearchDto;
import com.example.approval.exception.BadRequestException;
import com.example.approval.exception.ForbiddenException;
import com.example.approval.model.ApprovalRequest;
import com.example.approval.model.User;
import com.example.approval.model.enums.RequestCategory;
import com.example.approval.model.enums.RequestPriority;
import com.example.approval.model.enums.RequestStatus;
import com.example.approval.model.enums.Role;
import com.example.approval.repository.RequestRepository;
import com.example.approval.repository.UserRepository;
import com.example.approval.security.UserPrincipal;
import com.example.approval.service.RequestNumberService;
import com.example.approval.service.RequestService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

    @Mock
    private RequestRepository requestRepository;

    @Mock
    private UserRepository userRepository;

    private RequestService requestService;
    private User regularUser;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        requestService = new RequestService(requestRepository, userRepository, new RequestNumberService());

        regularUser = makeUser("6744b0a1f1a2b3c4d5e6f004", "Asha Nair", Role.USER);
        reviewer = makeUser("6744b0a1f1a2b3c4d5e6f002", "Ravi Kumar", Role.REVIEWER);
        admin = makeUser("6744b0a1f1a2b3c4d5e6f001", "Priya Sharma", Role.ADMIN);
    }

    private User makeUser(String id, String name, Role role) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(name.toLowerCase().replace(" ", ".") + "@approvalflow.test");
        u.setRole(role);
        u.setActive(true);
        u.setActiveRequestCount(0);
        return u;
    }

    @Test
    void createIncrementsActiveRequestCountAndSetsThreeDaySlaOnSubmit() {
        when(userRepository.findById(regularUser.getId())).thenReturn(Optional.of(regularUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestRepository.save(any(ApprovalRequest.class))).thenAnswer(inv -> {
            ApprovalRequest r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId("6744c0a1f1a2b3c4d5e6f999");
            }
            return r;
        });

        RequestResponseDto created = requestService.create(
                new CreateRequestDto("Laptop", "Dev laptop", RequestCategory.IT, RequestPriority.HIGH),
                new UserPrincipal(regularUser));

        assertThat(created.status()).isEqualTo(RequestStatus.DRAFT);
        assertThat(regularUser.getActiveRequestCount()).isEqualTo(1);

        ApprovalRequest stored = new ApprovalRequest();
        stored.setId(created.id());
        stored.setRequestNo(created.requestNo());
        stored.setStatus(RequestStatus.DRAFT);
        stored.setCreatedBy(new ApprovalRequest.UserSnapshot(regularUser.getId(), regularUser.getName()));
        stored.setCreatedAt(Instant.now());
        when(requestRepository.findById(created.id())).thenReturn(Optional.of(stored));

        RequestResponseDto submitted = requestService.submit(created.id(), new UserPrincipal(regularUser));
        assertThat(submitted.status()).isEqualTo(RequestStatus.PENDING);
        assertThat(submitted.sla()).isNotNull();
        assertThat(submitted.sla().dueAt()).isAfter(submitted.submittedAt().plusSeconds(3 * 86400 - 10));
    }

    @Test
    void assignRejectsNonReviewerTarget() {
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
        when(userRepository.findById(regularUser.getId())).thenReturn(Optional.of(regularUser));

        assertThatThrownBy(() -> requestService.assign("req1", regularUser.getId(), new UserPrincipal(admin)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("REVIEWER role");
    }

    @Test
    void searchFiltersAndPaginatesForReviewerExcludingOtherUsersDrafts() {
        ApprovalRequest otherDraft = new ApprovalRequest();
        otherDraft.setId("1");
        otherDraft.setStatus(RequestStatus.DRAFT);
        otherDraft.setCreatedBy(new ApprovalRequest.UserSnapshot(regularUser.getId(), regularUser.getName()));
        otherDraft.setCreatedAt(Instant.now().minusSeconds(100));

        ApprovalRequest pendingReq = new ApprovalRequest();
        pendingReq.setId("2");
        pendingReq.setTitle("Cloud Spend");
        pendingReq.setCategory(RequestCategory.FINANCE);
        pendingReq.setPriority(RequestPriority.URGENT);
        pendingReq.setStatus(RequestStatus.PENDING);
        pendingReq.setCreatedBy(new ApprovalRequest.UserSnapshot(regularUser.getId(), regularUser.getName()));
        pendingReq.setCreatedAt(Instant.now());

        when(userRepository.findById(reviewer.getId())).thenReturn(Optional.of(reviewer));
        when(requestRepository.findByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(pendingReq, otherDraft));

        PageResponseDto<RequestResponseDto> result = requestService.search(
                new RequestSearchDto(null, null, null, null, null, null, "cloud", 0, 10, "createdAt", "desc"),
                new UserPrincipal(reviewer));

        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.content().getFirst().id()).isEqualTo("2");

        when(requestRepository.findById("1")).thenReturn(Optional.of(otherDraft));
        assertThatThrownBy(() -> requestService.getDto("1", new UserPrincipal(reviewer)))
                .isInstanceOf(ForbiddenException.class);
    }
}
