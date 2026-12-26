"""Plays omok against the computer by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder> [play | shell]
Two parts that do not need each other (CI runs them side by side): "play" is the game itself, at the table and in other shapes of screen; "shell" is what is around it: the studio's mark,
the title, its pages, going on with a game, the shop, the ads (Google's test ads) and the release build. Without a part named, both.
The board is a picture: a screen-reader dump says how many stones of each colour are on it, not where. So where the stones go is read from what the debug build
writes to the log (tag "omok": "board x0 y0 x1 y1" (where the first and last lines are on the screen), "choose 84", "put 1 84" (the colour and the place: row x 13 + column),
"undo 6" (moves left), "new 1" (the level), "over 2 23" (the winner's colour or 0, and the moves)). The script keeps a board of its own from those lines
and finds the five in a row itself. Beside the game it says which screen is up ("screen logo -", "screen title -", "screen title settings", "screen play -"), "leave" when the table is left for the title,
what the ads do ("ads ready", "ads banner loaded", "ads banner none 3", "ads between shown", ...) and what the shop knows ("shop closed NoPlay").
The debug build is opened at the table with --ez table true, without ads with --ez ads false, and with a full-screen ad due after the very first game with --ez eager true.
Whether a test ad comes is up to the emulator's network, so both answers are taken.
"""
import queue, re, subprocess, sys, threading, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3]); PART = sys.argv[4] if len(sys.argv) > 4 else ""
PKG = "com.jeiel85.omok.debug"; ACT = "com.jeiel85.omok.ui.MainActivity"
OUT.mkdir(parents=True, exist_ok=True)
HAPPENED = ("choose", "put", "undo", "new", "over")
BESIDE = ("screen", "leave", "ads", "shop")
N, LEVELS, RULES = 13, ["쉬움", "보통", "어려움"], "검은 돌과 흰 돌을 번갈아"
MENU = ("오목", "놀이 방법", "설정", "만든 이들")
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
        self.q = queue.Queue(); self.all = []; self.side = []; self.box = None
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
            elif w[0] in BESIDE: self.side.append(w)
    def said(self, word, since=0.0, until=None): self.take(); return [w for t, w in self.all if w[0] == word and t >= since and (until is None or t < until)]
    def wait(self, word, seconds, since):
        """The first time `word` is said after the moment `since`, waited for up to some seconds from now; None if it is not said."""
        end = time.time() + seconds
        while True:
            x = self.said(word, since)
            if x or time.time() >= end: return x[0] if x else None
            self.take(.3)
    def note(self): self.take(); return len(self.side)
    def heard(self, words, seconds, since=0):
        """The first line said beside the game since a mark (see note) that begins with one of these words ("ads banner loaded|ads banner none"); waited for up to some seconds. None if none is said."""
        end = time.time() + seconds
        while True:
            self.take(.3); hit = next((" ".join(w) for w in self.side[since:] if any(" ".join(w).startswith(x) for x in words.split("|"))), None)
            if hit is not None or time.time() >= end: return hit

def lying():
    """Whether the emulator's screen lies on its side now; None if it does not say."""
    m = re.search(r"mCurrentRotation=(?:ROTATION_)?(\d+)", sh("dumpsys window displays")); return None if m is None else int(m[1]) in (1, 90)
def turn(way):
    """Turns the emulator (1: on its side, 0: upright). Now and then it takes no notice: then it is asked again, and that is said."""
    for k in range(6):
        sh(f"settings put system accelerometer_rotation 0; settings put system user_rotation {way}; wm user-rotation lock {way} 2>/dev/null || true"); end = time.time() + 8
        while time.time() < end:
            r = lying(); time.sleep(1)
            if r is not None and r == (way == 1): return
        print("the emulator was asked again to turn", flush=True)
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
        print("on the screen:", says(xml)[:30], "| saved:", saved(), "| the log's last words:", [" ".join(w) for t, w in log.all[-25:]], "| beside:", [" ".join(w) for w in log.side[-10:]], flush=True)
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
def shown(words, xml=None):
    """Whether these words are on the screen, alone or among others (a row that is read as one says all its words in one breath)."""
    return any(words in w for w in says(xml))
