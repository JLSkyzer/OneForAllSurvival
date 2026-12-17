"""Données et textures du lot S4 (éthylotest, test salivaire, charbon actif). Depuis la racine."""
from gen_substances_s1 import ASSETS, DATA, MOD, Tex, lang, out, rid


def textures():
    t = Tex(601)
    for y in range(5, 15):
        for x in range(5, 11):
            t.px(x, y, "3A3F46" if x not in (5, 10) and y != 14 else "22262B")
    for y in range(7, 10):
        for x in range(6, 10):
            t.px(x, y, "8FE3A8")
    for x, y in ((7, 12), (8, 12)):
        t.px(x, y, "D9433A")
    for y in range(1, 5):
        t.px(7, y, "EDEDED")
        t.px(8, y, "BDBDBD")
    t.save("item", "breathalyzer")
    t = Tex(602)
    for i in range(12):
        x, y = 2 + i, 13 - i
        t.px(x, y, "F2F2F2")
        t.px(x + 1, y, "C9C9C9")
    for x, y in ((2, 13), (3, 13), (2, 12), (3, 12)):
        t.px(x, y, "7FC6E8")
    for x, y in ((8, 7), (9, 6)):
        t.px(x, y, "D9433A")
    t.save("item", "saliva_test")
    t = Tex(603)
    for y in range(6, 14):
        for x in range(3, 13):
            t.px(x, y, "1E1E20" if (x + y) % 3 else "3A3A3E")
    for x in range(3, 13):
        t.px(x, 5, "E8E4DA")
        t.px(x, 14, "E8E4DA")
    for x, y in ((6, 9), (7, 9), (8, 9), (7, 8), (7, 10)):
        t.px(x, y, "F2F2F2")
    t.save("item", "activated_charcoal")


def data():
    for item in ("breathalyzer", "saliva_test", "activated_charcoal"):
        out(f"{ASSETS}/models/item/{item}.json",
            {"parent": "minecraft:item/generated", "textures": {"layer0": rid(f"item/{item}")}})

    def shaped(name, pattern, key):
        out(f"{DATA}/recipes/{name}.json", {"type": "minecraft:crafting_shaped", "pattern": pattern,
            "key": {k: {"item": v} for k, v in key.items()}, "result": {"item": rid(name)}})

    shaped("breathalyzer", [" G ", "IRI", " I "],
           {"G": "minecraft:glass_pane", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"})
    shaped("saliva_test", ["P", "R", "I"],
           {"P": "minecraft:paper", "R": "minecraft:redstone", "I": "minecraft:iron_nugget"})
    out(f"{DATA}/recipes/activated_charcoal.json", {"type": "minecraft:crafting_shapeless", "ingredients": [
        {"item": "minecraft:charcoal"}, {"item": "minecraft:charcoal"}, {"item": "minecraft:paper"}],
        "result": {"item": rid("activated_charcoal"), "count": 2}})


NAMES = {
    "record.oneforallsurvival.detox": ("Charbon actif", "Activated charcoal"),
    f"item.{MOD}.breathalyzer": ("Éthylotest", "Breathalyzer"),
    f"item.{MOD}.saliva_test": ("Test salivaire", "Saliva Test"),
    f"item.{MOD}.activated_charcoal": ("Charbon actif", "Activated Charcoal"),
    f"message.{MOD}.drugtest.too_far": ("Il faut être à moins de 2 blocs.", "You must be within 2 blocks."),
    f"message.{MOD}.drugtest.busy": ("%s a déjà une demande en attente.", "%s already has a pending request."),
    f"message.{MOD}.drugtest.asked.breath": ("%s demande un éthylotest (%s s pour répondre).",
                                            "%s asks for a breath test (%s s to answer)."),
    f"message.{MOD}.drugtest.asked.saliva": ("%s demande un test salivaire (%s s pour répondre).",
                                            "%s asks for a saliva test (%s s to answer)."),
    f"message.{MOD}.drugtest.accept": ("[Accepter]", "[Accept]"),
    f"message.{MOD}.drugtest.refuse": ("[Refuser]", "[Refuse]"),
    f"message.{MOD}.drugtest.sent": ("Demande envoyée à %s.", "Request sent to %s."),
    f"message.{MOD}.drugtest.invalid": ("Cette demande n'est plus valable.", "This request is no longer valid."),
    f"message.{MOD}.drugtest.refused": ("%s refuse le dépistage : c'est noté au casier.",
                                       "%s refuses the test: it goes on their record."),
    f"message.{MOD}.drugtest.you_refused": ("Ton refus est noté au casier.", "Your refusal is on your record."),
    f"message.{MOD}.drugtest.result": ("%s : %s", "%s: %s"),
    f"message.{MOD}.drugtest.tested": ("%s a fait le dépistage.", "%s ran the test."),
    f"message.{MOD}.charcoal.useless": ("%s n'a rien à soigner.", "%s has nothing to treat."),
    f"message.{MOD}.charcoal.given": ("Charbon actif donné à %s.", "Activated charcoal given to %s."),
    f"message.{MOD}.charcoal.received": ("%s t'a donné du charbon actif.", "%s gave you activated charcoal."),
}

if __name__ == "__main__":
    textures()
    data()
    lang(NAMES)
    print("ok")
