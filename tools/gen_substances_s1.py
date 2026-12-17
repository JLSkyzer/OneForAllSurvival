"""Données et textures du lot S1 des substances (plantes de l'île, tabac). À lancer depuis la racine du dépôt."""
import json
import os
import random

from PIL import Image

MOD = "oneforallsurvival"
RES = "src/main/resources"
ASSETS = f"{RES}/assets/{MOD}"
DATA = f"{RES}/data/{MOD}"


def out(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def rid(name):
    return f"{MOD}:{name}"


# --- Textures --------------------------------------------------------------------------------------
def color(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


class Tex:
    def __init__(self, seed):
        self.img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.rnd = random.Random(seed)

    def px(self, x, y, c):
        if 0 <= x < 16 and 0 <= y < 16:
            r, g, b, a = color(c)
            n = self.rnd.randint(-6, 6)
            self.img.putpixel((x, y), (max(0, min(255, r + n)), max(0, min(255, g + n)), max(0, min(255, b + n)), a))

    def line(self, x0, y0, x1, y1, c):
        steps = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(steps + 1):
            self.px(round(x0 + (x1 - x0) * i / steps), round(y0 + (y1 - y0) * i / steps), c)

    def leaf(self, x, y, dx, length, width, base, dark, vein):
        """Une large feuille qui part de la tige en (x, y), vers la gauche (dx = -1) ou la droite."""
        for i in range(1, length + 1):
            t = i / length
            half = max(0, round(width * (1 - (2 * t - 1) ** 2)))
            cy = y - round(2 * t) + (1 if t > 0.75 else 0)
            for k in range(-half, half + 1):
                self.px(x + dx * i, cy + k, dark if abs(k) == half else base)
            self.px(x + dx * i, cy, vein)

    def save(self, kind, name):
        os.makedirs(f"{ASSETS}/textures/{kind}", exist_ok=True)
        self.img.save(f"{ASSETS}/textures/{kind}/{name}.png")


T_BASE, T_DARK, T_VEIN, T_STEM = "5E9A3A", "3F6E28", "8FBF5A", "6B7F33"
D_BASE, D_DARK, D_VEIN, D_STEM = "7B5EA8", "52397A", "B79BE0", "4E6B4A"


def tobacco_stage(stage):
    """Étage 0 à 3 : la moitié basse du plant ; les grandes feuilles montent avec l'âge."""
    t = Tex(100 + stage)
    if stage == 0:
        for x in (4, 11):
            t.line(x, 15, x, 13, T_STEM)
            t.px(x - 1, 13, T_BASE)
            t.px(x + 1, 12, T_BASE)
    elif stage == 1:
        t.line(8, 15, 8, 8, T_STEM)
        t.leaf(8, 13, -1, 4, 1, T_BASE, T_DARK, T_VEIN)
        t.leaf(8, 11, 1, 4, 1, T_BASE, T_DARK, T_VEIN)
        t.leaf(8, 9, -1, 3, 1, T_BASE, T_DARK, T_VEIN)
    else:
        t.line(8, 15, 8, 0 if stage == 3 else 2, T_STEM)
        t.leaf(8, 13, -1, 7, 2, T_BASE, T_DARK, T_VEIN)
        t.leaf(8, 11, 1, 7, 2, T_BASE, T_DARK, T_VEIN)
        t.leaf(8, 7, -1, 6, 2, T_BASE, T_DARK, T_VEIN)
        t.leaf(8, 4, 1, 6, 2, T_BASE, T_DARK, T_VEIN)
    return t


def tobacco_top(stage):
    """La moitié haute (au-dessus du bloc) des deux derniers étages : rangées 8 à 15 seules."""
    t = Tex(200 + stage)
    t.line(8, 15, 8, 9 if stage == 3 else 12, T_STEM)
    t.leaf(8, 14, -1, 5, 1, T_BASE, T_DARK, T_VEIN)
    t.leaf(8, 13, 1, 4, 1, T_BASE, T_DARK, T_VEIN)
    if stage == 3:
        for dx, dy in ((0, 8), (-1, 9), (1, 9), (-2, 10), (2, 10), (0, 10)):
            t.px(8 + dx, dy, "E7A6B8")
            t.px(8 + dx, dy - 1, "F6D3DC")
    return t


def dream_stage(stage):
    """L'herbe-songe : des brins fins aux reflets violets."""
    t = Tex(300 + stage)
    height = (4, 6, 9, 12)[stage]
    for i, x in enumerate((2, 4, 6, 8, 10, 12, 14)[: 3 + stage + (1 if stage == 3 else 0)]):
        top = 16 - height + (i % 3)
        lean = -2 if i % 2 else 2
        t.line(x, 15, x, (15 + top) // 2, D_STEM)
        t.line(x, (15 + top) // 2, x + lean, top, D_BASE if stage else D_STEM)
        if stage >= 2:
            t.px(x + lean, top, D_VEIN)
            t.px(x + lean, top + 1, D_DARK)
    return t


def leaf_icon(name, base, dark, vein, curl):
    t = Tex(hash_of(name))
    t.line(2, 14, 12, 4, vein)
    for i in range(0, 11):
        x, y = 3 + i, 13 - i
        half = round(3.4 * (1 - ((i - 5) / 6.0) ** 2))
        for k in range(1, max(0, half) + 1):
            t.px(x - k, y - k // 2, dark if k == half else base)
            t.px(x + k // 2, y + k, dark if k == half else base)
    t.line(3, 13, 12, 4, vein)
    if curl:
        for x, y in ((6, 8), (9, 10), (10, 6), (5, 11), (8, 5)):
            t.px(x, y, dark)
    return t


def hash_of(name):
    return sum(ord(c) * (i + 1) for i, c in enumerate(name))


def seeds_icon(name, c1, c2):
    t = Tex(hash_of(name))
    for x, y in ((4, 5), (9, 3), (11, 8), (6, 10), (3, 11), (10, 12), (7, 7)):
        t.px(x, y, c1)
        t.px(x + 1, y, c1)
        t.px(x, y + 1, c2)
        t.px(x + 1, y + 1, c2)
    return t


def shisha_icon():
    t = Tex(77)
    for y in range(7, 14):
        half = 6 - max(0, 9 - y)
        for x in range(8 - half, 8 + half):
            t.px(x, y, t.rnd.choice(("7A4A22", "8C5A2B", "6A3D1C", "A9713A")))
    for x, y in ((5, 6), (7, 5), (9, 6), (10, 5), (8, 7)):
        t.px(x, y, "9C6A34")
    for x, y in ((6, 9), (10, 10), (8, 12)):
        t.px(x, y, "F2EDE2")
    return t


def textures():
    for s in range(4):
        tobacco_stage(s).save("block", f"tobacco_stage{s}")
        dream_stage(s).save("block", f"dreamherb_stage{s}")
    for s in (2, 3):
        tobacco_top(s).save("block", f"tobacco_top{s}")
    wild = tobacco_stage(2)
    wild.leaf(8, 15, 1, 6, 1, "7A8F3C", T_DARK, T_VEIN)
    wild.save("block", "wild_tobacco")
    wild = dream_stage(3)
    wild.px(5, 6, "E3D2FF")
    wild.px(11, 5, "E3D2FF")
    wild.save("block", "wild_dreamherb")
    leaf_icon("tobacco_leaf", T_BASE, T_DARK, T_VEIN, False).save("item", "tobacco_leaf")
    leaf_icon("dried_tobacco", "A8722F", "7C4F1F", "D09A52", True).save("item", "dried_tobacco")
    leaf_icon("dreamherb_leaf", D_BASE, D_DARK, D_VEIN, False).save("item", "dreamherb_leaf")
    leaf_icon("dried_dreamherb", "7E6A78", "55445A", "A893A8", True).save("item", "dried_dreamherb")
    seeds_icon("tobacco_seeds", "B08A4A", "6E5326").save("item", "tobacco_seeds")
    seeds_icon("dreamherb_seeds", "9C7FCB", "55407A").save("item", "dreamherb_seeds")
    shisha_icon().save("item", "shisha_tobacco")


# --- Blocs -----------------------------------------------------------------------------------------
def plane(y0, y1, uv, texture, angle):
    return {"from": [0.8, y0, 8], "to": [15.2, y1, 8], "shade": False,
            "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": angle, "rescale": True},
            "faces": {"north": {"uv": uv, "texture": texture}, "south": {"uv": uv, "texture": texture}}}


def crops_and_wild():
    for plant in ("tobacco", "dreamherb"):
        variants = {}
        for age, stage in enumerate((0, 0, 1, 1, 2, 2, 2, 3)):
            variants[f"age={age}"] = {"model": rid(f"block/{plant}_stage{stage}")}
        out(f"{ASSETS}/blockstates/{plant}_crop.json", {"variants": variants})
        for stage in range(4):
            tall = plant == "tobacco" and stage >= 2
            if tall:
                elements = []
                for angle in (45, -45):
                    elements.append(plane(-1, 15, [0, 0, 16, 16], "#cross", angle))
                    elements.append(plane(15, 23, [0, 8, 16, 16], "#top", angle))
                out(f"{ASSETS}/models/block/{plant}_stage{stage}.json", {
                    "ambientocclusion": False,
                    "textures": {"cross": rid(f"block/tobacco_stage{stage}"), "top": rid(f"block/tobacco_top{stage}"),
                                 "particle": rid(f"block/tobacco_stage{stage}")},
                    "render_type": "minecraft:cutout", "elements": elements})
            else:
                out(f"{ASSETS}/models/block/{plant}_stage{stage}.json", {
                    "parent": "minecraft:block/crop", "render_type": "minecraft:cutout",
                    "textures": {"crop": rid(f"block/{plant}_stage{stage}")}})
        out(f"{ASSETS}/blockstates/wild_{plant}.json", {"variants": {"": {"model": rid(f"block/wild_{plant}")}}})
        out(f"{ASSETS}/models/block/wild_{plant}.json", {
            "parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
            "textures": {"cross": rid(f"block/wild_{plant}")}})
        out(f"{ASSETS}/models/item/wild_{plant}.json", {
            "parent": "minecraft:item/generated", "textures": {"layer0": rid(f"block/wild_{plant}")}})
    for item in ("tobacco_seeds", "dreamherb_seeds", "tobacco_leaf", "dreamherb_leaf", "dried_tobacco",
                 "dried_dreamherb", "shisha_tobacco"):
        out(f"{ASSETS}/models/item/{item}.json",
            {"parent": "minecraft:item/generated", "textures": {"layer0": rid(f"item/{item}")}})


# --- Butins ----------------------------------------------------------------------------------------
def count(lo, hi):
    return {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}


FORTUNE = {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune",
           "formula": "minecraft:binomial_with_bonus_count",
           "parameters": {"extra": 3, "probability": 0.5714286}}


def loot():
    for plant, leaf, seeds in (("tobacco", "tobacco_leaf", "tobacco_seeds"),
                               ("dreamherb", "dreamherb_leaf", "dreamherb_seeds")):
        mature = {"condition": "minecraft:block_state_property", "block": rid(f"{plant}_crop"),
                  "properties": {"age": "7"}}
        out(f"{DATA}/loot_tables/blocks/{plant}_crop.json", {"type": "minecraft:block", "pools": [
            {"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
                {"type": "minecraft:item", "name": rid(leaf), "conditions": [mature], "functions": [count(1, 3)]},
                {"type": "minecraft:item", "name": rid(seeds)}]}]},
            {"rolls": 1, "conditions": [mature], "entries": [
                {"type": "minecraft:item", "name": rid(seeds), "functions": [FORTUNE]}]}],
            "functions": [{"function": "minecraft:explosion_decay"}]})
        # Le plant sauvage donne toujours des feuilles et au moins une graine.
        out(f"{DATA}/loot_tables/blocks/wild_{plant}.json", {"type": "minecraft:block", "pools": [
            {"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
                {"type": "minecraft:item", "name": rid(f"wild_{plant}"), "conditions": [
                    {"condition": "minecraft:match_tool", "predicate": {"items": ["minecraft:shears"]}}]},
                {"type": "minecraft:item", "name": rid(leaf), "functions": [count(1, 2)]}]}]},
            {"rolls": 1, "conditions": [{"condition": "minecraft:inverted", "term": {
                "condition": "minecraft:match_tool", "predicate": {"items": ["minecraft:shears"]}}}],
             "entries": [{"type": "minecraft:item", "name": rid(seeds), "functions": [count(1, 2)]}]}],
            "functions": [{"function": "minecraft:explosion_decay"}]})
    out(f"{RES}/data/forge/loot_modifiers/global_loot_modifiers.json",
        {"replace": False, "entries": [rid("grass_seeds")]})
    out(f"{DATA}/loot_modifiers/grass_seeds.json", {"type": rid("grass_seeds"), "conditions": []})


