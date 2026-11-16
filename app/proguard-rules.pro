# Kotlinx serialization keeps generated serializers via the serialization plugin.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

# Retrofit / OkHttp
-dontwarn okhttp3.**
-dontwarn retrofit2.**
-keepattributes Signature, Exceptions
