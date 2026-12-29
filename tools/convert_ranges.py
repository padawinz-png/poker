"""Turns Leakproof's nodes.json into facing_raise.txt: python3 -I tools/convert_ranges.py nodes.json > facing_raise.txt"""
import json
import sys

RANKS = "AKQJT98765432"
HANDS = [a + b if a == b else a + b + "s" if i < j else b + a + "o" for i, a in enumerate(RANKS) for j, b in enumerate(RANKS)]
SEATS = {"HJ": "MP"}  # The app calls the second of six seats MP.

print("# Preflop ranges: Leakproof 6max-100bb-norake 1.0.0 (https://github.com/a-hanamoto/leakproof-preflop-ranges),")
print("# CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/). Changed: only the answers to a raise, all-ins counted")
print("# as raises, HJ called MP, and stored as twelfths. Columns: seat, raiser, raise size, raises, calls. 0 to c = 0 to 12.")
for node in json.load(open(sys.argv[1])):
    if node["raises"] != 1:
        continue
    raiser, _, size = node["line"].split()
    raises, calls = "", ""
    for hand in HANDS:
        entry = node["classes"][hand]
        assert entry["reach"] == 1
        share = dict(zip(node["actions"], entry["strategy"]))
        assert abs(sum(share.values()) - 1) < 0.001
        call = share.get("call", 0) * 12
        up = (1 - share["fold"]) * 12 - call
        assert abs(call - round(call)) < 0.02 and abs(up - round(up)) < 0.02, (node["line"], hand, share)
        raises += "0123456789abc"[round(up)]
        calls += "0123456789abc"[round(call)]
    print(SEATS.get(node["actor"], node["actor"]), SEATS.get(raiser, raiser), size.removesuffix("bb"), raises, calls)
