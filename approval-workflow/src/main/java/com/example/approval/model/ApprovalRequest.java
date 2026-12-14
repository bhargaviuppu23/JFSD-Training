package com.example.approval.model;

import com.example.approval.model.enums.ActorRole;
import com.example.approval.model.enums.DecisionOutcome;
import com.example.approval.model.enums.HistoryAction;
import com.example.approval.model.enums.RequestCategory;
import com.example.approval.model.enums.RequestPriority;
import com.example.approval.model.enums.RequestStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Maps to the "requests" root collection.
 * Nested static classes represent embedded sub-documents stored inside each request document.
 */
@Data
@NoArgsConstructor
@Document(collection = "requests")
@CompoundIndexes({
    @CompoundIndex(name = "idx_deleted_status", def = "{'deleted': 1, 'status': 1}"),
    @CompoundIndex(name = "idx_deleted_creator", def = "{'deleted': 1, 'createdBy.userId': 1}"),
    @CompoundIndex(name = "idx_deleted_reviewer", def = "{'deleted': 1, 'assignedReviewer.userId': 1}")
})
public class ApprovalRequest {

    @Id
    private String id;

    @Indexed(unique = true)
    private String requestNo;

    private String title;
    private String description;
    private RequestCategory category;
    private RequestPriority priority;

    @Indexed
    private RequestStatus status;

    private UserSnapshot createdBy;
    private UserSnapshot assignedReviewer;
    private Instant submittedAt;
    private SlaInfo sla;
    private Instant escalatedAt;
    private Decision decision;
    private Instant closedAt;

    private Boolean archived = false;
    private Instant archivedAt;

    @Indexed
    private Boolean deleted = false;
    private Instant deletedAt;

    private List<HistoryEntry> history = new ArrayList<>();

    private Instant createdAt;
    private Instant updatedAt;
    private Long version = 0L;

    /** Embedded creator or reviewer snapshot storing an ObjectId reference and name. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserSnapshot {
        @Field(targetType = FieldType.OBJECT_ID)
        private String userId;
        private String name;
    }

    /** Embedded SLA tracking metadata. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SlaInfo {
        private Instant dueAt;
        private Boolean breached = false;
        private Instant breachedAt;
    }

    /** Embedded approval or rejection decision. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Decision {
        private DecisionOutcome outcome;
        private DecisionActor by;
        private String reason;
        private Instant at;
    }

    /** Embedded actor snapshot inside decisions and history entries. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DecisionActor {
        @Field(targetType = FieldType.OBJECT_ID)
        private String userId;
        private String name;
        private ActorRole role;
    }

    /** Embedded workflow audit entry. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HistoryEntry {
        private HistoryAction action;
        private RequestStatus fromStatus;
        private RequestStatus toStatus;
        private DecisionActor performedBy;
        private String remarks;
        private Instant at;
    }
}
