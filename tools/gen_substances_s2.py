"""Données et textures des lots S2 et S3 (boissons, alambic, café, herbe-songe, labo, poussière). Depuis la racine."""
from gen_substances_s1 import ASSETS, DATA, MOD, RES, Tex, lang, out, rid


def bottle(name, liquid, shade, label):
    t = Tex(sum(map(ord, name)))
    for y in range(1, 5):
        for x in (7, 8):
            t.px(x, y, "BFD8D2")
    t.px(7, 1, "8A6A3C")
    t.px(8, 1, "8A6A3C")
    for y in range(5, 15):
        half = 2 if y == 5 else 3
        for x in range(8 - half, 8 + half):
            edge = x in (8 - half, 8 + half - 1) or y == 14
            t.px(x, y, shade if edge else liquid)
    for y in (9, 10, 11):
        for x in range(6, 10):
            t.px(x, y, label)
    t.px(6, 7, "FFFFFF")
    t.save("item", name)


def cup(name):
    t = Tex(sum(map(ord, name)))
    for y in range(7, 14):
        for x in range(4, 11):
            t.px(x, y, "D8D2C4" if x not in (4, 10) and y != 13 else "A39C8C")
    for x in range(5, 10):
        t.px(x, 7, "4A2A16")
    for x, y in ((11, 8), (12, 9), (12, 10), (11, 11)):
        t.px(x, y, "A39C8C")
    for x, y in ((6, 5), (6, 3), (8, 4), (8, 2)):
        t.px(x, y, "EEEEEE")
    t.save("item", name)


def beans(name, c1, c2):
    t = Tex(sum(map(ord, name)))
    for x, y in ((3, 4), (9, 2), (6, 8), (11, 9), (3, 11), (9, 12)):
        for dx, dy, c in ((0, 0, c1), (1, 0, c1), (0, 1, c1), (1, 1, c2), (2, 1, c1), (1, 2, c2), (2, 2, c1)):
            t.px(x + dx, y + dy, c)
    t.save("item", name)


def bush(stage):
    """Le caféier : un buisson qui grossit, puis ses cerises rouges."""
    t = Tex(520 + stage)
    height = (4, 7, 11, 11)[stage]
    t.line(8, 15, 8, 16 - height, "5A4326")
    for i in range(height - 1):
        y = 15 - i
        half = min(6, 2 + min(i, height - i))
        for x in range(8 - half, 8 + half):
            if t.rnd.random() < 0.55:
                t.px(x, y, t.rnd.choice(("2F6B2F", "3D8038", "275A28")))
    if stage == 3:
        for x, y in ((5, 8), (10, 9), (7, 11), (11, 12), (4, 12), (9, 7)):
            t.px(x, y, "C32F27")
            t.px(x, y + 1, "8E1F1A")
    t.save("block", f"coffee_stage{stage}")
    return t


