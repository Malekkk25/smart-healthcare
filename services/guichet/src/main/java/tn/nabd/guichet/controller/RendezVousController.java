package tn.nabd.guichet.controller;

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
import tn.nabd.guichet.Dtos.ConsultationAgenda;
import tn.nabd.guichet.Dtos.Creneau;
import tn.nabd.guichet.Dtos.RendezVous;
import tn.nabd.guichet.Dtos.RendezVousCreation;
import tn.nabd.guichet.Dtos.RendezVousModification;
import tn.nabd.guichet.service.GestionRendezVous;
import tn.nabd.guichet.web.Acces;

@RestController
public class RendezVousController {

    private static final String ROLE = "X-User-Role";
    private static final String PATIENT = "X-Patient-Id";

    private final GestionRendezVous service;

    public RendezVousController(GestionRendezVous service) {
        this.service = service;
    }

    @GetMapping("/disponibilites")
    public List<Creneau> creneaux(@RequestParam(required = false) String doctorId,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                  LocalDate date) {
        return service.creneauxLibres(doctorId, date);
    }

    @GetMapping("/rendezvous")
    public List<RendezVous> lister(@RequestParam String patientId,
                                   @RequestHeader(value = ROLE, required = false) String role,
                                   @RequestHeader(value = PATIENT, required = false) String appelant) {
        Acces.verifierPatient(role, appelant, patientId);
        return service.listerParPatient(patientId);
    }

    @GetMapping("/agenda")
    public List<ConsultationAgenda> agenda(@RequestParam String doctorId,
                                           @RequestHeader(value = ROLE, required = false) String role) {
        if ("PATIENT".equals(role)) {
            throw tn.nabd.guichet.web.ApiException.interdit("L'agenda est réservé au personnel soignant.");
        }
        return service.agendaMedecin(doctorId);
    }

    @PostMapping("/rendezvous")
    public ResponseEntity<RendezVous> creer(@Valid @RequestBody RendezVousCreation body,
                                            @RequestHeader(value = ROLE, required = false) String role,
                                            @RequestHeader(value = PATIENT, required = false) String appelant) {
        Acces.verifierPatient(role, appelant, body.patientId());
        RendezVous rdv = service.creer(body.patientId(), body.slotId(), body.motif());
        return ResponseEntity.created(URI.create("/rendezvous/" + rdv.id())).body(rdv);
    }

    @GetMapping("/rendezvous/{id}")
    public RendezVous consulter(@PathVariable String id,
                                @RequestHeader(value = ROLE, required = false) String role,
                                @RequestHeader(value = PATIENT, required = false) String appelant) {
        RendezVous rdv = service.obtenir(id);
        Acces.verifierPatient(role, appelant, rdv.patientId());
        return rdv;
    }

    @PutMapping("/rendezvous/{id}")
    public RendezVous modifier(@PathVariable String id, @RequestBody RendezVousModification body,
                               @RequestHeader(value = ROLE, required = false) String role,
                               @RequestHeader(value = PATIENT, required = false) String appelant) {
        Acces.verifierPatient(role, appelant, service.obtenir(id).patientId());
        return service.modifier(id, body);
    }

    @PostMapping("/rendezvous/{id}/terminer")
    public RendezVous terminer(@PathVariable String id,
                               @RequestHeader(value = ROLE, required = false) String role) {
        if ("PATIENT".equals(role)) {
            throw tn.nabd.guichet.web.ApiException.interdit("Seul le personnel soignant peut terminer une consultation.");
        }
        return service.terminer(id);
    }

    @DeleteMapping("/rendezvous/{id}")
    public ResponseEntity<Void> annuler(@PathVariable String id,
                                        @RequestHeader(value = ROLE, required = false) String role,
                                        @RequestHeader(value = PATIENT, required = false) String appelant) {
        Acces.verifierPatient(role, appelant, service.obtenir(id).patientId());
        service.annuler(id);
        return ResponseEntity.noContent().build();
    }
}
