#!/usr/bin/env python3
"""Makes the resource pack that gives pieces their own pictures in the inventory.

    python3 pack/make-pack.py path/to/minecraft-client.jar

Run it again when a Minecraft update adds or changes blocks. The pack only names the game's textures: it holds
none of them. It changes no items either. A piece already borrows the picture of a vanilla item (Items.looksLike),
so the pack adds "if this is a small block, show that instead" to those pictures. Without the pack, or on a game
too old for it, everything looks as it did.
"""
import hashlib
import json
import pathlib
import re
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
# Kept the same as Shape and Items.looksLike: the box in sixteenths, and the endings of the borrowed pictures.
SHAPES = {
    "slab": ((0, 0, 0, 16, 8, 16), ["_slab"]),
    "panel": ((0, 0, 0, 16, 4, 16), ["_trapdoor"]),
    "cover": ((0, 0, 0, 16, 2, 16), ["_pressure_plate"]),
    "quarter_block": ((0, 0, 0, 16, 8, 8), ["_stairs"]),
    "strip": ((0, 0, 0, 16, 4, 4), []),
    "post": ((6, 0, 6, 10, 16, 10), ["_fence", "_wall"]),
    "corner": ((0, 0, 0, 8, 8, 8), ["_button"]),
}

WHOLE = (0, 0, 0, 16, 16, 16)


def plain(name):
    return name.removeprefix("minecraft:")


def outside(element):
    """Only the faces that cover a whole side of the block, leaving out the middle of slime or mangrove roots."""
    low, high = element["from"], element["to"]
    whole = [low[i] == 0 and high[i] == 16 for i in range(3)]
    sides = {"west": (0, low[0] == 0), "east": (0, high[0] == 16), "down": (1, low[1] == 0),
             "up": (1, high[1] == 16), "north": (2, low[2] == 0), "south": (2, high[2] == 16)}
    faces = {side: face for side, face in element["faces"].items()
             if "rotation" not in element and sides[side][1]
             and all(whole[i] for i in range(3) if i != sides[side][0])}
    return {k: v for k, v in element.items() if k not in ("from", "to")} | {"faces": faces}


class Game:
    """The models inside the game's own jar."""

    def __init__(self, path):
        self.jar = zipfile.ZipFile(path)
        self.files = set(self.jar.namelist())
        self.format = json.loads(self.jar.read("version.json"))["pack_version"]["resource_major"]
        self.items = {m[1] for f in self.files if (m := re.fullmatch(r"assets/minecraft/items/(\w+)\.json", f))}

    def read(self, kind, name):
        return json.loads(self.jar.read(f"assets/minecraft/{kind}/{plain(name)}.json"))

    def model(self, name):
        """A model's textures and elements, with everything it takes from its parents."""
        textures, elements = {}, None
        while name and not plain(name).startswith("builtin/"):
            model = self.read("models", name)
            textures = model.get("textures", {}) | textures
            elements = elements or model.get("elements")
            name = model.get("parent")
        return textures, elements or []

    def cube(self, item):
        """A full block's textures, elements and tints, or None if the item isn't a plain full block."""
        model = self.read("items", item)["model"]
        if plain(model["type"]) != "model" or not plain(model["model"]).startswith("block/"):
            return None
        textures, elements = self.model(model["model"])
        elements = [e for e in map(outside, elements) if e["faces"]]
        if {side for e in elements for side in e["faces"]} != {"up", "down", "north", "south", "east", "west"}:
            return None
        return textures, elements, model.get("tints")


def looks_like(shape, block, items):
    """Items.looksLike: the vanilla item whose picture a piece borrows."""
    family = block[:-7] if block.endswith("_planks") else block[:-1] if block.endswith(("bricks", "tiles")) else block
    return next((family + e for e in SHAPES[shape][1] if family + e in items), block)


