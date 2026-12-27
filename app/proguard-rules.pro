# ProGuard / R8 rules for Meteo

# Attributi necessari a Gson per tipi generici (List<HourlyForecast>, ecc.), annotazioni e classi annidate
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Modelli serializzati/deserializzati con Gson nella cache Room (WeatherBundle e tutte le classi/enum di dominio)
-keep class it.franco.meteo.domain.model.** { *; }
-keepclassmembers enum it.franco.meteo.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Modelli escursioni/GPX serializzati con Gson in Room v2 (saved_excursion_routes)
-keep class it.franco.meteo.domain.excursion.** { *; }
-keepclassmembers enum it.franco.meteo.domain.excursion.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep difensivi per componenti istanziati via reflection (ViewModel, WorkManager, Jetpack Glance)
-keepclassmembers class it.franco.meteo.ui.MainViewModel {
    public <init>(android.app.Application);
}
-keep class it.franco.meteo.worker.WeatherSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class it.franco.meteo.widget.MeteoWidgetReceiver { *; }
-keep class it.franco.meteo.widget.MeteoGlanceWidget { *; }
