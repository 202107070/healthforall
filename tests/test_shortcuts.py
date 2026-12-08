"""Run with python -m unittest discover -s tests from the Android project."""
import unittest
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main"
A = "{http://schemas.android.com/apk/res/android}"


class ShortcutResources(unittest.TestCase):
    def setUp(self):
        self.manifest = ET.parse(MAIN / "AndroidManifest.xml")
        self.menu = ET.parse(MAIN / "res/xml/shortcuts.xml").find("shortcut")
        self.labels = {s.get("name"): s.text for s in
                       ET.parse(MAIN / "res/values/strings.xml").findall("string")}

    def test_launcher_publishes_menu(self):
        activities = self.manifest.findall("./application/activity")
        launcher = next(a for a in activities if a.find(
            f"./intent-filter/category[@{A}name='android.intent.category.LAUNCHER']") is not None)
        meta = launcher.find(f"meta-data[@{A}name='android.app.shortcuts']")
        self.assertEqual(meta.get(A + "resource"), "@xml/shortcuts")
        self.assertEqual(self.labels[self.menu.get(A + "shortcutShortLabel").split("/")[1]],
                         "AI 건강 비서 실행")
        self.assertEqual(self.labels["pin_voice"], "건강 비서")

    def test_cold_start_target_exists(self):
        intent = self.menu.find("intent")
        package = intent.get(A + "targetPackage")
        target = intent.get(A + "targetClass")
        self.assertIn(f'applicationId = "{package}"', (ROOT / "app/build.gradle.kts").read_text())
        self.assertTrue((MAIN / "java" / (target.replace(".", "/") + ".kt")).is_file())
        activity = self.manifest.find(f"./application/activity[@{A}name='{target[len(package):]}']")
        self.assertIsNotNone(activity)
        self.assertEqual(activity.get(A + "exported"), "false")

    def test_microphone_and_service_visibility(self):
        self.assertIsNotNone(self.manifest.find(
            f"uses-permission[@{A}name='android.permission.RECORD_AUDIO']"))
        self.assertIsNotNone(self.manifest.find(
            f"queries/intent/action[@{A}name='android.speech.RecognitionService']"))