def crop(face, side, box):
    """The part of a full block's face that a piece keeps, as a face of its own."""
    x1, y1, z1, x2, y2, z2 = box
    s1, t1, s2, t2 = {
        "up": (x1, z1, x2, z2), "down": (x1, 16 - z2, x2, 16 - z1),
        "south": (x1, 16 - y2, x2, 16 - y1), "north": (16 - x2, 16 - y2, 16 - x1, 16 - y1),
        "west": (z1, 16 - y2, z2, 16 - y1), "east": (16 - z2, 16 - y2, 16 - z1, 16 - y1),
    }[side]
    turn = face.get("rotation", 0)
    u1, v1, u2, v2 = {0: (s1, t1, s2, t2), 90: (t1, 16 - s2, t2, 16 - s1),
                      180: (16 - s2, 16 - t2, 16 - s1, 16 - t1), 270: (16 - t2, s1, 16 - t1, s2)}[turn]
    a, b, c, d = face.get("uv", [0, 0, 16, 16])
    uv = [a + (c - a) * u1 / 16, b + (d - b) * v1 / 16, a + (c - a) * u2 / 16, b + (d - b) * v2 / 16]
    cropped = {k: v for k, v in face.items() if k != "cullface"}
    cropped["uv"] = [int(n) if n == int(n) else n for n in uv]
    return cropped


def piece_model(shape, textures, elements, glass):
    box = SHAPES[shape][0]
    middle = [8 - (box[i] + box[i + 3]) / 2 for i in range(3)]  # centred, so small pieces sit in the middle
    start, end = ([box[i + k] + middle[i] for i in range(3)] for k in (0, 3))
    model = {"parent": "minecraft:block/block", "textures": textures, "elements": [
        # Glass keeps its whole texture, squeezed to fit, or it would lose its frame and hardly show.
        {**e, "from": start, "to": end, "faces": {s: crop(f, s, WHOLE if glass else box) for s, f in e["faces"].items()}}
        for e in elements]}
    if shape == "corner":  # a little bigger, or it's hard to make out
        model["display"] = {"gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [.84, .84, .84]}}
    return model


def build(game):
    files, changed = {}, {}
    blocks = {item: cube for item in sorted(game.items) if (cube := game.cube(item))}
    for block, (textures, elements, tints) in blocks.items():
        for shape in SHAPES:
            files[f"assets/smallblocks/models/{shape}/{block}.json"] = piece_model(shape, textures, elements, block.endswith("glass"))
            picture = {"type": "minecraft:model", "model": f"smallblocks:{shape}/{block}"}
            if tints:
                picture["tints"] = tints
            changed.setdefault(looks_like(shape, block, game.items), []).append((f"{shape};{block.upper()}", picture))
    for item, pieces in changed.items():
        definition = game.read("items", item)
        for saved, picture in reversed(pieces):
            definition["model"] = {
                "type": "minecraft:condition", "property": "minecraft:component",
                "predicate": "minecraft:custom_data", "value": {"PublicBukkitValues": {"smallblocks:item": saved}},
                "on_true": picture, "on_false": definition["model"]}
        files[f"assets/minecraft/items/{item}.json"] = definition
    return blocks, files


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    game = Game(sys.argv[1])
    blocks, files = build(game)
    # In an overlay, so that older games, which can't read these files, skip them and keep their own pictures.
    newest = 9999
    packed = {f"pieces/{name}": data for name, data in files.items()}
    packed["pack.mcmeta"] = {
        "pack": {"description": "Pictures for small blocks", "pack_format": 15, "supported_formats": [15, newest],
                 "min_format": 15, "max_format": newest},
        "overlays": {"entries": [{"directory": "pieces", "min_format": game.format, "max_format": newest}]}}
    out = ROOT / "pack" / "SmallBlocks-images.zip"
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as pack:
        for name in sorted(packed):  # the same order and dates every time, so the same pack has the same hash
            info = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            pack.writestr(info, json.dumps(packed[name], separators=(",", ":")))
    sha1 = hashlib.sha1(out.read_bytes()).hexdigest()
    (ROOT / "src/main/resources/pack.properties").write_text(
        "# Written by pack/make-pack.py. The release for each version carries the pack.\n"
        f"url=https://github.com/enfie01s/small-blocks/releases/download/v${{project.version}}/{out.name}\n"
        f"sha1={sha1}\n")
    print(f"{out.relative_to(ROOT)}: {len(blocks)} blocks, {len(files)} files, {out.stat().st_size // 1024} KB, {sha1}")


if __name__ == "__main__":
    main()
