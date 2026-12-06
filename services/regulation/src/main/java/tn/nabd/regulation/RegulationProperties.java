package tn.nabd.regulation;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Adresses des services appelés, délais et paramètres de reprise (voir application.yml). */
@ConfigurationProperties(prefix = "regulation")
public record RegulationProperties(
        String registreUrl,
        String portalUrl,
        String dashboardUrl,
        String triageUrl,
        String telemetryTarget,
        String defaultActe,
        String triggerSeverity,
        int timeoutMs,
        int attempts,
        long waitMs,
        long deferredDelaySeconds,
        int deferredMaxAttempts,
        String registreUser,
        String registrePassword) {}
