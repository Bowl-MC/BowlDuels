# BowlDuels: diseño

Encargo: sección 7 bis del diseño de la suite (aprobada por Miguel y Alejandro el 31-dic-2026). Aquí está cómo se
hace. **[decisión]** marca lo que he elegido yo y se puede cambiar.

## Qué ve el jugador

1. `/duel <nick>` abre un menú: elige un kit o "inventario propio", pone la apuesta en coins si quiere y reta.
2. El otro recibe el reto con dos botones. Al aceptar ve un menú con las condiciones y confirma.
3. Se retienen las coins y, si hay arena libre, los dos aparecen en los extremos. Si no, esperan en cola.
4. Cuenta atrás, pelea y vuelta al sitio exacto donde estaba cada uno, con todo como lo tenía.

| Modo | Con qué se pelea | Qué pasa al acabar |
|---|---|---|
| Kit | copia del kit que guardó un admin | cada uno recupera lo suyo |
| Inventario propio | lo que lleva puesto | quien gana se queda con lo del otro. Se avisa y confirman los dos |

En los dos modos se puede apostar coins. Desconectarse, ser expulsado o baneado es perder.

## La idea que sostiene todo: nadie muere

El golpe mortal se cancela y acaba el duelo. No hay `PlayerDeathEvent`, así que no suman ni la estadística del juego,
ni BowlClans, ni BowlSeasons, ni los scripts de muerte, sin tocar ninguno. Lo que no se puede tapar desde aquí
(tótems en una guerra de clanes, matarse a propósito nada más volver) está en `integracion.md`.

- El golpe se mira en prioridad MONITOR, cuando los demás ya han decidido: un anillo o un tótem salvan igual.
- Al volver se borra el último atacante que recuerda el juego.
- Si algo mata sin golpe (`setHealth(0)`), la muerte se cancela en LOWEST.

## Que no se pierda ni se duplique nada

El inventario vive en el `.dat` del jugador, los datos del duelo en la base de datos y las coins en otro plugin. Los
tres se guardan en momentos distintos, así que un corte puede dejarlos descuadrados. Reglas:

1. **Antes de tocar nada** se guarda el estado previo de los dos y se espera a que esté escrito.
2. **El `.dat` lleva el número del último duelo ya devuelto** (datos ocultos del jugador, dentro del mismo archivo que
   el inventario). Al entrar se compara con la base: si le falta uno, se le pone el estado guardado; si ya lo tiene,
   no se toca. Así se devuelve una sola vez, caiga cuando caiga el servidor.
3. **Inventario propio:** el resultado de los dos se escribe en una sola transacción y solo después se mueve. Si se cae
   antes, el duelo no ha existido; si se cae después, cada uno recibe el resultado al entrar.
4. **Lo que no cabe** al ganador, y lo que otro plugin le dé a alguien en mitad de un duelo (una compra), va a
   `/duel premios`. Los objetos del kit llevan una marca oculta para distinguirlos.
5. Durante los milisegundos en que se guarda, el jugador no puede moverse ni tocar nada.

### Coins

Cada movimiento es una línea en un libro: `QUEUED`, `TRYING` (con el saldo que había) y `DONE`. Al arrancar tras
una caída, los duelos sin terminar se anulan y se devuelve lo retenido. Si una línea se quedó en `TRYING`, el saldo
dice si llegó a hacerse. Un pago que falla se reintenta, nunca se da por hecho.

## Fases

`ESPERA` (coins retenidas, cola) > `ENTRADA` (se guarda el estado) > `CUENTA` > `PELEA` > `FINAL` (3 s) > cerrado.

- **[decisión]** Si los dos se desconectan con menos de medio segundo de diferencia, es una caída de la red: se anula.
- **[decisión]** Límite de 10 minutos. Si nadie gana, empate: las coins vuelven y, con inventario propio, cada uno se
  queda con lo que le quede. No se rebobina, porque así un vale o una nota de coins gastados en la arena volverían.
- **[decisión]** Tras una caída del servidor sí se rebobina, también con inventario propio.
- **[decisión]** Con inventario propio, si a alguien le falta algo que llevaba al confirmar, no empieza.
- **[decisión]** En la cola, si a uno le toca y está en combate o muerto, pasa el siguiente y él espera.
- Todos empiezan con la vida y la comida llenas y sin efectos. Al volver recuperan la vida, comida, efectos y
  experiencia de antes: un duelo no cura ni gasta.

## Combate y gente de fuera

- No se reta, acepta ni empieza en combate: lo que diga PvPManager o un golpe entre jugadores reciente.
- En la cuenta atrás se puede ordenar el inventario (con el kit ya puesto), pero no tirar, usar ni comer nada.
- PvPManager no marca combate dentro del duelo (se cancela su aviso). Si no, mataría al que se desconecta y soltaría
  sus cosas.
- El fuego amigo de los clanes no se aplica entre los dos del duelo. Solo se deshace lo cancelado hasta la prioridad
  LOW; las habilidades de los scripts, que van después, siguen valiendo.
- En el mundo de arenas solo están quienes pelean y quien tenga `bowlduels.arena`. A los demás se les cancela el
  teletransporte y, si aparecen, se les saca.
- Dentro no hay comandos (salvo los de la lista), cofres, menús de otros plugins ni teletransportes fuera de la arena.
- Bloques: solo se rompe lo puesto en el duelo. Con inventario propio solo se coloca lo de una lista corta.

## Arenas

- **[decisión]** Mundo vacío propio que crea y carga el plugin, con las arenas separadas 128 bloques.
- **[decisión]** `/duel arena crear-todas` construye las 10 (5 temas, 2 de cada uno, 20 x 50) con los bloques de la
  configuración, para jugar desde el primer día. Miguel las retoca o las rehace: `editar`, construir y `guardar`.
- `guardar` hace una plantilla (`.nbt` normal de Minecraft). Al acabar cada duelo se compara bloque a bloque con ella y
  se corrige lo que cambió, repartido en ticks. Arregla fuego, agua y explosiones sin seguir cada evento.
- Al arrancar se repasan todas con su plantilla antes de abrirlas (menos de 3 s para 10 arenas, repartido en ticks). Así
  da igual en qué momento se cayera el servidor o qué chunks llegó a guardar.

## Kits

`/duel kit guardar <nombre>` guarda lo que llevas, con icono propio. Son copias: un kit no se gasta.

## Datos y hilos

- SQLite. **[decisión]** Sin MySQL: son datos de recuperación de este servidor y no hay nada que compartir.
- Un solo hilo propio, el de BowlKit. `kits.yml`, `arenas.yml` y las plantillas también se escriben ahí.
- Al apagar bien el servidor, a cada uno se le devuelve lo suyo antes de cerrar y el duelo queda anulado.

## Piezas

| Paquete | Qué |
|---|---|
| `domain` | reglas puras, con pruebas: coins, libro, región, plano de arena, objetos ajenos, cola, retos |
| `storage` | la base de datos |
| `player` | guardar y devolver el estado de un jugador, premios |
| `arena` | mundo, plantillas, construcción y limpieza |
| `duel` | el duelo de principio a fin |
| `listener`, `gui`, `command`, `hook` | bordes con el juego y con otros plugins |
| `api` | `inDuel(uuid)` e `isArena(location)`, sin ofuscar |
