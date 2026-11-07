package com.quickhelp.service;

import com.quickhelp.entity.ActivityLog;
import com.quickhelp.entity.User;
import com.quickhelp.repository.ActivityLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;

    public ActivityLogService(ActivityLogRepository activityLogRepository) {
        this.activityLogRepository = activityLogRepository;
    }

    @Transactional
    public void log(User actor, String action, String entityType, Long entityId, String details) {
        ActivityLog log = new ActivityLog();
        if (actor != null) {
            log.setActorEmail(actor.getEmail());
            log.setActorRole(actor.getRole().name());
        } else {
            log.setActorEmail("SYSTEM");
            log.setActorRole("SYSTEM");
        }
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details);
        activityLogRepository.save(log);
    }

    @Transactional(readOnly = true)
    public List<ActivityLog> getRecentLogs() {
        return activityLogRepository.findTop100ByOrderByCreatedAtDesc();
    }
}
