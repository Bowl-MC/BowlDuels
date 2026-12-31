# BowlDuels

Duelos 1 contra 1 para Paper 1.21.4 (Java 21), con kit o con el inventario propio, apuestas de objetos y coins, y arenas
que se construyen y se limpian solas.

> **Guía del plugin:** https://claude.ai/artifact/8WosHG2K1mcqKyb96rodTn (artefacto privado de BowlMC)

- [Diseño y decisiones](docs/design.md)
- [Qué tienen que cambiar los otros plugins](docs/integracion.md)

## Jugadores

| Comando | Qué hace |
|---|---|
| `/duel` | Abrir el menú: a quién retar, retos recibidos y premios |
| `/duel <jugador>` | Abre el menú para retarlo. Si él ya te había retado, enseña su reto |
| `/duel aceptar <jugador>` / `rechazar` | Ver las condiciones y aceptar, o decir que no |
| `/duel rendirse` | Perder el duelo, salir de la cola o dejar la apuesta |
| `/duel premios` | Recoger lo que no te cupo |
| `/duel ayuda` | Ver los comandos |

Lo que se escribe a medias también vale si no hay duda y solo enseña algo: `/duel prem` y `/duel recoger` abren los premios.
Si hay alguien conectado que se llama así, se le reta a él.

### Apuestas

En el menú del reto se elige si el duelo lleva apuesta. Si la lleva, al aceptar se abre a los dos un menú partido en dos,
como el de `/trade`:

- Cada uno pulsa objetos de su inventario (clic derecho, de uno en uno) y escribe sus coins en el chat. Caben 20 huecos
  por lado, y se puede no poner nada si el otro pone algo.
- Cualquier cambio quita los "listo" de los dos y bloquea el botón unos segundos.
- Con los dos listos hay una cuenta atrás. Al acabar se retira todo y empieza el duelo. Si no hay arena libre, no se
  mueve nada y el menú sigue abierto.
- Quien gana se lo lleva todo. Si no gana nadie, cada uno recupera lo suyo. Lo que no quepa va a `/duel premios`.
- Cerrar el menú, desconectarse, entrar en combate o irse a un mundo cerrado lo cancela sin mover nada.

## Admin

| Comando | Qué hace |
|---|---|
| `/duel kit guardar <nombre>` | Guarda lo que llevas encima. Vale cualquier nombre, con espacios y colores. Si el kit ya existe cambia lo que trae; escrito sin colores, conserva los que tenía |
| `/duel kit nombre <kit> <nombre>` | Cambia solo cómo se ve |
| `/duel kit icono <kit>` | El icono pasa a ser lo que llevas en la mano, con su textura |
| `/duel kit cargar <kit>` | Te pone el kit para cambiarlo y volver a guardarlo (con el inventario vacío) |
| `/duel kit borrar <kit>`, `/duel kit lista` | Borrar uno y ver todos |
| `/duel arena crear-todas` | Construye dos arenas de cada tema de la configuración |
| `/duel arena crear <nombre> <tema>` | Construye una |
| `/duel arena editar <nombre>` | La cierra y te lleva. Se retoca a mano (en creativo) |
| `/duel arena guardar <nombre>` | La guarda como está y la abre |
| `/duel arena salida1` y `salida2 <nombre>` | Donde aparece cada jugador: donde estás tú |
| `/duel salida` | A dónde va quien no tiene sitio al que volver. Conviene ponerla en el spawn |
| `/duel anular <jugador>` | Para un duelo sin ganador y devuelve lo apostado |
| `/duel recargar` | Vuelve a leer `config.yml` y los textos |

### Nombres e iconos de los kits

- El nombre se ve tal como se escribe, sin pasarlo a small caps. Colores: `&c`, `&#FF5555` o MiniMessage
  (`<gradient:#FF5F6D:#FFC371>Clasic</gradient>`). Solo da formato: clic, hover y demás se quitan.
- Las órdenes usan su identificador, que sale del nombre sin colores (`Clasic Nivel 19` es `clasic_nivel_19`) y es lo que
  sugiere el tabulador. También entienden el nombre que se ve.
- Un kit nuevo toma como icono lo que tienes en la mano o, con la mano vacía, su primera arma.
- En `kits.yml`, cada kit tiene `name` (el texto escrito), `icon-item` (el objeto, en base64), `icon` (solo el material, para
  las versiones de antes) e `items`. Los archivos sin `name` ni `icon-item` se leen igual.

| Permiso | Quién | Para |
|---|---|---|
| `bowlduels.use` | todos | usar `/duel` |
| `bowlduels.admin` | op | lo de admin |
| `bowlduels.arena` | op | entrar y construir en el mundo de las arenas |

## Instalar

1. El servidor necesita Vault y un plugin de economía para apostar coins (los objetos no lo necesitan), y la licencia en `plugins/licencia.key`.
2. Copiar `BowlDuels-<versión>-obf.jar` a `plugins` y **reiniciar** (no `/reload`). Crea el mundo `duels`.
3. En `plugins/BowlDuels/config.yml`, `small-caps: true` si el servidor escribe así. `/duel recargar`.
4. En el spawn, `/duel salida`. Después `/duel arena crear-todas` (unos 20 segundos).
5. Ponerse cada kit y `/duel kit guardar <nombre>`.
6. Si hay lista de comandos permitidos, añadir `duel` y `duelo`.

## Actualizar desde una versión sin apuestas de objetos

Al arrancar cambia `duels.db` a la versión 2. La anterior ya no la abre, así que **copia antes `duels.db`** (con el
servidor parado, o junto a `duels.db-wal`) por si hay que volver atrás. A `config.yml` se le añaden solas las claves nuevas.
Los textos nuevos salen del jar, pero los que ya estén en `messages_es.yml` del servidor se respetan: para ver los
retocados, quita ese archivo si no lo has cambiado (se vuelve a crear solo).

## Quitarlo o volver atrás

1. Que no haya nadie en un duelo. Con el servidor parado bien (`stop`), a cada uno se le devuelve lo suyo.
2. Los que tengan algo en `/duel premios` tienen que recogerlo antes: vive en `duels.db`.
3. Si el servidor se **cayó** a mitad de un duelo, arrancar una vez con el plugin y que esos jugadores entren antes de
   quitarlo. El suyo está en `duels.db`.
4. Quitar el jar. La carpeta `plugins/BowlDuels` y el mundo `duels` se pueden dejar: no molestan.

## Datos

`plugins/BowlDuels`: `config.yml`, textos, `kits.yml`, `arenas.yml`, `arenas/*.nbt`, `duels.log` (una línea por duelo,
con lo que apostó cada uno, y otra al empezar si hay apuesta, para reclamaciones) y `duels.db`.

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
