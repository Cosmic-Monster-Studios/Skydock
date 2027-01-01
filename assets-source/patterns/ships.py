#!/usr/bin/env python3
"""Writes Skydock's ship pattern files; standard library only.
Run from the repository root: python3 assets-source/patterns/ships.py [id ...]

With no ids it writes every ship; an id without a design stops it before anything is written. Each ship is drawn by designs/<id>.py on the
shipwright's kit, shipkit.py, and goes to common/src/main/resources/data/skydock/skydock_patterns/<id>.json, the file the game loads and the
tests read: the committed JSON is the artifact, and the design is how it is made. A design that burns fuel oil is written twice, the second
time as its steam twin, <id>_steam.

Coordinates are box-relative: a ship's box is (W, H, L), and a cell (x, y, z) stands in the dock at
((tier width - W) // 2 + x, y, 3 + z). The bow faces low z, the dock's controller."""
import importlib
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

sys.dont_write_bytecode = True
import shipkit

DESIGNS = sorted(path.stem for path in (Path(__file__).resolve().parent / "designs").glob("*.py"))


def draw(id):
    """Writes the ship of designs/<id>.py, and its steam twin when it burns fuel oil; returns a line on each."""
    design = importlib.import_module("designs." + id)
    ships = [design.build()]
    if any("turbine" in block for block, _, _ in ships[0].cells.values()):
        ships.append(design.build(steam=True))
    lines = []
    for ship in ships:
        (shipkit.PATTERNS / f"{ship.id}.json").write_text(shipkit.write(ship), encoding="utf-8")
        core = [p for p, cell in ship.cells.items() if not cell[2]]
        size = " x ".join(str(max(p[i] for p in core) - min(p[i] for p in core) + 1) for i in range(3))
        lines.append(f"{ship.id}: {len(ship.cells)} cells, core {size}")
    return lines


def main(ids):
    unknown = [i for i in ids if i not in DESIGNS]
    if unknown:
        sys.exit("no design for: " + ", ".join(unknown))
    with ProcessPoolExecutor() as pool:
        for lines in pool.map(draw, ids or DESIGNS):
            print("\n".join(lines), flush=True)


if __name__ == "__main__":
    main(sys.argv[1:])
