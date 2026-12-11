A client-side scientific and graphing calculator for Minecraft. Evaluate expressions, save custom variables and functions, and plot interactive graphs right in your chat or in a full-screen GUI window.

Works completely client-side—no server installation required.

---

### Commands

* **`/calc <expression>`** — Calculate math (`2*(3+4)^2`), define variables (`a = 5`), or save custom functions (`f(x) = x^2 + 1`).
* **`/calc list` / `/calc clear`** — View or reset your saved variables and functions.
* **`/graph <f(x)>`** — Plot a function of `x` directly in chat (e.g. `/graph sin(x)`).
* **`/graph <f(x)> @ xmin xmax [ymin ymax]`** — Plot with custom axis bounds (e.g. `/graph x^3 @ -3 3 -10 10`).
* **`/graph gui`** — Open the interactive full-screen graph window.

---

### Features

* **Scientific Math Engine:** Supports standard operators (`+`, `-`, `*`, `/`, `%`, `^`, `!`), implicit multiplication (`2x`, `2(3+4)`), constants (`pi`, `e`, `tau`, `phi`), `ans`, and 35+ built-in functions (`sin`, `cos`, `tan`, `sqrt`, `abs`, `ln`, `log`, `round`, `floor`, `ceil`, `min`, `max`, `gcd`, `lcm`, `fact`, and more).
* **Interactive Chat Graphs:** High-resolution color-coded braille plots with `(x, y)` hover tooltips and clickable buttons underneath to zoom, pan, auto-fit Y, or reset.
* **Full-Screen Graph GUI:** Live equation editing, scroll-to-cursor zoom, middle-click drag panning, dynamic gridlines, and a hover crosshair that snaps to the curve with exact coordinates.