# --- Recettes et étiquettes ------------------------------------------------------------------------
def recipes():
    for plant, leaf, dried in (("tobacco", "tobacco_leaf", "dried_tobacco"),
                               ("dreamherb", "dreamherb_leaf", "dried_dreamherb")):
        out(f"{DATA}/recipes/drying/{plant}.json", {"type": rid("drying"), "ingredient": {"item": rid(leaf)},
                                                     "result": {"item": rid(dried)}, "ticks": 600})
        out(f"{DATA}/recipes/{dried}_from_smelting.json", {"type": "minecraft:smelting",
            "ingredient": {"item": rid(leaf)}, "result": rid(dried), "experience": 0.1, "cookingtime": 2400})
    out(f"{DATA}/recipes/shisha_tobacco.json", {"type": "minecraft:crafting_shapeless", "ingredients": [
        {"item": rid("dried_tobacco")}, {"item": rid("dried_tobacco")}, {"item": "minecraft:sugar"}],
        "result": {"item": rid("shisha_tobacco")}})
    out(f"{DATA}/tags/items/shisha_tobacco.json", {"replace": False, "values": [rid("shisha_tobacco")]})
    out(f"{RES}/data/minecraft/tags/blocks/crops.json",
        {"replace": False, "values": [rid("tobacco_crop"), rid("dreamherb_crop")]})
    out(f"{RES}/data/forge/tags/items/seeds.json",
        {"replace": False, "values": [rid("tobacco_seeds"), rid("dreamherb_seeds")]})


