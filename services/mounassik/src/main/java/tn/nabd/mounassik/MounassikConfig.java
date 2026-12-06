package tn.nabd.mounassik;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import tn.nabd.mounassik.Liaisons.DossierPort;
import tn.nabd.mounassik.Liaisons.DiwanPort;
import tn.nabd.mounassik.Liaisons.PortalPort;
import tn.nabd.mounassik.Liaisons.TriagePort;

@Configuration
public class MounassikConfig {

    /** Les interventions s'exécutent en parallèle, chacune dans son propre thread. */
    @Bean(destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor workflowExecutor() {
        ThreadPoolTaskExecutor e = new ThreadPoolTaskExecutor();
        e.setCorePoolSize(8);
        e.setMaxPoolSize(16);
        e.setQueueCapacity(200);
        e.setThreadNamePrefix("workflow-");
        return e;
    }

    @Bean
    public ChaineDeSecours workflowEngine(JournalDesInterventions repo, Diffuseur hub, DiwanPort diwan, PortalPort portal,
                                         DossierPort dossier, TriagePort triage, MounassikProperties p,
                                         Executor workflowExecutor, MeterRegistry metrics) {
        var settings = new ChaineDeSecours.Settings(p.defaultActe(), p.attempts(), p.waitMs(),
                p.deferredDelaySeconds(), p.deferredMaxAttempts());
        return new ChaineDeSecours(repo, hub, diwan, portal, dossier, triage, settings, workflowExecutor, metrics);
    }
}
