package com.daya.payments.repository;

import com.daya.payments.document.RefundRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RefundRecordRepository extends MongoRepository<RefundRecord, String> {

    Optional<RefundRecord> findByBookingId(String bookingId);

    List<RefundRecord> findByBookingIdIn(List<String> bookingIds);

    List<RefundRecord> findByRefundStatus(RefundRecord.RefundStatus status);

    Page<RefundRecord> findByRefundStatus(
            RefundRecord.RefundStatus status,
            Pageable pageable
    );

}
