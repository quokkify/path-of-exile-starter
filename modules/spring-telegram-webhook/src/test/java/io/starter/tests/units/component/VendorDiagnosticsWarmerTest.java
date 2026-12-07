package io.starter.tests.units.component;

import java.util.List;

import io.starter.component.VendorDiagnosticsWarmer;
import io.starter.entity.LeagueEntity;
import io.starter.repo.LeagueRepository;
import io.starter.service.CallbackAnswerService;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Epic("Telegram Webhook")
@Feature("Vendor recipes")
public class VendorDiagnosticsWarmerTest {

  private LeagueRepository leagues;
  private CallbackAnswerService answers;
  private VendorDiagnosticsWarmer warmer;

  @BeforeMethod
  void setUp() {
    leagues = mock(LeagueRepository.class);
    answers = mock(CallbackAnswerService.class);
    warmer = new VendorDiagnosticsWarmer(leagues, answers);
  }

  @Test(description = "Start-up loads recipe details for every stored league")
  void warmsEveryStoredLeague() {
    LeagueEntity standard = new LeagueEntity();
    standard.setName("Standard");
    LeagueEntity hardcore = new LeagueEntity();
    hardcore.setName("Hardcore");
    when(leagues.findAll()).thenReturn(List.of(standard, hardcore));

    warmer.run(null);

    verify(answers).warmVendorDiagnostics(List.of("Standard", "Hardcore"));
  }

  @Test(description = "A failure to read leagues does not stop the bot from starting")
  void leagueLookupFailureDoesNotStopStartup() {
    when(leagues.findAll()).thenThrow(new IllegalStateException("database is not reachable"));

    assertThatCode(() -> warmer.run(null)).doesNotThrowAnyException();
    verifyNoInteractions(answers);
  }
}
