from html.parser import HTMLParser
from pathlib import Path
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
HTML = ROOT / "index.html"
KOTLIN = ROOT / "app/src/main/java/com/akshat/reelstudio/MainActivity.kt"

class EditorParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = []
        self.scripts = []
        self.in_script = False
        self.script_parts = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if "id" in attrs:
            self.ids.append(attrs["id"])
        if tag.lower() == "script":
            self.in_script = True
            self.script_parts = []

    def handle_endtag(self, tag):
        if tag.lower() == "script" and self.in_script:
            self.scripts.append("\n".join(self.script_parts))
            self.in_script = False

    def handle_data(self, data):
        if self.in_script:
            self.script_parts.append(data)

source = HTML.read_text(encoding="utf-8")
parser = EditorParser()
parser.feed(source)
duplicates = sorted({item for item in parser.ids if parser.ids.count(item) > 1})
if duplicates:
    raise SystemExit("Duplicate HTML ids: " + ", ".join(duplicates))

script = "\n".join(parser.scripts)
refs = set(part.split("')", 1)[0] for part in script.split("getElementById('")[1:])
missing = sorted(refs - set(parser.ids))
if missing:
    raise SystemExit("JavaScript references missing HTML ids: " + ", ".join(missing))

with tempfile.NamedTemporaryFile("w", suffix=".js", encoding="utf-8") as tmp:
    tmp.write(script)
    tmp.flush()
    subprocess.run(["node", "--check", tmp.name], check=True)

required = [
    "sceneCounts", "manualSceneRanges", "renderSlots", "shotPlan",
    "MediaRecorder", "captureStream", "musicSource.loop",
    "musicSource.start", "recorder.pause()", "recorder.resume()",
    "audioContext.suspend()", "audioContext.resume()",
    "Math.abs(rendered-target)>0.75", "AndroidExport.beginSaveVideo",
    "AndroidAudio.pickAudio", "speedRamp", "musicBounds"
]
for token in required:
    if token not in script:
        raise SystemExit("Missing expected editor feature: " + token)

native = KOTLIN.read_text(encoding="utf-8")
for token in ["onShowFileChooser", "pickAudio()", "beginSaveVideo(", "appendVideoChunk(", "finishSaveVideo("]:
    if token not in native:
        raise SystemExit("Missing Android bridge method: " + token)

print("Editor validation passed: unique IDs, DOM references, JavaScript syntax, core export and Android bridge checks.")
