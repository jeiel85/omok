"""Plays omok against the computer by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
The board is a picture: a screen-reader dump says how many stones of each colour are on it, not where. So where the stones go is read from what the debug build
writes to the log (tag "omok": "board x0 y0 x1 y1" (where the first and last lines are on the screen), "choose 84", "put 1 84" (the colour and the place: row x 13 + column),
"undo 6" (moves left), "new 1" (the level), "over 2 23" (the winner's colour or 0, and the moves)). The script keeps a board of its own from those lines
and finds the five in a row itself.
"""
import queue, re, subprocess, sys, threading, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.omok.debug"
OUT.mkdir(parents=True, exist_ok=True)
HAPPENED = ("choose", "put", "undo", "new", "over")
N, LEVELS, RULES = 13, ["쉬움", "보통", "어려움"], "검은 돌과 흰 돌을 번갈아"
POINT, AGAIN, BUSY = "둘 자리를 눌러요", "한 번 더 누르거나", "컴퓨터가 두는 중"

def five(cells, place):
    """Whether the stone at a place is in a row of five or more of its colour (the script's own look at the board)."""
    c = cells[place]
    for dx, dy in ((1, 0), (0, 1), (1, 1), (1, -1)):
        n = 1
        for s in (1, -1):
            x, y = place % N + s * dx, place // N + s * dy
            while 0 <= x < N and 0 <= y < N and cells[y * N + x] == c: n += 1; x += s * dx; y += s * dy
        if n >= 5: return True
    return False

def adb(*a, raw=False, wait=240):
    # A command the emulator never answers is named at once, instead of holding the whole run until its time is up.
    try: r = subprocess.run(["adb", *a], capture_output=True, check=True, timeout=wait).stdout
    except subprocess.TimeoutExpired: print(f"FAILED adb {' '.join(a)[:90]} gave no answer in {wait} s", flush=True); raise
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true") if PKG.endswith(".debug") else ""

class Log:
    """What the debug build says as it happens, each word with the moment it arrived here."""
    def __init__(self):
        subprocess.run(["adb", "logcat", "-c"], check=False, timeout=60)
        self.p = subprocess.Popen(["adb", "logcat", "-v", "raw", "-s", "omok:D"], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        self.q = queue.Queue(); self.all = []; self.box = None
        threading.Thread(target=self.read, daemon=True).start()
    def read(self):
        for line in self.p.stdout: self.q.put((time.time(), line.decode("utf-8", "replace").split()))
    def take(self, wait=0.0):
        """Takes in what was said since the last call; waits up to `wait` seconds for the first of it."""
        got = []
        try:
            got.append(self.q.get(timeout=wait) if wait > 0 else self.q.get_nowait())
            while True: got.append(self.q.get_nowait())
        except queue.Empty: pass
        for t, w in got:
            if not w: continue
            if w[0] == "board" and len(w) == 5: self.box = tuple(int(v) for v in w[1:])
            elif w[0] in HAPPENED: self.all.append((t, w))
    def said(self, word, since=0.0, until=None): self.take(); return [w for t, w in self.all if w[0] == word and t >= since and (until is None or t < until)]
    def wait(self, word, seconds, since):
        """The first time `word` is said after the moment `since`, waited for up to some seconds from now; None if it is not said."""
        end = time.time() + seconds
        while True:
            x = self.said(word, since)
            if x or time.time() >= end: return x[0] if x else None
            self.take(.3)

def screen(tries=4):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the table: it is told to wait. A screen that could not be read is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if m and tries: x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1); return screen(tries - 1)
    if "<node" not in xml and tries: time.sleep(.3); return screen(tries - 1)
    return xml
def tap(p, rest=.15): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(rest)
def check(ok, what, seconds=8):
    """ok may be a function: it is then asked again for a few seconds."""
    if callable(ok):
        end = time.time() + seconds; good = ok()
        while not good and time.time() < end: time.sleep(.4); good = ok()
        ok = good
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok:
        shot("failed"); xml = screen(); (OUT / "failed.xml").write_text(xml, "utf-8")
        print("on the screen:", says(xml)[:30], "| saved:", saved(), "| the log's last words:", [" ".join(w) for t, w in log.all[-25:]], flush=True)
        raise SystemExit(what)
