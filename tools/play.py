"""The whole game tried by touch on a phone or an emulator.

python3 tools/play.py <debug apk> <release apk> <folder for pictures> [game | release]
The game is one picture, so the debug build says to the log (tag "omok") which screen is up ("screen PLAY NONE"), where its buttons are ("places 게임 시작:0.500,0.790|…", in parts of the screen),
how the climb stands ("run 0 MINE moves 2 life 20 foe 8 stones 0 dealt 0 pouch 10 slot 0 at 0.1,0.7,0.09,0.04 board 000...": the duel, whose turn, " BUSY" while something is still being shown, stones left to put down, both lives,
the stones on the board, what was dealt, the stones in the pouch, which of the hand is chosen, where the first place of the board is and how far apart they are, and what lies on each: 0 nothing, 1 mine, 2 the other's, 3 a leaf) and what ads and shop do. The release build says nothing: there only pictures and the absence of a crash are looked at.
"game" plays the debug build only, "release" opens the release build only (the two can run at the same time on two emulators); without a word both are done.
"""
import re, subprocess, sys, threading, time
from pathlib import Path
DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3]); PART = sys.argv[4] if len(sys.argv) > 4 else "both"; OUT.mkdir(parents=True, exist_ok=True)
APP = "com.jeiel85.omok"; PKG = APP + ".debug"; lines = []; begun = time.time()

def adb(*a, raw=False, wait=120, ok=True):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=wait)
    if ok and r.returncode: raise SystemExit(f"FAILED adb {' '.join(a)[:80]}: {r.stderr.decode(errors='replace')[:300]}")
    return r.stdout if raw else r.stdout.decode("utf-8", "replace")
