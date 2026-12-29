# Translating

The app is in English for now. Every text goes through `t("…")`, and the English text is the key.

1. Create `app/src/main/assets/i18n/<language>.json`, for example `de.json`: `{ "Folders": "Ordner", "%s added": "%s hinzugefügt" }`.
   Texts are in `core/Rows.kt`, `core/Motion.kt` and `ui/`. Anything missing stays English.
2. Keep `%s` (a value) and `%%` (a percent sign). To change the order of values, write `%1$s` and `%2$s`.
3. Translate `app/src/main/res/values/strings.xml` to `values-<language>/`.
4. Add the language to `res/xml/locales_config.xml` and to `localeFilters` in `app/build.gradle.kts`.
