package io.starter.controller;

import io.starter.component.DatabaseHealthProbe;
import io.starter.component.StartupReadiness;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/health")
public class HealthCheckController {

  private final StartupReadiness startupReadiness;
  private final DatabaseHealthProbe databaseHealthProbe;

  public HealthCheckController(
      StartupReadiness startupReadiness, DatabaseHealthProbe databaseHealthProbe) {
    this.startupReadiness = startupReadiness;
    this.databaseHealthProbe = databaseHealthProbe;
  }

  @GetMapping("/ping")
  public Mono<ResponseEntity<String>> ping() {
    if (!startupReadiness.isReady()) {
      return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("starting"));
    }
    return databaseHealthProbe.isAvailable().map(available -> available
        ? ResponseEntity.ok("ok")
        : ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("database unavailable"));
  }
}
