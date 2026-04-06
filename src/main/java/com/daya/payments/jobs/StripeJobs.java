package com.daya.payments.jobs;

import com.daya.payments.document.RefundRecord;
import com.daya.payments.repository.RefundRecordRepository;
import com.daya.payments.service.StripeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class StripeJobs {

    private final RefundRecordRepository refundRecordRepository;
    private final StripeService stripeService;

    @Scheduled(fixedDelay = 3600000) // every 1 hour
    public void retryFailedRefunds() {

        List<RefundRecord> failedRefunds =
                refundRecordRepository.findByRefundStatus(RefundRecord.RefundStatus.FAILED);

        for (RefundRecord record : failedRefunds) {

            try {
                stripeService.refundAdvancePayment(
                        record.getPaymentIntentId(),
                        record.getRefundAmount(),
                        "Retry refund"
                );

            } catch (Exception ex) {
                log.error("Refund retry failed for refundId={}", record.getRefundId(), ex);
            }
        }
    }
}
