package tn.nabd.dar.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.nabd.dar.Dtos.Ambulance;
import tn.nabd.dar.Dtos.UrgenceDemande;
import tn.nabd.dar.Dtos.UrgenceReponse;
import tn.nabd.dar.service.ServiceDeSecours;

@RestController
public class SecoursController {

    private final ServiceDeSecours service;

    public SecoursController(ServiceDeSecours service) {
        this.service = service;
    }

    @GetMapping("/secours/flotte")
    public List<Ambulance> ambulances() {
        return service.listerAmbulances();
    }

    @PostMapping("/secours/depeche")
    @ResponseStatus(HttpStatus.CREATED)
    public UrgenceReponse dispatch(@Valid @RequestBody UrgenceDemande body) {
        return service.declencher(body);
    }
}
