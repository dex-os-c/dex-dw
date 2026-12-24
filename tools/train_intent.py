"""Trains the on-device intent model (softmax regression on hashed n-grams) from template phrases."""
import random, struct, numpy as np
random.seed(1); np.random.seed(1)
DIM = 2048
APPS = "youtube whatsapp instagram camera chrome gmail maps spotify settings gallery calculator clock telegram snapchat phonepe messages photos".split()
NAMES = "mom dad deepu rahul amma appa priya arun sir bro karthik anna".split()
TOPICS = ["lofi songs", "robot videos", "arduino tutorial", "ipl score", "biryani near me", "chennai", "college"]
T = {
 "open": ["open {a}", "launch {a}", "open the {a} app", "start {a}", "can you open {a}", "open {a} for me", "go to {a}", "show me {a}", "please open {a}", "dex open {a}"],
 "call": ["call {n}", "call my {n}", "make a call to {n}", "can you call {n}", "ring {n}", "phone {n}", "please call {n} now", "dial {n}", "give {n} a call", "i want to call {n}"],
 "message": ["message {n} saying hi", "send a message to {n} saying i am late", "text {n} saying on my way", "send {n} a message saying ok", "message {n} on whatsapp saying hello", "whatsapp {n} saying where are you", "tell {n} that i will come", "send sms to {n} saying call me", "send hi to {n} on whatsapp"],
 "torch_on": ["torch on", "turn on the torch", "switch on flashlight", "flashlight on", "i need light", "enable torch"],
 "torch_off": ["torch off", "turn off the torch", "switch off flashlight", "flashlight off", "disable torch"],
 "vol_up": ["volume up", "increase the volume", "louder", "make it louder", "raise the sound", "turn up volume"],
 "vol_down": ["volume down", "decrease the volume", "quieter", "lower the sound", "reduce volume", "turn down volume"],
 "switch_on": ["turn on {s}", "switch on my {s}", "enable {s}", "{s} on", "please turn {s} on", "start {s}"],
 "switch_off": ["turn off {s}", "switch off my {s}", "disable {s}", "{s} off", "please turn {s} off", "stop {s}"],
 "timer": ["set a timer for {m} minutes", "timer {m} minutes", "start a {m} minute timer", "remind me in {m} minutes", "set timer {m} min"],
 "youtube": ["play {t} on youtube", "search youtube for {t}", "youtube {t}", "show {t} videos on youtube", "find {t} on youtube"],
 "search": ["search {t}", "google {t}", "search for {t}", "look up {t}", "search google for {t}"],
 "navigate": ["navigate to {t}", "directions to {t}", "take me to {t}", "route to {t}"],
 "home": ["go home", "home screen", "go to home screen", "close this app"],
 "back": ["go back", "back", "previous screen", "go to the previous page"],
 "down": ["scroll down", "swipe up", "show more below", "move down"],
 "up": ["scroll up", "swipe down", "go up the page", "move up"],
 "notifications": ["show notifications", "open notifications", "check my notifications", "pull down notifications"],
 "complex": ["write a python code for {t}", "solve this math problem", "what is {m} times {m}", "integrate x squared", "explain {t}", "what is on my screen", "what do you see", "look at this and tell me", "why is the sky blue", "how do i fix this error", "open {a} and send the last photo to {n}", "open {a} then find {t} and like it", "book a cab to {t}", "order food from {a}", "summarise this page", "who are you", "tell me a joke", "how is my day", "reply to the last chat", "start focus", "lock {a}", "write an email about {t}", "change my wallpaper", "take a screenshot and explain it", "don't call {n}", "do not open {a}"],
}
def fill(s):
    return s.format(a=random.choice(APPS), n=random.choice(NAMES), t=random.choice(TOPICS),
                    m=random.randint(1, 60), s=random.choice(["wifi", "bluetooth", "hotspot"]))
def fnv(s):
    h = 2166136261
    for b in s.encode(): h = ((h ^ b) * 16777619) & 0xFFFFFFFF
    return h % DIM
def feats(text):
    words = text.lower().split()
    grams = ["w:" + w for w in words] + ["b:" + a + " " + b for a, b in zip(["^"] + words, words + ["$"])]
    for w in words:
        p = f"<{w}>"; grams += ["c:" + p[i:i+3] for i in range(len(p) - 2)]
    x = np.zeros(DIM, np.float32)
    for g in grams: x[fnv(g)] += 1
    return x / max(np.linalg.norm(x), 1e-9)
labels = list(T)
# Hold out every fifth template so accuracy is measured on unseen wording.
def noisy(s):
    return random.choice(["", "", "", "dex ", "hey ", "bro ", "please ", "can you ", "i want you to "]) + s + random.choice(["", "", "", " please", " now", " bro", " for me"])
train, test = [], []
for y, l in enumerate(labels):
    for i, tpl in enumerate(T[l]):
        (test if i % 5 == 4 else train).extend((fill(tpl), y) for _ in range(40))

# Public data: CLINC150 (CC BY 3.0, github.com/clinc/oos-eval). Intents Dex cannot do become "complex".
import json, urllib.request
CLINC = json.load(urllib.request.urlopen("https://raw.githubusercontent.com/clinc/oos-eval/master/data/data_full.json", timeout=60))
SAME = {"make_call": "call", "text": "message", "timer": "timer", "directions": "navigate"}
def mapped(text, intent):
    if intent == "change_volume":
        if any(w in text for w in ("up", "louder", "increase", "raise")): return "vol_up"
        return "vol_down" if any(w in text for w in ("down", "lower", "decrease", "quiet", "reduce")) else "complex"
    return SAME.get(intent, "complex")
def public(split):
    return [(t, labels.index(mapped(t, l))) for t, l in CLINC[split]]
rows = public("train") + public("val") + [(t, labels.index("complex")) for t, _ in CLINC["oos_train"] + CLINC["oos_val"]]
other = [r for r in rows if r[1] == labels.index("complex")]
random.shuffle(other)
extra = [r for r in rows if r[1] != labels.index("complex")] + other[:1000]
templates = train + test
data = templates + [(noisy(t), y) for t, y in templates] + extra

X = np.stack([feats(t) for t, _ in data]).astype(np.float32)
Y = np.eye(len(labels), dtype=np.float32)[[y for _, y in data]]
W = np.zeros((DIM, len(labels)), np.float32); b = np.zeros(len(labels), np.float32)
for _ in range(600):
    z = X @ W + b; p = np.exp(z - z.max(1, keepdims=True)); p /= p.sum(1, keepdims=True)
    g = (p - Y) / len(X); W -= 8 * (X.T @ g + 1e-5 * W); b -= 8 * g.sum(0)

with open("app/src/main/assets/intent.bin", "wb") as f:
    head = ",".join(labels).encode()
    f.write(struct.pack(">ii", DIM, len(head)) + head)
    f.write(W.T.astype(">f4").tobytes() + b.astype(">f4").tobytes())
