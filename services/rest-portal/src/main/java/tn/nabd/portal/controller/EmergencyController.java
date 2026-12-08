package tn.nabd.portal.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.nabd.portal.Dtos.Ambulance;
import tn.nabd.portal.Dtos.EmergencyRequest;
import tn.nabd.portal.Dtos.EmergencyResponse;
import tn.nabd.portal.service.EmergencyService;

@RestController
public class EmergencyController {

    private final EmergencyService service;

    public EmergencyController(EmergencyService service) {
        this.service = service;
    }

    @GetMapping("/emergency/ambulances")
    public List<Ambulance> ambulances() {
        return service.listAmbulances();
    }

    @PostMapping("/emergency/dispatch")
    @ResponseStatus(HttpStatus.CREATED)
    public EmergencyResponse dispatch(@Valid @RequestBody EmergencyRequest body) {
        return service.trigger(body);
    }
}
