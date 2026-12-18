"""Rysunki do omówienia zadania 5 (Nordea): testy „na pałę” vs testy przez powłokę z wymienianym sterownikiem.
Kolejne pliki to klatki pseudo-animacji (każda na osobnym slajdzie).
python3 testy.py → straight-1.svg, straight-2.svg, shell-1.svg … shell-5.svg"""
import os
TU = os.path.dirname(os.path.abspath(__file__))
W, H = 1400, 640
RED, GREEN, GREY, INK, GOLD = "#e0352b", "#2f9e55", "#bbb", "#111", "#8a6a00"

STYLE = f'''<style>
text{{font-family:system-ui,sans-serif;fill:{INK}}}
.mono{{font-family:ui-monospace,Menlo,monospace;font-size:17px}}
.h{{font-weight:700;font-size:20px}}.cap{{font-size:22px}}.capb{{font-size:22px;font-weight:700}}
.box{{fill:#fff;stroke:#333;stroke-width:2}}.mech{{fill:#fff4f2;stroke:{RED};stroke-width:2}}
.new{{fill:#eef8f1;stroke:{GREEN};stroke-width:2}}.ghost{{fill:none;stroke:{GREY};stroke-width:2;stroke-dasharray:7 6}}
.shell{{fill:none;stroke:#7a5cff;stroke-width:3;stroke-dasharray:10 7}}
.w{{fill:{RED};font-weight:700}}.ok{{fill:{GREEN};font-weight:700}}.dim{{opacity:.28}}
.ar{{fill:none;stroke:#555;stroke-width:2}}.arr{{fill:none;stroke:{RED};stroke-width:2}}
</style><defs>
<marker id="a" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto"><path d="M0,0 L10,5 L0,10 z" fill="#555"/></marker>
<marker id="ar" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto"><path d="M0,0 L10,5 L0,10 z" fill="{RED}"/></marker>
</defs>'''


def frame(body):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}">{STYLE}'
            f'<rect width="{W}" height="{H}" rx="14" fill="#fff"/>{body}</svg>')


def words(x, y, parts, cls="mono"):
    """parts: list of (text, is_mechanism_word)."""
    spans = "".join(f'<tspan class="w">{t}</tspan>' if m else f'<tspan>{t}</tspan>' for t, m in parts)
    return f'<text class="{cls}" x="{x}" y="{y}" xml:space="preserve">{spans}</text>'


def group_tree(x, y, cls="", label="Group tree (today)"):
    s = f'<g class="{cls}"><rect class="mech" x="{x}" y="{y}" width="330" height="170" rx="12"/>'
    s += f'<text class="h" x="{x + 16}" y="{y + 30}">{label}</text>'
    pts = [(x + 165, y + 62), (x + 90, y + 108), (x + 240, y + 108), (x + 50, y + 150), (x + 130, y + 150), (x + 240, y + 150)]
    for a, b in [(0, 1), (0, 2), (1, 3), (1, 4), (2, 5)]:
        s += f'<line x1="{pts[a][0]}" y1="{pts[a][1]}" x2="{pts[b][0]}" y2="{pts[b][1]}" stroke="{RED}" stroke-width="2"/>'
    for px, py in pts:
        s += f'<circle cx="{px}" cy="{py}" r="9" fill="#fff" stroke="{RED}" stroke-width="2"/>'
    return s + '</g>'


def new_model(x, y, cls=""):
    s = f'<g class="{cls}"><rect class="new" x="{x}" y="{y}" width="330" height="170" rx="12"/>'
    s += f'<text class="h" x="{x + 16}" y="{y + 30}">New model</text>'
    for i, t in enumerate(["Campsite → Region", "Region → Settings", "Party · Role"]):
        s += f'<rect x="{x + 20 + (i % 2) * 150}" y="{y + 50 + (i // 2) * 56}" width="140" height="42" rx="8" fill="#fff" stroke="{GREEN}"/>'
        s += f'<text x="{x + 90 + (i % 2) * 150}" y="{y + 76 + (i // 2) * 56}" text-anchor="middle" font-size="14">{t}</text>'
    return s + '</g>'


# ---------- testy na pałę ----------
TESTS = [  # z przebiegu „po zwykłemu” 15.12 (prywatne/naive-tests-2026-12-15)
    [("campsite.set", False), ("Parent", True), ("(region);  ", False), ("// \"move\", in the test", False)],
    [("assertThat(", False), ("groupService", True), (".fetchSite", False), ("Group", True), ("(\"PULA\")", False)],
    [("    .get", False), ("Parent", True), ("()).isEqualTo(istria);", False)],
    [("assertThat(", False), ("groupService", True), (".validate", False), ("GroupTree", True), ("()).isTrue();", False)],
    [("assertThat(", False), ("groupService", True), (".isAcceptedAt(club, rovinj.getId()))", False)],
]


