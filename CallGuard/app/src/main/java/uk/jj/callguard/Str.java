// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

import java.util.Locale;
import java.util.function.Supplier;

/** On-screen text, read from res/values/strings.xml in the phone's language or the one chosen in the app. */
public final class Str {
  private static final String PREFS = "language", KEY = "app_language";
  private static volatile Context app, fixed;
  private static volatile String fixedTag = "";
  private static final ThreadLocal<Context> english = new ThreadLocal<>();

  /** Languages the app has text for, in the order shown. Keep res/xml/locales_config.xml in step. */
  public static final String[] LANGUAGES = {"en", "zh-CN", "de", "es", "fr", "it", "pt-BR", "ru", "tr", "hi", "id"};
  /** Each language's name written in that language, matching LANGUAGES. */
  private static final String[] NAMES = {"English", "简体中文", "Deutsch", "Español", "Français", "Italiano", "Português (Brasil)", "Русский", "Türkçe", "हिन्दी", "Bahasa Indonesia"};

  private Str() {}

  public static void init(Context c) { app = c; }

  public static String t(int id) { return context().getString(id); }

  public static String f(int id, Object... args) { return context().getString(id, args); }

  /** Counted text, with the right plural form for the language. */
  public static String q(int id, int n, Object... args) { return context().getResources().getQuantityString(id, n, args); }

  /** The in-app choice: "" follows the phone (and Android's App languages); a tag from LANGUAGES fixes the language. */
  public static String language() {
    String tag = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "");
    for (String l : LANGUAGES) if (l.equals(tag)) return tag;
    return "";
  }

  public static void choose(String tag) { app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).commit(); }

  /** The name shown in Settings, written in its own language. */
  public static String name(String tag) {
    for (int i = 0; i < LANGUAGES.length; i++) if (LANGUAGES[i].equals(tag)) return NAMES[i];
    return t(R.string.language_automatic);
  }

  /** Call from attachBaseContext so a screen, its dialogs and its layouts all use the chosen language. */
  public static void apply(Activity a) {
    String tag = language();
    if (!tag.isEmpty()) a.applyOverrideConfiguration(only(tag));
  }

  private static Configuration only(String tag) {
    Configuration c = new Configuration();
    c.setLocales(LocaleList.forLanguageTags(tag));
    return c;
  }

  /** The language being shown, for dates, numbers and capital letters. English is British. */
  public static Locale locale() {
    String code = t(R.string.language_code);
    return code.equals("en") ? Locale.UK : Locale.forLanguageTag(code);
  }

  /** Does {@code work} with every text in English, whatever language is chosen. For evidence, which UK services read. */
  public static <T> T inEnglish(Supplier<T> work) {
    Context before = english.get();
    if (before == null) english.set(app.createConfigurationContext(only("en")));
    try { return work.get(); } finally { if (before == null) english.remove(); }
  }

  /** A text in the phone's own language, as the home screen and Android's settings show it. */
  public static String phone(int id) {
    if (Build.VERSION.SDK_INT < 33) return app.getString(id);
    Configuration c = new Configuration();
    c.setLocales(app.getSystemService(LocaleManager.class).getSystemLocales());
    return app.createConfigurationContext(c).getString(id);
  }

  /** The app's context in the language being shown. */
  public static Context context() {
    Context e = english.get();
    if (e != null) return e;
    String tag = language();
    if (tag.isEmpty()) return app;
    Context c = fixed;
    if (c == null || !tag.equals(fixedTag)) { c = app.createConfigurationContext(only(tag)); fixed = c; fixedTag = tag; }
    return c;
  }
}
