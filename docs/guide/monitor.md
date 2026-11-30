# Tandem Monitor

**Tandem Monitor** tells you how a game really runs: the frame rate that reached the screen, how even it is, and what
holds it back. It shows on the bottom screen while you play, is what the Thor's middle button opens (with the
handheld's own switches beside it), and lives in **System › Monitor** too.

![Tandem's panel on the bottom screen during a made-up game, Puddle Hop: its cover and title with Live and Cool chips and Pip in the corner; 54 of 60 display fps marked Behind; the Refresh rate 60 Hz, Performance and Fan "Smart · 53%" chips; the verdict "Behind, with GPU and CPU to spare: it waits" over a graph of frame times with every ninth bar in peach (judder 5.4 ms, 12% off-beat); eight cards for frame time, 1% low, GPU (72%, 615 MHz), CPU (2.5 GHz), heat (47°, fan 53%), power (6.2 W), free memory and this run; and Controls, Both screens, Tandem and Close game along the bottom.](../../site/assets/screenshots/guide/monitor-bottom.webp "Tandem Monitor on the bottom screen")

## Honest numbers

An emulator's own counter can count frames it handed over, or count a held frame twice. Tandem Monitor doesn't ask the
game how it's doing; it reads what Android's display really showed.

- **Display fps** is the number of frames that reached the screen each second, from SurfaceFlinger, Android's own
  display log. It's the same figure whatever the game or emulator says.
- **Game fps** is the number of *new* frames the game made. Only the game knows whether two frames on screen were the
  same picture, so this shows only when the game tells Tandem: [Peanuts Native](switch.md#peanuts-native) builds do.
  When both show, a display rate above the game rate means some frames were shown twice.

![The monitor in Arabic for a Peanuts Native game, laid out right to left: the game's own frames, 26 of 30 a second, marked Behind, with the same chips, graph and cards.](../../site/assets/screenshots/guide/monitor-peanuts-ar.webp "Game fps from Peanuts Native, in Arabic")
- **of 30** after the big number is the rate the game is aiming for: the steady beat most of its frames keep (30 fps on
  a 60 Hz screen is every second refresh).
- **1% low** is the rate of the slowest 1 % of frames over the last 20 seconds; **Worst** is the slowest frame time
  (99th percentile). These are the hitches you feel.

### Frame times and pacing

The graph shows the last few seconds, one bar per frame, as wide as the frame lasted and as tall as its time. The
dashed line is the game's beat. **Peach bars** stayed on screen a different number of refreshes than the rest: that is
judder, the uneven feel a counter's average hides. **Judder** is how much frame times wander (in ms), with the share of
frames off the beat. The **Pacing** card counts held frames (shown longer than the beat) and stutters (more than twice
the usual time).

### The verdict

One line under the number says what holds the game back, checked in this order:

| Verdict | What it means |
| --- | --- |
| **Thermal throttling** | Android says the handheld is hot, or the GPU's top clocks are cut for heat. Cooling it down (fan to Sport) helps more than any setting. |
| **Memory pressure** | Apps are waiting for memory, or almost none is free. Close what you left open (System › Memory). |
| **Building shaders** | Peanuts+ is compiling shaders. It passes. |
| **GPU-bound at 680 MHz** | The GPU is busy 90 % of the time or more. A lower resolution or effects in the game help. **Its clock held at…** means the GPU runs well below its top speed: try a faster performance mode. |
| **CPU-bound (one thread), core 7** | One core is full while the rest idle: the game's main thread. |
| **CPU-bound (all cores)** | Every core is busy. |
| **Behind, with GPU and CPU to spare** | The game misses its beat although nothing is full: it waits on something (loading, sync, the emulator's own pacing). |
| **Uneven pacing** | The rate is fine, the rhythm isn't. |
| **Smooth** | On its beat, evenly. |

## On the bottom screen

While a game plays the bottom screen is Tandem's companion. Turn on **Frame rate while playing** (Settings › Two screens
› Tandem Monitor) for a small see-through pill at its top with the frame rate and a dot for how it goes; tap it, or
press the middle button, for the whole monitor. Closing the monitor goes back to the pill.

![The fps pill at the top of the bottom screen: a peach dot and 54 fps on a see-through dark pill.](../../site/assets/screenshots/guide/fps-pill.webp "Frame rate while playing")

The monitor draws over other apps, so Tandem needs the permission to "display over other apps". With
[Shizuku](resume.md) running Tandem gives it to itself; without it, the companion shows the monitor in its own window
instead.

## The middle button

On the Thor, the middle button opens **Tandem's panel** on the bottom screen, over anything: in a game, in Tandem or
in any other app. Press it again to close the panel. Hold it to turn the bottom screen off, as AYN's own panel does:
Tandem covers it in black, takes its touches and turns its backlight down; press it once more to bring it back.

The panel has the controller while it's open: the D-pad moves, Left and Right change a setting, <kbd>A</kbd> opens
or switches, <kbd>B</kbd> goes back (and closes from the first page), <kbd>L1</kbd> / <kbd>R1</kbd> go between the
monitor and Controls, <kbd>X</kbd> shrinks it to the pill and <kbd>Y</kbd> hands the controller back to the game while the
panel stays up. Touch works too.

During a game the bottom screen stays Tandem's companion; the middle button brings this panel over it, and takes it
away again.

The first page is the monitor: the game's cover and title with a few chips (live, and how warm the handheld is), the
real frame rate against its target and whether it keeps pace, the frame times with the target and the 1 % low, the
verdict, and eight cards: frame time, 1 % low, GPU, CPU, heat, power, memory and how long this run has gone. Out of a
game it shows the handheld instead: the time and date, battery, free space and how long it has been on. Pip sits in
the corner and pulls a face for what the numbers say: happy on pace, focused when the GPU or CPU is the limit, warm
and sweating when it runs hot, worried over memory or uneven pacing, sleepy with no game. It moves only when its face
changes, and not at all with Reduce motion.

The frame rate never blinks out: when frames stop for a moment (a pause, a loading screen, a still menu) the last
reading stays, greyed, marked *last seen*, for as long as the game is in front. When Peanuts+ stops reporting the
game's own count, its last figure stays a few seconds before the display's count takes over.

Under the header, three chips (each outlined, with a cycle mark) change at a press of <kbd>A</kbd> (or a tap): **Refresh rate** (60 or 120 Hz, AYN's "60 FPS mode"), **Performance** (Standard, Performance, High) and **Fan** (Off, Quiet, Smart, Sport, as far as the performance mode allows). A small status line on top has the time, the network's speed and the battery.

The bar at the bottom: **Controls**, **Screens** (both, bottom only, top only: each press steps it), **Tandem** (back
to Tandem, as the companion's Back does) and **Close game** (press it twice; Android's Force stop).

**Controls** has the rest: round toggles for Wi-Fi, Bluetooth, Vibration, Direct power (runs from the charger
without charging the battery), Stick lights and Clean memory (closes the apps in the background, never a game, an
emulator, the keyboard or the Home app); brightness and volume for the top and the bottom screen; **Buttons go to**
(the screen you touched last, or always the top or bottom one), **Controller style** (Standard, Xbox, off) and
**Force landscape**.

![Controls: round toggles for Wi-Fi, Bluetooth, Vibration, Direct power, Stick lights and Clean memory; brightness and volume sliders for the top and bottom screens; Buttons go to (Touched screen), Controller style (Standard) and Force landscape.](../../site/assets/screenshots/guide/monitor-controls.webp "The panel's Controls")

The switches are AYN's, set the way AYN's panel sets them, so AYN's apps see the same values. They need
[Shizuku](resume.md): Android lets only the shell change AYN's settings. Without it they can't change, and the monitor
still works.

**Settings › Two screens › Tandem Monitor › Middle button** can give the button back:

- **Tandem's panel** (the default).
- **AYN's panel**: as it always was.
- **Press: Tandem, hold: AYN**: a short press for Tandem's panel, a long press for AYN's.

### AYN panel → Tandem

Everything AYN's own panel has, and where it is in Tandem's: on the monitor page, or one press from it.

| AYN's panel | Tandem's panel | Where |
| --- | --- | --- |
| 60 FPS mode (refresh rate) | Refresh rate chip | Monitor page |
| Current FPS | The frame rate, against its target | Monitor page |
| High Performance (performance mode) | Performance chip | Monitor page |
| Smart Mode (fan mode) | Fan chip | Monitor page |
| Auto-lock (focus mode) | Buttons go to | Controls |
| Clean Memory | Clean memory | Controls |
| Standard Style (controller style) | Controller style | Controls |
| Direct Power Supply | Direct power | Controls |
| Vibration | Vibration | Controls |
| Ambient LED | Stick lights | Controls |
| Force Landscape (page 2) | Force landscape | Controls |
| Theme Mode (page 2, AYN's panel colours) | Tandem's theme, in Settings | Not on the panel |
| Mode: top and bottom screen brightness | Brightness, top and bottom | Controls |
| Mode: volume and bottom screen volume | Volume, top and bottom | Controls |
| Mode: dual screen, top only, bottom only | Screens button (and a held middle button) | Monitor page |
| Task (recent apps) | Tandem and Close game | Monitor page |
| Settings (AYN's main page) | The monitor page | Monitor page |
| TEMP | Heat, coloured as it warms | Monitor page |
| FAN % | Fan chip (mode and %), and on the Heat card | Monitor page |
| CPU GHz | CPU | Monitor page |
| GPU MHz | GPU, with how busy it is | Monitor page |
| PWR W | Power, with the battery | Monitor page |
| RAM GB | Free memory | Monitor page |
| Status bar: time, KB/s, Wi-Fi, battery | Status line (Wi-Fi on its toggle) | Monitor page, Controls |

### AYN's panel

AYN's framework tells AYN's assistant about every press, whatever Tandem does with the key. On a rooted Thor (root
through Shizuku or `su`), Tandem switches off just the assistant's panel service while its own panel has the button,
so AYN's panel never shows. It comes back by itself when you pick AYN's panel above, while one screen is off (AYN
draws that cover), and whenever Tandem's panel isn't answering, so the button is never dead. While it's off, AYN's
extra volume step past the top and bottom (its second speaker level) rests too.

Without root, AYN's panel opens with Tandem's and Tandem closes it again, so it flashes by.

Before you uninstall Tandem, give the button back to AYN in Settings. If Tandem was removed first, this brings AYN's
panel back (with adb): `adb shell su -c "pm default-state com.odin.dualscreen.assistant/.services.TccServices; kill \$(pidof com.odin.dualscreen.assistant)"`.

## In System

**System › Monitor** (<kbd>R1</kbd> from Storage) shows the same panel on the top screen while System is open, timing
Tandem's own frames, with **Show on the bottom screen**, **Frame rate while playing**, what the middle button does,
and the monitor's last crash, if it ever had one.

![System on the Monitor tab: the monitor on the top screen (18 of 20, GPU-bound at 680 MHz) beside Show on the bottom screen, Frame rate while playing (Off), the middle button set to Tandem's panel with the monitor up and answering, and "The monitor has never crashed".](../../site/assets/screenshots/guide/system-monitor.webp "System › Monitor")

## Settings

**Settings › Two screens › Tandem Monitor**:

- **Middle button** (above).
- **Frame rate while playing**: the small pill at the top of the bottom screen during games.
- **Frame-time graph**, **GPU card**, **CPU card**, **Heat card**, **Power card**, **Memory card**: each on by default;
  switch off what you don't look at.
- **Monitor's own cost**: a small line with what the monitor itself costs, and what the middle button last sent.

## What it costs

The monitor is built so a game can't feel it:

- It reads only while it shows, and stops with the screen off. Hidden, nothing runs at all: no timer, no thread.
  For the middle button it stays loaded from boot, waiting in the background with a silent notification (Android
  would close it otherwise). Waiting is free: it wakes only when the button is pressed or the screen goes on or off.
- The switches are read when the panel opens and after you change one. Nothing polls them.
- One shell (through Shizuku) stays open while it shows; each second it reads every number in one go. Frame timing
  asks Android for its record of the last 127 frames every second or two, instead of watching each frame.
- Nothing on the panel moves between samples, and it redraws at most once a second (every two seconds as the mini
  readout). The panel shifts by a pixel now and then to spare the OLED.
- It runs in a process of its own: if it ever crashes, Tandem doesn't, and it comes back by itself.
- **Monitor's own cost** shows the measured figure, as a share of one CPU core over the last minute.

<details>
<summary>Where the numbers come from</summary>

| Number | Source |
| --- | --- |
| Display fps, frame times, judder | `dumpsys SurfaceFlinger --latency` for the game's layer: the present time of each frame |
| Game fps | Peanuts Native's `Android/data/<package>/files/ctl/frames.json`, when it writes one (fields `written`, `game_fps`, `display_fps`, `target_fps`, `judder_ms`, `off_cadence`, `one_low_fps`, `bottleneck`) |
| GPU busy and clock | `/sys/class/kgsl/kgsl-3d0/` `gpu_busy_percentage`, `gpuclk`, `max_gpuclk`, `thermal_pwrlevel` |
| CPU load and clocks | `/proc/stat`, `cpu*/cpufreq/scaling_cur_freq` and `scaling_max_freq` |
| Heat | the CPU, GPU, skin and battery thermal zones, and Android's thermal status |
| Fan % | the Thor's fan PWM line, `/sys/class/gpio5_pwm2/` `duty` over `period` |
| Power | the battery's `current_now` × `voltage_now`, or Android's BatteryManager where those files can't be read; with neither, the card shows the battery level instead |
| Memory | `/proc/meminfo` and `/proc/pressure/memory` |

Without Shizuku only memory, the battery and some temperatures can be read, and the panel says so.

</details>