def flag(name):
    """A setting as it is written down (the debug build only): True, False, or None if it is not."""
    b = re.search(rf'<boolean name="{name}" value="(true|false)"', save()); return None if b is None else b[1] == "true"
def table(xml=None):
    """The table as the screen tells it: the level, how many stones of each colour, and which panel is up. None while it cannot be read."""
    xml = xml or screen(); g = {"xml": xml, "level": None, "black": None, "white": None, "panel": None}
    for w in says(xml):
        if (x := re.fullmatch(r"수준 (.+)", w)) and x[1] in LEVELS: g["level"] = LEVELS.index(x[1])
        elif x := re.fullmatch(r"오목판\. 검은 돌 (\d+)개, 흰 돌 (\d+)개", w): g["black"], g["white"] = int(x[1]), int(x[2])
        elif w == "판 보기": g["panel"] = "end"
        elif w.startswith(RULES): g["panel"] = "rules"
        elif w == "계속 두기": g["panel"] = "pause"
        elif w == "두던 판은 없어져요.": g["panel"] = "new"
    return g if g["level"] is not None and g["black"] is not None else None
def saved():
    """What is written down (the debug build only): the level and moves of the game, and what was won, lost and drawn."""
    s = save(); g = re.search(r'name="game">(\d)\|([\d,]*)<', s); t = re.search(r'name="tally">1;([\d;]+)<', s)
    return ((int(g[1]), [int(v) for v in g[2].split(",") if v]) if g else None, [int(v) for v in t[1].split(";")] if t else None)
def start(fresh=False, extras="--ez ads false"):
    """Opens the game at the table, `fresh` with nothing written down at all (the debug build only), and without ads unless asked otherwise. Gives the table as it came up."""
    sh("input keyevent 3"); time.sleep(.6); sh(f"am force-stop {PKG}")
    if fresh: subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'rm -f shared_prefs/play.xml'"], check=True)
    sh(f"am start -W -n {PKG}/{ACT} --ez table true {extras}"); began = time.time(); g = table()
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
def title(xml=None):
    """The title as a still screen tells it: where its name and the things of its menu are, by their words. None while it is not up."""
    t = {w: b for w, b in nodes(xml or screen()) if w in MENU + ("게임 시작", "새로 두기") or w.startswith("이어 두기")}
    return t if all(w in t for w in MENU) and ("게임 시작" in t or "새로 두기" in t) else None
def opened(what, fresh=False, extras="--ez ads false"):
    """Opens the game as a player does: the studio's mark, then the title. Gives the title."""
    sh("input keyevent 3"); time.sleep(.6); sh(f"am force-stop {PKG}")
    if fresh: subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'rm -f shared_prefs/play.xml'"], check=True)
    mark = log.note(); sh(f"am start -n {PKG}/{ACT} {extras}")
    if PKG.endswith(".debug"): check(log.heard("screen logo", 25, mark) is not None and log.heard("screen title -", 20, mark) is not None, f"{what}: the studio's mark comes first, then the title")
    check(lambda: title() is not None, f"{what}: the title is up, with its name and its menu", 40); return title()
def press(words, then, what, seconds=10, starts=False):
    """Touches something by its words, and waits for what must be said beside the game."""
    mark = log.note(); p = find(words, starts=starts); check(p is not None, f"{what}: '{words}' is on the screen"); tap(p); check(log.heard(then, seconds, mark) is not None, f"{what}: {then}")
def back(what):
    """Back, from a page to the title."""
    mark = log.note(); sh("input keyevent 4"); check(log.heard("screen title -", 8, mark) is not None, what)
def front():
    """Whether the game is the app in front."""
    return PKG + "/" in sh("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -3")
