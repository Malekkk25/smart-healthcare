package tn.nabd.dar.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.nabd.dar.Dtos.Ordonnance;
import tn.nabd.dar.Dtos.Patient;
import tn.nabd.dar.Dtos.PatientModification;
import tn.nabd.dar.service.UsagerRepository;
import tn.nabd.dar.web.Acces;

@RestController
public class UsagerController {

    private final UsagerRepository patients;

    public UsagerController(UsagerRepository patients) {
        this.patients = patients;
    }

    @GetMapping("/usagers")
    public List<Patient> lister(@RequestParam(required = false) String service,
                                @RequestParam(required = false) String pathologie,
                                @RequestParam(required = false) String niveauRisque) {
        return patients.lister(service, pathologie, niveauRisque);
    }

    @GetMapping("/usagers/{id}")
    public Patient consulter(@PathVariable String id,
                             @RequestHeader(value = "X-User-Role", required = false) String role,
                             @RequestHeader(value = "X-Patient-Id", required = false) String patientIdAppelant) {
        Acces.verifierPatient(role, patientIdAppelant, id);
        return patients.obtenir(id);
    }

    @PutMapping("/usagers/{id}")
    public Patient modifier(@PathVariable String id, @Valid @RequestBody PatientModification body,
                            @RequestHeader(value = "X-User-Role", required = false) String role,
                            @RequestHeader(value = "X-Patient-Id", required = false) String patientIdAppelant) {
        Acces.verifierPatient(role, patientIdAppelant, id);
        return patients.modifier(id, body);
    }

    @GetMapping("/usagers/{id}/ordonnances")
    public List<Ordonnance> ordonnances(@PathVariable String id,
                                        @RequestHeader(value = "X-User-Role", required = false) String role,
                                        @RequestHeader(value = "X-Patient-Id", required = false) String patientIdAppelant) {
        Acces.verifierPatient(role, patientIdAppelant, id);
        return patients.ordonnances(id);
    }
}