def sh(c, **k): return adb("shell", c, **k)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); say(f"shot {name}")
def say(s): print(f"{time.time() - begun:6.1f} {s}", flush=True)
def fail(s): shot("failed"); say("FAILED " + s); print(sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'", ok=False), [(w, b) for w, b in nodes()][:12]); print("\n".join(lines[-40:])); print("crashed:", (crashed() or [None])[0], "\n" + sh(f"dumpsys activity exit-info {PKG} | head -16; pidof {PKG}", ok=False)); raise SystemExit(1)
def nodes():
    """Words and places of what the system shows (the game itself is one picture without words)."""
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml", ok=False)
    return [(w, tuple(map(int, b))) for n in re.findall(r"<node [^>]*>", xml) for w in re.findall(r'(?:text|content-desc)="([^"]+)"', n) for b in re.findall(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)]
def middle(b): sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
def clear():
    """Closes what the system lays over a game at first: the note about the full screen, and a slow emulator's "isn't responding"."""
    for _ in range(4):
        b = next((b for w, b in nodes() if w in ("Got it", "Wait", "확인", "대기")), None)
        if b is None: return
        say("closed a note of the system"); middle(b); time.sleep(1)
def listen():
    p = subprocess.Popen(["adb", "logcat", "-v", "raw", "-s", "omok:D"], stdout=subprocess.PIPE)
    for l in p.stdout: lines.append(l.decode("utf-8", "replace").rstrip())
def last(head): return next((l for l in reversed(lines) if l.startswith(head)), "")
def until(what, test, wait=25):
    end = time.time() + wait
    while time.time() < end:
        if test(): return
        time.sleep(.1)
    fail(f"waited {wait} s for {what}; screen: {last('screen')!r}, run: {last('run')!r}")
def screen(want, wait=25): until(f"screen {want}", lambda: last("screen") == f"screen {want}", wait); time.sleep(.25)
def places(): return {n: (float(x), float(y)) for n, x, y in re.findall(r"([^|:]+):([\d.]+),([\d.]+)", last("places").removeprefix("places "))}
def touches(): return sum(l.startswith("touch ") for l in list(lines))
def press(name):
    if APP not in sh("dumpsys window | grep mCurrentFocus", ok=False): clear()
    until(f"the button {name}", lambda: name in places(), 12); x, y = places()[name]
    # (Cards slide in: a finger goes for one when it has come to rest, not for where it was a moment ago.)
    still = time.time(); end = still + 6
    while time.time() < end and time.time() - still < .7:
        time.sleep(.1); now = places().get(name, (x, y))
        if now != (x, y): x, y = now; still = time.time()
    # (The game writes down every touch it gets. While windows change places a slow emulator may give one to nobody: only then the button is pressed again.)
    for _ in range(4):
        n = touches(); sh(f"input tap {round(x * W)} {round(y * H)}"); end = time.time() + 5
        while time.time() < end:
            if touches() > n: return
            time.sleep(.05)
        say(f"no touch reached the game for {name}")
    fail(f"the game gets no touches (for the button {name})")
def run():
    m = re.match(r"run (\d+) (\w+)( BUSY)? moves (\d+) life (\d+) foe (\d+) stones (\d+) dealt (\d+) pouch (\d+) slot (\d) at ([\d.]+),([\d.]+),([\d.]+),([\d.]+) board (\d+)", last("run"))
    return None if m is None else dict(duel=int(m[1]), phase=m[2], busy=bool(m[3]), moves=int(m[4]), life=int(m[5]), foe=int(m[6]), stones=int(m[7]), dealt=int(m[8]), pouch=int(m[9]), slot=int(m[10]), at=tuple(map(float, m.groups()[10:14])), board=m[15])
def mine(): r = run(); return r and r["phase"] == "MINE" and not r["busy"]
def over(): r = run(); return r and r["phase"] in ("WON", "LOST")
def touch(q): x, y, sx, sy = run()["at"]; sh(f"input tap {round((x + q % 9 * sx) * W)} {round((y - q // 9 * sy) * H)}")
LINES = [[(y + k * dy) * 9 + x + k * dx for k in range(5)] for dx, dy in ((1, 0), (0, 1), (1, 1), (1, -1)) for y in range(9) for x in range(9) if 0 <= x + 4 * dx < 9 and 0 <= y + 4 * dy < 9]
def worth(b, q, who): return sum(12 ** sum(b[p] == who for p in l) for l in LINES if q in l and all(b[p] in ("0", who) for p in l))
def put(well=True):
    """Puts one stone down: where it does most, or (not `well`) where it does least and is in nobody's way. Waits until all of it has been shown."""
    until("my turn", lambda: mine() or over(), 40)
    if over(): return
    r = run(); b = r["board"]; free = [q for q in range(81) if b[q] == "0"]; q = max(free, key=lambda q: worth(b, q, "1") * 1.5 + worth(b, q, "2")) if well else min(free, key=lambda q: worth(b, q, "1") * 1.5 + worth(b, q, "2"))
    if r["stones"] == 0 and well: q = 40
    was = last("run"); touch(q); until(f"a stone at {q}", lambda: last("run") != was, 10); until("it to be shown", lambda: mine() or over(), 40)
def lose(then="LOST"):
    """Puts stones where they are of no use until the climb is lost. (So many of them can still make a row by chance and win: then on to the next, who is stronger.)"""
    n = 0
    while run()["phase"] != "LOST":
        if run()["phase"] == "WON": d = run()["duel"]; screen("PLAY PICK", 40); time.sleep(.6); press("다음 상대"); screen("PLAY NONE"); until("the next duel", lambda: run()["duel"] == d + 1 and mine(), 40); say(f"won by chance after {n} stones: on to duel {d + 2}")
        put(False); n += 1
        if n > 200: fail("a duel that does not end")
    say(f"{n} stones: {last('run')[:90]}"); screen(f"PLAY {then}", 40)
def kept(name): m = re.search(rf'name="{name}">([^<]*)<', sh(f"run-as {PKG} cat shared_prefs/duel.xml", ok=False)); return m and m[1]
def crashed(): return re.search(r"FATAL EXCEPTION.*|signal \d+ \(SIG.*|ANR in com\.jeiel85.*", adb("logcat", "-d", "-b", "main,crash,system", "-t", "3000"))
def start(*extra): sh(f"am start -W -n {PKG}/{APP}.MainActivity " + " ".join(extra))

adb("logcat", "-c"); threading.Thread(target=listen, daemon=True).start()
sh("settings put secure immersive_mode_confirmations confirmed", ok=False)
# (A slow emulator's launcher likes to stop answering, and says so over the game. What happens to the game itself is read from the log: crashed().)
sh("settings put global hide_error_dialogs 1", ok=False)
# (An emulator that draws without a graphics card is slow: with fewer points the same screen goes several times as fast. A phone is left as it is.)
if "sdk" in sh("getprop ro.product.model").lower(): sh("wm size 720x1600; wm density 280"); time.sleep(3)
size = re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]; W, H = map(int, size)
adb("uninstall", PKG, ok=False); adb("install", "-r", "-g", DEBUG, wait=240); start("--ei seed 11")
screen("TITLE NONE", 60); clear(); shot("title")