def up(panel): return lambda: (lambda s: s is not None and s["panel"] == panel)(table())
def paused(what): tap(find("잠깐 멈춤")); check(up("pause"), f"{what}: the pause panel is up")
def play_out(what, level=0):
    """A whole game: black goes to the nearest free place to the middle, row by row; the script keeps its own board from what the app tells. Gives the board, the end as told, and its last stone."""
    cells = [0] * (N * N); order = sorted(range(N * N), key=lambda p: (max(abs(p % N - 6), abs(p // N - 6)), p)); t0 = time.time(); over = None; asked = False
    while over is None and time.time() - t0 < 600:
        place = next(p for p in order if cells[p] == 0); t = time.time(); tap(at(place)); tap(at(place))
        w = log.wait("put", 5, t); check(w == ["put", "1", str(place)], f"{what}: black plays {place}: {w}"); cells[place] = 1
        done = time.time() + 10
        while time.time() < done:
            log.take(.3); told = [x for a, x in log.all if a >= t and x[0] in ("put", "over")]
            if any(x[0] == "over" for x in told) or len([x for x in told if x[0] == "put"]) >= 2: break
        for x in told[1:]:
            if x[0] == "put": check(x[1] == "2" and cells[int(x[2])] == 0, f"{what}: white plays a free place: {x}"); cells[int(x[2])] = 2
            else: over = x
        # (The stone that ends a game is told before the end is: with a five on the script's own board, the end is waited for.)
        if over is None and any(five(cells, p) for p in range(N * N) if cells[p]): over = log.wait("over", 5, t); check(over is not None, f"{what}: the end is told")
        if over is None and not asked and sum(1 for c in cells if c) >= 6:
            # With a game under way, a new board is asked about first.
            asked = True; tap(find("새 판")); check(up("new"), f"{what}: a new board is asked about in the middle of a game"); shot("5-asked"); sh("input keyevent 4")
            check(stones(sum(1 for c in cells if c == 1), sum(1 for c in cells if c == 2)), f"{what}: closed, the game is as it was")
    check(over is not None and asked, f"{what}: the game came to an end: {over}")
    return cells, order, over, [int(x[2]) for a, x in log.all if a >= t0 and x[0] == "put"][-1]

sh("settings put secure immersive_mode_confirmations confirmed")  # the system's note about full screens would lie over the ad
adb("install", "-r", DEBUG); log = Log(); WIDE, HIGH = (int(v) for v in re.search(r"(\d+)x(\d+)", sh("wm size")).groups())
mid = 6 * N + 6
def the_game():
    g = start(fresh=True); shot("1-start"); log.take()
    check(g["level"] == 1 and (g["black"], g["white"]) == (0, 0) and g["panel"] is None and named(POINT, g["xml"], starts=True), "an empty board waits, at the middle level")
    b = log.box; check(b is not None and 0 < b[0] < b[2] < WIDE and 0 < b[1] < b[3] < HIGH and abs((b[2] - b[0]) - (b[3] - b[1])) <= 2 and saved() == (None, None), f"the board is told where it is, and is square ({b}); nothing is written down yet")
    paused("at the table"); shot("2-pause"); tap(find("놀이 방법")); check(up("rules"), "the rules open from there"); shot("2-rules"); sh("input keyevent 4"); check(up(None), "back closes them")
    paused("for the sound"); tap(find("소리")); check(lambda: flag("sound") is False, "the sound can be turned off"); sh("input keyevent 4"); check(up(None), "back closes the panel")
    g = start(); check(flag("sound") is False, "it stays off"); paused("again"); tap(find("소리")); check(lambda: flag("sound") is True, "and is turned on again"); tap(find("계속 두기")); check(up(None), "계속 두기 goes on with the game")
    # The easy level is chosen on the title.
    paused("to leave"); press("처음 화면으로", "leave", "to the title"); check(lambda: title() is not None, "the title"); press("게임 시작", "screen title level", "게임 시작"); t = time.time(); press("쉬움. ", "screen play -", "쉬움", starts=True)
    check(log.wait("new", 4, t) == ["new", "0"], "the easy level is chosen, on a new board"); check(lambda: (lambda s: s is not None and s["level"] == 0 and s["panel"] is None)(table()) and saved()[0] == (0, []), "it is the one at the table, and written down"); log.take()

    # A place is pointed at first, and played by pointing at it again; the computer answers.
    t = time.time(); tap(at(mid)); check(log.wait("choose", 4, t) == ["choose", str(mid)], "a touch points at a place"); check(lambda: named(AGAIN, starts=True) and stones(0, 0)(), "nothing is played yet")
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

    cells, order, over, last = play_out("a game"); winner, count = int(over[1]), int(over[2]); placed = sum(1 for c in cells if c)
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
    log.take(); log.box = None; g = start(); check(lambda: (log.take() or log.box is not None and log.box[2] < wide and log.box[3] < high), f"{what}: the board is told where it lies", 25); time.sleep(1); log.take(); b = log.box
    shot(what.replace(" ", "-")); check(b is not None and 0 < b[0] < b[2] < wide and 0 < b[1] < b[3] < high and abs((b[2] - b[0]) - (b[3] - b[1])) <= 2 and b[2] - b[0] >= min(wide, high) * .4, f"{what}: the board is on the screen and square ({b})")
    t = time.time(); tap(at(mid)); check(log.wait("choose", 4, t) == ["choose", str(mid)], f"{what}: a touch on the middle points at the middle"); check(lambda: named("두기"), f"{what}: the button is there")
def menu(what, wide, high):
    """The title in this shape of screen: its name and its menu are all on the screen, and nothing lies on anything else. (Turned on its side, the game first comes up upright: what counts is how it lies once it is still.)"""
    opened(what); end = time.time() + 25; ok = False; turned = 0
    while not ok and time.time() < end:
        t = title(); b = list(t.values()) if t else []
        ok = bool(b) and all(0 <= x0 < x1 <= wide and 0 <= y0 < y1 <= high for x0, y0, x1, y1 in b) and not any(p[0] < q[2] and q[0] < p[2] and p[1] < q[3] and q[1] < p[3] for k, p in enumerate(b) for q in b[k + 1:])
        # (Going home and opening the game has now and then left the emulator itself upright again. It is then turned once more; the game is measured by the same rule.)
        if not ok and wide > high and turned < 3 and lying() is False: print("the emulator had gone back upright", flush=True); turned += 1; turn(1); end = time.time() + 25
        if not ok: time.sleep(1)
    check(ok, f"{what}: the title's name and its menu are all on the screen, and none of it lies on another part ({t})"); time.sleep(1); shot(what.replace(" ", "-") + "-title")
def the_shapes():
    # (A game is under way, so that the title has the most on it; its stones lie in a corner, far from the middle that is touched below.)
    start(); log.take(); t = time.time(); tap(at(0)); tap(at(0)); check(stones(1, 1), "a stone each, for the title to go on with", 12)
    def both(what, wide, high): menu(what, wide, high); whole(what, wide, high)
    sh("wm size 720x1280; wm density 320"); time.sleep(2); both("a small phone", 720, 1280)
    sh("wm size reset; wm density reset"); time.sleep(3); start(); turn(1); time.sleep(12); both("on its side", HIGH, WIDE)
    turn(0); time.sleep(3); sh("settings put system font_scale 1.3"); time.sleep(9); both("large letters", WIDE, HIGH)
    sh("settings put system font_scale 1.0"); time.sleep(1)

CLOSED = ("이 기기에서는 Play 결제를 쓸 수 없어요.", "아직 판매를 시작하지 않았어요.", "Play 스토어에 닿지 못했어요.")
def the_shell():
    # Opened as a player opens it: the studio's mark, the title, and the pages of its menu.
    mark = log.note(); sh("input keyevent 3"); sh(f"am force-stop {PKG}"); subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'rm -f shared_prefs/play.xml'"], check=True)
    sh(f"am start -n {PKG}/{ACT} --ez ads false"); check(log.heard("screen logo", 25, mark) is not None, "opened, the studio's mark is shown"); shot("0-logo")
    check(log.heard("screen title -", 20, mark) is not None, "the title follows by itself"); check(lambda: title() is not None, "it has the game's name and its menu", 40); time.sleep(1.5); t0 = title(); shot("0-title")
    check("게임 시작" in t0 and "새로 두기" not in t0, "a first title: 게임 시작"); check(all(0 <= b[0] < b[2] <= WIDE and 0 <= b[1] < b[3] <= HIGH for b in t0.values()), f"all of it is on the screen ({t0})")
    press("놀이 방법", "screen title how", "how to play"); check(lambda: shown("다섯을 먼저 이으면 이겨요") and named("돌아가기"), "its lessons are there"); shot("0-how"); check(not named("게임 시작"), "under an open page the title is not there to be read or touched"); back("back closes the page")
    # The settings: what is set is written down; the ads cannot be bought off here (the emulator has no Play to buy from), and that is what is said: nothing is ever shown as bought that was not.
    press("설정", "screen title settings", "the settings"); check(lambda: named("소리") and named("진동"), "sound, shakes"); shot("0-settings")
    for name, key, then in (("진동", "feel", False), ("소리", "sound", False), ("소리", "sound", True)): tap(find(name)); check(lambda: flag(key) is then, f"{name} is turned {'on' if then else 'off'}, and written down")
    tap(find("한 번 눌러 두기") or find("한 번 눌러 두기", starts=True)); check(lambda: flag("once") is True, "한 번 눌러 두기 is turned on, and written down")
    check(all(shown(f"{name}: 0승 0패") for name in LEVELS), "nothing is won or lost yet")
    shut = log.heard("shop closed|shop open|shop owned|shop waiting", 40); check(shut is not None and shut.startswith("shop closed"), f"the shop has asked Play and cannot sell here: {shut}")
    sh(f"input swipe {WIDE // 2} {int(HIGH * .75)} {WIDE // 2} {int(HIGH * .3)} 400"); time.sleep(1); check(lambda: any(shown(w) for w in CLOSED), "the settings say why it cannot be bought"); x = screen(); shot("0-settings-ads")
    check(not shown("광고를 지웠어요", x) and not shown("에 사기", x) and flag("noads") is None, "nothing is shown as bought, and there is no price to buy at")
    tap(find("구매 복원")); time.sleep(2); x = screen(); check(any(shown(w, x) for w in CLOSED) and not shown("광고를 지웠어요", x) and flag("noads") is not True, "asking Play again changes nothing: still not bought")
    # The way to the privacy policy is at the page's foot: it opens the policy on the web, or writes out its address where nothing can open it.
    sh(f"input swipe {WIDE // 2} {int(HIGH * .75)} {WIDE // 2} {int(HIGH * .3)} 400"); time.sleep(1); check(lambda: named("개인정보처리방침"), "the way to the privacy policy is there"); shot("0-settings-policy")
    tap(find("개인정보처리방침")); check(lambda: not front() or shown("omok/privacy.html"), "it goes to the policy")
    if not front(): sh("input keyevent 4")
    check(lambda: front() and named("돌아가기"), "and the settings are still there after it")
    mark = log.note(); tap(find("돌아가기")); check(log.heard("screen title -", 8, mark) is not None, "the arrow closes the page")
    press("만든 이들", "screen title credits", "the credits"); check(lambda: shown("EL Studio") and shown("이미지 생성 AI"), "who made it, and how"); shot("0-credits"); back("back closes it")

    # 게임 시작 asks for the level; with one touch a stone is put (as was set); back stops the game; it can be left for the title and gone on with, also after the game was closed.
    press("게임 시작", "screen title level", "게임 시작"); check(lambda: all(find(f"{n}. ", starts=True) for n in LEVELS), "three levels"); shot("0-levels"); x = screen(); check(all(any(w.startswith(f"{n}. ") and w.endswith("아직 안 뒀어요") for w in says(x)) for n in LEVELS) and not shown("두던 판은", x), "none played yet, and no game to lose")
    back("back closes the levels"); press("게임 시작", "screen title level", "again"); t = time.time(); press("어려움. ", "screen play -", "어려움", starts=True); check(log.wait("new", 4, t) == ["new", "2"], "a new board at the hard level"); check(lambda: (table() or {}).get("level") == 2 and saved()[0] == (2, []), "at the table, and written down")
    log.take(); t = time.time(); tap(at(mid)); check(log.wait("put", 5, t) == ["put", "1", str(mid)] and not log.said("choose", t), "one touch puts the stone"); check(stones(1, 1), "and is answered", 12); check(not named("두기"), "there is no button to put it with"); two = saved()[0]
    sh("input keyevent 4"); check(up("pause"), "back stops the game for a moment"); x = screen(); check(all(named(w, x) for w in ("계속 두기", "놀이 방법", "소리", "처음 화면으로")), "the pause panel: go on, how to play, sound, to the title")
    sh("input keyevent 4"); check(up(None), "back again goes on"); paused("to leave"); press("처음 화면으로", "leave", "처음 화면으로"); check(lambda: title() is not None, "the title"); t1 = title(); shot("0-going"); check("이어 두기. 어려움" in t1 and "새로 두기" in t1 and "게임 시작" not in t1, f"it offers to go on with the game at its level, or to begin a new one ({list(t1)})")
    t1 = opened("closed and opened again"); check("이어 두기. 어려움" in t1, "the game is still there to go on with"); press("이어 두기. 어려움", "screen play -", "이어 두기"); check(stones(1, 1), "the same stones"); check(saved()[0] == two and (table() or {}).get("level") == 2, f"the same game: {two}")
    paused("to leave again"); press("처음 화면으로", "leave", "to the title"); press("새로 두기", "screen title level", "새로 두기"); check(lambda: shown("두던 판은 없어지고 새 판을 시작해요."), "that the game will be gone is said"); check(saved()[0] == two, "it is not gone yet"); t = time.time(); press("쉬움. ", "screen play -", "쉬움", starts=True)
    check(log.wait("new", 4, t) == ["new", "0"], "a new board at the easy level"); check(stones(0, 0), "it is empty")
    # In the settings the touch that puts a stone is turned back to two.
    sh("input keyevent 4"); check(up("pause"), "stopped"); press("처음 화면으로", "leave", "to the title"); check(lambda: (lambda t: t is not None and "게임 시작" in t)(title()), "an empty board is no game to go on with")
    press("설정", "screen title settings", "the settings"); tap(find("한 번 눌러 두기") or find("한 번 눌러 두기", starts=True)); check(lambda: flag("once") is False, "두 번 again"); back("back to the title")
    sh("input keyevent 4"); check(lambda: not front(), "back on the title leaves the game")

def the_ads():
    # With the ads on (Google's test ads). Whether one comes is up to the emulator's network: both answers are taken, but one has to come, and the game has to go on either way.
    mark = log.note(); opened("with ads", extras=""); check(log.heard("ads ready", 90, mark) is not None, "the ads are started"); band = log.heard("ads banner loaded|ads banner none", 90, mark); check(band is not None, f"the band at the title's foot is answered: {band}"); time.sleep(2); shot("8-ads-title"); print("note", band, flush=True)
    t1 = title(); check(t1 is not None and all(0 <= b[0] < b[2] <= WIDE and 0 <= b[1] < b[3] <= HIGH for b in t1.values()), "the title's menu is all there with the band")
    # A game to its end, with a full-screen ad due after it: it comes when 한 판 더 is touched, and the new game begins when it is closed. The tally is then in the settings, and can be wiped.
    mark = log.note(); start(extras="--ez eager true"); log.take(); full = log.heard("ads between loaded|ads between none", 90, mark); check(full is not None, f"the full-screen ad is answered: {full}"); print("note", full, flush=True)
    before = saved()[1] or [0] * 9; cells, order, over, last = play_out("with ads"); winner = int(over[1]); check(up("end"), "the end panel comes up"); g = table(); shot("8-end"); now = list(before); now[0 if winner == 1 else 1] += 1; check(lambda: saved()[1] == now, f"counted: {now}")
    check(named("보통으로 한 판", g["xml"]) == (winner == 1), "after a win the next level is offered, after a loss it is not")
    mark = log.note(); t = time.time(); tap(find("한 판 더", g["xml"])); came = log.heard("ads between shown", 20 if full == "ads between loaded" else 6, mark); check(came is not None or full != "ads between loaded", "한 판 더: the ad that was ready is shown first")
    if came:
        time.sleep(3); shot("8-ads-between"); check(not log.said("new", t), "no new game begins under it")
        # (A test ad is closed with back; if it is one that cannot be, with its own button.)
        for k in range(8):
            if log.heard("ads between closed", 1, mark): break
            sh("input keyevent 4"); time.sleep(3)
            if log.heard("ads between closed", 1, mark): break
            p = next((middle(b) for w, b in nodes(screen()) if "close" in w.lower() or "닫기" in w or w == "Got it"), None)
            if p: tap(p, 2)
        check(log.heard("ads between closed", 5, mark) is not None, "the ad can be closed")
    check(log.wait("new", 15, t) == ["new", "0"], "and the new game begins"); check(stones(0, 0), "on an empty board", 20); check(front(), "the game is in front again")
    sh("input keyevent 4"); check(up("pause"), "stopped"); press("처음 화면으로", "leave", "to the title"); press("설정", "screen title settings", "the settings"); check(lambda: shown(f"쉬움: {now[0]}승 {now[1]}패"), "the tally is in the settings"); tap(find("전적 지우기")); check(lambda: named("전적을 지울까요?"), "wiping it is asked about first")
    tap(find("닫기")); time.sleep(.8); check(saved()[1] == now, "닫기 keeps it"); tap(find("전적 지우기")); check(lambda: named("전적을 지울까요?"), "asked again"); tap(find("지우기")); check(lambda: saved()[1] == [0] * 9, "지우기 wipes it"); check(lambda: shown("쉬움: 0승 0패"), "and the settings say so")

def the_release():
    global PKG
    # The release build says nothing to the log: it opens on the title (with the ads on, as players have it), and a stone is played and answered, as the screen's count of stones tells.
    start(); log.take(); box = log.box; adb("uninstall", PKG); adb("install", "-r", RELEASE); PKG = "com.jeiel85.omok"; t = time.time(); mark = log.note()
    opened("the release build"); time.sleep(3); shot("9-release-title"); tap(find("게임 시작")); check(lambda: find("보통. ", starts=True) is not None, "게임 시작 asks for the level"); time.sleep(.5); tap(find("보통. ", starts=True))
    check(lambda: (lambda g: g is not None and g["level"] == 1 and (g["black"], g["white"]) == (0, 0))(table()), "an empty board at the level chosen", 15); time.sleep(.6); log.box = box; tap(at(mid)); tap(at(mid)); check(stones(1, 1), "a stone is played and answered in the release build", 12); shot("9-release")
    check(not [w for w in HAPPENED if log.said(w, t)] and log.note() == mark, "the release build writes nothing to the log")

if PART in ("", "play"): the_game(); the_shapes()
if PART in ("", "shell"): the_shell(); the_ads(); the_release()
# (Only this app's crashes: another app of the emulator may well have crashed meanwhile.)
crashes = adb("logcat", "-b", "crash", "-d"); bad = [l for l in crashes.splitlines() if "com.jeiel85.omok" in l]
check(not bad, f"nothing crashed: {bad[:3]}")
print("all good", flush=True)
