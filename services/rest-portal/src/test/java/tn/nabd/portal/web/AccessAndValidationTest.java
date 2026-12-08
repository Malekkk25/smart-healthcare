package tn.nabd.portal.web;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tn.nabd.portal.Dtos.Location;
import tn.nabd.portal.Dtos.EmergencyRequest;

class AccessAndValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void unPatientAccedeASesPropresDonnees() {
        assertDoesNotThrow(() -> AccessControl.verifyPatient("PATIENT", "PAT-000002", "PAT-000002"));
    }

    @Test
    void unPatientNeLitPasLesDonneesDUnAutre() {
        var e = assertThrows(ApiException.class, () -> AccessControl.verifyPatient("PATIENT", "PAT-000002", "PAT-000004"));
        assertEquals(HttpStatus.FORBIDDEN, e.status());
        assertEquals("ACCES_REFUSE", e.code());
    }

    @Test
    void unPatientSansIdentiteEstRefuse() {
        assertThrows(ApiException.class, () -> AccessControl.verifyPatient("PATIENT", null, "PAT-000004"));
    }

    @Test
    void lePersonnelEtLesAppelsInternesSontAutorises() {
        assertDoesNotThrow(() -> AccessControl.verifyPatient("MEDECIN", null, "PAT-000004"));
        assertDoesNotThrow(() -> AccessControl.verifyPatient("ADMIN", null, "PAT-000004"));
        assertDoesNotThrow(() -> AccessControl.verifyPatient(null, null, "PAT-000004")); // appel service à service
    }

    @Test
    void doctorAgendaIsRefusedToPatient() {
        var c = new tn.nabd.portal.controller.AppointmentController(null);
        var e = assertThrows(ApiException.class, () -> c.agenda("DOC-001", "PATIENT"));
        assertEquals(HttpStatus.FORBIDDEN, e.status());
    }

    private static EmergencyRequest demande(String patient, String alerte, String gravite, double lat) {
        return new EmergencyRequest(patient, alerte, gravite, new Location(lat, 10.18, null));
    }

    @Test
    void uneDemandeDUrgenceValideEstAcceptee() {
        assertTrue(validator.validate(demande("PAT-000004", "a1", "CRITIQUE", 36.8)).isEmpty());
    }

    @Test
    void lesGravitesInconnuesSontRefusees() {
        assertEquals(1, validator.validate(demande("PAT-000004", "a1", "URGENT", 36.8)).size());
    }

    @Test
    void unIdentifiantPatientMalFormeEstRefuse() {
        assertEquals(1, validator.validate(demande("oups", "a1", "CRITIQUE", 36.8)).size());
    }

    @Test
    void uneLatitudeHorsLimitesEstRefusee() {
        assertEquals(1, validator.validate(demande("PAT-000004", "a1", "CRITIQUE", 95)).size());
    }

    @Test
    void lIdentifiantDAlerteEstObligatoire() {
        assertEquals(1, validator.validate(demande("PAT-000004", " ", "CRITIQUE", 36.8)).size());
    }
}
