# BowlDuels

Duelos 1 contra 1 para Paper 1.21.4 (Java 21), con kit o con el inventario propio, apuestas en coins y arenas que se
construyen y se limpian solas.

> **Guía del plugin:** https://claude.ai/artifact/8WosHG2K1mcqKyb96rodTn (artefacto privado de BowlMC)

- [Diseño y decisiones](docs/design.md)
- [Qué tienen que cambiar los otros plugins](docs/integracion.md)

## Jugadores

| Comando | Qué hace |
|---|---|
| `/duel <jugador>` | Abre el menú para retarlo. Si él ya te había retado, enseña su reto |
| `/duel aceptar <jugador>` / `rechazar` | Ver las condiciones y aceptar, o decir que no |
| `/duel rendirse` | Perder el duelo, o salir de la cola |
| `/duel premios` | Recoger lo que no te cupo |

## Admin

| Comando | Qué hace |
|---|---|
| `/duel kit guardar <nombre> [icono]` | Guarda lo que llevas encima. El icono es lo que tienes en la mano |
| `/duel kit icono`, `cargar`, `borrar`, `lista` | `cargar` te pone el kit para cambiarlo y volver a guardarlo |
| `/duel arena crear-todas` | Construye dos arenas de cada tema de la configuración |
| `/duel arena crear <nombre> <tema>` | Construye una |
| `/duel arena editar <nombre>` | La cierra y te lleva. Se retoca a mano (en creativo) |
| `/duel arena guardar <nombre>` | La guarda como está y la abre |
| `/duel arena salida1` y `salida2 <nombre>` | Donde aparece cada jugador: donde estás tú |
| `/duel salida` | A dónde va quien no tiene sitio al que volver. Conviene ponerla en el spawn |
| `/duel anular <jugador>` | Para un duelo sin ganador y devuelve las coins |
| `/duel recargar` | Vuelve a leer `config.yml` y los textos |

| Permiso | Quién | Para |
|---|---|---|
| `bowlduels.use` | todos | usar `/duel` |
| `bowlduels.admin` | op | lo de admin |
| `bowlduels.arena` | op | entrar y construir en el mundo de las arenas |

## Instalar

1. El servidor necesita Vault y un plugin de economía para las apuestas, y la licencia en `plugins/licencia.key`.
2. Copiar `BowlDuels-<versión>-obf.jar` a `plugins` y **reiniciar** (no `/reload`). Crea el mundo `duels`.
3. En `plugins/BowlDuels/config.yml`, `small-caps: true` si el servidor escribe así. `/duel recargar`.
4. En el spawn, `/duel salida`. Después `/duel arena crear-todas` (unos 20 segundos).
5. Ponerse cada kit y `/duel kit guardar <nombre>`.
6. Si hay lista de comandos permitidos, añadir `duel` y `duelo`.

## Quitarlo o volver atrás

1. Que no haya nadie en un duelo. Con el servidor parado bien (`stop`), a cada uno se le devuelve lo suyo.
2. Los que tengan algo en `/duel premios` tienen que recogerlo antes: vive en `duels.db`.
3. Si el servidor se **cayó** a mitad de un duelo, arrancar una vez con el plugin y que esos jugadores entren antes de
   quitarlo. El suyo está en `duels.db`.
4. Quitar el jar. La carpeta `plugins/BowlDuels` y el mundo `duels` se pueden dejar: no molestan.

## Datos

`plugins/BowlDuels`: `config.yml`, textos, `kits.yml`, `arenas.yml`, `arenas/*.nbt`, `duels.log` (una línea por duelo,
para reclamaciones) y `duels.db`.

**No borres `duels.db` ni lo cambies por una copia vieja con el servidor en marcha.** Si restauras una copia del
servidor, restaura juntos `duels.db`, los datos de jugadores (`world/playerdata`) y los de la economía: son los tres
sitios que tienen que cuadrar.

## Desarrollo

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./gradlew test assemble
```

Necesita BowlKit 0.1.0 en mavenLocal y la línea `bowl.license.publicKey` (ver el README de BowlKit). El jar que se
instala es el `-obf`. `./gradlew publishToMavenLocal` publica `bowlduels-api`.
