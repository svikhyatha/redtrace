package io.github.svikhyatha.redtrace.analyses;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/analyses")
public class AnalysisController {
    private final AnalysisService service;
    private final AnalysisStore store;

    public AnalysisController(AnalysisService service, AnalysisStore store) {
        this.service = service;
        this.store = store;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AnalysisResponse create(@Valid @RequestBody AnalysisRequest request) {
        return service.analyze(request.log(), request.runUrl());
    }

    @GetMapping
    public List<AnalysisResponse> list() {
        return store.findRecent();
    }

    @GetMapping("/{id}")
    public AnalysisResponse get(@PathVariable("id") long id) {
        return store.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
