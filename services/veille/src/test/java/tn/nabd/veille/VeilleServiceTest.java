package tn.nabd.veille;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.google.protobuf.Timestamp;
import io.grpc.stub.ServerCallStreamObserver;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import tn.nabd.veille.grpc.Signal;
import tn.nabd.veille.grpc.EtatSignal;
import tn.nabd.veille.grpc.Conscience;
import tn.nabd.veille.grpc.Gravite;
import tn.nabd.veille.grpc.DemandeSurveillance;
import tn.nabd.veille.grpc.Releve;

/** Chaîne complète (validation, NEWS2, stockage, dédoublonnage, diffusion) sur une base H2 en mémoire. */
class VeilleServiceTest {

    private VeilleRepository repo;
    private VeilleService service;
    private SignalBus bus;
    private ServerCallStreamObserver<Signal> abonne;
    private long t;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void init() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:tel" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        new JdbcTemplate(ds).execute("CREATE DOMAIN IF NOT EXISTS TIMESTAMPTZ AS TIMESTAMP WITH TIME ZONE");
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(ds);
        repo = new VeilleRepository(new JdbcTemplate(ds));
        bus = new SignalBus();
        service = new VeilleService(repo, bus, new SimpleMeterRegistry());
        abonne = mock(ServerCallStreamObserver.class);
        bus.subscribe(DemandeSurveillance.getDefaultInstance(), abonne);
        t = Instant.now().getEpochSecond() - 1000;
    }

    private Releve.Builder mesure(String patient) {
        t += 1;
        return Releve.newBuilder().setPatientId(patient)
                .setMeasuredAt(Timestamp.newBuilder().setSeconds(t))
                .setHeartRate(70).setRespRate(16).setSpo2(98).setSystolicBp(120).setDiastolicBp(80)
                .setTemperature(36.8).setConsciousness(Conscience.ALERT);
    }

    private Releve.Builder critique(String patient) {
        return mesure(patient).setHeartRate(148).setRespRate(27).setSpo2(90);
    }

    @Test
    void desMesuresNormalesNeDeclenchentAucuneAlerte() {
        for (int i = 0; i < 5; i++) service.process(mesure("PAT-000004").build());
        verify(abonne, never()).onNext(any());
        assertTrue(repo.list("PAT-000004", EtatSignal.STATUS_UNSPECIFIED, 10).isEmpty());
        assertEquals(5, repo.list("PAT-000004", 100).size());
    }

    @Test
    void uneMesureCritiqueCreeUneAlerteDiffusee() {
        service.process(critique("PAT-000004").build());
        ArgumentCaptor<Signal> c = ArgumentCaptor.forClass(Signal.class);
        verify(abonne, times(1)).onNext(c.capture());
        Signal a = c.getValue();
        assertEquals(Gravite.CRITIQUE, a.getSeverity());
        assertEquals("PAT-000004", a.getPatientId());
        assertEquals(9, a.getNews2Score());
        assertEquals(EtatSignal.OPEN, a.getStatus());
        assertTrue(a.getAlertId().matches("[0-9a-f-]{36}"));
        assertEquals(148, a.getVitals().getHeartRate());
    }

    @Test
    void deuxMesuresCritiquesConsecutivesNeFontQuUneAlerte() {
        service.process(critique("PAT-000004").build());
        service.process(critique("PAT-000004").build());
        verify(abonne, times(1)).onNext(any());
        assertEquals(1, repo.list("PAT-000004", EtatSignal.OPEN, 10).size());
    }

    @Test
    void uneAggravationCreeUneNouvelleAlerteEtFermeLAncienne() {
        // ELEVEE : FR 22 (2) + pouls 115 (2) + SpO2 94 (1) = 5
        service.process(mesure("PAT-000004").setRespRate(22).setHeartRate(115).setSpo2(94).build());
        service.process(critique("PAT-000004").build()); // CRITIQUE
        verify(abonne, times(2)).onNext(any());
        var ouvertes = repo.list("PAT-000004", EtatSignal.OPEN, 10);
        assertEquals(1, ouvertes.size());
        assertEquals(Gravite.CRITIQUE, ouvertes.get(0).getSeverity());
        assertEquals(1, repo.list("PAT-000004", EtatSignal.CLOSED, 10).size());
    }

    @Test
    void unPatientStabiliseVoitSonAlerteFermee() {
        service.process(critique("PAT-000004").build());
        assertEquals(1, repo.list("PAT-000004", EtatSignal.OPEN, 10).size());
        for (int i = 0; i < VeilleService.CALM_SAMPLES_TO_CLOSE; i++) service.process(mesure("PAT-000004").build());
        assertTrue(repo.list("PAT-000004", EtatSignal.OPEN, 10).isEmpty());
        assertEquals(1, repo.list("PAT-000004", EtatSignal.CLOSED, 10).size());
    }

    @Test
    void lesPatientsSontIndependants() {
        service.process(critique("PAT-000004").build());
        service.process(mesure("PAT-000002").build());
        assertEquals(1, repo.list("", EtatSignal.OPEN, 10).size());
        assertEquals(1, repo.latest("PAT-000002").map(v -> 1).orElse(0));
    }

    @Test
    void ladegradationProgressiveEstDetectee() {
        for (int i = 0; i < 4; i++) service.process(mesure("PAT-000012").build());
        service.process(mesure("PAT-000012").setRespRate(22).setTemperature(38.5).build()); // total 3
        var alertes = repo.list("PAT-000012", EtatSignal.OPEN, 10);
        assertEquals(1, alertes.size());
        assertEquals(Gravite.MOYENNE, alertes.get(0).getSeverity());
        assertTrue(alertes.get(0).getTrendWorsening());
    }

    @Test
    void lAbonnementFiltreParGraviteMinimale() {
        @SuppressWarnings("unchecked")
        ServerCallStreamObserver<Signal> exigeant = mock(ServerCallStreamObserver.class);
        bus.subscribe(DemandeSurveillance.newBuilder().setMinSeverity(Gravite.CRITIQUE).build(), exigeant);
        service.process(mesure("PAT-000004").setRespRate(22).setHeartRate(115).setSpo2(94).build()); // ELEVEE
        verify(exigeant, never()).onNext(any());
        service.process(critique("PAT-000004").build());
        verify(exigeant, times(1)).onNext(any());
    }

    @Test
    void lAbonnementFiltreParPatient() {
        @SuppressWarnings("unchecked")
        ServerCallStreamObserver<Signal> cible = mock(ServerCallStreamObserver.class);
        bus.subscribe(DemandeSurveillance.newBuilder().addPatientIds("PAT-000099").build(), cible);
        service.process(critique("PAT-000004").build());
        verify(cible, never()).onNext(any());
    }

    @Test
    void desMesuresInvalidesSontRefusees() {
        assertThrows(IllegalArgumentException.class, () -> service.process(mesure("oups").build()));
        assertThrows(IllegalArgumentException.class, () -> service.process(mesure("PAT-000004").setSpo2(140).build()));
        assertThrows(IllegalArgumentException.class, () -> service.process(mesure("PAT-000004").setTemperature(10).build()));
        assertTrue(repo.list("PAT-000004", 10).isEmpty());
    }

    @Test
    void lesDernieresConstantesSontLuesDuPlusRecent() {
        service.process(mesure("PAT-000004").setHeartRate(60).build());
        service.process(mesure("PAT-000004").setHeartRate(61).build());
        service.process(mesure("PAT-000004").setHeartRate(62).build());
        assertEquals(62, repo.latest("PAT-000004").orElseThrow().getHeartRate());
        List<Releve> deux = repo.list("PAT-000004", 2);
        assertEquals(List.of(62, 61), deux.stream().map(Releve::getHeartRate).toList());
    }
}
