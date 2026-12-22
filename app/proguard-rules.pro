# revela: reglas R8
# kotlinx-serialization: mantiene serializers generados
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class app.revela.core.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclasseswithmembers class app.revela.update.** { kotlinx.serialization.KSerializer serializer(...); }

# El registro de depuracion no llega a release. La unica forma de que no vuelva a
# colarse uno (habia un `Log.d` por cada toque en la foto desde octubre) es que R8 lo
# quite solo. Los avisos de verdad (`e`, `w`, `i` de PreviewRender, fallos al
# decodificar) se quedan: son lo que se pide cuando alguien informa de un fallo.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
