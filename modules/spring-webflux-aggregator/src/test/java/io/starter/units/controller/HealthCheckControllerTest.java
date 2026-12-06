package io.starter.units.controller;

import io.starter.component.DatabaseHealthProbe;
import io.starter.component.StartupReadiness;
import io.starter.controller.HealthCheckController;

import org.springframework.test.web.reactive.server.WebTestClient;
import org.testng.annotations.Test;
import reactor.core.publisher.Mono;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class HealthCheckControllerTest {

  private static WebTestClient client(boolean ready, boolean databaseUp) {
    return client(ready, mockProbe(databaseUp));
  }

  private static DatabaseHealthProbe mockProbe(boolean databaseUp) {
    DatabaseHealthProbe probe = mock(DatabaseHealthProbe.class);
    when(probe.isAvailable()).thenReturn(Mono.just(databaseUp));
    return probe;
  }

  private static WebTestClient client(boolean ready, DatabaseHealthProbe probe) {
    StartupReadiness readiness = mock(StartupReadiness.class);
    when(readiness.isReady()).thenReturn(ready);
    return WebTestClient.bindToController(new HealthCheckController(readiness, probe)).build();
  }

  @Test
  void notReadyIs503Starting() {
    DatabaseHealthProbe probe = mockProbe(true);
    client(false, probe).get().uri("/health/ping").exchange()
        .expectStatus().isEqualTo(503)
        .expectBody(String.class).isEqualTo("starting");
    verifyNoInteractions(probe);
  }

  @Test
  void databaseDownIs503() {
    client(true, false).get().uri("/health/ping").exchange()
        .expectStatus().isEqualTo(503)
        .expectBody(String.class).isEqualTo("database unavailable");
  }

  @Test
  void readyAndDatabaseUpIs200Ok() {
    client(true, true).get().uri("/health/ping").exchange()
        .expectStatus().isOk()
        .expectBody(String.class).isEqualTo("ok");
  }
}
