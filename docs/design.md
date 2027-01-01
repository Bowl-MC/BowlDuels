# BowlDuels: diseño

Encargo: sección 7 bis del diseño de la suite (aprobada por Miguel y Alejandro el 31-dic-2026). Aquí está cómo se
hace. **[decisión]** marca lo que he elegido yo y se puede cambiar.

## Qué ve el jugador

1. `/duel` abre el menú principal: las cabezas de quienes pueden pelear ahora, los retos recibidos y los premios. Con
   `/duel <nick>` se va directo a preparar el reto: con qué se juega, si hay apuesta o no, y retar.
2. El otro recibe el reto con dos botones en el chat, y también lo ve en su menú. Al abrirlo ve las condiciones y acepta.
3. Con apuesta se abre a los dos el menú para decidirla. Sin ella, o cuando los dos la aceptan, aparecen en los extremos de
   una arena. Sin apuesta, si no hay arena libre esperan en cola.
4. Cuenta atrás, pelea y vuelta al sitio exacto donde estaba cada uno, con todo como lo tenía.

| Modo | Con qué se pelea | Qué pasa al acabar |
|---|---|---|
| Kit | copia del kit que guardó un admin | cada uno recupera lo suyo |
| Inventario propio | lo que lleva puesto | quien gana se queda con lo del otro. Se avisa y confirman los dos |

En los dos modos se pueden apostar objetos y coins. Desconectarse, ser expulsado o baneado es perder.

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

### Objetos apostados

Sección aparte porque salen del inventario **antes** de que empiece el duelo y no vuelven con él.

1. Mientras se decide, el menú solo enseña copias. No hay nada que devolver si se cancela.
2. Al acabar la cuenta atrás se comprueban saldo y arena, se reserva la arena, los dos quedan quietos y se retienen las
   coins.
3. En **una sola escritura** van el estado previo de los dos, ya **sin** lo apostado, y lo apostado aparte (tabla
   `stakes`, en `HELD`). En el inventario de verdad sigue estando.
4. Con eso escrito, en un mismo tick se vuelve a comprobar que lo llevan todo y se retira. Si falta algo, nadie pierde
   nada y consta como `VOID`.
5. Al acabar, la misma escritura que guarda el resultado pone lo apostado en los premios de quien gana (o de cada dueño)
   y lo marca `GIVEN`. Después se entrega desde los premios, que ya saben no salir dos veces.

| Se cae el servidor | Qué recibe cada uno |
|---|---|
| Decidiendo, o antes de la escritura del paso 3 | no ha pasado nada: los objetos siguen en su `.dat` |
| Entre el paso 3 y el final | el estado sin lo apostado, y lo apostado en `/duel premios` |
| Después del final | el resultado. Lo de quien gana sigue en `/duel premios` si su `.dat` no llegó a guardarse |

**[decisión]** La escritura va antes de tocar el inventario, y no al revés: si se quitara primero y el servidor se cayera
antes de escribir, un autoguardado en medio perdería los objetos.

Si no se puede apuntar que un duelo no llegó a empezar, se insiste cada 30 segundos: si constara como cortado, al arrancar
se devolvería una apuesta que nunca salió del inventario.

### Coins

Cada movimiento es una línea en un libro: `QUEUED`, `TRYING` (con el saldo que había) y `DONE`. Al arrancar tras
una caída, los duelos sin terminar se anulan y se devuelve lo retenido. Si una línea se quedó en `TRYING`, el saldo
dice si llegó a hacerse. Un pago que falla se reintenta, nunca se da por hecho.

## Fases

`APUESTA` (solo si la hay) > `ESPERA` (coins retenidas, cola) > `ENTRADA` (se guarda el estado) > `CUENTA` > `PELEA` > `FINAL` (3 s) > cerrado.

- **[decisión]** Si los dos se desconectan con menos de medio segundo de diferencia, es una caída de la red: se anula.
- **[decisión]** Sin límite de tiempo (`duel.limit-minutes: 0`, lo pidió Miguel el 1-ene-2027; antes eran 10 minutos). Quien
  quiera parar usa `/duel rendirse`, y el staff `/duel anular`. Si se pone un límite y nadie gana, empate: lo apostado vuelve y, con inventario propio, cada uno se
  queda con lo que le quede. No se rebobina, porque así un vale o una nota de coins gastados en la arena volverían.
