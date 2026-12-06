package tn.nabd.vigie;

import graphql.execution.DataFetcherResult;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Résolveurs du schéma contracts/vigie.graphql :
 * profil et traitement via le REST du portail, constantes et alertes via le gRPC de télémétrie.
 */
@Controller
public class VigieController {

    private final GuichetClient patients;
    private final VeilleClient telemetry;
    private final FluxDeSignaux alertStream;

    public VigieController(GuichetClient patients, VeilleClient telemetry, FluxDeSignaux alertStream) {
        this.patients = patients;
        this.telemetry = telemetry;
        this.alertStream = alertStream;
    }

    private static String cid(String fromContext) {
        return fromContext != null ? fromContext : UUID.randomUUID().toString();
    }

    // ------------------------------------------------------------------ Query

    @QueryMapping
    public Mono<List<Map<String, Object>>> patientsSuivis(@Argument Map<String, Object> filtre,
                                                    @ContextValue(required = false) String correlationId) {
        return patients.list(filtre, cid(correlationId));
    }

    @QueryMapping
    public Mono<Map<String, Object>> dossierClinique(@Argument String id, @ContextValue(required = false) String correlationId) {
        return patients.get(id, cid(correlationId));
    }

    @QueryMapping
    public Mono<DataFetcherResult<List<Map<String, Object>>>> signaux(@Argument String patientId, @Argument String status,
                                                                      @Argument int limit,
                                                                      @ContextValue(required = false) String correlationId) {
        return degrade(telemetry.alerts(patientId, status, limit, cid(correlationId)));
    }

    // ------------------------------------------------------------------ Patient

    @SchemaMapping(typeName = "Assure", field = "dernierReleve")
    public Mono<Map<String, Object>> latestVital(Map<String, Object> patient,
                                                 @ContextValue(required = false) String correlationId) {
        return telemetry.latestVital((String) patient.get("id"), cid(correlationId));
    }

    @SchemaMapping(typeName = "Assure", field = "constantes")
    public Mono<DataFetcherResult<List<Map<String, Object>>>> vitals(Map<String, Object> patient, @Argument int limit,
                                                                     @ContextValue(required = false) String correlationId) {
        return degrade(telemetry.vitals((String) patient.get("id"), limit, cid(correlationId)));
    }

    @SchemaMapping(typeName = "Assure", field = "signaux")
    public Mono<DataFetcherResult<List<Map<String, Object>>>> patientAlerts(Map<String, Object> patient,
                                                                             @Argument String status,
                                                                             @ContextValue(required = false) String correlationId) {
        return degrade(telemetry.alerts((String) patient.get("id"), status, 50, cid(correlationId)));
    }

    @SchemaMapping(typeName = "Assure", field = "traitement")
    public Mono<Map<String, Object>> treatment(Map<String, Object> patient,
                                               @ContextValue(required = false) String correlationId) {
        return patients.prescriptions((String) patient.get("id"), cid(correlationId))
                .map(ordonnances -> Map.<String, Object>of("ordonnances", ordonnances));
    }

    // ------------------------------------------------------------------ Signal

    @SchemaMapping(typeName = "Signal", field = "assure")
    public Mono<Map<String, Object>> alertPatient(Map<String, Object> alert,
                                                  @ContextValue(required = false) String correlationId) {
        return patients.get((String) alert.get("patientId"), cid(correlationId));
    }

    // ------------------------------------------------------------------ Subscription

    @SubscriptionMapping
    public Flux<Map<String, Object>> alerteDeclenchee(@Argument String minSeverity) {
        return alertStream.alerts(minSeverity);
    }

    // ------------------------------------------------------------------ erreurs partielles

    /**
     * Les listes du schéma ne peuvent pas être nulles : si la télémétrie est en panne, on renvoie une liste vide
     * ET une erreur ciblée, au lieu de faire échouer toute la fiche du patient.
     */
    private static Mono<DataFetcherResult<List<Map<String, Object>>>> degrade(Mono<List<Map<String, Object>>> source) {
        return source
                .map(liste -> DataFetcherResult.<List<Map<String, Object>>>newResult().data(liste).build())
                .onErrorResume(e -> Mono.just(DataFetcherResult.<List<Map<String, Object>>>newResult()
                        .data(List.of())
                        .error(VigieErrorResolver.erreur(
                                "Service de télémétrie indisponible : liste vide renvoyée", "TELEMETRIE_INDISPONIBLE"))
                        .build()));
    }
}
