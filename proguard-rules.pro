-dontoptimize
-keepattributes Signature,Exceptions,SourceFile,LineNumberTable
-renamesourcefileattribute x
-adaptresourcefilecontents plugin.yml

# Sin -repackageclasses, como en BowlBots: si ProGuard junta clases de distintos paquetes, los metodos protected y de
# paquete entre las que se mueven y las que no dan IllegalAccessError.
#
# Sin -dontwarn ni -ignorewarnings: si a ProGuard le falta una clase, el jar puede no cargar. Mejor que falle aqui.

# Entrada del plugin
-keep public class net.bowlmc.duels.BowlDuelsPlugin { public *; }
# Lo que usan otros plugins: no puede cambiar de nombre.
-keep public class net.bowlmc.duels.api.** { public *; }
# Lo del plugin se queda todo (con otro nombre). De BowlKit, solo lo que se usa.
-keep,allowobfuscation class !net.bowlmc.duels.kit.**,net.bowlmc.duels.** { *; }
-keepclassmembers class * { @org.bukkit.event.EventHandler <methods>; }
# Enums (valueOf/values por reflexion)
-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }
