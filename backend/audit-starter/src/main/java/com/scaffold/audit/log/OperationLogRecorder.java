package com.scaffold.audit.log;

import com.scaffold.audit.entity.OperationLogRecord;
import com.scaffold.audit.mapper.OperationLogMapper;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/**
 * 操作日志落库。异步执行，写入失败只告警不抛出：
 * 审计失败不应反过来让已经成功的业务操作表现为失败。
 */
@Slf4j
public class OperationLogRecorder {

    private final OperationLogMapper operationLogMapper;
    private final Executor auditLogExecutor;

    public OperationLogRecorder(OperationLogMapper operationLogMapper, Executor auditLogExecutor) {
        this.operationLogMapper = operationLogMapper;
        this.auditLogExecutor = auditLogExecutor;
    }

    public void record(OperationLogRecord record) {
        try {
            auditLogExecutor.execute(() -> persist(record));
        } catch (RejectedExecutionException e) {
            log.warn("操作日志未能提交：action={}", record.getAction(), e);
        }
    }

    private void persist(OperationLogRecord record) {
        try {
            record.setCreateTime(LocalDateTime.now());
            operationLogMapper.insert(record);
        } catch (RuntimeException e) {
            log.error("操作日志写入失败：module={}, action={}, uri={}, cause={}",
                    record.getModule(), record.getAction(), record.getUri(), e.getMessage());
        }
    }
}
