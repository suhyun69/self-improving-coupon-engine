package com.example.api.common.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.TransactionExecution;
import org.springframework.transaction.TransactionExecutionListener;

/**
 * 트랜잭션 시작·커밋·롤백만 기록한다. Spring Boot 가 트랜잭션 매니저에 자동으로 붙인다.
 *
 * <p>{@code JpaTransactionManager} 의 DEBUG 로그는 도메인 서비스 호출마다 "참여" 로그를 두 줄씩 남겨
 * 흐름이 묻힌다. 경계(유스케이스)에서 일어나는 일만 남긴다.
 */
public class TransactionCallTraceListener implements TransactionExecutionListener {

    private static final Logger log = LoggerFactory.getLogger("call-trace.tx");

    @Override
    public void afterBegin(TransactionExecution transaction, Throwable beginFailure) {
        if (beginFailure != null) {
            log.info("  ✕ [tx] begin failed {} error={}", name(transaction), beginFailure.getClass().getSimpleName());
        } else {
            log.info("  ┌ [tx] begin {}{}", name(transaction), transaction.isReadOnly() ? " (readOnly)" : "");
        }
    }

    @Override
    public void afterCommit(TransactionExecution transaction, Throwable commitFailure) {
        if (commitFailure != null) {
            log.info("  └ [tx] commit failed {} error={}: {}", name(transaction),
                    commitFailure.getClass().getSimpleName(), commitFailure.getMessage());
        } else {
            log.info("  └ [tx] commit {}", name(transaction));
        }
    }

    @Override
    public void afterRollback(TransactionExecution transaction, Throwable rollbackFailure) {
        log.info("  └ [tx] rollback {}{}", name(transaction),
                rollbackFailure == null ? "" : " failed=" + rollbackFailure.getClass().getSimpleName());
    }

    /** com.example.api.usecase.order.impl.PlaceOrderUseCaseImpl.place → PlaceOrderUseCaseImpl.place */
    private static String name(TransactionExecution transaction) {
        String name = transaction.getTransactionName();
        if (name == null || name.isEmpty()) {
            return "(unnamed)";
        }
        int methodDot = name.lastIndexOf('.');
        int classDot = methodDot > 0 ? name.lastIndexOf('.', methodDot - 1) : -1;
        return classDot >= 0 ? name.substring(classDot + 1) : name;
    }
}