def straight(n):
    b = ['<text class="h" x="40" y="50">Your tests</text>',
         '<rect class="box" x="30" y="70" width="700" height="300" rx="12"/>']
    for i, t in enumerate(TESTS):
        b.append(words(54, 116 + i * 52, t))
        ok = n == 1
        b.append(f'<text x="700" y="{116 + i * 52}" text-anchor="end" class="{"ok" if ok else "w"}" font-size="22">{"✓" if ok else "✗"}</text>')
    if n == 1:
        b.append(group_tree(960, 120))
        for i in range(5):
            b.append(f'<path class="arr" d="M730,{110 + i * 52} C840,{110 + i * 52} 860,{170 + i * 18} 958,{170 + i * 18}" marker-end="url(#ar)"/>')
        b.append('<text class="capb" x="40" y="430">Every test reaches straight into the mechanism.</text>')
        b.append(f'<text class="cap" x="40" y="466">Its words are in the fixtures and the asserts: <tspan class="w">group, parent, tree</tspan>.</text>')
        b.append('<text class="cap" x="40" y="502">Plain Claude, one prompt: 6 tests, 90 s, all green.</text>')
        b.append('<text class="cap" x="40" y="538">Test names in business words. Bodies: <tspan class="w">group</tspan> ×77, <tspan class="w">GroupService</tspan> ×31.</text>')
    else:
        b.append(group_tree(960, 90, "dim"))
        b.append(f'<line x1="950" y1="80" x2="1300" y2="270" stroke="{RED}" stroke-width="5"/>')
        b.append(new_model(960, 300))
        for i in range(5):
            b.append(f'<path class="arr" d="M730,{110 + i * 52} C800,{110 + i * 52} 820,{150 + i * 14} 870,{150 + i * 14}"/>'
                     f'<text x="880" y="{156 + i * 14}" class="w" font-size="18">✗</text>')
        b.append('<text class="capb" x="40" y="430">Change the model, and the tests go to the bin.</text>')
        b.append('<text class="cap" x="40" y="466">They don\'t compile: no group, no parent, no ancestors.</text>')
        b.append('<text class="cap" x="40" y="502">They protected the mechanism, not the behaviour.</text>')
        b.append('<text class="cap" x="40" y="538">And they are gone exactly when you need them.</text>')
    return frame("".join(b))


# ---------- testy przez powłokę ----------
SCEN = ["Given Rovinj is in Istria", "When Rovinj moves to Dalmatia", "Then Rovinj follows Dalmatia's settings"]


def shell(n):
    b = []
    X = 40
    # scenariusz
    b.append(f'<rect class="box" x="{X}" y="30" width="640" height="130" rx="12"/><text class="h" x="{X + 16}" y="58">Scenario</text>')
    for i, t in enumerate(SCEN):
        b.append(f'<text class="mono" x="{X + 20}" y="{90 + i * 26}">{t}</text>')
    if n >= 2:
        b.append(f'<path class="ar" d="M{X + 320},160 L{X + 320},182" marker-end="url(#a)"/>')
        b.append(f'<rect class="box" x="{X}" y="184" width="640" height="60" rx="12"/><text class="h" x="{X + 16}" y="210">DSL</text>')
        b.append(f'<text class="mono" x="{X + 90}" y="211">campsite("Rovinj").movesTo("Dalmatia")</text>')
        b.append(f'<path class="ar" d="M{X + 320},244 L{X + 320},266" marker-end="url(#a)"/>')
        b.append(f'<rect class="box" x="{X}" y="268" width="640" height="60" rx="12"/><text class="h" x="{X + 16}" y="294">Port</text>')
        b.append(f'<text class="mono" x="{X + 90}" y="295">move(campsite, region) · settingOf(campsite, key)</text>')
        b.append(f'<rect class="shell" x="{X - 14}" y="18" width="668" height="322" rx="18"/>')
        b.append(f'<text x="{X + 330}" y="360" text-anchor="middle" style="fill:#7a5cff" font-weight="700" font-size="16">the shell · no mechanism words</text>')
    # sterowniki i systemy
    old_dim = n == 5
    if n >= 3:
        cls = "dim" if old_dim else ""
        b.append(f'<g class="{cls}"><path class="ar" d="M{X + 165},328 L{X + 165},366" marker-end="url(#a)"/>'
                 f'<rect class="mech" x="{X}" y="368" width="320" height="64" rx="12"/><text class="h" x="{X + 16}" y="394">Old driver</text>'
                 + words(X + 16, 420, [("Group", True), ("Service, ", False), ("parent", True)]) + '</g>')
        b.append(group_tree(X - 5, 452, "dim" if old_dim else "", "Group tree"))
    if n >= 4:
        conn = n == 5
        b.append(f'<path class="{"ar" if conn else "ar dim"}" d="M{X + 490},328 L{X + 490},366" {"marker-end=" + chr(34) + "url(#a)" + chr(34) if conn else ""}/>')
        b.append(f'<rect class="{"new" if conn else "ghost"}" x="{X + 340}" y="368" width="300" height="64" rx="12"/>'
                 f'<text class="h" x="{X + 356}" y="394">New driver</text><text class="mono" x="{X + 356}" y="420">Region, Settings, Party</text>')
        b.append(new_model(X + 330, 452, "" if conn else "dim"))
    # status przy scenariuszu
    if n >= 3:
        b.append(f'<text x="{X + 620}" y="58" text-anchor="end" class="ok" font-size="26">✓</text>')
    caps = {
        1: ["Start from the behaviour,", "in the words of the business.",
            "No group, no parent, no tree.", "Just what someone can see."],
        2: ["Below it, a DSL and a port:", "the shell.",
            "Still no mechanism words.", "A script checks that against",
            "forbidden words taken from the island's code."],
        3: ["Only the driver knows the mechanism.",
            "It turns move(campsite, region)", "into GroupService calls.",
            "Green on the old system.", "Break one 'then' once: red from the assert."],
        4: ["The new model comes.", "You write a second driver,",
            "under the same port.", "The scenario doesn't move."],
        5: ["Swap the driver.", "The same scenarios, unchanged,", "run on the new model.",
            "Green: you kept the behaviour.",
            "Red: a bug, or a decision", "to ask the business about."],
    }[n]
    for i, c in enumerate(caps):
        b.append(f'<text class="{"capb" if i == 0 else "cap"}" x="740" y="{80 + i * 40}">{c}</text>')
    return frame("".join(b))


for k in (1, 2):
    open(os.path.join(TU, f"straight-{k}.svg"), "w").write(straight(k))
for k in range(1, 6):
    open(os.path.join(TU, f"shell-{k}.svg"), "w").write(shell(k))
print("ok")
