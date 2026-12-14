package com.ud4.skateco.controller;

import com.ud4.skateco.dto.spot.TipoObstaculoResponse;
import com.ud4.skateco.service.ObstaculoService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/obstaculos")
public class ObstaculoController {

    private final ObstaculoService obstaculoService;

    public ObstaculoController(ObstaculoService obstaculoService) {
        this.obstaculoService = obstaculoService;
    }

    @GetMapping
    public List<TipoObstaculoResponse> listAll() {
        return obstaculoService.listAll();
    }
}
