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
import tn.nabd.portal.Dtos.Slot;
import tn.nabd.portal.Dtos.Appointment;
import tn.nabd.portal.Dtos.AppointmentRequest;
import tn.nabd.portal.Dtos.AppointmentUpdate;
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
    public List<Slot> slots(@RequestParam(required = false) String doctorId,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                  LocalDate date) {
        return service.freeSlots(doctorId, date);
    }

    @GetMapping("/appointments")
    public List<Appointment> list(@RequestParam String patientId,
                                   @RequestHeader(value = ROLE, required = false) String role,
                                   @RequestHeader(value = PATIENT, required = false) String appelant) {
        AccessControl.verifyPatient(role, appelant, patientId);
        return service.listByPatient(patientId);
    }

    @GetMapping("/agenda")
    public List<AgendaEntry> agenda(@RequestParam String doctorId,
                                           @RequestHeader(value = ROLE, required = false) String role) {
        if ("PATIENT".equals(role)) {
            throw tn.nabd.portal.web.ApiException.forbidden("L'agenda est réservé au personnel soignant.");
        }
        return service.doctorAgenda(doctorId);
    }

    @PostMapping("/appointments")
    public ResponseEntity<Appointment> create(@Valid @RequestBody AppointmentRequest body,
                                            @RequestHeader(value = ROLE, required = false) String role,
                                            @RequestHeader(value = PATIENT, required = false) String appelant) {
        AccessControl.verifyPatient(role, appelant, body.patientId());
        Appointment rdv = service.create(body.patientId(), body.slotId(), body.motif());
        return ResponseEntity.created(URI.create("/appointments/" + rdv.id())).body(rdv);
    }

    @GetMapping("/appointments/{id}")
    public Appointment getById(@PathVariable String id,
                                @RequestHeader(value = ROLE, required = false) String role,
                                @RequestHeader(value = PATIENT, required = false) String appelant) {
        Appointment rdv = service.getById(id);
        AccessControl.verifyPatient(role, appelant, rdv.patientId());
        return rdv;
    }

    @PutMapping("/appointments/{id}")
    public Appointment update(@PathVariable String id, @RequestBody AppointmentUpdate body,
                               @RequestHeader(value = ROLE, required = false) String role,
                               @RequestHeader(value = PATIENT, required = false) String appelant) {
        AccessControl.verifyPatient(role, appelant, service.getById(id).patientId());
        return service.update(id, body);
    }

    @PostMapping("/appointments/{id}/complete")
    public Appointment complete(@PathVariable String id,
                               @RequestHeader(value = ROLE, required = false) String role) {
        if ("PATIENT".equals(role)) {
            throw tn.nabd.portal.web.ApiException.forbidden("Seul le personnel soignant peut terminer une consultation.");
        }
        return service.complete(id);
    }

    @DeleteMapping("/appointments/{id}")
    public ResponseEntity<Void> cancel(@PathVariable String id,
                                        @RequestHeader(value = ROLE, required = false) String role,
                                        @RequestHeader(value = PATIENT, required = false) String appelant) {
        AccessControl.verifyPatient(role, appelant, service.getById(id).patientId());
        service.cancel(id);
        return ResponseEntity.noContent().build();
    }
}
