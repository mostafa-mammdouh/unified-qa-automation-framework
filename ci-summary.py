"""Export only test names, timings and outcomes. Never publish system properties."""
import json
from pathlib import Path
from xml.etree import ElementTree as ET

rows = []
seconds = 0
for file in Path("target/surefire-reports").glob("TEST-*.xml"):
    suite = ET.parse(file).getroot()
    seconds += float(suite.attrib["time"])
    for case in suite.findall("testcase"):
        status = "passed"
        if case.find("skipped") is not None:
            status = "skipped"
        if case.find("failure") is not None or case.find("error") is not None:
            status = "failed"
        rows.append(dict(name=case.attrib["name"], seconds=float(case.get("time","0")), status=status))

if not rows:
    raise SystemExit("No tests reported")
Path("checks.json").write_text(json.dumps(dict(seconds=seconds, rows=rows), indent=2))
for row in rows:
    print(row["name"], row["status"], row["seconds"])
if any(row["status"] != "passed" for row in rows):
    raise SystemExit("Incomplete test run. Check the failed and skipped cases above.")
