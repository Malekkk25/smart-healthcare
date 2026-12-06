package tn.nabd.regulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import tn.nabd.regulation.Model.Step;
import tn.nabd.regulation.Model.Intervention;
import tn.nabd.regulation.Raccords.DispatchOutcome;
import tn.nabd.regulation.Raccords.DossierPort;
import tn.nabd.regulation.Raccords.DroitsOutcome;
import tn.nabd.regulation.Raccords.RegistrePort;
import tn.nabd.regulation.Raccords.NoResourceException;
import tn.nabd.regulation.Raccords.PortalPort;
import tn.nabd.regulation.Raccords.ServiceUnavailableException;
import tn.nabd.regulation.Raccords.TriagePort;

/**
 * Le workflow d'urgence avec des services simulés (pannes injectées) et une base H2 :
 * nominal, idempotence, mode dégradé SOAP, replis REST et GraphQL, rejeu différé, disjoncteur, compensation.
 */
class ProtocoleUrgenceTest {

    // ------------------------------------------------------------------ doublures des services appelés

    static class FakeRegistre implements RegistrePort {
        Supplier<DroitsOutcome> behaviour = () -> new DroitsOutcome(true, 80, "ok", null, null);
        final AtomicInteger calls = new AtomicInteger();

        @Override
        public DroitsOutcome verifierDroits(String patientId, String acte, String cid) {
            calls.incrementAndGet();
            return behaviour.get();
        }

        @Override
        public int compterActes(String patientId, String cid) {
            return 3;
        }
    }

    static class FakePortal implements PortalPort {
        Supplier<DispatchOutcome> dispatchBehaviour = () -> new DispatchOutcome("DSP-1", "AMB-03", 7, null);
        Supplier<String> bookingBehaviour = () -> "APT-9";
        final AtomicInteger dispatchCalls = new AtomicInteger();
        final List<String> cancelled = new ArrayList<>();

        @Override
        public DispatchOutcome dispatch(String alertId, String patientId, String severity, double lat, double lon, String cid) {
            dispatchCalls.incrementAndGet();
            return dispatchBehaviour.get();
        }

        @Override
        public String bookEmergencyAppointment(String patientId, String alertId, String cid) {
            return bookingBehaviour.get();
        }

        @Override
        public void cancelAppointment(String appointmentId, String cid) {
            cancelled.add(appointmentId);
        }
    }

    static class FakeDossier implements DossierPort {
        Supplier<Map<String, Object>> behaviour = () -> Map.of("id", "PAT-000004", "nom", "Bouzid", "prenom", "Sarra",
                "service", "cardiologie", "pathologie", "Arythmie");

        @Override
        public Map<String, Object> fetch(String patientId, String cid) {
            return behaviour.get();
        }
    }

    static class FakeTriage implements TriagePort {
        Supplier<Map<String, Object>> behaviour = () -> Map.of("riskScore", 92, "riskLevel", "CRITIQUE",
                "summary", "Résumé IA", "source", "regles");

        @Override
        public Map<String, Object> triage(Map<String, Object> payload, String cid) {
            return behaviour.get();
        }
    }

    private static ServiceUnavailableException panne() {
        return new ServiceUnavailableException("panne simulée", null);
    }

    // ------------------------------------------------------------------ mise en place

    private HistoriqueInterventions repo;
    private FakeRegistre registre;
    private FakePortal portal;
    private FakeDossier dossier;
    private FakeTriage triage;
    private ProtocoleUrgence engine;

