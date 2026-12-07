package io.starter.service;

import java.util.List;

import io.starter.cache.state.CallbackState;
import io.starter.constants.Constants;
import io.starter.constants.CurrencyDisplay;
import io.starter.constants.League;
import io.starter.dao.UserDao;
import io.starter.entity.LeagueEntity;
import io.starter.generator.messages.Markdown;
import io.starter.generator.replykeyboard.InlineKeyboardGenerator;
import io.starter.generator.replykeyboard.buttons.InlineKeyboardButtonGenerator;
import io.starter.generator.replykeyboard.rows.InlineKeyboardRowGenerator;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;

@Service
@AllArgsConstructor
public class SettingsService {

  private final UserDao userDao;

  public String generateInlineMessage(User user) {
    LeagueEntity leagueEntity = userDao.readLeague(user);
    CurrencyDisplay currencyDisplay = userDao.readCurrency(user);
    League selected = League.byId(leagueEntity.getId());
    return Constants.Settings.ANSWER_FORMAT.formatted(
        mark(selected == League.STANDARD),
        Markdown.escape(leagueName(League.LEAGUE, Constants.Settings.LEAGUE)), mark(selected == League.LEAGUE),
        mark(selected == League.HARDCORE),
        Markdown.escape(leagueName(League.LEAGUE_HARDCORE, Constants.Settings.LEAGUE_HARDCORE)),
        mark(selected == League.LEAGUE_HARDCORE),
        mark(currencyDisplay == CurrencyDisplay.CHAOS),
        mark(currencyDisplay == CurrencyDisplay.DIVINE));
  }

  private static String mark(boolean selected) {
    return selected ? "⭐" : StringUtils.EMPTY;
  }

  /** The temporary league is shown under its real name once the league list is loaded. */
  private String leagueName(League league, String fallback) {
    String name = userDao.readLeagueName(league);
    return name == null || name.isBlank() ? fallback : name;
  }

  public InlineKeyboardMarkup generateKeyboard() {
    InlineKeyboardButton button1 = InlineKeyboardButtonGenerator
        .generate(Constants.Settings.STANDARD, CallbackState.SETTING_STANDARD.value);
    InlineKeyboardButton button2 = InlineKeyboardButtonGenerator
        .generate(leagueName(League.LEAGUE, Constants.Settings.LEAGUE), CallbackState.SETTING_LEAGUE.value);
    InlineKeyboardButton button3 = InlineKeyboardButtonGenerator
        .generate(Constants.Settings.HARDCORE, CallbackState.SETTING_HARDCORE.value);
    InlineKeyboardButton button4 = InlineKeyboardButtonGenerator
        .generate(leagueName(League.LEAGUE_HARDCORE, Constants.Settings.LEAGUE_HARDCORE),
            CallbackState.SETTING_LEAGUE_HARDCORE.value);
    InlineKeyboardButton button5 = InlineKeyboardButtonGenerator
        .generate(Constants.Settings.CURRENCY_CHAOS, CallbackState.SETTING_CURRENCY_CHAOS.value);
    InlineKeyboardButton button6 = InlineKeyboardButtonGenerator
        .generate(Constants.Settings.CURRENCY_DIVINE, CallbackState.SETTING_CURRENCY_DIVINE.value);

    List<InlineKeyboardButton> row1 = List.of(button1, button2);
    List<InlineKeyboardButton> row2 = List.of(button3, button4);
    List<InlineKeyboardButton> row3 = List.of(button5, button6);
    List<InlineKeyboardRow> keyboard = InlineKeyboardRowGenerator.generate(row1, row2, row3);
    return InlineKeyboardGenerator.withRows(keyboard);
  }
}