def textures():
    bottle("beer", "D9A52B", "9C7317", "F2E6C4")
    bottle("cider", "C98A2E", "8F5E18", "B8D470")
    bottle("cane_must", "B9C46A", "87913F", "E6E0B0")
    bottle("rum", "8A4A1E", "572C0E", "E8D49A")
    bottle("apple_brandy", "E0A24A", "A86E22", "C9453B")
    bottle("berry_wine_bottle", "7A1F45", "4B0F29", "E9D7DF")
    cup("coffee")
    beans("coffee_cherries", "C32F27", "8E1F1A")
    beans("coffee_beans", "8FA35A", "62753A")
    beans("roasted_coffee_beans", "5A3218", "341B0B")
    for s in range(4):
        bush(s)
    bush(3).save("block", "wild_coffee")
    # Poussière d'épave : un petit tas gris-vert dans un papier.
    t = Tex(540)
    for y in range(9, 14):
        half = 2 + (y - 9)
        for x in range(8 - half, 8 + half):
            t.px(x, y, t.rnd.choice(("B9C9B2", "A2B59C", "D4E0CE")))
    for x in range(1, 15):
        t.px(x, 14, "E9E2CF")
    t.save("item", "wreck_dust")
    t = Tex(541)
    for y in range(5, 13):
        for x in range(3, 13):
            t.px(x, y, "6E4A2C" if (x + y) % 4 else "8A5F38")
    for x, y in ((5, 6), (9, 7), (7, 10), (11, 9), (4, 10)):
        t.px(x, y, "9C7FCB")
    for x in range(3, 13):
        t.px(x, 4, "B58A5A")
    t.save("item", "dreamherb_cake")
    t = Tex(542)
    for i in range(11):
        x, y = 13 - i, 3 + i
        c = "7B5EA8" if i < 2 else "E5DFD2"
        t.px(x, y, c)
        t.px(x - 1, y + 1, c)
        t.px(x, y + 1, "BDB6A6")
    t.save("item", "dream_roll")
    # Icônes des effets (18 x 18).
    from PIL import Image, ImageDraw
    for name, color, mark in (("drunk", (217, 165, 43), "waves"), ("blackout", (40, 40, 48), "dot"),
                              ("dream", (156, 127, 203), "waves"), ("wreck_rush", (120, 210, 90), "up"),
                              ("wreck_crash", (90, 110, 80), "down")):
        img = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.ellipse((1, 1, 16, 16), fill=color + (255,), outline=(20, 20, 20, 255))
        white = (255, 255, 255, 255)
        if mark == "waves":
            for y in (6, 11):
                d.line([(4, y), (7, y - 2), (10, y), (13, y - 2)], fill=white)
        elif mark == "dot":
            d.ellipse((6, 6, 11, 11), fill=white)
        else:
            tip, base = (4, 11) if mark == "up" else (13, 6)
            d.polygon([(9, tip), (4, base), (13, base)], fill=white)
        import os
        os.makedirs(f"{ASSETS}/textures/mob_effect", exist_ok=True)
        img.save(f"{ASSETS}/textures/mob_effect/{name}.png")


def generated(item, texture=None):
    out(f"{ASSETS}/models/item/{item}.json",
        {"parent": "minecraft:item/generated", "textures": {"layer0": rid(texture or f"item/{item}")}})