def game():
    for name, over_ in (("돌방", "SHOP"), ("과제", "GOALS"), ("만난 상대", "BOOK"), ("놀이 방법", "HOW"), ("만든 이들", "CREDITS"), ("설정", "SETTINGS")):
        press(name); screen(f"TITLE {over_}"); shot(over_.lower())
        if over_ == "SHOP": press("새 돌"); time.sleep(.5); shot("stones")
        if over_ != "SETTINGS": press("돌아가기") if over_ == "SHOP" else sh("input keyevent 4"); screen("TITLE NONE")
    press("소리"); until("sound off", lambda: kept("sound") == "off", 8); press("소리"); until("sound on", lambda: kept("sound") == "on", 8)
    press("기록 지우기"); screen("TITLE WIPE"); press("그만두기"); screen("TITLE SETTINGS"); sh("input keyevent 4"); screen("TITLE NONE"); say("pages and the back key work")

    press("게임 시작"); screen("PLAY NONE"); until("a duel", mine, 40); shot("play")
    sh("input keyevent 4"); screen("PLAY PAUSE"); shot("pause"); press("계속하기"); screen("PLAY NONE")
    sh("input keyevent 3"); time.sleep(1.5); start(); until("the game to be in front again", lambda: APP in sh("dumpsys window | grep mCurrentFocus", ok=False), 20); time.sleep(2.5); screen("PLAY PAUSE", 15); press("계속하기"); screen("PLAY NONE"); say("pausing, leaving and coming back work")
    # A stone goes where the finger was; on a stone there is no room for another; another of the hand can be chosen.
    touch(40); until("a stone in the middle", lambda: run()["board"][40] == "1" and mine(), 10); assert run()["stones"] == 1 and run()["moves"] in (1, 2), last("run"); was = last("run"); touch(40); time.sleep(1.5); assert last("run") == was, last("run")
    press("돌 3"); until("the third stone to be chosen", lambda: run()["slot"] == 2, 5); touch(41); until("a second stone", lambda: run()["stones"] >= 2, 10); say("choosing and putting down work")
    n = 0
    while not over(): put(); n += 1; assert n < 90, "the first duel does not end: " + last("run")
    say(f"{n} more stones: {last('run')[:90]}"); assert run()["phase"] == "WON" and run()["dealt"] >= 8, last("run")
    # Won: something for the pouch, then the next duel.
    screen("PLAY PICK", 20); time.sleep(.6); shot("pick"); had = run()["pouch"]; press(next(n for n in places() if n.startswith("고르기"))); until("the stone in the pouch", lambda: run()["pouch"] == had + 1, 8); time.sleep(.5); shot("picked"); assert not any(n.startswith("고르기") for n in places()), places()
    sh("input keyevent 4"); screen("PLAY PAUSE"); press("계속하기"); screen("PLAY PICK", 10); press("다음 상대"); screen("PLAY NONE"); until("the next duel", lambda: run()["duel"] == 1 and mine(), 40); [put() for _ in range(6)]; shot("duel2")
    # The system closes the game: the run is still there, with every stone where it lay.
    again = 0
    if mine():
        time.sleep(.6); was = kept("run"); assert was and was.startswith("1;"), was; had = run(); again = len(lines); sh(f"am force-stop {PKG}"); start(); screen("TITLE NONE", 60); until("the run to be offered", lambda: "이어 하기" in places(), 8); shot("left"); press("이어 하기"); screen("PLAY NONE")
        until("the run once more", lambda: any(l.startswith("run ") for l in lines[again:]) and mine(), 40); time.sleep(1); now = run(); assert kept("run") == was and all(now[k] == had[k] for k in ("duel", "phase", "moves", "life", "foe", "dealt", "pouch", "board")), (was, kept("run"), had, now); say("a run the system has closed goes on")
    lose(); time.sleep(.6); shot("lost")
    # Going on for an ad, if one came (that is up to the network): the test ad is watched, closed, and the duel goes on.
    until("an answer of the ads", lambda: any(l.startswith("ads reward") for l in lines[again:]), 40); say(last("ads reward"))
    if "다시 일어나기" in places():
        press("다시 일어나기"); until("the ad", lambda: last("ads reward shown") or last("ads reward closed"), 20); say("an ad is up"); time.sleep(4); shot("ad")
        end = time.time() + 75
        while time.time() < end and not last("ads reward closed"):
            if last("ads reward earned"):
                b = next((b for w, b in nodes() if re.search("close|skip|닫기|dismiss", w, re.I)), None)
                if b: middle(b)
                else: sh("input keyevent 4")
            time.sleep(2)
        until("the ad to be closed", lambda: last("ads reward closed"), 5); say(last("ads reward closed"))
        if last("ads reward closed").endswith("true"):
            screen("PLAY NONE", 15); until("my turn again", mine, 20); shot("revived"); assert run()["life"] >= 10 and run()["stones"] == 0, last("run"); lose("RESULT")
        else: screen("PLAY LOST", 15); press("끝내기")
    else: press("끝내기")
    screen("PLAY RESULT", 40); time.sleep(1.2); shot("result"); save = kept("save"); say(f"kept: {save}")
    # What was tried for: every goal the game told of is kept as done, and no other.
    told = {l for l in lines if l.startswith("goal ")}; goals = kept("goals"); say(f"goals {sorted(told)}: {goals}"); assert goals and goals.startswith("1;") and goals.split(";")[1].split(",").count("1") == len(told), (told, goals)
    assert not kept("run"), kept("run"); assert save and save.startswith("2;") and int(save.split(";")[1]) > 0, save
    press("다시 오르기"); screen("PLAY NONE", 20); press("멈춤"); screen("PLAY PAUSE"); press("처음 화면으로"); screen("TITLE NONE"); assert "이어 하기" in places(), places(); shot("going"); press("이어 하기"); screen("PLAY NONE")
    sh(f"am force-stop {PKG}"); start(); screen("TITLE NONE", 60); until("the run to be offered", lambda: "이어 하기" in places(), 8); assert kept("save") == save, (kept("save"), save); say("a climb left, gone on with, and the record after a restart are right")
    if (c := crashed()): fail(c[0])
    sh(f"am force-stop {PKG}")

def release():
    spot = places()["게임 시작"][1]; sh(f"am force-stop {PKG}"); adb("uninstall", APP, ok=False); adb("install", "-r", RELEASE, wait=240); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(9); clear(); shot("release-title")
    x, y = .5, spot; sh(f"input tap {round(x * W)} {round(y * H)}"); time.sleep(6); sh(f"input tap {round(W * .5)} {round(H * .52)}"); time.sleep(1.2); shot("release-play")
    a, b = ((OUT / f"release-{n}.png").stat().st_size for n in ("title", "play")); assert min(a, b) > 300_000, f"pictures of the release build are nearly empty: {a}, {b}"
    assert APP in sh("dumpsys activity activities | grep -m1 ResumedActivity"), "the release build is not in front"
    if (c := crashed()): fail(c[0])

if PART != "release": game()
if PART != "game": release()
say("everything passed")
