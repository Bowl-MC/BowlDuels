# BowlDuels con los otros plugins

En un duelo no muere nadie: el golpe mortal se cancela. Por eso las kills no llegan a ningún plugin ni a las
estadísticas del juego. Quedan dos cosas que solo pueden arreglar los otros plugins, porque cuentan **golpes** y no
muertes.

| Qué puede pasar hoy | Quién lo tiene que cambiar |
|---|---|
| Alguien se mata a propósito justo después de volver del duelo (en los segundos en que se recuerda el último golpe) y la muerte se le apunta al rival. Sirve para regalar kills | BowlClans y BowlSeasons |
| Dos jugadores de clanes en guerra hacen un duelo: los tótems y anillos que gasten cuentan para la guerra | BowlClans |

## Cómo se pregunta

`net.bowlmc:bowlduels-api:0.1.0`, `compileOnly`, publicado en mavenLocal con `./gradlew publishToMavenLocal`. En
`plugin.yml`, `softdepend: [BowlDuels]`, **menos en BowlClans**: ahí haría que BowlDuels cargara antes y dos del mismo clan
no podrían pelear en un duelo. BowlClans encuentra la api sin declararla.

```java
var duels = Bukkit.getServicesManager().load(BowlDuelsApi.class);   // null si no está
boolean skip = duels != null && duels.inDuel(victim.getUniqueId());
```

El servicio se pide cuando hace falta, no al arrancar: BowlDuels carga después que BowlClans.

## Qué cambia en cada uno

Hecho el 31 de diciembre de 2026: BowlSeasons `883f315` y BowlClans `7961a61`. Usan `isArena` y no `inDuel`, y olvidan los
golpes de antes al entrar y al salir.

**BowlClans**

- `PointsListener.onDamage`: si `inDuel(victim)`, no llamar a `credit.hit`.
- `WarListener.onHit`: si `inDuel(victim)`, no apuntar el golpe. Con eso `onTotem` y `ring` tampoco encuentran
  atacante, así que no hay que tocarlos.

**BowlSeasons**

- `PlayerListener.onDamage`: si `inDuel(victim)`, no llamar a `credit.hit`.

**BowlNameTags, BowlTrade, BowlToken, BowlItems**: nada. BowlTrade no abre en la arena porque ahí no hay comandos ni se
abren menús de otros plugins.

## Scripts

Los scripts que devuelven o gastan objetos al usarlos en combate (manzanas infinitas, anillos) siguen funcionando
dentro de la arena. Si se quiere que en los duelos no, basta con mirar el mundo: `if world of player is "duels": stop`.

## Lista de comandos permitidos

Si el servidor usa una lista de comandos permitidos, hay que añadir `duel` y `duelo`.

## PvPManager

BowlDuels cancela su aviso de combate dentro de la arena, por reflexión (`PlayerTagEvent` y `PlayerCombatLogEvent`,
probado con la 4.0.22). Si una versión nueva cambia esas clases, sale un aviso en la consola al arrancar.
