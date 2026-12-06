package tn.nabd.guichet.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.nabd.guichet.Dtos.Ordonnance;
import tn.nabd.guichet.Dtos.Patient;
import tn.nabd.guichet.Dtos.PatientModification;
import tn.nabd.guichet.service.AssureRepository;
import tn.nabd.guichet.web.Acces;

@RestController
public class AssureController {

    private final AssureRepository patients;

    public AssureController(AssureRepository patients) {
        this.patients = patients;
    }

    @GetMapping("/assures")
    public List<Patient> lister(@RequestParam(required = false) String service,
                                @RequestParam(required = false) String pathologie,
                                @RequestParam(required = false) String niveauRisque) {
        return patients.lister(service, pathologie, niveauRisque);
    }

    @GetMapping("/assures/{id}")
    public Patient consulter(@PathVariable String id,
                             @RequestHeader(value = "X-User-Role", required = false) String role,
                             @RequestHeader(value = "X-Patient-Id", required = false) String patientIdAppelant) {
        Acces.verifierPatient(role, patientIdAppelant, id);
        return patients.obtenir(id);
    }

    @PutMapping("/assures/{id}")
    public Patient modifier(@PathVariable String id, @Valid @RequestBody PatientModification body,
                            @RequestHeader(value = "X-User-Role", required = false) String role,
                            @RequestHeader(value = "X-Patient-Id", required = false) String patientIdAppelant) {
        Acces.verifierPatient(role, patientIdAppelant, id);
        return patients.modifier(id, body);
    }

    @GetMapping("/assures/{id}/ordonnances")
    public List<Ordonnance> ordonnances(@PathVariable String id,
                                        @RequestHeader(value = "X-User-Role", required = false) String role,
                                        @RequestHeader(value = "X-Patient-Id", required = false) String patientIdAppelant) {
        Acces.verifierPatient(role, patientIdAppelant, id);
        return patients.ordonnances(id);
    }
}