- **[decisión]** Tras una caída del servidor sí se rebobina, también con inventario propio.
- **[decisión]** Con inventario propio, si a alguien le falta algo que llevaba al confirmar, no empieza.
- **[decisión]** En la cola, si a uno le toca y está en combate o muerto, pasa el siguiente y él espera.
- **[decisión]** Un duelo con apuesta no entra en la cola: si no hay arena, el menú sigue abierto y se acepta otra vez.
  Así nadie se queda con sus cosas retenidas esperando.
- **[decisión]** Uno puede no poner nada, pero no los dos: para eso está el duelo sin apuesta.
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

`/duel kit guardar <nombre>` guarda lo que llevas. Son copias: un kit no se gasta.

- **Identificador y nombre van aparte.** El identificador va a la base de datos, a `duels.log` y a las órdenes, y no cambia.
  El nombre es libre y sin límite de letras. Solo se rechaza el que se queda en nada sin los colores.
- Los nombres se juntan con los textos del plugin, así que `<kit>` sale con sus colores en cualquier mensaje o menú. Van
  entre `<cmd>` para que no pasen a small caps, y con las etiquetas cerradas para no teñir lo que venga detrás.
- **[decisión]** Al cambiar un nombre, si la primera palabra es un identificador, ese es el kit. Si no, el nombre visible más
  largo que encaje. Dos kits no pueden leerse igual.
- El icono es una copia del objeto con su aspecto (modelo, cara) y sin nombre, descripción, encantamientos ni datos ocultos,
  para que ningún otro plugin lo confunda con el de verdad.
- **[decisión]** Caben 20 kits: con el inventario propio son 21, tres filas de siete.

## Menús

Todos con el mismo aspecto (`WarmMenu`): cristales marrones, naranjas y amarillos con una onda que sale del centro, como
en `/token`. Lo elegido va rodeado de verde, porque el brillo no se ve en las cabezas ni en algunas texturas. Nada depende
del clic derecho: es un atajo de un botón que también está.

| Menú | Huecos |
|---|---|
| Principal (6 filas) | 4 tú, con tus victorias y derrotas. Filas 2 a 4: a quién retar, 21 por página. Fila 5: retos recibidos, sobre verde. 45 y 53 páginas, 47 cómo funciona, 49 premios, 51 cerrar |
| Preparar (6 filas) | 0 volver. 3, 4 y 5 las dos cabezas. 18 paso 1 y, en las filas 2 a 4, los kits centrados con el inventario propio al final. 26 ver qué trae. 36 paso 2, 39 sin apuesta, 41 con apuesta. 45 paso 3, 49 retar |
| Contestar (5 filas) | 3, 4 y 5 las dos cabezas. 20 aceptar, 22 con qué se juega, 24 rechazar, 40 ver qué trae |
| Confirmar inventario propio (3 filas) | 11 sí, 13 qué te juegas, 15 no |
| Premios (6 filas) | 4 cuántos. Filas 2 a 5: los objetos, 28 por página. 45 volver, 47 y 51 páginas, 49 recoger todo |
| Apuesta (6 filas) | Cuatro columnas a cada lado y la del centro con la onda, que pasa a verde en la cuenta atrás. 45 aceptar, 46 coins, 47 tu cabeza, 48 cancelar, 50 cómo funciona, 51 a 53 lo del rival |

- La lista solo enseña a quien puede pelear en ese momento. Si deja de poder con el menú abierto, el clic avisa y lo pone
  al día.
- Las victorias y derrotas salen de `duels`, que no se borra nunca. Se leen en el hilo de datos con el menú ya abierto.

## Datos y hilos

- SQLite. **[decisión]** Sin MySQL: son datos de recuperación de este servidor y no hay nada que compartir.
- Un solo hilo propio, el de BowlKit. `kits.yml`, `arenas.yml` y las plantillas también se escriben ahí.
- Al apagar bien el servidor, a cada uno se le devuelve lo suyo antes de cerrar y el duelo queda anulado.

## Piezas

| Paquete | Qué |
|---|---|
| `domain` | reglas puras, con pruebas: coins, libro, región, plano de arena, objetos ajenos, retos, lo ofrecido y los "listo" |
| `storage` | la base de datos |
| `bet` | el menú de la apuesta. No mueve nada: le pide al duelo que empiece |
| `player` | guardar y devolver el estado de un jugador, premios |
| `arena` | mundo, plantillas, construcción y limpieza |
| `duel` | el duelo de principio a fin |
| `listener`, `gui`, `command`, `hook` | bordes con el juego y con otros plugins |
| `api` | `inDuel(uuid)` e `isArena(location)`, sin ofuscar |