def nodes(xml):
    out = []
    for n in re.findall(r"<node [^>]*>", xml):
        words = re.search(r'content-desc="([^"]+)"', n) or re.search(r'text="([^"]+)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if words and b: out.append((words[1], tuple(int(v) for v in b.groups())))
    return out
def says(xml=None): return [w for w, b in nodes(xml or screen())]
def middle(b): return ((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)
def find(words, xml=None, starts=False):
    b = next((b for w, b in nodes(xml or screen()) if (w.startswith(words) if starts else w == words)), None)
    return middle(b) if b else None
def named(words, xml=None, starts=False): return find(words, xml, starts) is not None
def table(xml=None):
    """The table as the screen tells it: the level, how many stones of each colour, and which panel is up. None while it cannot be read."""
    xml = xml or screen(); g = {"xml": xml, "level": None, "black": None, "white": None, "panel": None}
    for w in says(xml):
        if x := re.fullmatch(r"수준 고르기\. 지금 (.+)", w): g["level"] = LEVELS.index(x[1])
        elif x := re.fullmatch(r"오목판\. 검은 돌 (\d+)개, 흰 돌 (\d+)개", w): g["black"], g["white"] = int(x[1]), int(x[2])
        elif w == "판 보기": g["panel"] = "end"
        elif w.startswith(RULES): g["panel"] = "rules"
        elif w.startswith("쉬움. "): g["panel"] = "level"
        elif w == "두던 판은 없어져요.": g["panel"] = "new"
    return g if g["level"] is not None and g["black"] is not None else None
def saved():
    """What is written down (the debug build only): the level and moves of the game, and what was won, lost and drawn."""
    s = save(); g = re.search(r'name="game">(\d)\|([\d,]*)<', s); t = re.search(r'name="tally">1;([\d;]+)<', s)
    return ((int(g[1]), [int(v) for v in g[2].split(",") if v]) if g else None, [int(v) for v in t[1].split(";")] if t else None)
def start(fresh=False):
    """Opens the game, `fresh` with nothing written down at all (the debug build only). Gives the table as it came up."""
    sh("input keyevent 3"); time.sleep(.6); sh(f"am force-stop {PKG}")
    if fresh: subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'rm -f shared_prefs/play.xml'"], check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.omok.ui.MainActivity"); began = time.time(); g = table()
    while not g:
        if time.time() - began > 40: check(False, "the table came up")
        time.sleep(1); g = table()
    return g
def at(place):
    """Where a place is on the screen."""
    b = log.box; return (b[0] + (b[2] - b[0]) * (place % N) / (N - 1), b[1] + (b[3] - b[1]) * (place // N) / (N - 1))
def stones(black, white): return lambda: (lambda g: g is not None and (g["black"], g["white"]) == (black, white))(table())
def puts(since):
    """The stones the app said were put since a moment, in order."""
    log.take(); return [w for a, w in log.all if w[0] == "put" and a >= since]

adb("install", "-r", DEBUG); log = Log(); WIDE, HIGH = (int(v) for v in re.search(r"(\d+)x(\d+)", sh("wm size")).groups())
g = start(fresh=True); shot("1-start"); log.take()
check(g["level"] == 1 and (g["black"], g["white"]) == (0, 0) and g["panel"] is None and named(POINT, g["xml"], starts=True), "an empty board waits, at the middle level")
b = log.box; check(b is not None and 0 < b[0] < b[2] < WIDE and 0 < b[1] < b[3] < HIGH and abs((b[2] - b[0]) - (b[3] - b[1])) <= 2 and saved() == (None, None), f"the board is told where it is, and is square ({b}); nothing is written down yet")
HELP = find("놀이 방법", g["xml"])
tap(HELP); check(lambda: (table() or {}).get("panel") == "rules", "the rules open"); shot("2-rules"); sh("input keyevent 4"); check(lambda: (lambda s: s is not None and s["panel"] is None)(table()), "back closes them")
tap(find("소리 끄기")); check(lambda: named("소리 켜기"), "the sound can be turned off"); g = start(); check(named("소리 켜기", g["xml"]), "and stays off"); tap(find("소리 켜기")); check(lambda: named("소리 끄기"), "and on again")

# The levels: the easy one is chosen.
tap(find("수준 고르기", starts=True)); check(lambda: (table() or {}).get("panel") == "level", "the levels open"); g = table(); shot("3-levels")
for name in LEVELS: check(find(f"{name}. ", g["xml"], starts=True) is not None and any(w.startswith(f"{name}. ") and w.endswith("0승 0패") for w in says(g["xml"])), f"{name} is there, with nothing won or lost")
t = time.time(); tap(find("쉬움. ", g["xml"], starts=True)); check(log.wait("new", 4, t) == ["new", "0"], "the easy level is chosen, on a new board")
check(lambda: (lambda s: s is not None and s["level"] == 0 and s["panel"] is None)(table()) and saved()[0] == (0, []), "it is the one on the screen, and written down")

# A place is pointed at first, and played by pointing at it again; the computer answers.
mid = 6 * N + 6; t = time.time(); tap(at(mid)); check(log.wait("choose", 4, t) == ["choose", str(mid)], "a touch points at a place"); check(lambda: named(AGAIN, starts=True) and stones(0, 0)(), "nothing is played yet")
other = 7 * N + 7; t = time.time(); tap(at(other)); check(log.wait("choose", 4, t) == ["choose", str(other)] and not log.said("put", t), "a touch elsewhere points there instead")
t = time.time(); tap(at(other)); check(log.wait("put", 4, t) == ["put", "1", str(other)], "the same place again plays it"); mine = [other]
check(lambda: len(puts(t)) == 2, "the computer answers", 10); p = puts(t)
check(p[1][1] == "2" and int(p[1][2]) != other and 0 <= int(p[1][2]) < N * N, f"with a white stone on another place: {p}"); theirs = [int(p[1][2])]
check(stones(1, 1), "one stone each is on the board"); shot("4-two-stones"); check(lambda: saved()[0] == (0, [other, theirs[0]]), "and written down")
# The button plays the place pointed at; a taken place cannot be pointed at.
free = next(p for p in (mid, mid + 1, mid - 1, mid + N) if p not in mine + theirs)
t = time.time(); tap(at(free)); check(log.wait("choose", 4, t) is not None, "another place is pointed at"); t = time.time(); tap(find("두기")); check(log.wait("put", 4, t) == ["put", "1", str(free)], "the button plays it")
check(lambda: len(puts(t)) == 2, "the computer answers again", 10); theirs.append(int(puts(t)[1][2])); mine.append(free)
check(stones(2, 2), "two stones each"); t = time.time(); tap(at(theirs[0])); tap(at(mine[0])); time.sleep(1); check(not [w for w in HAPPENED if log.said(w, t)], "a taken place cannot be pointed at")
# A step back takes the last stone of each off.
t = time.time(); tap(find("되돌리기")); check(log.wait("undo", 4, t) == ["undo", "2"], "a step back"); check(stones(1, 1), "takes one stone of each off"); check(lambda: saved()[0] == (0, [mine[0], theirs[0]]), "and it is written down")
# Opened again, the game is as it was.
g = start(); log.take(); check(g["level"] == 0 and (g["black"], g["white"]) == (1, 1) and g["panel"] is None, "opened again, the game goes on where it was")
t = time.time(); tap(find("새 판", g["xml"])); check(log.wait("new", 4, t) == ["new", "0"], "with few stones on it a new board comes at once"); check(stones(0, 0), "it is empty")

# A whole game: black goes to the nearest free place to the middle, row by row; the script keeps its own board from what the app tells.
cells = [0] * (N * N); order = sorted(range(N * N), key=lambda p: (max(abs(p % N - 6), abs(p // N - 6)), p)); t0 = time.time(); over = None; asked = False
while over is None and time.time() - t0 < 600:
    place = next(p for p in order if cells[p] == 0); t = time.time(); tap(at(place)); tap(at(place))
    w = log.wait("put", 5, t); check(w == ["put", "1", str(place)], f"black plays {place}: {w}"); cells[place] = 1
    done = time.time() + 10
    while time.time() < done:
        log.take(.3); told = [x for a, x in log.all if a >= t and x[0] in ("put", "over")]
        if any(x[0] == "over" for x in told) or len([x for x in told if x[0] == "put"]) >= 2: break
    for x in told[1:]:
        if x[0] == "put": check(x[1] == "2" and cells[int(x[2])] == 0, f"white plays a free place: {x}"); cells[int(x[2])] = 2
        else: over = x
    # (The stone that ends a game is told before the end is: with a five on the script's own board, the end is waited for.)
    if over is None and any(five(cells, p) for p in range(N * N) if cells[p]): over = log.wait("over", 5, t); check(over is not None, "the end is told")
    if over is None and not asked and sum(1 for c in cells if c) >= 6:
        # With a game under way, a new board is asked about first.
        asked = True; tap(find("새 판")); check(lambda: (table() or {}).get("panel") == "new", "a new board is asked about in the middle of a game"); shot("5-asked"); sh("input keyevent 4")
        check(stones(sum(1 for c in cells if c == 1), sum(1 for c in cells if c == 2)), "closed, the game is as it was")
check(over is not None and asked, f"the game came to an end: {over}"); winner, count = int(over[1]), int(over[2]); placed = sum(1 for c in cells if c)
last = [int(x[2]) for a, x in log.all if a >= t0 and x[0] == "put"][-1]
check(winner in (1, 2) and count == placed and cells[last] == winner and five(cells, last) and not any(five(cells, p) for p in range(N * N) if cells[p] and cells[p] != winner), f"the winner ({winner}) has five in a row through the last stone, and the other has none; {count} stones")
check(lambda: (table() or {}).get("panel") == "end", "the end panel comes up"); g = table(); shot("6-end"); won, lost = (1, 0) if winner == 1 else (0, 1)
check(named("이겼어요" if winner == 1 else "졌어요", g["xml"]) and named(f"{count}수", g["xml"]) and named(f"쉬움: {won}승 {lost}패", g["xml"]), "the panel says who won, in how many stones, and the count at this level")
check(lambda: saved()[1] == [won, lost, 0, 0, 0, 0, 0, 0, 0] and len(saved()[0][1]) == count, "written down")
t = time.time(); tap(find("판 보기", g["xml"])); check(lambda: (lambda s: s is not None and s["panel"] is None and named("검은 돌(나)이 이겼어요" if winner == 1 else "흰 돌(컴퓨터)이 이겼어요", s["xml"]))(table()), "the panel can be put away to look at the board")
free = next(p for p in order if cells[p] == 0); tap(at(free)); tap(at(free)); time.sleep(1); check(not [w for w in HAPPENED if log.said(w, t)], "after the end nothing can be played")
g = start(); log.take(); check((g["black"] + g["white"]) == count, "opened again, the finished game is still there"); check(lambda: saved()[1] == [won, lost, 0, 0, 0, 0, 0, 0, 0], "and is not counted a second time")
t = time.time(); check(lambda: find("한 판 더") is not None, "another game is offered"); tap(find("한 판 더")); check(log.wait("new", 5, t) == ["new", "0"], "another game"); check(stones(0, 0), "on an empty board")
# (A new game is written down with the count as the app has it by now: a game counted again on opening would show here.)
check(lambda: saved() == ((0, []), [won, lost, 0, 0, 0, 0, 0, 0, 0]), "the new game is written down, and the finished one still counted once")

# Other shapes of screen: opened anew in each, the board is whole on the screen and square, and a touch on its middle points there.
def whole(what, wide, high):
    log.take(); log.box = None; g = start(); log.take(); b = log.box
    shot(what.replace(" ", "-")); check(b is not None and 0 < b[0] < b[2] < wide and 0 < b[1] < b[3] < high and abs((b[2] - b[0]) - (b[3] - b[1])) <= 2 and b[2] - b[0] >= min(wide, high) * .4, f"{what}: the board is on the screen and square ({b})")
    t = time.time(); tap(at(mid)); check(log.wait("choose", 4, t) == ["choose", str(mid)], f"{what}: a touch on the middle points at the middle"); check(lambda: named("두기"), f"{what}: the button is there")
sh("wm size 720x1280; wm density 320"); time.sleep(2); whole("a small phone", 720, 1280)
sh("wm size reset; wm density reset; settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3); whole("on its side", HIGH, WIDE)
sh("settings put system user_rotation 0"); time.sleep(3); sh("settings put system font_scale 1.3"); time.sleep(2); whole("large letters", WIDE, HIGH)
sh("settings put system font_scale 1.0"); time.sleep(1); start(); log.take(); BOX = log.box

# The release build says nothing to the log: a stone is played and answered, as the screen's count of stones tells.
adb("uninstall", PKG); adb("install", "-r", RELEASE); PKG = "com.jeiel85.omok"
g = start(); check((g["black"], g["white"]) == (0, 0) and named(POINT, g["xml"], starts=True), "the release build opens on an empty board")
log.box = BOX; t = time.time(); tap(at(mid)); tap(at(mid)); check(stones(1, 1), "a stone is played and answered in the release build", 12); shot("9-release")
check(not [w for w in HAPPENED if log.said(w, t)], "the release build writes nothing to the log")
# (Only this app's crashes: another app of the emulator may well have crashed meanwhile.)
crashes = adb("logcat", "-b", "crash", "-d"); bad = [l for l in crashes.splitlines() if "com.jeiel85.omok" in l]
check(not bad, f"nothing crashed: {bad[:3]}")
print("all good", flush=True)
