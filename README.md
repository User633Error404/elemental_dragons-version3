# Dragones Elementales (Fabric 1.21.1)

Dragones de **fuego, hielo y electricidad** con arte, modelo y código propios (inspirados en el género, sin copiar
ningún recurso de otros mods): huevos que eclosionan, crías que crecen en 4 etapas, doma, órdenes, monturas con
vuelo libre, aliento controlable, armas y herramientas, y armaduras de piel.

## Compilar
JDK 21 + Gradle 8.8 (`gradle build`) o con GitHub Actions. El jar queda en `build/libs/elemental_dragons-0.3.1.jar`
(el que **no** termina en `-sources`).

## Instalar
Carpeta `mods` de Fabric 1.21.1: **Fabric API** + **GeckoLib 4.7.x** + este jar.

## Reyes dragón (jefes)
Tres jefes gigantes con **cinemática de presentación**, barra de vida y 3 fases de combate. No se pueden domar.

| Rey | Se invoca con | Habilidades |
|---|---|---|
| **Pyrorax, Rey del Fuego** | Sello del Rey del Fuego: 4 sangre + 4 lingotes de acero de dragón de fuego + estrella del Nether (`BIB/INI/BIB`) | Aliento de fuego potenciado, lluvia de meteoritos que explotan |
| **Talassor, Rey del Agua** | Sello del Rey del Agua: 4 sangre + 4 lingotes de acero de dragón de hielo + corazón del mar | Chorro de agua, ola que empuja y daña, tormenta de rayos, remolino que arrastra |
| **Arcanus, Rey Elemental** | Sello del Rey Elemental (sin forma): corazón del Rey del Fuego + corazón del Rey del Agua + 4 sangre de rayo + estrella del Nether + 2 lingotes de acero de dragón de rayo | Cambia de elemento cada 14 s: meteoritos, ventisca o tormenta de rayos |

Usa el sello con clic derecho sobre un bloque **al aire libre** (no funciona en pacífico). Cada rey suelta su **corazón**,
pieles, escamas, huesos, sangre y huevos. Son inmunes a fuego, hielo, rayos y explosiones.

## Cómo jugar
### Conseguir un dragón
- **Huevos** (pestaña creativa o botín de dragones adultos, 20 %): colócalos y espera. Cada uno exige su entorno:
  - Fuego: cerca de fuego, fogata o lava.
  - Hielo: cerca de nieve o hielo.
  - Electricidad: al aire libre bajo una tormenta.
  Se agrietan por etapas y al eclosionar la cría se vincula al jugador más cercano.
- **Dragones salvajes** (adultos, aparecen de forma muy rara): se doman con el **Reclamo de dragón** cuando tienen
  menos del 30 % de vida. Las crías/jóvenes salvajes se doman dándoles carne (la favorita da más probabilidad):
  fuego = cerdo/vaca, hielo = pescado, electricidad = pollo/conejo.

### Crecimiento
Cría → joven → subadulto → adulto. La carne acelera el crecimiento y cura. El **Elixir de crecimiento** sube una etapa.
Se puede montar desde la etapa de subadulto.

### Controles
- Mano vacía: montar. **Agacharse + mano vacía**: sentar / seguir.
- **Bastón de dragón** (clic derecho sobre el dragón): cambia la orden (seguir / explorar / quedarse).
- **Flauta de dragón** (clic derecho en el aire): llama a todos tus dragones cercanos.
- Montado: **W/A/S/D** mueven (en vuelo, hacia donde miras) · **Espacio** despegar y subir · **Ctrl** bajar ·
  **R** aliento (tecla configurable) · **Shift** desmontar (recibes caída lenta).

### Crafteos
| Objeto | Receta |
|---|---|
| Armaduras de piel | casco `SSS/SCS`, peto `S_S/SCS/SSS`, grebas `SSS/SCS/S_S`, botas `SCS/S_S` (S = piel, C = escama) |
| Lingote de acero de dragón | lingote de hierro + sangre + escama del mismo elemento (sin forma) |
| Espada / pico / hacha / pala / azada de acero de dragón | lingotes + palos (formas de vanilla) |
| Herramientas de hueso de dragón | huesos de dragón + palos |
| Bastón | cualquier escama arriba + 2 huesos |
| Reclamo (x2) | hueso + escama + sangre (cualquier elemento) |
| Flauta | 2 huesos + sangre |
| Elixir de crecimiento | botella de cristal + sangre + manzana dorada |

Los dragones sueltan pieles, escamas, **huesos** y **sangre** (según su edad).

### Efectos elementales
- Espadas y hachas de acero de dragón: fuego prende, hielo congela y ralentiza, electricidad invoca rayos (18 %).
- Set completo de piel: fuego = resistencia al fuego; hielo = sin congelación + resistencia; electricidad =
  velocidad + inmunidad a rayos. Además, los dragones de ese elemento no te atacan ni te dañan con su aliento.
