#!/usr/bin/env python3
"""Makes the Bedrock resource pack that draws pieces for players who join through Geyser.

    python3 pack/make-bedrock-pack.py path/to/minecraft-client.jar path/to/bedrock-samples

bedrock-samples is https://github.com/Mojang/bedrock-samples. Run it again when a Minecraft update adds or changes
blocks. It needs Pillow, to compare each block's Bedrock textures with its Java ones. Like the Java pack, this one
only names the game's textures.

Every piece is the same unit cube, stretched by the plugin (see Bedrock.java) and textured by number.
"""
import importlib
import json
import pathlib
import re
import sys
import uuid
import zipfile

from PIL import Image, ImageStat

ROOT = pathlib.Path(__file__).resolve().parent.parent
RESOURCES = ROOT / "src/main/resources"
sys.path.insert(0, str(ROOT / "pack"))
java = importlib.import_module("make-pack")

SIDES = ("up", "down", "north", "south", "east", "west")
# What Bedrock calls blocks that have a different name there.
NAMES = {
    "bricks": "brick_block", "end_stone_bricks": "end_bricks", "grass_block": "grass", "jack_o_lantern": "lit_pumpkin",
    "light_gray_glazed_terracotta": "silver_glazed_terracotta", "magma_block": "magma", "melon": "melon_block",
    "nether_bricks": "nether_brick", "nether_quartz_ore": "quartz_ore", "red_nether_bricks": "red_nether_brick",
    "rooted_dirt": "dirt_with_roots", "slime_block": "slime", "snow_block": "snow", "terracotta": "hardened_clay",
    "waxed_copper_block": "waxed_copper",
}
# Bedrock's grass textures are coloured in by the game. These ones already are.
COLOURED = {"textures/blocks/grass_top": "textures/blocks/grass_carried",
            "textures/blocks/grass_side": "textures/blocks/grass_side_carried"}
OPAQUE, CUTOUT, BLENDED = range(3)


def loose_json(path):
    return json.loads(re.sub(r"(?m)^\s*//.*$", "", path.read_text(encoding="utf-8-sig")))


class Bedrock:
    def __init__(self, samples):
        self.root = samples / "resource_pack"
        self.blocks = loose_json(self.root / "blocks.json")
        self.textures = loose_json(self.root / "textures/terrain_texture.json")["texture_data"]
        self.flipbooks = {f["flipbook_texture"]: f for f in loose_json(self.root / "textures/flipbook_textures.json")}
        self.images = {}

    def image(self, path):
        if path not in self.images:
            file = next((f for e in (".png", ".tga") if (f := self.root / (path + e)).exists()), None)
            if not file:
                raise FileNotFoundError(path)
            self.images[path] = Image.open(file).convert("RGBA")
        return self.images[path]

    def choices(self, block, side):
        """The textures a side might have. Some names are lists, for blocks that used to share one name."""
        textures = self.blocks[NAMES.get(block, block)]["textures"]
        key = textures if isinstance(textures, str) else textures.get(side) or textures["side"]
        found = self.textures[key]["textures"]
        for one in found if isinstance(found, list) else [found]:
            if isinstance(one, dict):
                one = one.get("path") or one["variations"][0]["path"]
            yield COLOURED.get(one, one)


def colour(image):
    """The average colour of the first frame, ignoring what's see-through."""
    frame = image.crop((0, 0, image.width, image.width))
    return ImageStat.Stat(frame.convert("RGB"), frame.getchannel("A").point(lambda a: 255 if a else 0)).mean


def distance(a, b):
    return max(abs(x - y) for x, y in zip(colour(a), colour(b)))


def java_images(game, textures, elements):
    images = {}
    for side in SIDES:
        name = next(e["faces"][side]["texture"] for e in elements if side in e["faces"])
        while isinstance(name, str) and name.startswith("#"):
            name = textures[name[1:]]
        name = java.plain(name["sprite"] if isinstance(name, dict) else name)
        with game.jar.open(f"assets/minecraft/textures/{name}.png") as file:
            images[side] = Image.open(file).convert("RGBA")
    return images


