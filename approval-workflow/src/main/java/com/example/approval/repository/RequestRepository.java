package com.example.approval.repository;

import com.example.approval.model.ApprovalRequest;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RequestRepository extends MongoRepository<ApprovalRequest, String> {

    Optional<ApprovalRequest> findByRequestNo(String requestNo);

    boolean existsByRequestNo(String requestNo);

    List<ApprovalRequest> findByDeletedFalseOrderByCreatedAtDesc();

    List<ApprovalRequest> findByCreatedByUserIdAndDeletedFalseOrderByCreatedAtDesc(String userId);
}