    @BeforeEach
    void init() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:wf" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        new JdbcTemplate(ds).execute("CREATE DOMAIN IF NOT EXISTS TIMESTAMPTZ AS TIMESTAMP WITH TIME ZONE");
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(ds);
        repo = new HistoriqueInterventions(new JdbcTemplate(ds), new ObjectMapper());
        registre = new FakeRegistre();
        portal = new FakePortal();
        dossier = new FakeDossier();
        triage = new FakeTriage();
        engine = new ProtocoleUrgence(repo, new Annonceur(), registre, portal, dossier, triage,
                new ProtocoleUrgence.Settings("C", 3, 1, 0, 5), Runnable::run, new SimpleMeterRegistry());
    }

    private Intervention demarrer(String alertId) {
        return engine.start(alertId, "PAT-000004", "CRITIQUE", 9, "NEWS2 = 9").workflow();
    }

    private Intervention recharger(Intervention w) {
        return repo.get(w.id()).orElseThrow();
    }

    private static Step etape(Intervention w, String name) {
        return w.steps().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ scénarios

    @Test
    void deroulementNominalEnQuatreEtapes() {
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("COMPLETED", w.status());
        assertEquals(List.of("DETECTION", "AFFILIATION", "MOBILISATION", "BILAN_MEDECIN"), w.steps().stream().map(Step::name).toList());
        w.steps().forEach(s -> assertEquals("SUCCEEDED", s.status(), s.name()));
        assertTrue(etape(w, "AFFILIATION").detail().contains("droits ouverts, remboursement 80 %"));
        assertEquals("AMB-03, ETA 7 min", etape(w, "MOBILISATION").detail());
        assertEquals("AMB-03", w.ambulanceId());
        assertEquals(7, w.etaMinutes());
        assertNotNull(w.endedAt());
        assertNotNull(w.correlationId());
        @SuppressWarnings("unchecked")
        Map<String, Object> t = (Map<String, Object>) w.dossier().get("triage");
        assertEquals("Résumé IA", t.get("summary"));
    }

    @Test
    void uneAlerteDejaOuverteNeRelancePasLeWorkflow() {
        Intervention premier = demarrer("alert-1");
        var second = engine.start("alert-1", "PAT-000004", "CRITIQUE", 9, "NEWS2 = 9");
        assertFalse(second.created());
        assertEquals(premier.id(), second.workflow().id());
        assertEquals(1, portal.dispatchCalls.get(), "un seul envoi d'ambulance");
        assertEquals(1, repo.list(null, null, 50).size());
    }

    @Test
    void soapEnPanneActiveLeModeDegradeEtLesSecoursPartent() {
        registre.behaviour = () -> { throw panne(); };
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("DEGRADED", w.status());
        assertEquals("DEGRADED", etape(w, "AFFILIATION").status());
        assertEquals(3, etape(w, "AFFILIATION").attempts());
        assertEquals("SOAP indisponible : vérification différée", etape(w, "AFFILIATION").detail());
        assertEquals("SUCCEEDED", etape(w, "MOBILISATION").status(), "l'assurance ne bloque jamais les secours");
        assertEquals("SUCCEEDED", etape(w, "BILAN_MEDECIN").status());
        assertEquals(1, repo.pendingCount(w.id()));
    }

    @Test
    void lesDroitsSontVerifiesApresCoupQuandLeSoapRevient() {
        registre.behaviour = () -> { throw panne(); };
        Intervention w = demarrer("alert-1");
        registre.behaviour = () -> new DroitsOutcome(true, 50, "ok", null, null);
        engine.processDue();
        w = recharger(w);
        assertEquals("SUCCEEDED", etape(w, "AFFILIATION").status());
        assertTrue(etape(w, "AFFILIATION").detail().startsWith("vérifié après coup"));
        assertEquals("COMPLETED", w.status());
        assertEquals(0, repo.pendingCount(w.id()));
    }

    @Test
    void unFaultSoapDeDroitsExpiresEstUnResultatPasUnePanne() {
        registre.behaviour = () -> new DroitsOutcome(false, null, null, "AffiliationExpireeFault", "Les droits CNAM du patient ont expiré");
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("SUCCEEDED", etape(w, "AFFILIATION").status());
        assertEquals("droits CNAM expirés : facturation à régulariser", etape(w, "AFFILIATION").detail());
        assertEquals(1, registre.calls.get(), "pas de nouvel essai pour un résultat métier");
        assertEquals("AMB-03", w.ambulanceId(), "les secours partent malgré les droits expirés");
        assertEquals("COMPLETED", w.status());
        assertEquals(0, repo.pendingCount(w.id()));
    }

    @Test
    void unePanneRestPassagereEstAbsorbeeParLesEssais() {
        AtomicInteger n = new AtomicInteger();
        portal.dispatchBehaviour = () -> {
            if (n.incrementAndGet() < 3) throw panne();
            return new DispatchOutcome("DSP-1", "AMB-01", 4, null);
        };
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("SUCCEEDED", etape(w, "MOBILISATION").status());
        assertEquals(3, etape(w, "MOBILISATION").attempts());
        assertEquals(3, portal.dispatchCalls.get());
        assertNull(w.adminAlert());
    }

    @Test
    void apresTroisEssaisRestBasculeSurUnCreneauDUrgenceEtAlerteLAdmin() {
        portal.dispatchBehaviour = () -> { throw panne(); };
        Intervention w = recharger(demarrer("alert-1"));
        Step s = etape(w, "MOBILISATION");
        assertEquals("DEGRADED", s.status());
        assertEquals(3, s.attempts());
        assertTrue(s.detail().contains("créneau d'urgence APT-9"), s.detail());
        assertEquals("APT-9", w.appointmentId());
        assertNotNull(w.adminAlert());
        assertTrue(w.adminAlert().contains("APT-9"));
        assertEquals("DEGRADED", w.status());
    }

    @Test
    void sansRestNiCreneauLIntervention_EchoueAvecAlerteAdmin() {
        portal.dispatchBehaviour = () -> { throw panne(); };
        portal.bookingBehaviour = () -> { throw panne(); };
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("FAILED", etape(w, "MOBILISATION").status());
        assertEquals("FAILED", w.status());
        assertTrue(w.adminAlert().contains("intervention manuelle"));
        assertEquals("SUCCEEDED", etape(w, "BILAN_MEDECIN").status(), "la fiche est quand même produite");
        @SuppressWarnings("unchecked")
        Map<String, Object> t = (Map<String, Object>) w.dossier().get("triage");
        assertNotNull(t);
    }

    @Test
    void sansAmbulanceLeRestPropose_UnCreneauEtLAdminEstPrevenu() {
        portal.dispatchBehaviour = () -> new DispatchOutcome("DSP-2", null, null, "APT-77");
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("DEGRADED", etape(w, "MOBILISATION").status());
        assertEquals("APT-77", w.appointmentId());
        assertTrue(w.adminAlert().contains("APT-77"));
    }

    @Test
    void plusAucuneRessourceEstUnEchecSansNouvelEssai() {
        portal.dispatchBehaviour = () -> { throw new NoResourceException("aucune ressource"); };
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("FAILED", etape(w, "MOBILISATION").status());
        assertEquals(1, portal.dispatchCalls.get(), "inutile de réessayer");
        assertNotNull(w.adminAlert());
    }

    @Test
    void graphqlEnPanneMetLaFicheEnFileEtLaRejoue() {
        dossier.behaviour = () -> { throw panne(); };
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("DEGRADED", etape(w, "BILAN_MEDECIN").status());
        assertEquals("GraphQL indisponible : fiche mise en file", etape(w, "BILAN_MEDECIN").detail());
        assertNull(w.dossier());
        assertEquals("DEGRADED", w.status());

        dossier.behaviour = () -> Map.of("id", "PAT-000004", "nom", "Bouzid", "prenom", "Sarra");
        engine.processDue();
        w = recharger(w);
        assertEquals("SUCCEEDED", etape(w, "BILAN_MEDECIN").status());
        assertTrue(etape(w, "BILAN_MEDECIN").detail().startsWith("fiche rejouée"));
        assertNotNull(w.dossier());
        assertEquals("COMPLETED", w.status());
    }

    @Test
    void sansServiceIaLaFicheUtiliseLeResumeLocal() {
        triage.behaviour = () -> { throw panne(); };
        Intervention w = recharger(demarrer("alert-1"));
        assertEquals("SUCCEEDED", etape(w, "BILAN_MEDECIN").status());
        @SuppressWarnings("unchecked")
        Map<String, Object> t = (Map<String, Object>) w.dossier().get("triage");
        assertEquals("template-orchestrateur", t.get("source"));
        String resume = (String) t.get("summary");
        assertTrue(resume.contains("Sarra Bouzid") && resume.contains("AMB-03") && resume.contains("NEWS2 9"), resume);
    }

    @Test
    void leDisjoncteurSOuvreEtEvitedAppelerUnServiceMort() {
        registre.behaviour = () -> { throw panne(); };
        demarrer("alert-1"); // 3 appels en échec
        demarrer("alert-2"); // 4e appel en échec : le disjoncteur s'ouvre, les suivants sont refusés sans appel
        assertEquals(4, registre.calls.get());
        Intervention second = recharger(repo.findByAlertId("alert-2").orElseThrow());
        assertEquals("DEGRADED", etape(second, "AFFILIATION").status());
        assertEquals("SUCCEEDED", etape(second, "MOBILISATION").status());
    }

    @Test
    void lAnnulationCompenseLeRendezVousDUrgence() {
        portal.dispatchBehaviour = () -> { throw panne(); };
        Intervention w = demarrer("alert-1");
        registre.behaviour = () -> { throw panne(); };
        Intervention annule = engine.cancel(w.id());
        assertEquals(List.of("APT-9"), portal.cancelled);
        assertEquals("FAILED", annule.status());
        assertTrue(annule.adminAlert().contains("rendez-vous d'urgence APT-9 annulé"));
        assertEquals(0, repo.pendingCount(w.id()), "les tâches différées sont abandonnées");
    }

    @Test
    void lAnnulationIndiqueQueLAmbulanceNePeutPasEtreRappelee() {
        Intervention w = demarrer("alert-1");
        Intervention annule = engine.cancel(w.id());
        assertTrue(annule.adminAlert().contains("non rappelable"));
        assertTrue(portal.cancelled.isEmpty());
    }

    @Test
    void lesEvenementsSuiventLOrdreDesEtapes() {
        Intervention w = demarrer("alert-1");
        List<Map<String, Object>> journal = repo.journal(w.id());
        List<String> ordre = journal.stream().filter(l -> "SUCCEEDED".equals(l.get("status")))
                .map(l -> (String) l.get("step")).toList();
        assertEquals(List.of("DETECTION", "AFFILIATION", "MOBILISATION", "BILAN_MEDECIN"), ordre);
    }

    @Test
    void leStatutGlobalDecouleDesEtapes() {
        assertEquals("COMPLETED", Model.computeStatus(List.of(new Step("A", "SUCCEEDED", 1, null))));
        assertEquals("DEGRADED", Model.computeStatus(List.of(new Step("A", "SUCCEEDED", 1, null), new Step("B", "DEGRADED", 3, null))));
        assertEquals("FAILED", Model.computeStatus(List.of(new Step("A", "DEGRADED", 1, null), new Step("B", "FAILED", 3, null))));
        assertEquals("RUNNING", Model.computeStatus(List.of(new Step("A", "SUCCEEDED", 1, null), new Step("B", "PENDING", 0, null))));
    }

    @Test
    void leDomicileSimuleEstStableEtDansLeGrandTunis() {
        double[] a = HomeLocation.of("PAT-000004");
        assertEquals(a[0], HomeLocation.of("PAT-000004")[0]);
        assertTrue(a[0] > 36.7 && a[0] < 36.9 && a[1] > 10.1 && a[1] < 10.3);
        assertTrue(a[0] != HomeLocation.of("PAT-000005")[0] || a[1] != HomeLocation.of("PAT-000005")[1]);
    }
}
