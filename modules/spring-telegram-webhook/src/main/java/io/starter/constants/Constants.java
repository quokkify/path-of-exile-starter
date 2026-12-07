package io.starter.constants;

import java.util.List;

import io.starter.model.telegram.MenuCommand;

public class Constants {

  public static class General {

    public static final String SEPARATER = " : ";
    public static final String UNKNOWN_INPUT = "I did not get that. Use the menu below or send /start.";
    public static final String HELP = """
        I show the most profitable ways to earn your first Divine in Path of Exile.

        Start - pick a section: Skills, Vendor Recipes or Divination Recipes
        Settings - choose your league and the currency for prices
        /help - show this message""";
    public static final String HELP_FEEDBACK = "\nFeedback - send a message to the bot owner";
    public static final String QUESTION = "What would you like to see?";
    public static final String WELCOME_BEFORE_NAME = """
        %s
        Greetings, Exile\s""";
    public static final String WELCOME_AFTER_NAME = """
        !
        I will tell you the most profitable ways to earn your first Divine.
        """;
  }

  public static class Commands {
    public static final List<MenuCommand> MENU = List.of(
        new MenuCommand("start", "Show the greeting and the menu"),
        new MenuCommand("settings", "Choose your league and price currency"),
        new MenuCommand("help", "What this bot can do"));
  }

  public static class Feedback {
    public static final int MAX_LENGTH = 3500;
    public static final String PROMPT = "Write your feedback in one message. "
        + "Your name and username will be shown to the bot owner. To skip, press any menu button.";
    public static final String THANKS = "Thanks! Your feedback was sent.";
    public static final String NOT_DELIVERED =
        "Sorry, the feedback could not be delivered. Please try again later.";
    public static final String TEXT_ONLY = "Please send your feedback as text.";
    public static final String TOO_LONG = "That is too long: " + MAX_LENGTH + " characters at most. "
        + "Nothing was sent. Press Feedback to try again.";
    public static final String TOO_FREQUENT = "You have just sent feedback. Please try again in a minute.";
  }

  public static class Start {
    public static final String SKILLS_GUIDE_LINK =
        "https://quokkify.github.io/path-of-exile-starter/guides/how_to_interact_with_skills/";
    public static final String SKILLS = "Skills";
    public static final String SKILLS_WITH_DIVINE_RATE = "Skills (1 div = %d c)";
    public static final String VENDOR_RECIPES = "Vendor Recipes";
    public static final String DIVINATION_RECIPES = "Divination Recipes";
    public static final String BACK = "« Back";
    public static final String NO_SKILLS = "No skill prices for league '%s' yet. Try again later.";
  }

  public static class Recipes {
    public static final String ANIMA_STONE = "The Anima Stone";
    public static final String PRIMORDIAL_MIGHT = "Primordial Might";
    public static final String PRIMORDIAL_HARMONY = "Primordial Harmony";
    public static final String PRIMORDIAL_EMINENCE = "Primordial Eminence";
  }

  public static class Settings {

    public static final String ANSWER_FORMAT = """
        If you want change settings
        please select one of available options

        ⭐ - Current selection

        League:
        ➡️ Standard %s
        ➡️ %s %s
        ➡️ Hardcore %s
        ➡️ %s %s

        Currency:
        ➡️ Chaos Orbs %s
        ➡️ Divine Orbs %s""";
    public static final String STANDARD = "Standard";
    public static final String HARDCORE = "Hardcore";
    public static final String LEAGUE = "League";
    public static final String LEAGUE_HARDCORE = "League Hardcore";
    public static final String CURRENCY_CHAOS = "Chaos Orbs";
    public static final String CURRENCY_DIVINE = "Divine Orbs";

    public static final String SETTINGS_UPDATED = "Your settings has been updated";
  }
}
