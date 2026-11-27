import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec=importlib.util.spec_from_file_location("tv",Path(__file__).resolve().parents[1]/"tools/tv.py")
tv=importlib.util.module_from_spec(spec);spec.loader.exec_module(tv)

class ToolTests(unittest.TestCase):
    def test_json_reply(self):
        obj={"appVersion":"0.3.2","current":{"state":"NO_MATCH"}}
        text='Broadcasting: Intent {...}\nBroadcast completed: result=0, data="'+json.dumps(obj)+'"\n'
        self.assertEqual(tv.parse_reply(text),obj)
    def test_failed_broadcast(self):
        with self.assertRaises(RuntimeError):tv.parse_reply('Broadcast completed: result=1, data="error"')
    def test_no_legacy_status(self):
        with self.assertRaises((RuntimeError,ValueError)):tv.parse_reply('Broadcast completed: result=0, data="visual=SHORTS"')
    def test_shell_quote(self):
        with patch.object(tv,"run",return_value="") as call:
            tv.shell(["adb"],"printf","x; $(id)")
            self.assertEqual(call.call_args.args[0],["adb","shell","printf 'x; $(id)'"])
    def test_device_not_guessed(self):
        for data in ["List of devices attached\n","List of devices attached\na\tdevice\nb\tdevice\n"]:
            with patch.object(tv,"run",return_value=data):
                with self.assertRaises(RuntimeError):tv.device(None)
    def test_selected_device(self):
        with patch.object(tv,"run",return_value="List of devices attached\na\tdevice\nb\tunauthorized\n"):
            self.assertEqual(tv.device("a"),["adb","-s","a"])
            with self.assertRaises(RuntimeError):tv.device("b")
    def test_checksum(self):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/"app.apk";path.write_bytes(b"example")
            with self.assertRaises(RuntimeError):tv.checked_apk(path)
            path.with_name("app.apk.sha256").write_text(tv.hashlib.sha256(b"example").hexdigest()+"  app.apk\n")
            tv.checked_apk(path);path.write_bytes(b"changed")
            with self.assertRaises(RuntimeError):tv.checked_apk(path)
    def test_clean_install_only_removes_guard(self):
        calls=[]
        def fake_run(args,**kwargs):
            calls.append(args)
            if args==["adb","devices"]:return "List of devices attached\ntv:5555\tdevice\n"
            if args[-1]=="getprop ro.build.version.sdk":return "32\n"
            if args[-1]=="pm path com.felix.shortsguard":return "package:/data/app/guard.apk\n"
            return "Success\n"
        with patch.object(tv,"run",side_effect=fake_run),patch.object(tv,"checked_apk"),patch.object(tv.shutil,"which",return_value="adb"),patch.object(tv.sys,"argv",["tv.py","fresh-install"]):
            tv.main()
        uninstalls=[a for a in calls if "uninstall" in a]
        self.assertEqual(uninstalls,[["adb","-s","tv:5555","uninstall",tv.PACKAGE]])
        self.assertFalse(any("com.google.android.youtube.tv" in token for a in calls for token in a))
        self.assertFalse(any("settings put" in token for a in calls for token in a))
    def test_connect_refusal_is_failure_even_when_adb_returns_zero(self):
        with patch.object(tv,"run",return_value="failed to connect: Connection refused"),patch.object(tv.shutil,"which",return_value="adb"),patch.object(tv.sys,"argv",["tv.py","connect","192.168.1.50:5555"]):
            with self.assertRaises(RuntimeError):tv.main()

if __name__=="__main__":unittest.main()
