package io.starter.component;

import java.time.Duration;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Component
public class DatabaseHealthProbe {

  private static final Duration TIMEOUT = Duration.ofSeconds(2);

  private final JdbcTemplate jdbcTemplate;

  public DatabaseHealthProbe(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  public Mono<Boolean> isAvailable() {
    return Mono.fromCallable(() -> jdbcTemplate.queryForObject("SELECT 1", Integer.class) != null)
        .subscribeOn(Schedulers.boundedElastic())
        .timeout(TIMEOUT)
        .onErrorReturn(false);
  }
}
