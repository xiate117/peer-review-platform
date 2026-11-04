package com.example.peerreview.service;

import com.example.peerreview.domain.AuditLog;
import com.example.peerreview.domain.BusinessEvent;
import com.example.peerreview.repository.AuditLogRepository;
import com.example.peerreview.repository.BusinessEventRepository;
import com.example.peerreview.security.CurrentUser;
import com.example.peerreview.security.UserPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

@Service
public class AuditService {

    private final AuditLogRepository auditRepository;
    private final BusinessEventRepository eventRepository;
    private final ObjectMapper objectMapper;

    public AuditService(
            AuditLogRepository auditRepository,
            BusinessEventRepository eventRepository,
            ObjectMapper objectMapper
    ) {
        this.auditRepository = auditRepository;
        this.eventRepository = eventRepository;
        this.objectMapper = objectMapper;
    }

    public void record(String action, String objectType, Long objectId, String result) {
        recordAs(action, objectType, objectId, result, CurrentUser.require());
    }

    public void recordAs(String action, String objectType, Long objectId, String result, UserPrincipal actor) {
        String traceId = traceId();
        saveAudit(action, objectType, objectId, result, actor, traceId);

        BusinessEvent event = new BusinessEvent();
        event.setEventType(action);
        event.setActorId(actor == null ? null : actor.id());
        event.setActorRole(actor == null ? null : actor.role().name());
        event.setObjectType(objectType);
        event.setObjectId(objectId);
        event.setResult(result);
        event.setTraceId(traceId);
        event.setProperties("{}");
        eventRepository.save(event);
    }

    public void recordWithProperties(
            String action,
            String objectType,
            Long objectId,
            String result,
            Map<String, Object> properties
    ) {
        UserPrincipal actor = CurrentUser.require();
        String traceId = traceId();
        saveAudit(action, objectType, objectId, result, actor, traceId);
        BusinessEvent event = new BusinessEvent();
        event.setEventType(action);
        event.setActorId(actor.id());
        event.setActorRole(actor.role().name());
        event.setObjectType(objectType);
        event.setObjectId(objectId);
        event.setResult(result);
        event.setTraceId(traceId);
        try {
            event.setProperties(objectMapper.writeValueAsString(properties));
        } catch (JsonProcessingException ex) {
            event.setProperties("{}");
        }
        eventRepository.save(event);
    }

    private void saveAudit(
            String action,
            String objectType,
            Long objectId,
            String result,
            UserPrincipal actor,
            String traceId
    ) {
        AuditLog log = new AuditLog();
        log.setActorId(actor == null ? null : actor.id());
        log.setActorRole(actor == null ? null : actor.role().name());
        log.setAction(action);
        log.setObjectType(objectType);
        log.setObjectId(objectId);
        log.setResult(result);
        log.setIp(clientIp());
        log.setTraceId(traceId);
        auditRepository.save(log);
    }

    private String traceId() {
        String traceId = MDC.get("traceId");
        return traceId == null ? "unbound" : traceId;
    }

    private String clientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            return forwarded == null ? request.getRemoteAddr() : forwarded.split(",")[0].trim();
        }
        return null;
    }
}
