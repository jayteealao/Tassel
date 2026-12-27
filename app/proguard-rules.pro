-dontwarn com.squareup.okhttp.**

-keepattributes Signature,*Annotation*

# Firestore maps documents to these classes by reflection (toObject/set): keep their
# no-argument constructors, fields and accessors under R8 full mode.
-keep class xyz.graphitenerd.tassel.model.** {
    <init>();
    <fields>;
    public <methods>;
}

# Back stack routes and persisted app-state keys are saved through their kotlinx serializers.
# The stored names live in the key objects and the @Serializable routes, not in class names,
# so the classes may be renamed; only their serializers must stay reachable.
-keep,allowobfuscation class * implements androidx.navigation3.runtime.NavKey
-keepclassmembers class xyz.graphitenerd.tassel.navigation.TasselRoute$** {
    static ** Companion;
    static ** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class xyz.graphitenerd.tassel.data.appstate.** {
    static ** Companion;
    static ** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,allowobfuscation class xyz.graphitenerd.tassel.navigation.TasselRoute$**$$serializer { *; }
-keep,allowobfuscation class xyz.graphitenerd.tassel.data.appstate.**$$serializer { *; }