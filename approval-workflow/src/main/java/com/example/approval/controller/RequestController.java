package com.example.approval.controller;

import com.example.approval.dto.common.ApiResponse;
import com.example.approval.dto.common.PageResponseDto;
import com.example.approval.dto.request.AssignReviewerDto;
import com.example.approval.dto.request.CreateRequestDto;
import com.example.approval.dto.request.RequestDecisionDto;
import com.example.approval.dto.request.RequestResponseDto;
import com.example.approval.dto.request.RequestSearchDto;
import com.example.approval.dto.request.UpdateRequestDto;
import com.example.approval.model.enums.RequestCategory;
import com.example.approval.model.enums.RequestPriority;
import com.example.approval.model.enums.RequestStatus;
import com.example.approval.security.UserPrincipal;
import com.example.approval.service.RequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/requests")
@SecurityRequirement(name = "cookieAuth")
@SecurityRequirement(name = "csrfToken")
@Tag(name = "Approval Requests", description = "Approval request lifecycle and search endpoints")
public class RequestController {

    private final RequestService requestService;

    public RequestController(RequestService requestService) {
        this.requestService = requestService;
    }

    @PostMapping
    @Operation(summary = "Create a new approval request in DRAFT status")
    public ResponseEntity<ApiResponse<RequestResponseDto>> create(@Valid @RequestBody CreateRequestDto dto,
                                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Request created", requestService.create(dto, principal)));
    }

    @GetMapping
    @Operation(summary = "List and filter approval requests with sorting and pagination")
    public ApiResponse<PageResponseDto<RequestResponseDto>> search(
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) RequestPriority priority,
            @RequestParam(required = false) RequestCategory category,
            @RequestParam(required = false) String createdByUserId,
            @RequestParam(required = false) String assignedReviewerId,
            @RequestParam(required = false) Boolean archived,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @AuthenticationPrincipal UserPrincipal principal) {
        RequestSearchDto filter = new RequestSearchDto(
                status, priority, category, createdByUserId, assignedReviewerId,
                archived, search, page, size, sortBy, sortDir);
        return ApiResponse.success("Requests fetched", requestService.search(filter, principal));
    }

    @GetMapping("/by-user/{userId}")
    @Operation(summary = "List non-deleted requests created by a given user")
    public ApiResponse<PageResponseDto<RequestResponseDto>> byUser(
            @PathVariable String userId,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("User requests fetched",
                requestService.byUser(userId, principal, page, size, sortBy, sortDir));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single approval request by ID")
    public ApiResponse<RequestResponseDto> get(@PathVariable String id,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request fetched", requestService.getDto(id, principal));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a DRAFT request (creator only)")
    public ApiResponse<RequestResponseDto> update(@PathVariable String id,
                                                  @Valid @RequestBody UpdateRequestDto dto,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request updated", requestService.update(id, dto, principal));
    }

    @PatchMapping("/{id}/submit")
    @Operation(summary = "Submit a DRAFT request to PENDING with a 3-day SLA (creator only)")
    public ApiResponse<RequestResponseDto> submit(@PathVariable String id,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request submitted", requestService.submit(id, principal));
    }

    @PatchMapping("/{id}/assign")
    @Operation(summary = "Assign an active REVIEWER to a request (ADMIN only)")
    public ApiResponse<RequestResponseDto> assign(@PathVariable String id,
                                                  @Valid @RequestBody AssignReviewerDto dto,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Reviewer assigned", requestService.assign(id, dto.reviewerId(), principal));
    }

    @PatchMapping("/{id}/approve")
    @Operation(summary = "Approve a PENDING or ESCALATED request (assigned REVIEWER or ADMIN)")
    public ApiResponse<RequestResponseDto> approve(@PathVariable String id,
                                                   @Valid @RequestBody(required = false) RequestDecisionDto dto,
                                                   @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request approved", requestService.decide(id, dto, principal, true));
    }

    @PatchMapping("/{id}/reject")
    @Operation(summary = "Reject a PENDING or ESCALATED request (assigned REVIEWER or ADMIN)")
    public ApiResponse<RequestResponseDto> reject(@PathVariable String id,
                                                  @Valid @RequestBody(required = false) RequestDecisionDto dto,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request rejected", requestService.decide(id, dto, principal, false));
    }

    @PatchMapping("/{id}/escalate")
    @Operation(summary = "Escalate an overdue PENDING request (REVIEWER or ADMIN)")
    public ApiResponse<RequestResponseDto> escalate(@PathVariable String id,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request escalated", requestService.escalate(id, principal));
    }

    @PatchMapping("/{id}/close")
    @Operation(summary = "Close an APPROVED or REJECTED request (ADMIN only)")
    public ApiResponse<RequestResponseDto> close(@PathVariable String id,
                                                 @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request closed", requestService.close(id, principal));
    }

    @PatchMapping("/{id}/archive")
    @Operation(summary = "Archive a CLOSED request (ADMIN only)")
    public ApiResponse<RequestResponseDto> archive(@PathVariable String id,
                                                   @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request archived", requestService.archive(id, principal));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft-delete a DRAFT request (creator or ADMIN)")
    public ApiResponse<String> delete(@PathVariable String id,
                                      @AuthenticationPrincipal UserPrincipal principal) {
        requestService.softDelete(id, principal);
        return ApiResponse.success("Request soft-deleted", id);
    }
}
