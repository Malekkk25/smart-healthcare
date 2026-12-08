package tn.nabd.portal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.nabd.portal.Dtos.AgendaEntry;
import tn.nabd.portal.Dtos.Creneau;
import tn.nabd.portal.Dtos.RendezVous;
import tn.nabd.portal.Dtos.RendezVousCreation;
import tn.nabd.portal.Dtos.RendezVousModification;
import tn.nabd.portal.service.AppointmentService;
import tn.nabd.portal.web.AccessControl;

@RestController
public class AppointmentController {

    private static final String ROLE = "X-User-Role";
    private static final String PATIENT = "X-Patient-Id";

    private final AppointmentService service;

    public AppointmentController(AppointmentService service) {
        this.service = service;
    }

    @GetMapping("/slots")
    public List<Creneau> creneaux(@RequestParam(required = false) String doctorId,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                  LocalDate date) {
        return service.creneauxLibres(doctorId, date);
    }

    @GetMapping("/appointments")
    public List<RendezVous> lister(@RequestParam String patientId,
                                   @RequestHeader(value = ROLE, required = false) String role,
                                   @RequestHeader(value = PATIENT, required = false) String appelant) {
        AccessControl.verifierPatient(role, appelant, patientId);
        return service.listerParPatient(patientId);
    }

    @GetMapping("/agenda")
    public List<AgendaEntry> agenda(@RequestParam String doctorId,
                                           @RequestHeader(value = ROLE, required = false) String role) {
        if ("PATIENT".equals(role)) {
            throw tn.nabd.portal.web.ApiException.interdit("L'agenda est réservé au personnel soignant.");
        }
        return service.doctorAgenda(doctorId);
    }

    @PostMapping("/appointments")
    public ResponseEntity<RendezVous> creer(@Valid @RequestBody RendezVousCreation body,
                                            @RequestHeader(value = ROLE, required = false) String role,
                                            @RequestHeader(value = PATIENT, required = false) String appelant) {
        AccessControl.verifierPatient(role, appelant, body.patientId());
        RendezVous rdv = service.creer(body.patientId(), body.slotId(), body.motif());
        return ResponseEntity.created(URI.create("/appointments/" + rdv.id())).body(rdv);
    }

    @GetMapping("/appointments/{id}")
    public RendezVous consulter(@PathVariable String id,
                                @RequestHeader(value = ROLE, required = false) String role,
                                @RequestHeader(value = PATIENT, required = false) String appelant) {
        RendezVous rdv = service.obtenir(id);
        AccessControl.verifierPatient(role, appelant, rdv.patientId());
        return rdv;
    }

    @PutMapping("/appointments/{id}")
    public RendezVous modifier(@PathVariable String id, @RequestBody RendezVousModification body,
                               @RequestHeader(value = ROLE, required = false) String role,
                               @RequestHeader(value = PATIENT, required = false) String appelant) {
        AccessControl.verifierPatient(role, appelant, service.obtenir(id).patientId());
        return service.modifier(id, body);
    }

    @PostMapping("/appointments/{id}/complete")
    public RendezVous terminer(@PathVariable String id,
                               @RequestHeader(value = ROLE, required = false) String role) {
        if ("PATIENT".equals(role)) {
            throw tn.nabd.portal.web.ApiException.interdit("Seul le personnel soignant peut terminer une consultation.");
        }
        return service.terminer(id);
    }

    @DeleteMapping("/appointments/{id}")
    public ResponseEntity<Void> annuler(@PathVariable String id,
                                        @RequestHeader(value = ROLE, required = false) String role,
                                        @RequestHeader(value = PATIENT, required = false) String appelant) {
        AccessControl.verifierPatient(role, appelant, service.obtenir(id).patientId());
        service.annuler(id);
        return ResponseEntity.noContent().build();
    }
}
