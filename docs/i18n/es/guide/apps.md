# Apps de Android

Tus otras apps viven en el dock, en el cajón **Todas las apps** (el último ícono del dock), en los resultados de búsqueda, en los widgets y, en la cuadrícula de íconos, como íconos propios. Se comportan igual en todos lados: se abren en la pantalla que elegiste, y <kbd>Y</kbd> sobre cualquiera abre el mismo menú.

## El menú de la app

Presiona <kbd>Y</kbd> sobre cualquier app para abrirla, moverla, renombrarla u ocultarla.

| Acción | Qué hace |
| --- | --- |
| Abrir | Abre la app en su pantalla (indicada a la derecha) |
| Abrir en la pantalla de arriba / Abrir en la pantalla de abajo | La abre en la otra pantalla solo esta vez |
| Abrir siempre en | Predeterminado, Pantalla de arriba o Pantalla de abajo; <kbd>A</kbd> muestra las tres, <kbd>◀</kbd> / <kbd>▶</kbd> las recorren |
| Agregar al inicio / Quitar del inicio | Pone la app en la cuadrícula de íconos, o la quita |
| Fijar en el dock / Desfijar del dock | Lo mismo para el dock |
| Renombrar | Un nombre tuyo; bórralo para volver al nombre de la app |
| Elegir ícono | Una imagen de Archivos o Galería de Tandem, o un ícono de sistema de tus paquetes de tema |
| Tratar como juego | Agrega la app al sistema Juegos Android (tiempo de juego, arte, Seguir jugando) |
| Ocultar del cajón | La deja fuera de Todas las apps |
| Información de la app, Desinstalar… | Las pantallas propias de Android |

El menú del dock también puede mover la app a la izquierda o a la derecha. Los nombres e íconos que elijas se ven en todos los lugares donde aparece la app, Juegos Android incluido.

## Todas las apps

Todas tus apps en un lugar propio: el último ícono del dock. La app en la que estás se ve en grande en la otra pantalla.

- **Buscar**, arriba (o <kbd>X</kbd>), abre el teclado en pantalla; la lista se va filtrando mientras escribes.
- **Fijadas** y **Recientes** van primero; después, el resto en grupos: video y música, web y redes, emuladores y más.
- **Mostrar apps ocultas** aparece en cuanto ocultas una; las apps ocultas se ven atenuadas hasta que lo vuelves a desactivar.
- Cuando una búsqueda no encuentra nada, un botón la borra (o muestra las apps ocultas, si coincide una oculta).

## Elegir una pantalla para las apps

Si no tiene una elección propia, una app se abre en la pantalla desde la que la inicias:

- si la tocas en la pantalla de abajo, se abre en la de abajo; si la tocas en la de arriba, en la de arriba;
- con el mando, se abre en la pantalla donde está la biblioteca (la de abajo mientras las pantallas están intercambiadas).

Para cambiarlo:

- **Ajustes › Dos pantallas › Las apps abren en** define otro predeterminado (Arriba o Abajo) para todas las apps.
- **Abrir siempre en**, en el menú de una app, manda sobre ambos.

Los juegos tienen sus propias reglas: un juego Android se abre en la pantalla elegida para el juego (<kbd>Y</kbd> › **Editar** › **Jugar** › **Iniciar en**), si no, en la de su menú de app, y si no, en la de su sistema.

### Mover una app abierta

Android devuelve una app que ya está abierta a la pantalla donde está, así que para moverla necesitas una de estas:

- **Mantén Atrás** un momento (unos 0,6 s) con la app al frente. Se mueve a la otra pantalla y desde entonces se abre ahí; mantén Atrás otra vez antes de 10 segundos para deshacer las dos cosas. Una pulsación corta es un Atrás normal.
- En el panel propio de la pantalla de abajo (que aparece cuando no se puede mostrar la biblioteca, mira abajo), toca **Mover *app* aquí**.
- **Abrir en la pantalla de arriba** (o **de abajo**), o una pantalla que elegiste, mueve la app si estaba abierta en la equivocada.

Mover es un **intercambio**. Una app que sube manda lo que estaba arriba a la pantalla de abajo: otra app baja, y la biblioteca de Tandem aparece ahí abajo, lista para usar. Si la app baja, la biblioteca vuelve arriba.

> [!IMPORTANT]
> Mover requiere [acceso al dispositivo](resume.md), y mantener Atrás requiere el servicio Botón Home del mando (**Ajustes › Controles › Mandos conectados**).

Los juegos nunca se mueven al mantener Atrás, a menos que **Ajustes › Dos pantallas › Mantener Atrás para mover** esté en **Apps + juegos**; **Desactivado** apaga el atajo.

### La biblioteca en la pantalla de abajo

Mientras una app ocupa la pantalla de arriba, la pantalla de abajo muestra la biblioteca de Tandem (Tandem tiene que ser la app de inicio). Tócala para llevarte el mando ahí.

- Lo que inicies desde ella sigue las reglas de siempre: un juego toma la pantalla de arriba por encima de la app, y una app se abre en la pantalla de abajo a menos que su propia pantalla esté en Arriba.
- **Mantener Atrás** las vuelve a intercambiar, y <kbd>Home</kbd> deja todo como siempre.
- Sin la biblioteca (si Tandem no está corriendo), la pantalla de abajo ofrece **Volver a Tandem**, que baja la app en vez de cerrarla, y **Apps de Android**.

## Dónde se guarda

Las elecciones por app se guardan en `app-prefs.json`, junto a los demás datos de Tandem. **Ajustes › Tandem › Tus datos › Respaldar** las guarda con **Sistemas y emuladores**.
