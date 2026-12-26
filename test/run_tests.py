#!/usr/bin/env python3
"""Runs the scripts with the CPI Groovy Tester: python3 test/run_tests.py <folder of the unpacked tester>"""
import datetime, json, pathlib, re, shutil, subprocess, sys, tempfile

HERE = pathlib.Path(__file__).resolve().parent
TESTER = pathlib.Path(sys.argv[1]).resolve()
work = pathlib.Path(tempfile.mkdtemp())
failed = 0


def run(script, properties, body):
    out = work / "out"
    shutil.rmtree(out, ignore_errors=True)
    (work / "body.xml").write_text(body, encoding="utf8")
    config = {"script": str(HERE.parent / "script" / script), "body": str(work / "body.xml"), "entryMethod": "processData", "messageLogEnabled": True,
              "headers": {}, "properties": properties, "credentials": {}}
    (work / "config.json").write_text(json.dumps(config))
    result = subprocess.run(["java", "@jvm.options", "-jar", "target/cpi-groovy-tester.jar", "run", "--config", str(work / "config.json"), "--outdir", str(out)],
                            cwd=TESTER, capture_output=True, text=True, encoding="utf8")
    body = next((f.read_text(encoding="utf8") for f in out.glob("output.*")), "")
    props = json.loads((out / "properties.json").read_text(encoding="utf8")) if (out / "properties.json").exists() else {}
    return {"ok": result.returncode == 0, "console": result.stdout + result.stderr, "body": body, "names": re.findall("<objectName>(.*?)</objectName>", body), "props": props}


def check(name, condition, detail=""):
    global failed
    print(("ok      " if condition else "FAILED  ") + name)
    if not condition:
        failed += 1
        print(detail["console"][:600] if detail else "")


LIST = (HERE / "list.xml").read_text(encoding="utf8")
READY = (HERE / "ready.xml").read_text(encoding="utf8")
FILTER, REPORT = "filterSmbList.groovy", "reportWaitingFiles.groovy"
stamp = lambda minutes: (datetime.datetime.now(datetime.timezone.utc) - datetime.timedelta(minutes=minutes)).strftime("%Y-%m-%dT%H:%M:%S.000GMT")
files = lambda *items: "<ListFiles>" + "".join(f"<file><objectName>{n}</objectName><type>file</type><endOfFile>5</endOfFile><lastWriteTime>{t}</lastWriteTime></file>" for n, t in items) + "</ListFiles>"

r = run(FILTER, {"smb.files": r"(?i)^invoice_.*\.xml$", "smb.maxFileSize": "5"}, LIST)
check("name and maximum size, newest first", r["names"] == ["invoice_1003 A&amp;B.xml", "invoice_1001.xml"], r)
r = run(FILTER, {"smb.minFileSize": "1"}, LIST)
check("minimum size is inclusive", r["names"] == ["invoice_1002.xml", "invoice_1003 A&amp;B.xml"], r)
r = run(FILTER, {"smb.files": ".", "smb.maxFiles": "1", "smb.sort": "oldest", "smb.orderMode": "unified"}, LIST)
check("oldest first with limit", r["names"] == ["invoice_1001.xml"] and r["props"]["smb.matches"] == "4" and r["props"]["smb.returned"] == "1", r)
r = run(FILTER, {"smb.files": "xyz"}, LIST)
check("no match gives an empty list", r["ok"] and r["names"] == [] and r["props"]["smb.matches"] == "0", r)
r = run(FILTER, {"smb.files": "."}, "<ListFiles/>")
check("empty folder", r["ok"] and r["names"] == [], r)
r = run(FILTER, {"smb.readySuffix": ".ok"}, READY)
check("only files with a ready file", r["names"] == ["b.csv", "a.xml"], r)
r = run(FILTER, {"smb.olderThan": "60"}, files(("old.xml", stamp(90)), ("new.xml", stamp(5))))
check("only files that have not changed for a while", r["names"] == ["old.xml"], r)
r = run(FILTER, {"smb.olderThan": "60"}, files(("odd.xml", "yesterday")))
check("unreadable date with olderThan is an error", not r["ok"] and "odd.xml" in r["console"], r)
for props, expected in [({}, "at least one"), ({"smb.maxFileSize": "5MB"}, "not a valid number"), ({"smb.minFileSize": "5", "smb.maxFileSize": "5"}, "must be smaller"), ({"smb.files": ".", "smb.sort": "name"}, "must be one of")]:
    r = run(FILTER, props, LIST)
    check(f"clear error: {expected}", not r["ok"] and expected in r["console"], r)

r = run(REPORT, {"smb.olderThan": "60", "smb.directory": "in/orders"}, files(("b.xml", "2026-12-21T06:15:00.000GMT"), ("a.xml", "2026-12-20T06:15:00.000GMT")))
check("waiting files stop the message", not r["ok"] and "2 files have been waiting in in/orders for more than 60 minutes: a.xml (2026-12-20 06:15 UTC), b.xml" in r["console"], r)
r = run(REPORT, {}, "<ListFiles/>")
check("no waiting files, no error", r["ok"] and r["props"]["smb.waiting"] == "0", r)
r = run(REPORT, {"smb.failOnFiles": "false", "smb.matches": "250"}, files(*[(f"f{i:02}.xml", stamp(i)) for i in range(12)]))
check("long lists are shortened", r["ok"] and r["props"]["smb.waiting"] == "250" and "and 240 more" in r["props"]["smb.waitingText"], r)

shutil.rmtree(work, ignore_errors=True)
print(f"\n{failed} failed" if failed else "\nAll tests passed")
sys.exit(1 if failed else 0)
