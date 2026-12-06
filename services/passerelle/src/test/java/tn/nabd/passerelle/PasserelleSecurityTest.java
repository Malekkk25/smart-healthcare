package tn.nabd.passerelle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.jsonwebtoken.JwtException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class PasserelleSecurityTest {

    private static final String SECRET = "un-secret-de-test-d-au-moins-32-octets!!";

    private static JwtService jwt(String secret, long ttl) {
        return new JwtService(new AppProperties("x", new AppProperties.Jwt(secret, ttl),
                new AppProperties.RateLimit(100, 10), new AppProperties.Registre("registre-client", ""), List.of()));
    }

    // ------------------------------------------------------------------ JWT

    @Test
    void unJetonEmisPuisVerifieConserveSesChamps() {
        var s = jwt(SECRET, 3600);
        var claims = s.verifier(s.emettre("patient1", "PATIENT", "PAT-000002"));
        assertEquals("patient1", claims.getSubject());
        assertEquals("PATIENT", claims.get("role", String.class));
        assertEquals("PAT-000002", claims.get("patientId", String.class));
        assertNotNull(claims.getExpiration());
    }

    @Test
    void lePersonnelNAPasDePatientId() {
        var s = jwt(SECRET, 3600);
        assertNull(s.verifier(s.emettre("medecin", "MEDECIN", null)).get("patientId"));
    }

    @Test
    void unJetonSigneAvecUnAutreSecretEstRefuse() {
        String jeton = jwt("un-autre-secret-de-test-aussi-long-32-octets", 3600).emettre("x", "ADMIN", null);
        assertThrows(JwtException.class, () -> jwt(SECRET, 3600).verifier(jeton));
    }

    @Test
    void unJetonExpireEstRefuse() {
        String jeton = jwt(SECRET, -10).emettre("x", "ADMIN", null);
        assertThrows(JwtException.class, () -> jwt(SECRET, 3600).verifier(jeton));
    }

    @Test
    void unJetonFalsifieEstRefuse() {
        String jeton = jwt(SECRET, 3600).emettre("patient1", "PATIENT", "PAT-000002");
        String[] p = jeton.split("\\.");
        String falsifie = p[0] + "." + p[1].substring(0, p[1].length() - 2) + "AA." + p[2];
        assertThrows(JwtException.class, () -> jwt(SECRET, 3600).verifier(falsifie));
    }

    // ------------------------------------------------------------------ matrice d'accès

    private final AccessRules rules = new AccessRules();

    @Test
    void laConnexionEstPublique() {
        assertTrue(rules.trouver(HttpMethod.POST, "/api/auth/login").rule().pub());
        assertTrue(rules.trouver(HttpMethod.GET, "/actuator/health").rule().pub());
    }

    @Test
    void leProfilEstProtegeParLIdentifiantDuPatient() {
        var m = rules.trouver(HttpMethod.GET, "/api/guichet/assures/PAT-000002");
        assertEquals("id", m.rule().selfVar());
        assertEquals("PAT-000002", m.variables().get("id"));
        var o = rules.trouver(HttpMethod.GET, "/api/guichet/assures/PAT-000002/ordonnances");
        assertEquals("PAT-000002", o.variables().get("id"));
    }

    @Test
    void laModificationDuProfilEstReserveAuPatientEtALAdmin() {
        assertEquals(Set.of("PATIENT", "ADMIN"), rules.trouver(HttpMethod.PUT, "/api/guichet/assures/PAT-000002").rule().roles());
    }

    @Test
    void laListeDesPatientsEstReserveAuPersonnel() {
        assertEquals(Set.of("MEDECIN", "ADMIN"), rules.trouver(HttpMethod.GET, "/api/guichet/assures").rule().roles());
    }

    @Test
    void ambulancesEtUrgencesSontReservees() {
        assertEquals(Set.of("MEDECIN", "ADMIN"), rules.trouver(HttpMethod.GET, "/api/guichet/secours/vehicules").rule().roles());
        assertEquals(Set.of("MEDECIN", "ADMIN"), rules.trouver(HttpMethod.GET, "/api/guichet/agenda").rule().roles());
        assertEquals(Set.of("MEDECIN", "ADMIN"), rules.trouver(HttpMethod.POST, "/api/guichet/secours/mobilisation").rule().roles());
    }

    @Test
    void lesRendezVousDUnPatientSontFiltresParSonIdentifiant() {
        assertEquals("patientId", rules.trouver(HttpMethod.GET, "/api/guichet/rendezvous").rule().selfQuery());
    }

    @Test
    void lesServicesDeBSontReservesAuPersonnel() {
        assertEquals(Set.of("MEDECIN", "ADMIN"), rules.trouver(HttpMethod.POST, "/api/vigie/graphql").rule().roles());
        assertEquals(Set.of("MEDECIN", "ADMIN"), rules.trouver(HttpMethod.GET, "/api/regulation/interventions/events").rule().roles());
    }

    @Test
    void leSoapEstOuvertATousLesUtilisateursAuthentifies() {
        assertTrue(rules.trouver(HttpMethod.POST, "/api/registre").rule().roles().isEmpty());
        assertFalse(rules.trouver(HttpMethod.POST, "/api/registre").rule().pub());
    }

    @Test
    void laVueFhirEstProtegeeParLIdentifiantDuPatient() {
        var m = rules.trouver(HttpMethod.GET, "/api/guichet/fhir/Patient/PAT-000002");
        assertEquals("id", m.rule().selfVar());
        assertEquals("patient", rules.trouver(HttpMethod.GET, "/api/guichet/fhir/Appointment").rule().selfQuery());
        assertEquals("patient", rules.trouver(HttpMethod.GET, "/api/guichet/fhir/MedicationRequest").rule().selfQuery());
    }

    @Test
    void lesMetriquesPrometheusSontPubliques() {
        assertTrue(rules.trouver(HttpMethod.GET, "/actuator/prometheus").rule().pub());
    }

    @Test
    void uneRouteInconnueNAPasDeRegle() {
        assertNull(rules.trouver(HttpMethod.GET, "/api/inconnu"));
    }
}