# --- Génération sauvage (nouveaux chunks) ----------------------------------------------------------
def worldgen():
    for plant, biomes, rarity, tries in (("tobacco", ("#forge:is_plains", "#minecraft:is_savanna"), 48, 24),
                                         ("dreamherb", ("#minecraft:is_river",), 24, 12)):
        name = f"patch_wild_{plant}"
        out(f"{DATA}/worldgen/configured_feature/{name}.json", {"type": "minecraft:random_patch", "config": {
            "tries": tries, "xz_spread": 5, "y_spread": 3, "feature": {"feature": {
                "type": "minecraft:simple_block", "config": {"to_place": {"type": "minecraft:simple_state_provider",
                    "state": {"Name": rid(f"wild_{plant}")}}}},
                "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {
                    "type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                        {"type": "minecraft:would_survive", "state": {"Name": rid(f"wild_{plant}")}}]}}]}}})
        out(f"{DATA}/worldgen/placed_feature/{name}.json", {"feature": rid(name), "placement": [
            {"type": "minecraft:rarity_filter", "chance": rarity}, {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]})
        for i, biome in enumerate(biomes):
            suffix = "" if i == 0 else f"_{i + 1}"
            out(f"{DATA}/forge/biome_modifier/wild_{plant}{suffix}.json", {"type": "forge:add_features",
                "biomes": biome, "features": rid(name), "step": "vegetal_decoration"})


# --- Langues (lignes ajoutées en fin de fichier, sans réécrire le reste) --------------------------
def lang(entries):
    for index, code in enumerate(("fr_fr", "en_us")):
        path = f"{ASSETS}/lang/{code}.json"
        raw = open(path, "rb").read().decode("utf-8")
        nl = "\r\n" if "\r\n" in raw else "\n"
        have = json.loads(raw)
        lines = [f"  {json.dumps(k)}: {json.dumps(v[index], ensure_ascii=False)}"
                 for k, v in entries.items() if k not in have]
        if not lines:
            continue
        head = raw.rstrip()
        assert head.endswith("}")
        head = head[:-1].rstrip()
        text = head + "," + nl + ("," + nl).join(lines) + nl + "}" + nl
        json.loads(text)
        open(path, "wb").write(text.encode("utf-8"))


NAMES = {
    f"block.{MOD}.tobacco_crop": ("Tabac", "Tobacco"),
    f"block.{MOD}.dreamherb_crop": ("Herbe-songe", "Dreamherb"),
    f"block.{MOD}.wild_tobacco": ("Tabac sauvage", "Wild Tobacco"),
    f"block.{MOD}.wild_dreamherb": ("Herbe-songe sauvage", "Wild Dreamherb"),
    f"item.{MOD}.tobacco_seeds": ("Graines de tabac", "Tobacco Seeds"),
    f"item.{MOD}.dreamherb_seeds": ("Graines d'herbe-songe", "Dreamherb Seeds"),
    f"item.{MOD}.tobacco_leaf": ("Feuille de tabac fraîche", "Fresh Tobacco Leaf"),
    f"item.{MOD}.dreamherb_leaf": ("Herbe-songe fraîche", "Fresh Dreamherb"),
    f"item.{MOD}.dried_tobacco": ("Tabac séché", "Dried Tobacco"),
    f"item.{MOD}.dried_dreamherb": ("Herbe-songe séchée", "Dried Dreamherb"),
    f"item.{MOD}.shisha_tobacco": ("Tabac à chicha", "Shisha Tobacco"),
}

if __name__ == "__main__":
    textures()
    crops_and_wild()
    loot()
    recipes()
    worldgen()
    lang(NAMES)
    print("ok")
