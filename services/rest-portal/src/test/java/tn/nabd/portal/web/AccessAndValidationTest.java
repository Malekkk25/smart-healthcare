package tn.nabd.portal.web;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tn.nabd.portal.Dtos.Localisation;
import tn.nabd.portal.Dtos.UrgenceDemande;

class AccessAndValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void unPatientAccedeASesPropresDonnees() {
        assertDoesNotThrow(() -> AccessControl.verifierPatient("PATIENT", "PAT-000002", "PAT-000002"));
    }

    @Test
    void unPatientNeLitPasLesDonneesDUnAutre() {
        var e = assertThrows(ApiException.class, () -> AccessControl.verifierPatient("PATIENT", "PAT-000002", "PAT-000004"));
        assertEquals(HttpStatus.FORBIDDEN, e.status());
        assertEquals("ACCES_REFUSE", e.code());
    }

    @Test
    void unPatientSansIdentiteEstRefuse() {
        assertThrows(ApiException.class, () -> AccessControl.verifierPatient("PATIENT", null, "PAT-000004"));
    }

    @Test
    void lePersonnelEtLesAppelsInternesSontAutorises() {
        assertDoesNotThrow(() -> AccessControl.verifierPatient("MEDECIN", null, "PAT-000004"));
        assertDoesNotThrow(() -> AccessControl.verifierPatient("ADMIN", null, "PAT-000004"));
        assertDoesNotThrow(() -> AccessControl.verifierPatient(null, null, "PAT-000004")); // appel service à service
    }

    @Test
    void doctorAgendaIsRefusedToPatient() {
        var c = new tn.nabd.portal.controller.AppointmentController(null);
        var e = assertThrows(ApiException.class, () -> c.agenda("DOC-001", "PATIENT"));
        assertEquals(HttpStatus.FORBIDDEN, e.status());
    }

    private static UrgenceDemande demande(String patient, String alerte, String gravite, double lat) {
        return new UrgenceDemande(patient, alerte, gravite, new Localisation(lat, 10.18, null));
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
