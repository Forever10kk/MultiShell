# Only these adapter classes run in the Gecko SDK class loader.
-keep class app.multishell.gecko.** { *; }
-keeppackagenames app.multishell.gecko
-keep interface app.multishell.browser.EngineProvider { *; }
-keep interface app.multishell.browser.EngineTab { *; }
-keep class app.multishell.browser.EngineActivity { *; }
-keep class app.multishell.browser.LocalCheck { *; }
-keep class app.multishell.browser.TabEvents { *; }
-dontwarn org.mozilla.geckoview.**
