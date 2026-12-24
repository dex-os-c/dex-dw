"""Scores app/src/main/assets/intent.bin (or a given file) the way the app uses it."""
import json, struct, sys, urllib.request, numpy as np

def fnv(s, dim):
    h = 2166136261
    for b in s.encode(): h = ((h ^ b) * 16777619) & 0xFFFFFFFF
    return h % dim

raw = open(sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/intent.bin", "rb").read()
dim, n = struct.unpack(">ii", raw[:8])
labels = raw[8:8 + n].decode().split(",")
values = np.frombuffer(raw[8 + n:], ">f4")
W = values[:dim * len(labels)].reshape(len(labels), dim); bias = values[dim * len(labels):]

def answer(text):
    words = text.lower().split()
    grams = ["w:" + w for w in words] + ["b:" + a + " " + c for a, c in zip(["^"] + words, words + ["$"])]
    for w in words:
        p = f"<{w}>"; grams += ["c:" + p[i:i+3] for i in range(len(p) - 2)]
    x = np.zeros(dim)
    for g in grams: x[fnv(g, dim)] += 1
    z = W @ (x / max(np.linalg.norm(x), 1e-9)) + bias
    p = np.exp(z - z.max()); p /= p.sum()
    best = int(p.argmax())
    return "complex" if p[best] < 0.7 else labels[best]

rows = [l.rstrip("\n").split("\t") for l in open("tools/eval_commands.tsv") if l.strip()]
commands = [(y, t) for y, t in rows if y != "complex"]
got = [(y, answer(t)) for y, t in commands]
acted = [(y, a) for y, a in got if a != "complex"]
print("commands:", len(commands), "handled:", len(acted), "right:", sum(y == a for y, a in acted), "wrong:", sum(y != a for y, a in acted))
chat = [t for y, t in rows if y == "complex"]
print("chat wrongly acted on:", sum(answer(t) != "complex" for t in chat), "of", len(chat))
data = json.load(urllib.request.urlopen("https://raw.githubusercontent.com/clinc/oos-eval/master/data/data_full.json", timeout=60))
oos = [t for t, _ in data["oos_test"]]
print("public unrelated sentences wrongly acted on:", sum(answer(t) != "complex" for t in oos), "of", len(oos))