def match(game, bedrock):
    """Each block's texture for each side."""
    blocks, odd = {}, []
    for block in sorted(game.items):
        name = NAMES.get(block, block)
        if not (cube := game.cube(block)) or "textures" not in bedrock.blocks.get(name, {}):
            continue
        try:
            wanted = java_images(game, *cube[:2])
            sides = {}
            for side in SIDES:
                # Bedrock's pumpkins face south and Java's face north, so either could be meant.
                either = [side, {"north": "south", "south": "north"}.get(side, side)]
                choices = dict.fromkeys(t for s in either for t in bedrock.choices(block, s))
                sides[side] = min(choices, key=lambda t: distance(bedrock.image(t), wanted[side]))
        except (KeyError, FileNotFoundError):
            continue
        blocks[block] = sides
        if not cube[2]:
            odd += [f"{block} {s}: {t}" for s, t in sides.items() if distance(bedrock.image(t), wanted[s]) > 20]
    return blocks, odd


def see_through(image):
    levels = image.getchannel("A").getextrema()[0], image.getchannel("A").getcolors()
    if levels[0] == 255:
        return OPAQUE
    return BLENDED if any(0 < a < 255 for _, a in levels[1]) else CUTOUT


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    game, bedrock = java.Game(sys.argv[1]), Bedrock(pathlib.Path(sys.argv[2]))
    blocks, odd = match(game, bedrock)
    textures = sorted({t for sides in blocks.values() for t in sides.values()})
    number = {t: i for i, t in enumerate(textures)}
    # Moving textures are strips of frames. Pieces show the first.
    frames = [bedrock.image(t).height // bedrock.image(t).width for t in textures]

    def prop(name):
        return f"query.property('smallblocks:{name}')"

    def cube(sides):
        return {"origin": [-8, 0, -8], "size": [16, 16, 16],
                "uv": {s: {"uv": [0, 0], "uv_size": [16, 16]} for s in sides}}

    def geometry(name, cubes):
        return {"description": {"identifier": f"geometry.smallblocks.{name}", "texture_width": 16, "texture_height": 16,
                                "visible_bounds_width": 3, "visible_bounds_height": 3, "visible_bounds_offset": [0, 0.5, 0]},
                "bones": [{"name": "piece", "pivot": [0, 0, 0], **({"cubes": cubes} if cubes else {})}]}

    # A model faces the other way from the world it's in, so its south side is the piece's north.
    parts = {"all": SIDES, "up": ["up"], "down": ["down"], "north": ["south"], "south": ["north"], "sides": ["east", "west"]}
    controllers = {}
    for part in parts:
        face = "up" if part == "all" else part
        controllers[f"controller.render.smallblocks.{part}"] = {
            "arrays": {"textures": {"Array.textures": [f"Texture.t{i}" for i in range(len(textures))]},
                       "materials": {"Array.materials": ["Material.opaque", "Material.cutout", "Material.blended"]}},
            "geometry": f"Geometry.{part}",
            "materials": [{"*": f"Array.materials[{prop('material')}]"}],
            "textures": [f"Array.textures[{prop(face)}]"],
            "uv_anim": {"offset": [0, 0], "scale": [1, f"1 / {prop(face + '_frames')}"]}}
    one = prop("one_texture")
    piece = {"format_version": "1.10.0", "minecraft:client_entity": {"description": {
        "identifier": "smallblocks:piece",
        "materials": {"opaque": "entity", "cutout": "entity_alphatest", "blended": "entity_alphablend"},
        "textures": {f"t{i}": t for i, t in enumerate(textures)},
        "geometry": {part: f"geometry.smallblocks.{part}" for part in parts},
        "animations": {"stretch": "animation.smallblocks.stretch"},
        "scripts": {"animate": ["stretch"]},
        "render_controllers": [{f"controller.render.smallblocks.{p}": one if p == "all" else f"!{one}"} for p in parts]}}}
    # What makes pieces solid, drawn as nothing at all.
    solid = {"format_version": "1.10.0", "minecraft:client_entity": {"description": {
        "identifier": "smallblocks:solid", "materials": {"default": "entity_alphatest"},
        "textures": {"default": "textures/blocks/stone"}, "geometry": {"default": "geometry.smallblocks.nothing"},
        "render_controllers": ["controller.render.smallblocks.nothing"]}}}
    controllers["controller.render.smallblocks.nothing"] = {
        "geometry": "Geometry.default", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"]}
    files = {
        "entity/smallblocks_piece.entity.json": piece,
        "entity/smallblocks_solid.entity.json": solid,
        "models/entity/smallblocks.geo.json": {"format_version": "1.12.0", "minecraft:geometry":
            [geometry(p, [cube(s)]) for p, s in parts.items()] + [geometry("nothing", [])]},
        "animations/smallblocks.animation.json": {"format_version": "1.8.0", "animations": {"animation.smallblocks.stretch": {
            "loop": True, "bones": {"piece": {"scale": [prop("width"), prop("height"), prop("depth")]}}}}},
        "render_controllers/smallblocks.render_controllers.json": {"format_version": "1.8.0", "render_controllers": controllers},
    }
    # Pictures of pieces as items: the same shapes and parts of the texture as in the Java pack. Glass keeps its edges.
    pictures = []
    for shape, (box, _) in java.SHAPES.items():
        # Corners are a little bigger, as in the Java pack, or they're hard to make out.
        size = [(box[i + 3] - box[i]) * (1.34 if shape == "corner" else 1) for i in range(3)]
        for kind, part in (("item", box), ("glass", java.WHOLE)):
            uv = {}
            for side in SIDES:
                u1, v1, u2, v2 = java.crop({}, side, part)["uv"]
                uv[side] = {"uv": [u1, v1], "uv_size": [u2 - u1, v2 - v1]}
            # Seen as on Java. The game would otherwise enlarge each to fill its slot, making strips look thick.
            pictures.append(geometry(f"{kind}_{shape}", [
                {"origin": [-size[0] / 2, 8 - size[1] / 2, -size[2] / 2], "size": size, "uv": uv}])
                | {"item_display_transforms": {"gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0],
                                                       "scale": [.625, .625, .625], "fit_to_frame": False}}})
    files["models/blocks/smallblocks.geo.json"] = {"format_version": "1.21.0", "minecraft:geometry": pictures}
    files["textures/terrain_texture.json"] = {"resource_pack_name": "smallblocks", "texture_name": "atlas.terrain",
        "texture_data": {f"smallblocks_{i}": {"textures": t} for i, t in enumerate(textures)}}
    files["textures/flipbook_textures.json"] = [
        bedrock.flipbooks[t] | {"atlas_tile": f"smallblocks_{i}"} for i, t in enumerate(textures) if frames[i] > 1]
    # Phones keep a pack until its version or ID changes, so both come from what's in it.
    content = json.dumps(files, sort_keys=True)
    space = uuid.UUID("5b9f3f0e-54c8-4a4c-9d5b-7a4f2f4f6f11")
    files["manifest.json"] = {"format_version": 2,
        "header": {"name": "Small blocks", "description": "Draws small blocks", "uuid": str(uuid.uuid5(space, content)),
                   "version": [1, 0, 0], "min_engine_version": [1, 21, 0]},
        "modules": [{"type": "resources", "uuid": str(uuid.uuid5(space, "module" + content)), "version": [1, 0, 0]}]}
    out = RESOURCES / "bedrock.mcpack"
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as pack:
        for name in sorted(files):
            info = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            pack.writestr(info, json.dumps(files[name], separators=(",", ":")))
    lines = ["# Written by pack/make-bedrock-pack.py. For each block: the texture numbers and frames of its up, down, north,",
             "# south and other sides, then how see-through it is (0 not, 1 holes, 2 tinted)."]
    for block, sides in blocks.items():
        used = [sides[s] for s in ("up", "down", "north", "south", "east")]
        # Grass sides have see-through bits that only mark where to colour them in.
        clear = OPAQUE if block == "grass_block" else max(see_through(bedrock.image(t)) for t in used)
        lines.append(f"{block}=" + ",".join(f"{number[t]}/{frames[number[t]]}" for t in used) + f",{clear}")
    (RESOURCES / "bedrock-blocks.properties").write_text("\n".join(lines) + "\n")
    print(f"{out.relative_to(ROOT)}: {len(blocks)} blocks, {len(textures)} textures, {out.stat().st_size // 1024} KB")
    print("Colours to look at:", *(odd or ["none"]), sep="\n  ")


if __name__ == "__main__":
    main()
