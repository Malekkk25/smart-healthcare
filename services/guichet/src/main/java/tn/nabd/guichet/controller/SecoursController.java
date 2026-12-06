package tn.nabd.guichet.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.nabd.guichet.Dtos.Ambulance;
import tn.nabd.guichet.Dtos.UrgenceDemande;
import tn.nabd.guichet.Dtos.UrgenceReponse;
import tn.nabd.guichet.service.CentreDeSecours;

@RestController
public class SecoursController {

    private final CentreDeSecours service;

    public SecoursController(CentreDeSecours service) {
        this.service = service;
    }

    @GetMapping("/secours/vehicules")
    public List<Ambulance> ambulances() {
        return service.listerVehicules();
    }

    @PostMapping("/secours/mobilisation")
    @ResponseStatus(HttpStatus.CREATED)
    public UrgenceReponse dispatch(@Valid @RequestBody UrgenceDemande body) {
        return service.declencher(body);
    }
}