def data():
    for item in ("beer", "cider", "cane_must", "rum", "apple_brandy", "coffee", "coffee_cherries", "coffee_beans",
                 "roasted_coffee_beans", "wreck_dust", "dreamherb_cake", "dream_roll"):
        generated(item)
    generated("berry_wine", "item/berry_wine_bottle")
    generated("wild_coffee", "block/wild_coffee")
    variants = {}
    for age, stage in enumerate((0, 0, 1, 1, 2, 2, 2, 3)):
        variants[f"age={age}"] = {"model": rid(f"block/coffee_stage{stage}")}
    out(f"{ASSETS}/blockstates/coffee_crop.json", {"variants": variants})
    for s in range(4):
        out(f"{ASSETS}/models/block/coffee_stage{s}.json", {"parent": "minecraft:block/cross",
            "render_type": "minecraft:cutout", "textures": {"cross": rid(f"block/coffee_stage{s}")}})
    out(f"{ASSETS}/blockstates/wild_coffee.json", {"variants": {"": {"model": rid("block/wild_coffee")}}})
    out(f"{ASSETS}/models/block/wild_coffee.json", {"parent": "minecraft:block/cross",
        "render_type": "minecraft:cutout", "textures": {"cross": rid("block/wild_coffee")}})
    out(f"{ASSETS}/particles/green_smoke.json", {"textures": [f"minecraft:big_smoke_{i}" for i in range(12)]})

    cherries, beans_ = rid("coffee_cherries"), rid("coffee_beans")
    mature = {"condition": "minecraft:block_state_property", "block": rid("coffee_crop"), "properties": {"age": "7"}}

    def count(lo, hi):
        return {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}

    out(f"{DATA}/loot_tables/blocks/coffee_crop.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "name": cherries, "conditions": [mature], "functions": [count(2, 4)]},
            {"type": "minecraft:item", "name": cherries}]}]}],
        "functions": [{"function": "minecraft:explosion_decay"}]})
    out(f"{DATA}/loot_tables/blocks/wild_coffee.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": cherries, "functions": [count(2, 3)]}]}],
        "functions": [{"function": "minecraft:explosion_decay"}]})

    def shapeless(name, ingredients, result, n=1):
        out(f"{DATA}/recipes/{name}.json", {"type": "minecraft:crafting_shapeless",
            "ingredients": [{"item": i} for i in ingredients], "result": {"item": result, "count": n}})

    shapeless("coffee_beans", [cherries], beans_, 2)
    shapeless("dreamherb_cake", [rid("dried_dreamherb"), "minecraft:wheat", "minecraft:sugar", "minecraft:egg"],
              rid("dreamherb_cake"))
    shapeless("dream_roll", [rid("dried_dreamherb"), "minecraft:paper"], rid("dream_roll"))
    out(f"{DATA}/recipes/roasted_coffee_beans_from_smelting.json", {"type": "minecraft:smelting",
        "ingredient": {"item": beans_}, "result": rid("roasted_coffee_beans"), "experience": 0.1,
        "cookingtime": 200})
    water = [{"item": "minecraft:water_bucket"}, {"item": rid("potable_water_bottle")}]
    shapeless_water = {"type": "minecraft:crafting_shapeless", "ingredients": [
        {"item": rid("roasted_coffee_beans")}, {"item": rid("roasted_coffee_beans")}, {"item": "minecraft:glass_bottle"},
        water], "result": {"item": rid("coffee")}}
    out(f"{DATA}/recipes/coffee.json", shapeless_water)

    def entry(item, n):
        ingredient = water if item == "water" else {"item": item}
        return {"ingredient": ingredient, "count": n}

    def barrel(name, ingredients, result, n, ticks, extra=None):
        recipe = {"type": rid("fermenting"), "station": "barrel", "open_to_all": True,
                  "ingredients": [entry(i, c) for i, c in ingredients], "result": {"item": result, "count": n},
                  "ticks": ticks}
        recipe.update(extra or {})
        out(f"{DATA}/recipes/cellar/{name}.json", recipe)

    barrel("beer", [("minecraft:wheat", 8), ("water", 1)], rid("beer"), 1, 36000)
    barrel("cider", [("minecraft:apple", 8), ("water", 1)], rid("cider"), 1, 36000)
    barrel("wine", [("minecraft:sweet_berries", 8), ("water", 1)], rid("berry_wine"), 1, 48000,
           {"forgotten_result": {"item": rid("vinegar")}, "forgotten_after": 72000})
    barrel("cane_must", [("minecraft:sugar_cane", 8), ("water", 1)], rid("cane_must"), 2, 24000)

    def process(name, station, ingredients, result, n, ticks):
        out(f"{DATA}/recipes/processing/{name}.json", {"type": rid("processing"), "station": station,
            "ingredients": [{"ingredient": {"item": i}, "count": c} for i, c in ingredients],
            "result": {"item": result, "count": n}, "ticks": ticks})

    process("rum", "still", [(rid("cane_must"), 2)], rid("rum"), 1, 2400)
    process("apple_brandy", "still", [(rid("cider"), 2)], rid("apple_brandy"), 1, 2400)
    process("wreck_dust", "lab", [(rid("dried_ruin_mushroom"), 3), ("minecraft:gunpowder", 1),
                                  ("minecraft:sugar", 1)], rid("wreck_dust"), 4, 6000)

    def shaped(name, pattern, key, result):
        out(f"{DATA}/recipes/{name}.json", {"type": "minecraft:crafting_shaped", "pattern": pattern,
            "key": {k: {"item": v} for k, v in key.items()}, "result": {"item": result}})

    shaped("still", [" C ", "C C", "CBC"], {"C": "minecraft:copper_ingot", "B": "minecraft:barrel"}, rid("still"))
    shaped("clandestine_lab", ["G G", "GCG", "III"],
           {"G": "minecraft:glass", "C": "minecraft:cauldron", "I": "minecraft:iron_ingot"}, rid("clandestine_lab"))
    for block in ("still", "clandestine_lab"):
        out(f"{DATA}/loot_tables/blocks/{block}.json", {"type": "minecraft:block", "pools": [
            {"rolls": 1, "entries": [{"type": "minecraft:item", "name": rid(block)}],
             "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    # Le caféier sauvage : forêts et jungles.
    out(f"{DATA}/worldgen/configured_feature/patch_wild_coffee.json", {"type": "minecraft:random_patch", "config": {
        "tries": 12, "xz_spread": 4, "y_spread": 3, "feature": {"feature": {"type": "minecraft:simple_block",
            "config": {"to_place": {"type": "minecraft:simple_state_provider",
                "state": {"Name": rid("wild_coffee")}}}},
            "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of",
                "predicates": [{"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                               {"type": "minecraft:would_survive", "state": {"Name": rid("wild_coffee")}}]}}]}}})
    out(f"{DATA}/worldgen/placed_feature/patch_wild_coffee.json", {"feature": rid("patch_wild_coffee"),
        "placement": [{"type": "minecraft:rarity_filter", "chance": 32}, {"type": "minecraft:in_square"},
                      {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"},
                      {"type": "minecraft:biome"}]})
    for i, biome in enumerate(("#minecraft:is_forest", "#minecraft:is_jungle")):
        out(f"{DATA}/forge/biome_modifier/wild_coffee_{i + 1}.json", {"type": "forge:add_features",
            "biomes": biome, "features": rid("patch_wild_coffee"), "step": "vegetal_decoration"})


NAMES = {
    f"block.{MOD}.coffee_crop": ("Caféier", "Coffee Plant"),
    f"block.{MOD}.wild_coffee": ("Caféier sauvage", "Wild Coffee Plant"),
    f"block.{MOD}.still": ("Alambic", "Still"),
    f"block.{MOD}.clandestine_lab": ("Labo clandestin", "Clandestine Lab"),
    f"item.{MOD}.coffee_cherries": ("Cerises de café", "Coffee Cherries"),
    f"item.{MOD}.coffee_beans": ("Grains de café verts", "Green Coffee Beans"),
    f"item.{MOD}.roasted_coffee_beans": ("Grains de café torréfiés", "Roasted Coffee Beans"),
    f"item.{MOD}.coffee": ("Café", "Coffee"),
    f"item.{MOD}.beer": ("Bouteille de bière", "Bottle of Beer"),
    f"item.{MOD}.cider": ("Bouteille de cidre", "Bottle of Cider"),
    f"item.{MOD}.cane_must": ("Moût de canne", "Cane Must"),
    f"item.{MOD}.rum": ("Bouteille de rhum", "Bottle of Rum"),
    f"item.{MOD}.apple_brandy": ("Eau-de-vie de pomme", "Apple Brandy"),
    f"item.{MOD}.dream_roll": ("Roulé d'herbe-songe", "Dreamherb Roll"),
    f"item.{MOD}.dreamherb_cake": ("Gâteau d'herbe-songe", "Dreamherb Cake"),
    f"item.{MOD}.wreck_dust": ("Poussière d'épave", "Wreck Dust"),
    f"effect.{MOD}.drunk": ("Ivresse", "Drunkenness"),
    f"effect.{MOD}.blackout": ("Malaise", "Blackout"),
    f"effect.{MOD}.dream": ("Songe", "Dreaming"),
    f"effect.{MOD}.wreck_rush": ("Montée", "Rush"),
    f"effect.{MOD}.wreck_crash": ("Descente", "Crash"),
    f"attribute.name.{MOD}.drunkenness": ("Ivresse", "Drunkenness"),
    f"tooltip.{MOD}.drink.glasses": ("Verres restants : %s", "Glasses left: %s"),
    f"message.{MOD}.processor.still.empty": ("Alambic vide : verse un moût ou une boisson.",
                                            "Empty still: pour in a must or a drink."),
    f"message.{MOD}.processor.lab.empty": ("Labo vide : il attend ses ingrédients.",
                                          "Empty lab: it needs ingredients."),
    f"message.{MOD}.processor.still.working": ("Ça distille : encore %s s.", "Distilling: %s s left."),
    f"message.{MOD}.processor.lab.working": ("Le mélange travaille : encore %s s.", "The mix is working: %s s left."),
    f"message.{MOD}.processor.holds": ("Dedans : %s", "Inside: %s"),
    f"message.{MOD}.processor.ready": ("Prêt : %s (main vide pour le prendre).",
                                      "Ready: %s (use an empty hand to take it)."),
    f"message.{MOD}.processor.cold": ("Il faut de la chaleur : un feu dessous, ou du charbon.",
                                     "It needs heat: a fire below, or coal."),
    f"message.{MOD}.processor.fuelled": ("Le foyer est déjà chargé.", "The firebox is already loaded."),
    f"message.{MOD}.processor.refused": ("Cela n'a rien à faire là.", "That does not belong in there."),
}

if __name__ == "__main__":
    textures()
    data()
    lang(NAMES)
    print("ok")
