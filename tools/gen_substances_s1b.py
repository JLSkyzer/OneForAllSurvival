"""Données et textures de la fin du lot S1 (champignon des ruines, cigarette, cigare, pipe). Depuis la racine."""
from gen_substances_s1 import ASSETS, DATA, MOD, Tex, lang, out, rid


def mushroom(cap, spot, stem, name, kind, dried):
    t = Tex(410 + dried)
    for x in (7, 8):
        t.line(x, 15, x, 9, stem)
    for y, half in ((5, 2), (6, 4), (7, 5), (8, 5)):
        for x in range(8 - half, 8 + half):
            t.px(x, y, cap)
    for x, y in ((6, 6), (10, 7), (8, 5)):
        t.px(x, y, spot)
    t.line(4, 9, 11, 9, stem)
    t.save(kind, name)


def roll(name, body, dark, tip, length, width):
    """Un bâtonnet en diagonale : le corps, puis le bout (filtre ou bague)."""
    t = Tex(420 + length)
    for i in range(length):
        x, y = 13 - i, 3 + i
        c = tip if i >= length - 3 else body
        for w in range(width):
            t.px(x - w, y, c if w < width - 1 or width == 1 else dark)
            t.px(x - w, y + 1, c if w == 0 else dark)
    t.save("item", name)


def textures():
    mushroom("BFE9E2", "F4FFFD", "8FA7A4", "ruin_mushroom", "block", 0)
    mushroom("9A8F6E", "C7BD98", "6E6450", "dried_ruin_mushroom", "item", 1)
    roll("cigarette", "F1EDE4", "C9C2B4", "D08B45", 11, 1)
    roll("cigar", "7A4A24", "57331A", "D9B44A", 12, 2)
    t = Tex(431)
    for i, (x, y) in enumerate(((3, 13), (3, 14))):
        pass
    for x in range(4, 12):
        t.px(x, 10 + (x % 2 == 0), "B9B2A4")
        t.px(x, 11, "8E877A")
    for x in (3, 4, 5):
        t.px(x, 10, "D08B45")
        t.px(x, 11, "A86D33")
    for x, y in ((12, 10), (12, 11), (11, 10)):
        t.px(x, y, "3A3330")
    t.save("item", "cigarette_butt")
    t = Tex(432)
    for y in range(6, 14):
        half = 3 if 7 <= y <= 12 else 2
        for x in range(11 - half, 11 + half):
            t.px(x, y, "6B4226" if x not in (11 - half, 11 + half - 1) else "4A2C18")
    for x in range(9, 13):
        t.px(x, 6, "2A1C12")
    t.line(1, 6, 4, 7, "2E2320")
    t.line(4, 7, 8, 11, "8A5A33")
    t.line(4, 8, 8, 12, "5C3A20")
    t.save("item", "pipe")


def data():
    for item in ("cigarette", "cigar", "cigarette_butt", "pipe", "dried_ruin_mushroom"):
        out(f"{ASSETS}/models/item/{item}.json",
            {"parent": "minecraft:item/generated", "textures": {"layer0": rid(f"item/{item}")}})
    out(f"{ASSETS}/models/item/ruin_mushroom.json",
        {"parent": "minecraft:item/generated", "textures": {"layer0": rid("block/ruin_mushroom")}})
    out(f"{ASSETS}/blockstates/ruin_mushroom.json", {"variants": {"": {"model": rid("block/ruin_mushroom")}}})
    out(f"{ASSETS}/models/block/ruin_mushroom.json", {"parent": "minecraft:block/cross",
        "render_type": "minecraft:cutout", "textures": {"cross": rid("block/ruin_mushroom")}})
    out(f"{DATA}/loot_tables/blocks/ruin_mushroom.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": rid("ruin_mushroom")}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    out(f"{DATA}/recipes/drying/ruin_mushroom.json", {"type": rid("drying"),
        "ingredient": {"item": rid("ruin_mushroom")}, "result": {"item": rid("dried_ruin_mushroom")}, "ticks": 600})
    out(f"{DATA}/recipes/dried_ruin_mushroom_from_smelting.json", {"type": "minecraft:smelting",
        "ingredient": {"item": rid("ruin_mushroom")}, "result": rid("dried_ruin_mushroom"),
        "experience": 0.1, "cookingtime": 2400})
    tobacco = {"item": rid("dried_tobacco")}
    out(f"{DATA}/recipes/cigarette.json", {"type": "minecraft:crafting_shapeless",
        "ingredients": [tobacco, {"item": "minecraft:paper"}], "result": {"item": rid("cigarette")}})
    out(f"{DATA}/recipes/cigar.json", {"type": "minecraft:crafting_shapeless",
        "ingredients": [tobacco, tobacco, tobacco], "result": {"item": rid("cigar")}})
    out(f"{DATA}/recipes/pipe.json", {"type": "minecraft:crafting_shaped", "pattern": ["  P", "PP "],
        "key": {"P": {"tag": "minecraft:planks"}}, "result": {"item": rid("pipe")}})


NAMES = {
    f"block.{MOD}.ruin_mushroom": ("Champignon des ruines", "Ruin Mushroom"),
    f"item.{MOD}.dried_ruin_mushroom": ("Champignon des ruines séché", "Dried Ruin Mushroom"),
    f"item.{MOD}.cigarette": ("Cigarette", "Cigarette"),
    f"item.{MOD}.cigar": ("Cigare", "Cigar"),
    f"item.{MOD}.cigarette_butt": ("Mégot", "Cigarette Butt"),
    f"item.{MOD}.pipe": ("Pipe", "Pipe"),
    f"tooltip.{MOD}.smoking.puffs": ("Bouffées restantes : %s", "Puffs left: %s"),
    f"tooltip.{MOD}.smoking.lit": ("Allumé", "Lit"),
    f"tooltip.{MOD}.smoking.pipe_empty": ("Vide : tabac séché dans l'autre main, puis clic droit",
                                          "Empty: hold dried tobacco in the other hand, then right-click"),
    f"message.{MOD}.smoking.unlit": ("Il faut un briquet dans l'autre main, ou un feu tout près.",
                                     "You need flint and steel in the other hand, or a fire nearby."),
    f"message.{MOD}.smoking.pipe_empty": ("La pipe est vide : prends du tabac séché dans l'autre main.",
                                          "The pipe is empty: hold dried tobacco in the other hand."),
}

if __name__ == "__main__":
    textures()
    data()
    lang(NAMES)
    print("ok")
