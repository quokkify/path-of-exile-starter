package io.starter.units.component;

import io.starter.component.DatabaseHealthProbe;

import org.springframework.jdbc.core.JdbcTemplate;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class DatabaseHealthProbeTest {

  private static final String QUERY = "SELECT 1";

  @Test
  void querySuccessIsAvailable() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForObject(eq(QUERY), eq(Integer.class))).thenReturn(1);

    assertThat(new DatabaseHealthProbe(jdbc).isAvailable().block()).isTrue();
  }

  @Test
  void queryExceptionIsUnavailable() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForObject(eq(QUERY), eq(Integer.class)))
        .thenThrow(new IllegalStateException("connection refused"));

    assertThat(new DatabaseHealthProbe(jdbc).isAvailable().block()).isFalse();
  }

  @Test
  void queryBlockingPastTimeoutIsUnavailable() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForObject(eq(QUERY), eq(Integer.class))).thenAnswer(invocation -> {
      Thread.sleep(3_000);
      return 1;
    });

    assertThat(new DatabaseHealthProbe(jdbc).isAvailable().block()).isFalse();
  }
}
